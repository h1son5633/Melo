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
        val cookie = header.keys().asSequence().joinToString("; ") { key ->
            "${URLEncoder.encode(key, "UTF-8")}=${URLEncoder.encode(header.optString(key), "UTF-8")}"
        }
        val url = "https://interface.music.163.com/eapi/" + path.removePrefix("/api/")
        val request = Request.Builder().url(url)
            .post(FormBody.Builder().add("params", params).build())
            .header("User-Agent", EAPI_UA)
            .header("Cookie", cookie)
            .build()
        client.newCall(request).execute().use { response ->
            JSONObject(response.body.string().ifBlank { "{}" })
        }
    }

    private fun md5Hex(input: String): String =
        MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private companion object {
        const val DEVICE_ID_KEY = "netease.deviceId"
        const val EAPI_KEY = "e82ckenh8dichen8"
        const val EAPI_UA = "NeteaseMusic 9.0.90/5038 (iPhone; iOS 16.2; zh_CN)"
    }
}
