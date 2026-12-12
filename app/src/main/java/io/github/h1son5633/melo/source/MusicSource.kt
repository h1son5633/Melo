package io.github.h1son5633.melo.source

import io.github.h1son5633.melo.data.model.AccountInfo
import io.github.h1son5633.melo.data.model.Lyrics
import io.github.h1son5633.melo.data.model.PlaybackAddress
import io.github.h1son5633.melo.data.model.PlaylistSummary
import io.github.h1son5633.melo.data.model.SessionStatus
import io.github.h1son5633.melo.data.model.Track

enum class QrStatus { WAITING, SCANNED, EXPIRED, SUCCESS }

data class QrChallenge(val key: String, val content: String)

/** 登录接口结果：失败必须带具体原因（接口 code/message），不许只给笼统失败。 */
data class AuthResult(
    val success: Boolean,
    val code: Int? = null,
    val message: String,
)

data class HomeFeed(val dailyTracks: List<Track>, val playlists: List<PlaylistSummary>)

/**
 * 进程内音源接口（规格 §2）：AuthProvider / Catalog / Playback / Lyrics 四部分合一，
 * 字段与语义对齐 MusicOne SourceAuthentication / SourceContract，不用动态加载方案。
 */
interface MusicSource {
    val id: String
    val displayName: String
    /** WebView 登录入口（平台要求网页登录/验证时使用），无则为 null。 */
    val webLoginUrl: String? get() = null

    suspend fun sessionStatus(): SessionStatus
    suspend fun account(): AccountInfo?
    suspend fun logout()

    suspend fun beginQrLogin(): QrChallenge?
    suspend fun pollQrLogin(key: String): QrStatus
    suspend fun sendSmsCode(phone: String): AuthResult =
        AuthResult(false, null, "$displayName 不支持验证码登录，请用网页登录")
    suspend fun loginWithSms(phone: String, code: String): AuthResult =
        AuthResult(false, null, "$displayName 不支持验证码登录，请用网页登录")
    /** WebView 登录结束后用其 cookie 刷新会话。 */
    suspend fun importWebCookies(cookieHeader: String) {}

    suspend fun homeFeed(): HomeFeed
    suspend fun search(keyword: String, type: SearchType): List<Track>
    suspend fun searchPlaylists(keyword: String): List<PlaylistSummary>
    suspend fun playlistTracks(playlistId: String): List<Track>
    suspend fun resolve(track: Track, quality: String): PlaybackAddress
    suspend fun lyrics(track: Track): Lyrics

    /** 收藏/取消收藏歌单本身（平台账号侧）。不支持返回 false，调用方走本地收藏。 */
    suspend fun setPlaylistSaved(playlist: PlaylistSummary, save: Boolean): Boolean = false
}

enum class SearchType { SONG, ALBUM, ARTIST }

class SourceRegistry(private val sources: List<MusicSource>) {
    fun all(): List<MusicSource> = sources
    fun get(id: String): MusicSource = sources.firstOrNull { it.id == id } ?: sources.first()
}
