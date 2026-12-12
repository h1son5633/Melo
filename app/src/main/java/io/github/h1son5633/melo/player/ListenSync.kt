package io.github.h1son5633.melo.player

import android.os.SystemClock
import io.github.h1son5633.melo.data.model.Track
import io.github.h1son5633.melo.source.netease.NeteasePlaybackLog
import io.github.h1son5633.melo.source.netease.NeteaseSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.ConnectException
import java.net.UnknownHostException
import java.util.UUID
import javax.net.ssl.SSLException
import kotlin.math.min

/**
 * NCBL 网易云听歌时长同步（松果 NeteaseListenSyncReporter 语义移植）：
 * - _plv 开始日志：会话第一份检查点快照时发一次（跨过 min(30s, 时长一半)/
 *   满 30s/暂停/seek 先到者）；
 * - _pld 完成日志：会话结束结算一次，playedMs >= min(duration/2, 30s) 才报，
 *   秒数向下取整且不超过歌长；
 * - 累计用单调时钟只在真正在播时累加，暂停不计、seek 不虚增、间隔 >10s 不计；
 * - 失败不重试、不影响播放；开关关时零网络流量。
 * 真机是否入账以网易云官方听歌时长为准。
 */
class ListenSync(
    private val netease: () -> NeteaseSource?,
    private val scope: CoroutineScope,
) {
    @Volatile var enabled: Boolean = true

    private class Session(
        val eventId: String,
        val track: Track,
        val startedAtMs: Long,
    ) {
        var playedMs: Long = 0L
        var lastTickMs: Long = 0L
        var startSent: Boolean = false
        var checkpointed: Boolean = false
        var lastCheckpointPlayedMs: Long = 0L
    }

    private var session: Session? = null
    private val deviceId: String = UUID.randomUUID().toString()
    private val client = OkHttpClient()

    /** 播放状态采样（PlayerController 500ms ticker 调用）。 */
    fun onTick(track: Track?, isPlaying: Boolean) {
        if (!enabled || track == null || track.sourceId != "netease") {
            if (session != null && (track == null || track.sourceId != "netease")) {
                finish(completed = false)
            }
            return
        }
        val now = SystemClock.elapsedRealtime()
        val current = session
        if (current == null || current.track.stableId != track.stableId) {
            if (current != null) finish(completed = false)
            if (!isPlaying) return
            session = Session(UUID.randomUUID().toString(), track, System.currentTimeMillis())
                .apply { lastTickMs = now }
            return
        }
        val dt = now - current.lastTickMs
        current.lastTickMs = now
        if (isPlaying && dt in 1..10_000) current.playedMs += dt
        val threshold = thresholdMs(track.durationMs)
        val crossed = current.playedMs >= threshold
        val dueCheckpoint = current.playedMs - current.lastCheckpointPlayedMs >= 30_000L
        if (!current.startSent && (crossed || dueCheckpoint)) {
            current.startSent = true
            current.checkpointed = true
            current.lastCheckpointPlayedMs = current.playedMs
            upload(track, NeteasePlaybackLog.Event.START, seconds = 0, completed = false)
        }
    }

    /** 暂停/seek 等强制检查点：还没发 _plv 就补发。 */
    fun onCheckpoint() {
        val current = session ?: return
        if (!enabled || current.startSent || current.playedMs <= 0L) return
        current.startSent = true
        current.checkpointed = true
        upload(current.track, NeteasePlaybackLog.Event.START, seconds = 0, completed = false)
    }

    /** 会话结束结算 _pld。 */
    fun finish(completed: Boolean) {
        val current = session ?: return
        session = null
        if (!enabled) return
        val threshold = thresholdMs(current.track.durationMs)
        if (current.playedMs < threshold) return
        val durationSec = (current.track.durationMs / 1000L).toInt()
        var seconds = (current.playedMs / 1000L).toInt()
        if (durationSec > 0) seconds = min(seconds, durationSec)
        val done = completed ||
            (current.track.durationMs > 0 && current.playedMs >= current.track.durationMs - 1_500L)
        upload(current.track, NeteasePlaybackLog.Event.FINISH, seconds, done)
    }

    private fun thresholdMs(durationMs: Long): Long =
        if (durationMs > 0) min(durationMs / 2, 30_000L) else 30_000L

    private fun upload(
        track: Track,
        event: NeteasePlaybackLog.Event,
        seconds: Int,
        completed: Boolean,
    ) {
        val trackId = track.remoteId.toLongOrNull()?.takeIf { it > 0 } ?: return
        scope.launch(Dispatchers.IO) {
            runCatching {
                val source = netease() ?: return@launch
                val (_, cookie) = source.ncblSession() ?: return@launch
                val cookies = cookie.split(";").mapNotNull { part ->
                    val kv = part.trim().split("=", limit = 2)
                    if (kv.size == 2) kv[0] to kv[1] else null
                }.toMap()
                if (cookies["MUSIC_U"].isNullOrEmpty()) return@launch
                val upload = NeteasePlaybackLog.buildUpload(
                    song = NeteasePlaybackLog.Song(
                        id = trackId,
                        sourceId = 0L,
                        durationSec = (track.durationMs / 1000L).toInt(),
                        quality = null,
                        fee = 0,
                    ),
                    event = event,
                    seconds = seconds,
                    completed = completed,
                    cookies = cookies,
                    deviceId = deviceId,
                )
                postUpload(upload)
            }
        }
    }

    private suspend fun postUpload(upload: NeteasePlaybackLog.Upload) {
        val urls = listOf(
            "https://clientlog3.music.163.com/api/clientlog/encrypt/upload?multiupload=true",
            "https://music.163.com/api/clientlog/encrypt/upload?multiupload=true",
        )
        for ((index, url) in urls.withIndex()) {
            try {
                withContext(Dispatchers.IO) {
                    val request = Request.Builder().url(url)
                        .post(upload.body.toRequestBody(upload.contentType.toMediaType()))
                        .header("Referer", "https://music.163.com/di")
                        .header("User-Agent", NCBL_UA)
                        .header("Accept-Language", "zh-CN,zh;q=0.8")
                        .header("Cookie", upload.cookieHeader)
                        .build()
                    client.newCall(request).execute().use { response ->
                        val json = runCatching { JSONObject(response.body.string()) }.getOrNull()
                        val success = json?.optJSONObject("data")
                            ?.optJSONArray("successfiles")?.toString()
                            ?.contains(upload.filename) == true
                        check(success) { "NCBL 服务器未确认接收" }
                    }
                }
                return
            } catch (e: Exception) {
                val connectFailure = e is UnknownHostException ||
                    e is ConnectException || e is SSLException
                if (!connectFailure || index == urls.lastIndex) return
            }
        }
    }

    private companion object {
        const val NCBL_UA =
            "Mozilla/5.0 (Windows NT 10.0; WOW64) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/91.0.4472.164 Safari/537.36 NeteaseMusicDesktop/3.1.35"
    }
}
