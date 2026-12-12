package io.github.h1son5633.melo.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.h1son5633.melo.data.local.HistoryEntity
import io.github.h1son5633.melo.data.local.MeloDatabase
import io.github.h1son5633.melo.data.local.SessionStore
import io.github.h1son5633.melo.data.model.PlaybackAddress
import io.github.h1son5633.melo.data.model.PlaybackPermissionException
import io.github.h1son5633.melo.data.model.SessionExpiredException
import io.github.h1son5633.melo.data.model.Track
import io.github.h1son5633.melo.source.SourceRegistry
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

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
 * 播放内核：ExoPlayer + MediaSessionService。队列先只建元数据 MediaItem；真实播放地址在
 * DataSource 准备阶段按需解析，并按过期时间刷新、按备用地址顺序回退。
 */
@Singleton
class PlayerController @Inject constructor(
    @ApplicationContext context: Context,
    private val registry: SourceRegistry,
    private val database: MeloDatabase,
    private val store: SessionStore,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var sleepJob: Job? = null
    private var consecutiveFailures = 0

    private val listenSync = ListenSync(
        netease = { registry.get("netease") as? io.github.h1son5633.melo.source.netease.NeteaseSource },
        scope = scope,
    )

    fun setNcblSyncEnabled(enabled: Boolean) {
        listenSync.enabled = enabled
        if (!enabled) listenSync.finish(completed = false)
    }

    private val addressCache = mutableMapOf<String, PlaybackAddress>()
    private val reresolvedOnce = mutableSetOf<String>()
    private val alternativeIndex = mutableMapOf<String, Int>()
    // 不在注入期 runBlocking 读 DataStore 堵主线程（启动卡退候选）；缓存上限用默认值，
    // 设置里的 cacheMb 仅作信息展示（与既有行为一致）。
    private val cacheMaxBytes: Long = 512L * 1024L * 1024L
    private val playbackCache: SimpleCache? = runCatching {
        val cacheDir = File(appContext.cacheDir, "media-cache")
        SimpleCache(cacheDir, LeastRecentlyUsedCacheEvictor(cacheMaxBytes))
    }.getOrNull()

    private val resolver = object : ResolvingDataSource.Resolver {
        override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
            val uri = dataSpec.uri
            if (uri.scheme != PLACEHOLDER_SCHEME) return dataSpec
            val stableId = uri.lastPathSegment ?: throw IOException("缺少曲目 ID")
            val track = _state.value.queue.firstOrNull { it.stableId == stableId }
                ?: throw IOException("曲目不在当前队列中")
            if (track.sourceId == "local") {
                return dataSpec.withUri(Uri.parse(track.remoteId))
            }
            val address = resolveCachedAddress(track)
            val index = alternativeIndex[stableId] ?: 0
            val resolvedUrl = address.urlAt(index) ?: throw IOException("播放地址不可用")
            return dataSpec
                .withUri(Uri.parse(resolvedUrl))
                .withRequestHeaders(address.headers)
        }
    }

    private val player: ExoPlayer = run {
        val upstream = OkHttpDataSource.Factory(OkHttpClient())
        val resolving = ResolvingDataSource.Factory(upstream, resolver)
        // cache 为 null 时不经 CacheDataSource（其构造对 cache 非空断言，兜底反成崩溃）
        val cacheFactory: androidx.media3.datasource.DataSource.Factory =
            if (playbackCache != null) {
                CacheDataSource.Factory().apply {
                    setCache(playbackCache)
                    setUpstreamDataSourceFactory(resolving)
                }
            } else {
                resolving
            }
        ExoPlayer.Builder(appContext)
            .setMediaSourceFactory(DefaultMediaSourceFactory(cacheFactory))
            .build()
    }

    val playerPublic: ExoPlayer get() = player

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.value = _state.value.copy(isPlaying = isPlaying)
                if (isPlaying) consecutiveFailures = 0
                if (!isPlaying) listenSync.onCheckpoint()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // NCBL：先结算旧会话（AUTO=播完），再切到新曲
                listenSync.finish(completed = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
                val index = player.currentMediaItemIndex
                _state.value = _state.value.copy(currentIndex = index)
                // 失败计数只在真正播起来时清零，否则熔断永不触发、失败环无限重试
                _state.value.current?.let { track ->
                    scope.launch(Dispatchers.IO) {
                        database.dao().upsertHistory(track.toHistoryEntity())
                    }
                }
                persistQueue()
            }

            override fun onPlayerError(error: PlaybackException) {
                handlePlaybackError(error)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                _state.value = _state.value.copy(durationMs = player.duration.coerceAtLeast(0L))
            }
        })
        scope.launch {
            listenSync.enabled =
                store.getPlain("settings.ncblListenSync")?.toBooleanStrictOrNull() ?: true
        }
        scope.launch { restoreQueue() }
        scope.launch {
            while (true) {
                _state.value = _state.value.copy(
                    positionMs = player.currentPosition.coerceAtLeast(0L),
                    durationMs = player.duration.coerceAtLeast(0L),
                )
                listenSync.onTick(_state.value.current, player.isPlaying)
                delay(500)
            }
        }
    }

    fun playQueue(tracks: List<Track>, startIndex: Int) {
        if (tracks.isEmpty()) return
        startService()
        addressCache.clear()
        alternativeIndex.clear()
        reresolvedOnce.clear()
        _state.value = _state.value.copy(queue = tracks, currentIndex = startIndex, message = null)
        // 未登录点歌明确引导（仍尝试匿名可播曲目，失败时错误条也会说明）
        val first = tracks.getOrNull(startIndex)
        if (first != null && first.sourceId != "local") {
            scope.launch {
                val status = runCatching {
                    registry.get(first.sourceId).sessionStatus()
                }.getOrNull()
                if (status != null &&
                    status != io.github.h1son5633.melo.data.model.SessionStatus.AUTHENTICATED &&
                    _state.value.message == null
                ) {
                    _state.value = _state.value.copy(message = "未登录，部分歌曲可能无法播放，登录后试试")
                }
            }
        }
        scope.launch { buildAndPlay(tracks, startIndex) }
    }

    fun playSingle(track: Track) = playQueue(listOf(track), 0)

    /** 下一首播放：插入当前曲之后（队列为空则直接播放）。 */
    fun playNext(track: Track) {
        val queue = _state.value.queue
        if (queue.isEmpty()) { playSingle(track); return }
        val insertAt = (_state.value.currentIndex + 1).coerceIn(0, queue.size)
        player.addMediaItem(insertAt, mediaItem(track))
        _state.value = _state.value.copy(
            queue = queue.toMutableList().apply { add(insertAt, track) },
            message = "已设为下一首播放",
        )
        persistQueue()
    }

    /** 加入队列末尾（队列为空则直接播放）。 */
    fun enqueue(track: Track) {
        val queue = _state.value.queue
        if (queue.isEmpty()) { playSingle(track); return }
        player.addMediaItem(mediaItem(track))
        _state.value = _state.value.copy(queue = queue + track, message = "已加入队列")
        persistQueue()
    }

    fun togglePlay() {
        startService()
        if (player.isPlaying) {
            player.pause()
        } else {
            // 出错后 ExoPlayer 在 STATE_IDLE，不 prepare 再 play 永远不出声
            if (player.playbackState == Player.STATE_IDLE && player.mediaItemCount > 0) {
                player.prepare()
            }
            player.play()
        }
    }

    fun next() { if (player.hasNextMediaItem()) player.seekToNextMediaItem() }
    fun previous() { if (player.hasPreviousMediaItem()) player.seekToPreviousMediaItem() }
    fun seekTo(positionMs: Long) { listenSync.onCheckpoint(); player.seekTo(positionMs) }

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
        addressCache.remove(current.stableId)
        alternativeIndex.remove(current.stableId)
        player.replaceMediaItem(index, mediaItem(current))
        player.seekTo(index, position)
        player.play()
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
        val items = tracks.map { mediaItem(it) }
        player.setMediaItems(items, startIndex, 0L)
        player.prepare()
        player.play()
    }

    private fun mediaItem(track: Track): MediaItem {
        val uri = if (track.sourceId == "local") {
            Uri.parse(track.remoteId)
        } else {
            Uri.parse("$PLACEHOLDER_SCHEME://track/${track.stableId}")
        }
        return MediaItem.Builder()
            .setMediaId(track.stableId)
            .setUri(uri)
            .setCustomCacheKey(track.stableId)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artists)
                    .setAlbumTitle(track.album)
                    .setArtworkUri(track.artworkUrl?.let { Uri.parse(it) })
                    .build(),
            )
            .build()
    }

    private fun resolveCachedAddress(track: Track): PlaybackAddress {
        synchronized(addressCache) {
            addressCache[track.stableId]?.takeIf { it.isValid() }?.let { return it }
            addressCache.remove(track.stableId)
        }
        val address = runBlocking(Dispatchers.IO) {
            try {
                registry.get(track.sourceId).resolve(track, _state.value.quality)
            } catch (e: PlaybackPermissionException) {
                throw IOException(e.message ?: "未登录或无播放权限，登录后试试", e)
            } catch (e: SessionExpiredException) {
                throw IOException(e.message ?: "登录已过期", e)
            } catch (e: Exception) {
                throw IOException("播放地址获取失败，检查网络后重试", e)
            }
        }
        synchronized(addressCache) { addressCache[track.stableId] = address }
        return address
    }

    private fun handlePlaybackError(error: PlaybackException) {
        val track = _state.value.current ?: run { onTrackFailed("播放失败"); return }
        val cached = addressCache[track.stableId]
        val currentAlt = alternativeIndex[track.stableId] ?: 0
        if (cached != null && currentAlt < cached.playableUrls().lastIndex) {
            alternativeIndex[track.stableId] = currentAlt + 1
            consecutiveFailures++
            _state.value = _state.value.copy(message = "正在切换备用线路")
            val index = player.currentMediaItemIndex
            val position = player.currentPosition
            player.replaceMediaItem(index, mediaItem(track))
            player.seekTo(index, position)
            player.prepare()
            player.play()
            return
        }
        // 备用线路也失败：清掉缓存地址重新解析一次（地址过期/登录后旧地址
        // 仍按未登录缓存时靠这步自愈），只重试一次防失败环。
        if (cached != null && track.stableId !in reresolvedOnce) {
            reresolvedOnce += track.stableId
            synchronized(addressCache) { addressCache.remove(track.stableId) }
            alternativeIndex.remove(track.stableId)
            _state.value = _state.value.copy(message = "正在重新获取播放地址")
            val index = player.currentMediaItemIndex
            player.replaceMediaItem(index, mediaItem(track))
            player.seekTo(index, 0L)
            player.prepare()
            player.play()
            return
        }
        // 错误提示只给小条中文，禁止原始英文堆栈大泡泡盖封面
        onTrackFailed(friendlyPlaybackMessage(error))
    }

    private fun friendlyPlaybackMessage(error: PlaybackException): String {
        var cause: Throwable? = error
        while (cause != null) {
            if (cause is PlaybackPermissionException) {
                return cause.message?.takeIf { it.isNotBlank() }
                    ?: "未登录或无播放权限，登录后试试"
            }
            if (cause is SessionExpiredException) return "登录已过期，请重新登录"
            cause = cause.cause
        }
        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            -> "网络连接失败，检查网络后重试"
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
                "未登录或无播放权限，登录后试试"
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            -> "这首歌暂时无法播放，已跳到下一首"
            else -> "播放失败，已跳到下一首"
        }
    }

    private fun onTrackFailed(message: String) {
        consecutiveFailures++
        if (consecutiveFailures >= 3) {
            player.pause()
            _state.value = _state.value.copy(message = "连续多首播放失败，已暂停")
            consecutiveFailures = 0
        } else {
            _state.value = _state.value.copy(message = message)
            if (player.hasNextMediaItem()) {
                player.seekToNextMediaItem()
                player.prepare()
                player.play()
            }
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
                val items = tracks.map { mediaItem(it) }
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

    private companion object {
        const val PLACEHOLDER_SCHEME = "melo"
    }
}
