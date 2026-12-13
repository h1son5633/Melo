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
import io.github.h1son5633.melo.source.AuthResult
import io.github.h1son5633.melo.source.HomeFeed
import io.github.h1son5633.melo.source.MusicSource
import io.github.h1son5633.melo.source.QrChallenge
import io.github.h1son5633.melo.source.QrStatus
import io.github.h1son5633.melo.source.SearchType
import io.github.h1son5633.melo.util.LrcParser
import org.json.JSONArray
import org.json.JSONObject

/**
 * 网易云音源。接口按松果已验证的那套对齐：扫码登录走 EAPI（type=3），
 * 播放地址走 player/url/v1 level 版，搜索走 cloudsearch/pc（search/get/web 返回加密 result 不可解析，实测换），
 * 歌单详情 v6 + v3/song/detail 分批补全，歌词 lyric/v1。
 */
class NeteaseSource(store: SessionStore) : MusicSource {
    override val id = "netease"
    override val displayName = "网易云音乐"
    override val webLoginUrl = "https://music.163.com/m/login"

    private val jar = PersistentCookieJar(store, "netease.cookies", "music.163.com")
    private val client = httpClient(jar)
    private val eapi = NeteaseEapi(client, store) { jar.headerValue() }
    @Volatile private var cachedUserId: String? = null

    /** NCBL 同步用：(userId, cookieHeader)，未登录返回 null。 */
    suspend fun ncblSession(): Pair<String, String>? {
        ready()
        if (!jar.hasCookie("MUSIC_U")) return null
        val uid = cachedUserId ?: account()?.id ?: return null
        return uid to jar.headerValue()
    }

    private suspend fun ready() = jar.ensureLoaded()

    override suspend fun sessionStatus(): SessionStatus {
        ready()
        if (!jar.hasCookie("MUSIC_U")) return SessionStatus.GUEST
        return if (account() != null) SessionStatus.AUTHENTICATED else SessionStatus.EXPIRED
    }

    override suspend fun account(): AccountInfo? {
        ready()
        val json = runCatching {
            client.getJson(
                "https://music.163.com/api/nuser/account/get?timestamp=${System.currentTimeMillis()}",
            )
        }.getOrNull() ?: return null
        if (json.optInt("code") != 200) return null
        val profile = json.optJSONObject("profile") ?: return null
        val uid = profile.optLong("userId", 0L)
        if (uid == 0L) return null
        cachedUserId = uid.toString()
        // 头像 picUrl 可能是 http 明文，会被 Android 拦截导致账号圆空白，升 https
        val avatar = profile.optString("avatarUrl").ifBlank { null }
            ?.replaceFirst("http://", "https://")
        return AccountInfo(uid.toString(), profile.optString("nickname"), avatar)
    }

    override suspend fun logout() { jar.clear() }

    override suspend fun beginQrLogin(): QrChallenge? {
        ready()
        // 松果验证：扫码必须 EAPI + type=3，明文直连扫码端会拒 key
        val json = eapi.post("/api/login/qrcode/unikey", JSONObject().put("type", 3))
        val key = json.optString("unikey").ifBlank { return null }
        return QrChallenge(key, "https://music.163.com/login?codekey=$key")
    }

    override suspend fun pollQrLogin(key: String): QrStatus {
        val json = eapi.post(
            "/api/login/qrcode/client/login",
            JSONObject().put("key", key).put("type", 3),
        )
        return when (json.optInt("code")) {
            803 -> {
                // 803 的凭证在响应体 cookie 字段里，Set-Cookie 由罐收走，两路合并
                json.optString("cookie").ifBlank { null }?.let { importWebCookies(it) }
                QrStatus.SUCCESS
            }
            802 -> QrStatus.SCANNED
            800 -> QrStatus.EXPIRED
            else -> QrStatus.WAITING
        }
    }

    override suspend fun sendSmsCode(phone: String): AuthResult {
        ready()
        // 对齐 MusicOne 已验证路线：EAPI /api/sms/captcha/sent，参数 cellphone+ctcode
        val (http, json) = eapi.postSms(
            "/api/sms/captcha/sent",
            JSONObject().put("cellphone", phone).put("ctcode", "86"),
        )
        return authResult(http, json, "验证码已发送")
    }

