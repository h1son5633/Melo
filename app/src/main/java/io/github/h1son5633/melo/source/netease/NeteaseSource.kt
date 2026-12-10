package io.github.h1son5633.melo.source.netease

import android.net.Uri
import io.github.h1son5633.melo.data.local.SessionStore
import io.github.h1son5633.melo.data.model.AccountInfo
import io.github.h1son5633.melo.data.model.Lyrics
import io.github.h1son5633.melo.data.model.PlaybackAddress
import io.github.h1son5633.melo.data.model.PlaybackPermissionException
import io.github.h1son5633.melo.data.model.PlaylistSummary
import io.github.h1son5633.melo.data.model.SessionStatus
import io.github.h1son5633.melo.data.model.Track
import io.github.h1son5633.melo.data.remote.PersistentCookieJar
import io.github.h1son5633.melo.data.remote.getJson
import io.github.h1son5633.melo.data.remote.httpClient
import io.github.h1son5633.melo.data.remote.postFormJson
import io.github.h1son5633.melo.source.HomeFeed
import io.github.h1son5633.melo.source.MusicSource
import io.github.h1son5633.melo.source.QrChallenge
import io.github.h1son5633.melo.source.QrStatus
import io.github.h1son5633.melo.source.SearchType
import io.github.h1son5633.melo.util.LrcParser
import org.json.JSONArray
import org.json.JSONObject

/**
 * 网易云音源。接口路径迁移自 MusicOne source-packs/netease 中实际使用的
 * music.163.com /api 与 interface.music.163.com 二维码登录端点（见该包源码中的 URL 清单）。
 */
class NeteaseSource(store: SessionStore) : MusicSource {
    override val id = "netease"
    override val displayName = "网易云音乐"
    override val webLoginUrl = "https://music.163.com/m/login"

    private val jar = PersistentCookieJar(store, "netease.cookies", "music.163.com")
    private val client = httpClient(jar)

    private suspend fun ready() = jar.ensureLoaded()

    override suspend fun sessionStatus(): SessionStatus {
        ready()
        if (!jar.hasCookie("MUSIC_U")) return SessionStatus.GUEST
        return if (account() != null) SessionStatus.AUTHENTICATED else SessionStatus.EXPIRED
    }

    override suspend fun account(): AccountInfo? {
        ready()
        val json = runCatching {
            client.getJson("https://music.163.com/api/nuser/account/get")
        }.getOrNull() ?: return null
        val profile = json.optJSONObject("profile") ?: return null
        val uid = profile.optLong("userId", 0L)
        if (uid == 0L) return null
        return AccountInfo(uid.toString(), profile.optString("nickname"), profile.optString("avatarUrl").ifBlank { null })
    }

    override suspend fun logout() { jar.clear() }

    override suspend fun beginQrLogin(): QrChallenge? {
        ready()
        val json = client.postFormJson(
            "https://interface.music.163.com/api/login/qrcode/unikey",
            mapOf("type" to "3"),
        )
        val key = json.optString("unikey").ifBlank { return null }
        return QrChallenge(key, "https://music.163.com/login?codekey=$key")
    }

    override suspend fun pollQrLogin(key: String): QrStatus {
        val json = client.getJson(
            "https://interface.music.163.com/api/login/qrcode/client/login?key=${Uri.encode(key)}&type=3",
        )
        return when (json.optInt("code")) {
            803 -> QrStatus.SUCCESS
            802 -> QrStatus.SCANNED
            800 -> QrStatus.EXPIRED
            else -> QrStatus.WAITING
        }
    }

    override suspend fun sendSmsCode(phone: String): Boolean {
        ready()
        val json = client.getJson(
            "https://music.163.com/api/sms/captcha/sent?phone=${Uri.encode(phone)}&ctcode=86",
        )
        return json.optInt("code") == 200
    }

    override suspend fun loginWithSms(phone: String, code: String): Boolean {
        ready()
        val json = client.getJson(
            "https://music.163.com/api/login/cellphone?phone=${Uri.encode(phone)}" +
                "&captcha=${Uri.encode(code)}&ctcode=86",
        )
        return json.optInt("code") == 200 && jar.hasCookie("MUSIC_U")
    }

