package io.github.h1son5633.melo.source.netease

import io.github.h1son5633.melo.data.local.SessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * 松果同款 EAPI 传输层（NeteaseAccountRepository.eapiPost 移植）：
 * AES/ECB params、桌面设备头、同一 deviceId。扫码登录必须走这里，
 * 明文 /api 直连虽返回 801 但扫码端会拒绝该 key。
 */
class NeteaseEapi(
    private val client: OkHttpClient,
    private val store: SessionStore,
    private val cookieHeader: () -> String,
) {
    // deviceId 持久化固定一个：每次启动随机生成更像异常设备，易触发风控
    @Volatile private var cachedDeviceId: String? = null

    private val deviceIdMutex = Mutex()
    private suspend fun deviceId(): String {
        cachedDeviceId?.let { return it }
        return deviceIdMutex.withLock {
            cachedDeviceId?.let { return@withLock it }
            val saved = store.getPlain(DEVICE_ID_KEY)?.takeIf { it.isNotBlank() }
            val id = saved ?: ("melo_" + UUID.randomUUID().toString().replace("-", "")).also {
                store.putPlain(DEVICE_ID_KEY, it)
            }
            cachedDeviceId = id
            id
        }
    }

    private fun cookieMap(): Map<String, String> =
        cookieHeader().split(";").mapNotNull { part ->
            val kv = part.trim().split("=", limit = 2)
            if (kv.size == 2) kv[0] to kv[1] else null
        }.toMap()

    /**
     * 短信登录 EAPI（对齐 MusicOne NeteaseSmsLoginClient 已验证路线）：
     * iOS 设备头 + 匿名会话 cookie 透传。明文 GET /api/sms/* 在风控下只会笼统失败，
     * 且发送验证码的 Set-Cookie 会话必须带到登录请求，否则验证码对不上会话。
     * 返回 (HTTP 状态, 响应 JSON)，业务错误码由调用方透传给界面。
     */
    suspend fun postSms(path: String, payload: JSONObject): Pair<Int, JSONObject> =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val header = JSONObject()
                .put("os", "ios")
                .put("appver", "9.0.90")
                .put("osver", "18.0")
                .put("buildver", (now / 1000).toString())
                .put("channel", "distribution")
                .put("requestId", "${now}_0000")
                .put("__csrf", cookieMap()["__csrf"] ?: "")
            execute(path, payload, header, SMS_UA, cookieHeader())
        }

    /** 返回响应 JSON；Set-Cookie 由 client 的 cookie 罐自动收走。 */
    suspend fun post(path: String, payload: JSONObject): JSONObject = withContext(Dispatchers.IO) {
        val cookies = cookieMap()
        val header = JSONObject()
            .put("osver", "Microsoft-Windows-10-Professional-build-19045-64bit")
            .put("deviceId", deviceId())
            .put("os", "pc")
            .put("appver", "3.1.17.204416")
            .put("versioncode", "140")
            .put("mobilename", "")
            .put("buildver", (System.currentTimeMillis() / 1000).toString())
            .put("resolution", "1920x1080")
            .put("__csrf", cookies["__csrf"] ?: "")
            .put("channel", "netease")
            .put(
                "requestId",
                "${System.currentTimeMillis()}_${(0..999).random().toString().padStart(4, '0')}",
            )
        cookies["MUSIC_U"]?.let { header.put("MUSIC_U", it) }
        cookies["MUSIC_A"]?.let { header.put("MUSIC_A", it) }
        execute(path, payload, header, EAPI_UA, "").second
    }

    private fun execute(
        path: String,
        payload: JSONObject,
        header: JSONObject,
        userAgent: String,
        sessionCookie: String,
    ): Pair<Int, JSONObject> {
        val data = JSONObject(payload.toString())
            .put("e_r", false)
            .put("header", header)
        val text = data.toString()
        val digest = md5Hex("nobody${path}use${text}md5forencrypt")
        val plain = "$path-36cd479b6b5-$text-36cd479b6b5-$digest"
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(EAPI_KEY.toByteArray(), "AES"))
        val params = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02X".format(it) }
        val headerCookie = header.keys().asSequence().joinToString("; ") { key ->
            "${URLEncoder.encode(key, "UTF-8")}=${URLEncoder.encode(header.optString(key), "UTF-8")}"
        }
        // 短信匿名会话 cookie 必须透传；扫码/播放路径 sessionCookie 为空，行为不变。
        val cookie = listOf(sessionCookie, headerCookie).filter { it.isNotBlank() }
            .joinToString("; ")
        val url = "https://interface.music.163.com/eapi/" + path.removePrefix("/api/")
        val request = Request.Builder().url(url)
            .post(FormBody.Builder().add("params", params).build())
            .header("Accept", "*/*")
            .header("User-Agent", userAgent)
            .header("Cookie", cookie)
            .build()
        return client.newCall(request).execute().use { response ->
            val body = response.body.string()
            val json = runCatching { JSONObject(body.ifBlank { "{}" }) }
                .getOrElse { JSONObject().put("code", response.code).put("message", "网易云返回了无法识别的数据") }
            response.code to json
        }
    }

    private fun md5Hex(input: String): String =
        MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private companion object {
        const val DEVICE_ID_KEY = "netease.deviceId"
        const val EAPI_KEY = "e82ckenh8dichen8"
        const val EAPI_UA = "NeteaseMusic 9.0.90/5038 (iPhone; iOS 16.2; zh_CN)"
        const val SMS_UA =
            "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 Mobile/15E148"
    }
}
