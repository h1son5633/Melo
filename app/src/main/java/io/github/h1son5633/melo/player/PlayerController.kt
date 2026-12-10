package io.github.h1son5633.melo.player

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.h1son5633.melo.data.local.HistoryEntity
import io.github.h1son5633.melo.data.local.MeloDatabase
import io.github.h1son5633.melo.data.local.SessionStore
import io.github.h1son5633.melo.data.model.PlaybackPermissionException
import io.github.h1son5633.melo.data.model.Track
import io.github.h1son5633.melo.source.SourceRegistry
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

enum class PlayMode { SEQUENCE, SHUFFLE, REPEAT_ONE }

data class PlayerUiState(
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val mode: PlayMode = PlayMode.SEQUENCE,
    val quality: String = "high",
    val message: String? = null,
) {
    val current: Track? get() = queue.getOrNull(currentIndex)
}

/**
 * 播放内核（规格 §6）：ExoPlayer + MediaSessionService 前台服务。
 * 地址在播放时经音源 resolve() 解析（ResolvingDataSource 语义的等价实现：先解析后建 MediaItem，
 * 并保留 alternatives 作为失败回退地址）；连续 3 首失败暂停并提示；队列/进度落盘恢复（不自动播放）。
 */
@Singleton
class PlayerController @Inject constructor(
    @ApplicationContext context: Context,
    private val registry: SourceRegistry,
    private val database: MeloDatabase,
    private val store: SessionStore,
) {
    val player: ExoPlayer = ExoPlayer.Builder(context).build()
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(Dispatchers.Main)
    private var sleepJob: Job? = null
    private var consecutiveFailures = 0

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.value = _state.value.copy(isPlaying = isPlaying)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val index = player.currentMediaItemIndex
                _state.value = _state.value.copy(currentIndex = index)
                _state.value.current?.let { track ->
                    scope.launch(Dispatchers.IO) {
                        database.dao().upsertHistory(track.toHistoryEntity())
                    }
                }
                persistQueue()
            }

            override fun onPlayerError(error: PlaybackException) {
                onTrackFailed("播放失败，已跳到下一首")
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                _state.value = _state.value.copy(durationMs = player.duration.coerceAtLeast(0L))
            }
        })
        scope.launch { restoreQueue() }
        scope.launch {
            while (true) {
                _state.value = _state.value.copy(
                    positionMs = player.currentPosition.coerceAtLeast(0L),
                    durationMs = player.duration.coerceAtLeast(0L),
                )
                delay(500)
            }
        }
    }

    fun playQueue(tracks: List<Track>, startIndex: Int) {
        if (tracks.isEmpty()) return
        startService()
        _state.value = _state.value.copy(queue = tracks, currentIndex = startIndex, message = null)
        scope.launch { buildAndPlay(tracks, startIndex) }
    }

    fun playSingle(track: Track) = playQueue(listOf(track), 0)

    fun togglePlay() {
        startService()
        if (player.isPlaying) player.pause() else player.play()
    }

    fun next() { if (player.hasNextMediaItem()) player.seekToNextMediaItem() }
    fun previous() { if (player.hasPreviousMediaItem()) player.seekToPreviousMediaItem() }
    fun seekTo(positionMs: Long) { player.seekTo(positionMs) }

    fun setMode(mode: PlayMode) {
        _state.value = _state.value.copy(mode = mode)
        player.repeatMode = if (mode == PlayMode.REPEAT_ONE) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        player.shuffleModeEnabled = mode == PlayMode.SHUFFLE
    }

    fun setQuality(quality: String) {
        _state.value = _state.value.copy(quality = quality)
        val current = _state.value.current ?: return
        val index = _state.value.currentIndex
        val position = player.currentPosition
        scope.launch {
            val address = runCatching {
                registry.get(current.sourceId).resolve(current, quality)
            }.getOrNull() ?: return@launch
            val item = mediaItem(current, address.url)
            player.replaceMediaItem(index, item)
            player.seekTo(index, position)
            player.play()
        }
    }

    fun moveQueueItem(from: Int, to: Int) {
        player.moveMediaItem(from, to)
        val queue = _state.value.queue.toMutableList()
        queue.add(to, queue.removeAt(from))
        _state.value = _state.value.copy(queue = queue)
        persistQueue()
    }

    fun removeQueueItem(index: Int) {
        player.removeMediaItem(index)
        val queue = _state.value.queue.toMutableList()
        if (index in queue.indices) queue.removeAt(index)
        _state.value = _state.value.copy(queue = queue)
        persistQueue()
    }

    fun setSleepTimer(minutes: Int) {
        sleepJob?.cancel()
        if (minutes <= 0) return
        sleepJob = scope.launch {
            delay(minutes * 60_000L)
            player.pause()
        }
    }

    fun clearMessage() { _state.value = _state.value.copy(message = null) }

    private suspend fun buildAndPlay(tracks: List<Track>, startIndex: Int) {
        val items = mutableListOf<MediaItem>()
        var failures = 0
        for (track in tracks) {
            if (track.sourceId == "local") {
                items += mediaItem(track, track.remoteId)
                continue
            }
            val address = runCatching {
                registry.get(track.sourceId).resolve(track, _state.value.quality)
            }.getOrElse { error ->
                failures++
                if (error is PlaybackPermissionException) {
                    _state.value = _state.value.copy(message = "当前账号无此曲目的播放权限")
                }
                null
            }
            if (address == null) {
                items += MediaItem.Builder().setMediaId(track.stableId).build()
            } else {
                items += mediaItem(track, address.url)
            }
        }
        if (failures >= tracks.size) {
            _state.value = _state.value.copy(message = "所选曲目暂时无法播放")
            return
        }
        player.setMediaItems(items, startIndex, 0L)
        player.prepare()
        player.play()
    }

    private fun mediaItem(track: Track, url: String): MediaItem = MediaItem.Builder()
        .setMediaId(track.stableId)
        .setUri(url)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artists)
                .setAlbumTitle(track.album)
                .setArtworkUri(track.artworkUrl?.let { android.net.Uri.parse(it) })
                .build(),
        )
        .build()

    private fun onTrackFailed(message: String) {
        consecutiveFailures++
        if (consecutiveFailures >= 3) {
            player.pause()
            _state.value = _state.value.copy(message = "连续多首播放失败，已暂停")
            consecutiveFailures = 0
        } else {
            _state.value = _state.value.copy(message = message)
            if (player.hasNextMediaItem()) player.seekToNextMediaItem()
        }
    }

    private fun startService() {
        val intent = Intent(appContext, PlaybackService::class.java)
        ContextCompat.startForegroundService(appContext, intent)
    }

    private fun persistQueue() {
        val snapshot = _state.value
        scope.launch(Dispatchers.IO) {
            val array = JSONArray()
            snapshot.queue.forEach { track ->
                array.put(JSONObject().apply {
                    put("sourceId", track.sourceId); put("remoteId", track.remoteId)
                    put("title", track.title); put("artists", track.artists)
                    put("album", track.album); put("artworkUrl", track.artworkUrl ?: "")
                    put("durationMs", track.durationMs)
                    put("opaque", JSONObject(track.opaque))
                })
            }
            store.putPlain("playback.queue", array.toString())
            store.putPlain("playback.index", snapshot.currentIndex.toString())
        }
    }

    private suspend fun restoreQueue() {
        val raw = store.getPlain("playback.queue") ?: return
        runCatching {
            val array = JSONArray(raw)
            val tracks = (0 until array.length()).map { i ->
                val obj = array.getJSONObject(i)
                val opaqueObj = obj.optJSONObject("opaque") ?: JSONObject()
                val opaque = mutableMapOf<String, String>()
                opaqueObj.keys().forEach { k -> opaque[k] = opaqueObj.optString(k) }
                Track(
                    sourceId = obj.optString("sourceId"),
                    remoteId = obj.optString("remoteId"),
                    title = obj.optString("title"),
                    artists = obj.optString("artists"),
                    album = obj.optString("album"),
                    artworkUrl = obj.optString("artworkUrl").ifBlank { null },
                    durationMs = obj.optLong("durationMs"),
                    opaque = opaque,
                )
            }
            val index = store.getPlain("playback.index")?.toIntOrNull() ?: 0
            if (tracks.isNotEmpty()) {
                _state.value = _state.value.copy(queue = tracks, currentIndex = index.coerceIn(0, tracks.lastIndex))
                // 恢复队列但不自动播放（规格 §6）；用户点播后由 buildAndPlay 解析地址。
                val items = tracks.map { track ->
                    MediaItem.Builder().setMediaId(track.stableId)
                        .setMediaMetadata(
                            MediaMetadata.Builder().setTitle(track.title).setArtist(track.artists).build(),
                        ).build()
                }
                player.setMediaItems(items, _state.value.currentIndex, 0L)
                player.prepare()
            }
        }
    }

    private fun Track.toHistoryEntity(): HistoryEntity = HistoryEntity(
        stableId = stableId, sourceId = sourceId, remoteId = remoteId, title = title,
        artists = artists, album = album, artworkUrl = artworkUrl, durationMs = durationMs,
        opaqueJson = JSONObject(opaque).toString(), playedAtEpochMs = System.currentTimeMillis(),
    )
}