    override suspend fun loginWithSms(phone: String, code: String): AuthResult {
        ready()
        // EAPI /api/w/login/cellphone：phone+countrycode+captcha+type=1+remember
        val (http, json) = eapi.postSms(
            "/api/w/login/cellphone",
            JSONObject().put("phone", phone).put("countrycode", "86")
                .put("captcha", code).put("type", 1).put("remember", true),
        )
        // 凭证可能在响应体 cookie 字段（Set-Cookie 由罐自动收走，两路合并）
        json.optString("cookie").ifBlank { null }?.let { importWebCookies(it) }
        val result = authResult(http, json, "登录成功")
        if (!result.success) return result
        if (!jar.hasCookie("MUSIC_U")) {
            return AuthResult(false, json.optInt("code"), "网易云没有返回有效登录凭据，请重试或用网页登录")
        }
        // 成功必须账号接口验过才算，避免假登录（主页仍显示未登录）
        if (account() == null) {
            return AuthResult(false, json.optInt("code"), "登录凭据未通过账号校验，请重试或用网页登录")
        }
        return result
    }

    /** 接口 code/message 原样透传，界面显示具体失败原因。 */
    private fun authResult(http: Int, json: JSONObject, okMessage: String): AuthResult {
        val code = json.optInt("code", http)
        val serverMessage = json.optString("message").ifBlank { json.optString("msg") }
        return if (code == 200) {
            AuthResult(true, code, serverMessage.ifBlank { okMessage })
        } else {
            AuthResult(
                false, code,
                serverMessage.ifBlank { "网易云请求失败" } + "（code=$code）",
            )
        }
    }

    override suspend fun importWebCookies(cookieHeader: String) {
        ready()
        // WebView 登录完成后把 cookie 头写入本源的罐（后续请求由 OkHttp 罐统一携带）。
        // 单个 cookie 值含非法字符时跳过它，不能让整批导入失败被上层吞掉。
        val url = okhttp3.HttpUrl.Builder().scheme("https").host("music.163.com").build()
        val cookies = cookieHeader.split(";").mapNotNull { part ->
            val pair = part.trim()
            val idx = pair.indexOf('=')
            if (idx <= 0) return@mapNotNull null
            val name = pair.take(idx).trim()
            val value = pair.substring(idx + 1).trim()
            if (name.isBlank() || value.isBlank()) return@mapNotNull null
            runCatching {
                okhttp3.Cookie.Builder().name(name).value(value)
                    .domain("music.163.com").path("/").build()
            }.getOrNull()
        }
        if (cookies.isNotEmpty()) jar.saveFromResponse(url, cookies)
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
            "https://music.163.com/api/cloudsearch/pc?s=${Uri.encode(keyword)}&type=$typeCode&limit=40&offset=0",
        )
        val result = json.optJSONObject("result") ?: return emptyList()
        if (type != SearchType.SONG) {
            // 专辑/歌手搜索在 Melo 中以其代表曲目列表呈现：取专辑/歌手 id 再拉歌曲详情不适用于
            // 匿名接口，这里返回歌曲维度结果保证可播放（搜索页分段仍按类型请求）。
            if (type == SearchType.ALBUM) {
                val albums = result.optJSONArray("albums") ?: return emptyList()
                val firstId = albums.optJSONObject(0)?.optLong("id", 0L) ?: 0L
                if (firstId == 0L) return emptyList()
                val albumJson = client.getJson("https://music.163.com/api/v1/album/$firstId")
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
            "https://music.163.com/api/cloudsearch/pc?s=${Uri.encode(keyword)}&type=1000&limit=30&offset=0",
        )
        return json.optJSONObject("result")?.optJSONArray("playlists").toPlaylists()
    }

