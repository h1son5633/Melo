package io.github.h1son5633.melo.source.kugou

import android.net.Uri
import android.util.Base64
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
import io.github.h1son5633.melo.source.HomeFeed
import io.github.h1son5633.melo.source.MusicSource
import io.github.h1son5633.melo.source.QrChallenge
import io.github.h1son5633.melo.source.SearchType
import io.github.h1son5633.melo.util.LrcParser
import org.json.JSONArray

/**
 * 酷狗音源。接口迁移自 MusicOne source-packs/kugou 中实际使用的端点：
 * songsearch.kugou.com 搜索、m.kugou.com getSongInfo 播放信息与歌单、lyrics.kugou.com 歌词。
 * 登录走 WebView（h5 登录页，参考松果 PluginSignInActivity 的网页登录路线），cookie 加密落盘。
 */
class KugouSource(store: SessionStore) : MusicSource {
    override val id = "kugou"
    override val displayName = "酷狗音乐"
    override val webLoginUrl = "https://h5.kugou.com/apps/loginQRCode/html/index.html"

    private val jar = PersistentCookieJar(store, "kugou.cookies", "kugou.com")
    private val client = httpClient(jar)

    override suspend fun sessionStatus(): SessionStatus {
        jar.ensureLoaded()
        return if (jar.hasCookie("KuGoo") || (jar.hasCookie("kg_mid") && jar.hasCookie("userid"))) {
            SessionStatus.AUTHENTICATED
        } else SessionStatus.GUEST
    }

    override suspend fun account(): AccountInfo? {
        jar.ensureLoaded()
        if (sessionStatus() != SessionStatus.AUTHENTICATED) return null
        val json = runCatching {
            client.getJson("https://gateway.kugou.com/v3/get_my_info?plat=1")
        }.getOrNull() ?: return null
        val data = json.optJSONObject("data") ?: return null
        val name = data.optString("nickname").ifBlank { data.optString("username") }
        if (name.isBlank()) return null
        return AccountInfo(data.optString("userid"), name, data.optString("pic").ifBlank { null })
    }

    override suspend fun logout() { jar.clear() }

    override suspend fun beginQrLogin(): QrChallenge? = null // 酷狗走 WebView 登录（见 webLoginUrl）

    override suspend fun pollQrLogin(key: String) = io.github.h1son5633.melo.source.QrStatus.EXPIRED

    override suspend fun importWebCookies(cookieHeader: String) {
        jar.ensureLoaded()
        val url = okhttp3.HttpUrl.Builder().scheme("https").host("www.kugou.com").build()
        val cookies = cookieHeader.split(";").mapNotNull { part ->
            val pair = part.trim()
            val idx = pair.indexOf('=')
            if (idx <= 0) return@mapNotNull null
            val name = pair.take(idx).trim()
            val value = pair.substring(idx + 1).trim()
            if (name.isBlank() || value.isBlank()) return@mapNotNull null
            runCatching {
                okhttp3.Cookie.Builder().name(name).value(value)
                    .domain("kugou.com").path("/").build()
            }.getOrNull()
        }
        if (cookies.isNotEmpty()) jar.saveFromResponse(url, cookies)
    }

    override suspend fun homeFeed(): HomeFeed {
        val json = runCatching { client.getJson("https://m.kugou.com/plist/index?json=true") }.getOrNull()
        val info = json?.optJSONObject("plist")?.optJSONObject("list")?.optJSONArray("info")
        val playlists = info.toPlaylists()
        val tracks = playlists.firstOrNull()?.let { runCatching { playlistTracks(it.remoteId) }.getOrNull() }.orEmpty()
        return HomeFeed(tracks.take(20), playlists)
    }

    override suspend fun search(keyword: String, type: SearchType): List<Track> {
        val json = client.getJson(
            "https://songsearch.kugou.com/song_search_v2?keyword=${Uri.encode(keyword)}" +
                "&page=1&pagesize=40&userid=0&clientver=&platform=WebFilter&filter=2&iscorrection=1&privilege_filter=0",
        )
        val lists = json.optJSONObject("data")?.optJSONArray("lists") ?: return emptyList()
        return (0 until lists.length()).mapNotNull { i ->
            val item = lists.optJSONObject(i) ?: return@mapNotNull null
            val hash = item.optString("FileHash").ifBlank { return@mapNotNull null }
            val image = item.optString("Image").replace("{size}", "240")
            Track(
                sourceId = id,
                remoteId = hash,
                title = item.optString("SongName"),
                artists = item.optString("SingerName"),
                album = item.optString("AlbumName"),
                artworkUrl = image.ifBlank { null },
                durationMs = item.optLong("Duration", 0L) * 1000,
                opaque = mapOf("hash" to hash, "albumId" to item.optString("AlbumID")),
            )
        }
    }