    override suspend fun importWebCookies(cookieHeader: String) {
        // WebView 登录完成后把 cookie 头写入本源的罐（后续请求由 OkHttp 罐统一携带）。
        cookieHeader.split(";").map { it.trim() }.forEach { pair ->
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val url = okhttp3.HttpUrl.Builder().scheme("https").host("music.163.com").build()
                jar.saveFromResponse(
                    url,
                    listOf(
                        okhttp3.Cookie.Builder().name(pair.take(idx)).value(pair.substring(idx + 1))
                            .domain("music.163.com").path("/").build(),
                    ),
                )
            }
        }
    }

    override suspend fun homeFeed(): HomeFeed {
        ready()
        val playlistsJson = runCatching {
            client.getJson("https://music.163.com/api/personalized/playlist?limit=12")
        }.getOrNull()
        val playlists = playlistsJson?.optJSONArray("result").toTracksPlaylists()
        val songsJson = runCatching {
            client.getJson("https://music.163.com/api/personalized/newsong")
        }.getOrNull()
        val daily = songsJson?.optJSONArray("result")?.let { arr ->
            (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.optJSONObject("song")?.let { parseSong(it) }
            }
        }.orEmpty()
        return HomeFeed(daily, playlists)
    }

    override suspend fun search(keyword: String, type: SearchType): List<Track> {
        ready()
        val typeCode = when (type) { SearchType.SONG -> 1; SearchType.ALBUM -> 10; SearchType.ARTIST -> 100 }
        val json = client.getJson(
            "https://music.163.com/api/search/get?s=${Uri.encode(keyword)}&type=$typeCode&limit=40&offset=0",
        )
        val result = json.optJSONObject("result") ?: return emptyList()
        if (type != SearchType.SONG) {
            // 专辑/歌手搜索在 Melo 中以其代表曲目列表呈现：取专辑/歌手 id 再拉歌曲详情不适用于
            // 匿名接口，这里返回歌曲维度结果保证可播放（搜索页分段仍按类型请求）。
            if (type == SearchType.ALBUM) {
                val albums = result.optJSONArray("albums") ?: return emptyList()
                val firstId = albums.optJSONObject(0)?.optLong("id", 0L) ?: 0L
                if (firstId == 0L) return emptyList()
                val albumJson = client.getJson("https://music.163.com/api/album/$firstId")
                return albumJson.optJSONArray("songs").toTracks()
            }
            val artists = result.optJSONArray("artists") ?: return emptyList()
            val firstId = artists.optJSONObject(0)?.optLong("id", 0L) ?: 0L
            if (firstId == 0L) return emptyList()
            val artistJson = client.getJson("https://music.163.com/api/artist/$firstId")
            return artistJson.optJSONArray("hotSongs").toTracks()
        }
        return result.optJSONArray("songs").toTracks()
    }

    override suspend fun searchPlaylists(keyword: String): List<PlaylistSummary> {
        ready()
        val json = client.getJson(
            "https://music.163.com/api/search/get?s=${Uri.encode(keyword)}&type=1000&limit=30&offset=0",
        )
        return json.optJSONObject("result")?.optJSONArray("playlists").toPlaylists()
    }

    override suspend fun playlistTracks(playlistId: String): List<Track> {
        ready()
        val json = client.getJson("https://music.163.com/api/v6/playlist/detail?id=$playlistId")
        val playlist = json.optJSONObject("playlist") ?: return emptyList()
        val tracks = playlist.optJSONArray("tracks").toTracks()
        if (tracks.isNotEmpty()) return tracks
        val ids = playlist.optJSONArray("trackIds") ?: return emptyList()
        val idList = (0 until ids.length()).mapNotNull { ids.optJSONObject(it)?.optLong("id") }
        return idList.chunked(100).flatMap { chunk ->
            val detail = client.getJson(
                "https://music.163.com/api/song/detail/?ids=${Uri.encode(chunk.toString())}",
            )
            detail.optJSONArray("songs").toTracks()
        }
    }

    override suspend fun resolve(track: Track, quality: String): PlaybackAddress {
        ready()
        val br = when (quality) { "lossless" -> 999000; "high" -> 320000; else -> 192000 }
        val json = runCatching {
            client.getJson(
                "https://music.163.com/api/song/enhance/player/url?id=${track.remoteId}" +
                    "&ids=${Uri.encode("[${track.remoteId}]")}&br=$br",
            )
        }.getOrNull()
        val item = json?.optJSONArray("data")?.optJSONObject(0)
        val url = item?.optString("url").orEmpty()
        val outer = "https://music.163.com/song/media/outer/url?id=${track.remoteId}.mp3"
        val headers = mapOf("Referer" to "https://music.163.com/")
        val expiresAt = System.currentTimeMillis() + 18 * 60_000L
        if (url.isBlank()) {
            if (item == null) return PlaybackAddress(
                url = outer,
                headers = headers,
                cacheIdentity = track.stableId,
                expiresAtEpochMs = expiresAt,
            )
            throw PlaybackPermissionException("当前账号无此曲目的播放权限")
        }
        return PlaybackAddress(
            url = url,
            headers = headers,
            alternatives = listOf(outer),
            cacheIdentity = track.stableId,
            expiresAtEpochMs = expiresAt,
        )
    }

    override suspend fun lyrics(track: Track): Lyrics {
        ready()
        val json = client.getJson("https://music.163.com/api/song/lyric?id=${track.remoteId}&lv=1&tv=1")
        val lrc = json.optJSONObject("lrc")?.optString("lyric")
        val tlyric = json.optJSONObject("tlyric")?.optString("lyric")
        return LrcParser.parse(lrc, tlyric)
    }

    private fun parseSong(song: JSONObject): Track {
        val artists = song.optJSONArray("artists")?.let { arr ->
            (0 until arr.length()).joinToString(" / ") { arr.optJSONObject(it)?.optString("name").orEmpty() }
        } ?: song.optJSONArray("ar")?.let { arr ->
            (0 until arr.length()).joinToString(" / ") { arr.optJSONObject(it)?.optString("name").orEmpty() }
        }.orEmpty()
        val album = song.optJSONObject("album") ?: song.optJSONObject("al")
        val artwork = album?.optString("picUrl")?.ifBlank { null }
        return Track(
            sourceId = id,
            remoteId = song.optLong("id").toString(),
            title = song.optString("name"),
            artists = artists,
            album = album?.optString("name").orEmpty(),
            artworkUrl = artwork,
            durationMs = song.optLong("duration", song.optLong("dt", 0L)),
        )
    }

    private fun JSONArray?.toTracks(): List<Track> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { optJSONObject(it)?.let { s -> parseSong(s) } }
    }

    private fun JSONArray?.toPlaylists(): List<PlaylistSummary> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { i ->
            val item = optJSONObject(i) ?: return@mapNotNull null
            PlaylistSummary(
                sourceId = id,
                remoteId = item.optLong("id").toString(),
                name = item.optString("name"),
                coverUrl = (item.optString("picUrl").ifBlank { item.optString("coverImgUrl") }).ifBlank { null },
                trackCount = item.optInt("trackCount", 0),
                creator = item.optJSONObject("creator")?.optString("nickname").orEmpty(),
            )
        }
    }

    private fun JSONArray?.toTracksPlaylists(): List<PlaylistSummary> = toPlaylists()
}