    override suspend fun playlistTracks(playlistId: String): List<Track> {
        ready()
        val json = client.getJson(
            "https://music.163.com/api/v6/playlist/detail?id=$playlistId&n=100000&s=0",
        )
        val playlist = json.optJSONObject("playlist") ?: return emptyList()
        val tracks = playlist.optJSONArray("tracks").toTracks()
        val ids = playlist.optJSONArray("trackIds") ?: return tracks
        val idList = (0 until ids.length()).mapNotNull { ids.optJSONObject(it)?.optLong("id") }
        // tracks 被截断或小封面缺失时，按 trackIds 分批拉 v3 详情补全并按原顺序组装
        val byId = tracks.associateBy { it.remoteId }.toMutableMap()
        val missing = idList.filter {
            val t = byId[it.toString()]
            t == null || t.artworkUrl.isNullOrBlank()
        }
        if (missing.isEmpty()) return tracks
        missing.chunked(200).forEach { chunk ->
            val c = chunk.joinToString(",", "[", "]") { "{\"id\":$it}" }
            val detail = runCatching {
                client.getJson("https://music.163.com/api/v3/song/detail?c=${Uri.encode(c)}")
            }.getOrNull()
            detail?.optJSONArray("songs").toTracks().forEach { fresh ->
                val old = byId[fresh.remoteId]
                byId[fresh.remoteId] = if (old != null && fresh.artworkUrl.isNullOrBlank()) {
                    fresh.copy(artworkUrl = old.artworkUrl)
                } else {
                    fresh
                }
            }
        }
        return idList.mapNotNull { byId[it.toString()] }
    }

    override suspend fun resolve(track: Track, quality: String): PlaybackAddress {
        ready()
        // 松果同款：player/url/v1 + level 音质，encodeType 默认 aac、lossless 才 flac
        val levels = when (quality) {
            "lossless" -> listOf("lossless", "exhigh", "standard")
            "high" -> listOf("exhigh", "standard")
            else -> listOf("standard")
        }
        val headers = mapOf(
            "Referer" to "https://music.163.com/",
            "User-Agent" to "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36",
        )
        val candidates = mutableListOf<String>()
        var trialCandidate: String? = null
        var expiresAt = System.currentTimeMillis() + 18 * 60_000L
        var sawResponse = false
        var lastDataCode = -1
        // 明文通道显式带 Cookie 头（松果 plain_fallback 同款）：只靠 cookie 罐时
        // 域不匹配会把 MUSIC_U 丢掉，服务端按未登录返回 url=null。
        val cookieHeader = jar.headerValue()
        fun accept(item: JSONObject): Boolean {
            lastDataCode = item.optInt("code", 200)
            if (lastDataCode != 200) return false
            // CDN 常返回 http://m7xx.music.126.net 明文地址，Android 默认拦截
            // 明文流量，ExoPlayer 报网络连接失败（关代理也一样）。统一升 https，
            // music.126.net 全站支持 https；另有 networkSecurityConfig 仅对该域兜底。
            val url = item.optString("url").takeIf {
                it.startsWith("https://") || it.startsWith("http://")
            }?.replaceFirst("http://", "https://") ?: return false
            val expiSec = item.optLong("expi", 0L)
            if (expiSec > 0) expiresAt = System.currentTimeMillis() + expiSec * 1000L
            if (!item.isNull("freeTrialInfo") && item.optJSONObject("freeTrialInfo") != null) {
                if (trialCandidate == null) trialCandidate = url
                return false
            }
            if (url !in candidates) candidates += url
            return true
        }
        for (level in levels) {
            val encodeType = if (level == "lossless") "flac" else "aac"
            val json = runCatching {
                client.postFormJson(
                    "https://music.163.com/api/song/enhance/player/url/v1",
                    mapOf(
                        "ids" to "[${track.remoteId}]",
                        "level" to level,
                        "encodeType" to encodeType,
                    ),
                    headers = if (cookieHeader.isNotBlank()) {
                        mapOf("Cookie" to cookieHeader)
                    } else {
                        emptyMap()
                    },
                )
            }.getOrNull()
            if (json != null && json.optInt("code", -1) == 200) {
                sawResponse = true
                val item = json.optJSONArray("data")?.optJSONObject(0)
                if (item != null && accept(item)) break
            }
            // EAPI 加密通道再试一档（松果以 XEAPI 为权威通道、明文兜底；
            // Melo 复用已验证的 EAPI 传输，MUSIC_U 进加密 header）。
            val eapiJson = runCatching {
                eapi.post(
                    "/api/song/enhance/player/url/v1",
                    JSONObject()
                        .put("ids", "[${track.remoteId}]")
                        .put("level", level)
                        .put("encodeType", encodeType),
                )
            }.getOrNull()
            if (eapiJson != null && eapiJson.optInt("code", -1) == 200) {
                sawResponse = true
                val item = eapiJson.optJSONArray("data")?.optJSONObject(0)
                if (item != null && accept(item)) break
            }
        }
        // outer 只在没有任何候选时才验证，避免每次播放多一次慢请求拖超时
        val outer = if (candidates.isEmpty() && trialCandidate == null) {
            validateOuterUrl(track.remoteId)
        } else {
            null
        }
        val main = candidates.firstOrNull() ?: trialCandidate ?: outer
        if (main != null) {
            val alternatives = (candidates.drop(1) + listOfNotNull(trialCandidate, outer))
                .filter { it != main }.distinct()
            return PlaybackAddress(
                url = main,
                headers = headers,
                alternatives = alternatives,
                cacheIdentity = track.stableId,
                expiresAtEpochMs = expiresAt,
            )
        }
        // url=null/code=404 等无权限情形：明确中文引导，禁止把 outer 非音频内容喂给播放器
        if (!jar.hasCookie("MUSIC_U")) {
            throw PlaybackPermissionException("未登录或无播放权限，登录后试试")
        }
        if (!sawResponse) {
            throw PlaybackPermissionException("播放地址获取失败，检查网络后重试")
        }
        throw PlaybackPermissionException("当前账号无此曲目的播放权限（接口 code=$lastDataCode），换一首或确认会员权益")
    }