    override suspend fun searchPlaylists(keyword: String): List<PlaylistSummary> {
        val json = client.getJson(
            "https://gateway.kugou.com/api/v3/search/special?keyword=${Uri.encode(keyword)}&page=1&pagesize=20",
        )
        val info = json.optJSONObject("data")?.optJSONArray("info")
        return info.toPlaylists()
    }

    override suspend fun playlistTracks(playlistId: String): List<Track> {
        val json = client.getJson("https://m.kugou.com/plist/list/$playlistId?json=true")
        val info = json.optJSONObject("list")?.optJSONObject("list")?.optJSONArray("info")
            ?: json.optJSONObject("plist")?.optJSONObject("list")?.optJSONArray("info")
            ?: return emptyList()
        return (0 until info.length()).mapNotNull { i ->
            val item = info.optJSONObject(i) ?: return@mapNotNull null
            val hash = item.optString("hash").ifBlank { item.optString("FileHash") }
            if (hash.isBlank()) return@mapNotNull null
            val filename = item.optString("filename")
            val parts = filename.split(" - ", limit = 2)
            Track(
                sourceId = id,
                remoteId = hash,
                title = item.optString("songname").ifBlank { parts.getOrNull(1) ?: filename },
                artists = item.optString("singername").ifBlank { parts.getOrNull(0).orEmpty() },
                album = item.optString("album_name"),
                artworkUrl = item.optString("imgurl").replace("{size}", "240").ifBlank {
                    item.optString("Image").replace("{size}", "240")
                }.ifBlank { null },
                durationMs = item.optLong("duration", 0L) * 1000,
                opaque = mapOf("hash" to hash, "albumId" to item.optString("album_id")),
            )
        }
    }

    override suspend fun resolve(track: Track, quality: String): PlaybackAddress {
        val hash = track.opaque["hash"] ?: track.remoteId
        val json = client.getJson(
            "https://m.kugou.com/app/i/getSongInfo.php?cmd=playInfo&hash=$hash",
        )
        val url = json.optString("url").replaceFirst("http://", "https://")
        if (!url.startsWith("https://") && !url.startsWith("http://")) {
            throw PlaybackPermissionException(
                if (sessionStatus() != SessionStatus.AUTHENTICATED) {
                    "未登录或无播放权限，登录后试试"
                } else {
                    "当前账号无此曲目的播放权限"
                },
            )
        }
        return PlaybackAddress(
            url = url,
            headers = mapOf("Referer" to "https://www.kugou.com/"),
            cacheIdentity = track.stableId,
        )
    }

    override suspend fun lyrics(track: Track): Lyrics {
        val keyword = Uri.encode("${track.title} ${track.artists}")
        val duration = if (track.durationMs > 0) "&duration=${track.durationMs}" else ""
        val search = client.getJson(
            "https://lyrics.kugou.com/search?ver=1&man=yes&client=pc&keyword=$keyword$duration",
        )
        val candidate = search.optJSONArray("candidates")?.optJSONObject(0) ?: return Lyrics(emptyList())
        val idValue = candidate.optString("id")
        val accessKey = candidate.optString("accesskey")
        if (idValue.isBlank() || accessKey.isBlank()) return Lyrics(emptyList())
        val download = client.getJson(
            "https://lyrics.kugou.com/download?ver=1&client=pc&id=$idValue&accesskey=$accessKey&fmt=lrc&charset=utf8",
        )
        val content = download.optString("content")
        if (content.isBlank()) return Lyrics(emptyList())
        val lrcText = runCatching {
            String(Base64.decode(content, Base64.DEFAULT), Charsets.UTF_8)
        }.getOrDefault(content)
        return LrcParser.parse(lrcText)
    }

    private fun JSONArray?.toPlaylists(): List<PlaylistSummary> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { i ->
            val item = optJSONObject(i) ?: return@mapNotNull null
            val name = item.optString("specialname").ifBlank { item.optString("name") }
            if (name.isBlank()) return@mapNotNull null
            PlaylistSummary(
                sourceId = id,
                remoteId = item.optString("specialid").ifBlank { item.optString("id") },
                name = name,
                coverUrl = item.optString("imgurl").replace("{size}", "240")
                    .ifBlank { item.optString("pic") }.ifBlank { null },
                trackCount = item.optInt("songcount", item.optInt("playcount", 0)),
                creator = item.optString("nickname").ifBlank { item.optString("username") },
                description = item.optString("intro").ifBlank { item.optString("des") },
            )
        }
    }

}