    /**
     * outer/url 回退前验证可用性：Range 请求确认状态与音频 Content-Type，
     * 返回重定向后的真实地址；非音频（如错误页）返回 null，杜绝 extractor 报错。
     */
    private suspend fun validateOuterUrl(remoteId: String): String? =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val request = okhttp3.Request.Builder()
                    .url("https://music.163.com/song/media/outer/url?id=$remoteId.mp3")
                    .header("Referer", "https://music.163.com/")
                    .header("Range", "bytes=0-1")
                    .build()
                client.newCall(request).execute().use { response ->
                    val type = response.header("Content-Type").orEmpty().lowercase()
                    val audio = type.startsWith("audio/") ||
                        type.contains("octet-stream") || type.contains("mpeg")
                    if ((response.code == 200 || response.code == 206) && audio) {
                        response.request.url.toString().replaceFirst("http://", "https://")
                    } else {
                        null
                    }
                }
            }.getOrNull()
        }

    override suspend fun setPlaylistSaved(playlist: PlaylistSummary, save: Boolean): Boolean {
        ready()
        if (sessionStatus() != SessionStatus.AUTHENTICATED) return false
        val id = playlist.remoteId.toLongOrNull() ?: return false
        val json = runCatching {
            eapi.post(
                if (save) "/api/playlist/subscribe" else "/api/playlist/unsubscribe",
                JSONObject().put("id", id),
            )
        }.getOrNull() ?: return false
        return json.optInt("code", -1) == 200
    }

    override suspend fun lyrics(track: Track): Lyrics {
        ready()
        // 松果同款：lyric/v1 公开版为主（含逐字 yrc），旧版 lv=-1 兜底
        val v1 = runCatching {
            client.getJson(
                "https://music.163.com/api/song/lyric/v1?cp=false&lv=0&tv=0&rv=0&kv=0" +
                    "&yv=0&ytv=0&yrv=0&id=${track.remoteId}",
            )
        }.getOrNull()
        var lrc = v1?.optJSONObject("lrc")?.optString("lyric")
        var tlyric = v1?.optJSONObject("tlyric")?.optString("lyric")
        val yrc = v1?.optJSONObject("yrc")?.optString("lyric")
        if (lrc.isNullOrBlank() && !yrc.isNullOrBlank()) lrc = yrcToLrc(yrc)
        if (lrc.isNullOrBlank()) {
            val old = runCatching {
                client.getJson(
                    "https://music.163.com/api/song/lyric?lv=-1&kv=-1&tv=-1&id=${track.remoteId}",
                )
            }.getOrNull()
            lrc = old?.optJSONObject("lrc")?.optString("lyric")
            if (tlyric.isNullOrBlank()) tlyric = old?.optJSONObject("tlyric")?.optString("lyric")
        }
        return LrcParser.parse(lrc?.let { stripCreditJsonLines(it) }, tlyric)
    }

    /** lyric/v1 的 lrc 头部是逐行 JSON 制作人员行，转回普通 LRC 行。 */
    private fun stripCreditJsonLines(lrc: String): String =
        lrc.lines().joinToString("\n") { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("{")) {
                runCatching {
                    val obj = JSONObject(trimmed)
                    val t = obj.optLong("t", 0L)
                    val text = obj.optJSONArray("c")?.let { arr ->
                        (0 until arr.length()).joinToString("") {
                            arr.optJSONObject(it)?.optString("tx").orEmpty()
                        }
                    }.orEmpty()
                    val mm = (t / 60000).toString().padStart(2, '0')
                    val ss = ((t % 60000) / 1000).toString().padStart(2, '0')
                    val xx = ((t % 1000) / 10).toString().padStart(2, '0')
                    "[$mm:$ss.$xx]$text"
                }.getOrDefault(line)
            } else {
                line
            }
        }

    /** YRC 逐字格式 [行始,时长](字始,时长,0)字 转 LRC 行。 */
    private fun yrcToLrc(yrc: String): String =
        yrc.lines().mapNotNull { line ->
            val head = Regex("""^\[(\d+),\d+]""").find(line) ?: return@mapNotNull null
            val t = head.groupValues[1].toLongOrNull() ?: return@mapNotNull null
            val text = line.substring(head.value.length)
                .replace(Regex("""\(\d+,\d+,\d+\)"""), "")
            val mm = (t / 60000).toString().padStart(2, '0')
            val ss = ((t % 60000) / 1000).toString().padStart(2, '0')
            val xx = ((t % 1000) / 10).toString().padStart(2, '0')
            "[$mm:$ss.$xx]$text"
        }.joinToString("\n")

    private fun parseSong(song: JSONObject): Track {
        val artists = song.optJSONArray("artists")?.let { arr ->
            (0 until arr.length()).joinToString(" / ") { arr.optJSONObject(it)?.optString("name").orEmpty() }
        } ?: song.optJSONArray("ar")?.let { arr ->
            (0 until arr.length()).joinToString(" / ") { arr.optJSONObject(it)?.optString("name").orEmpty() }
        }.orEmpty()
        val album = song.optJSONObject("album") ?: song.optJSONObject("al")
        // picUrl 常为 http 明文，Android 默认拦截导致小封面全占位；统一升 https
        val artwork = listOf(
            album?.optString("picUrl"),
            album?.optString("blurPicUrl"),
            song.optString("picUrl"),
        ).firstOrNull { !it.isNullOrBlank() }?.replaceFirst("http://", "https://")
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
            .filter { it.remoteId != "0" && it.remoteId.isNotBlank() }
            .distinctBy { it.stableId }
    }

    private fun JSONArray?.toPlaylists(): List<PlaylistSummary> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { i ->
            val item = optJSONObject(i) ?: return@mapNotNull null
            PlaylistSummary(
                sourceId = id,
                remoteId = item.optLong("id").toString(),
                name = item.optString("name"),
                coverUrl = (item.optString("picUrl").ifBlank { item.optString("coverImgUrl") }).ifBlank { null }?.replaceFirst("http://", "https://"),
                trackCount = item.optInt("trackCount", 0),
                creator = item.optJSONObject("creator")?.optString("nickname").orEmpty(),
                description = item.optString("description").ifBlank { item.optString("copywriter") },
            )
        }.filter { it.remoteId != "0" && it.remoteId.isNotBlank() }
            .distinctBy { it.remoteId }
    }

    private fun JSONArray?.toTracksPlaylists(): List<PlaylistSummary> = toPlaylists()
}
