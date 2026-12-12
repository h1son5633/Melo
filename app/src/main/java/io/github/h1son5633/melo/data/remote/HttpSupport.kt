package io.github.h1son5633.melo.data.remote

import io.github.h1son5633.melo.data.local.SessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException

/** 每个音源一份的 cookie 罐：内存保存 + 加密落盘（经 SessionStore），重启后恢复登录态。 */
class PersistentCookieJar(
    private val store: SessionStore,
    private val storeKey: String,
    private val hostHint: String,
) : CookieJar {
    private val cookies = mutableMapOf<String, MutableMap<String, Cookie>>()
    private val lock = Any()
    private val mutex = Mutex()
    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var loaded = false

    suspend fun ensureLoaded() {
        if (loaded) return
        mutex.withLock {
            if (loaded) return
            val raw = store.getSecret(storeKey).orEmpty()
            raw.split(";").mapNotNull { part ->
                val kv = part.trim().split("=", limit = 2)
                if (kv.size == 2) kv[0] to kv[1] else null
            }.forEach { (name, value) ->
                // 内存里已有更新的同名 cookie（如刚登录写入）时不被落盘旧值覆盖
                val existing = synchronized(lock) {
                    cookies.values.firstNotNullOfOrNull { it[name] }
                }
                if (existing == null) {
                    val cookie = Cookie.Builder().name(name).value(value).domain(hostHint).path("/").build()
                    synchronized(lock) {
                        cookies.getOrPut(hostHint) { mutableMapOf() }[name] = cookie
                    }
                }
            }
            loaded = true
        }
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        synchronized(lock) {
            val map = this.cookies.getOrPut(url.host) { mutableMapOf() }
            cookies.forEach { map[it.name] = it }
        }
        persistAsync()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        val snapshot = synchronized(lock) { cookies.values.flatMap { it.values.toList() } }
        // 同名 cookie 只带一份：优先域与请求 host 完全一致的，避免旧 MUSIC_U
        // 与新登录凭证同发、服务端取到旧值导致播放仍按未登录处理。
        return snapshot
            .filter { it.expiresAt > now && matchesHost(url.host, it.domain) }
            .groupBy { it.name }
            .values.map { group ->
                group.firstOrNull { it.domain.trimStart('.') == url.host } ?: group.last()
            }
    }

    private fun matchesHost(host: String, cookieDomain: String): Boolean {
        val domain = cookieDomain.trimStart('.')
        return host == domain || host.endsWith(".$domain")
    }

    fun headerValue(): String = synchronized(lock) {
        // 同名去重（后写入优先），显式 Cookie 头与罐内行为一致
        val byName = linkedMapOf<String, Cookie>()
        cookies.values.flatMap { it.values.toList() }.forEach { byName[it.name] = it }
        byName.values.joinToString("; ") { "${it.name}=${it.value}" }
    }

    fun hasCookie(name: String): Boolean =
        synchronized(lock) { cookies.values.any { it.containsKey(name) } }

    suspend fun clear() {
        synchronized(lock) { cookies.clear() }
        runCatching { store.removeSecret(storeKey) }
    }

    private fun persistAsync() {
        // 裸 Thread + runBlocking 无兜底时异常直接杀进程（v0.2.1 首屏崩溃候选）；
        // 改 SupervisorJob IO scope + runCatching，落盘失败只丢 cookie 不崩。
        val snapshot = headerValue()
        persistScope.launch { runCatching { store.putSecret(storeKey, snapshot) } }
    }
}

fun httpClient(cookieJar: CookieJar): OkHttpClient = OkHttpClient.Builder()
    .cookieJar(cookieJar)
    .followRedirects(true)
    .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
    .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
    .writeTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
    .callTimeout(25, java.util.concurrent.TimeUnit.SECONDS)
    .build()

suspend fun OkHttpClient.getJson(url: String, headers: Map<String, String> = emptyMap()): JSONObject =
    withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url)
            .header("User-Agent", USER_AGENT)
            .apply {
                if (url.contains("music.163.com")) header("Referer", "https://music.163.com/")
                headers.forEach { (k, v) -> header(k, v) }
            }
            .build()
        newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            JSONObject(response.body.string().ifBlank { "{}" })
        }
    }

suspend fun OkHttpClient.postFormJson(
    url: String,
    form: Map<String, String>,
    headers: Map<String, String> = emptyMap(),
): JSONObject = withContext(Dispatchers.IO) {
    val body = FormBody.Builder().apply { form.forEach { (k, v) -> add(k, v) } }.build()
    val request = Request.Builder().url(url).post(body)
        .header("User-Agent", USER_AGENT)
        .apply {
            if (url.contains("music.163.com")) header("Referer", "https://music.163.com/")
            headers.forEach { (k, v) -> header(k, v) }
        }
        .build()
    newCall(request).execute().use { response ->
        if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
        JSONObject(response.body.string().ifBlank { "{}" })
    }
}

suspend fun OkHttpClient.getText(url: String, headers: Map<String, String> = emptyMap()): String =
    withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url)
            .header("User-Agent", USER_AGENT)
            .apply {
                if (url.contains("music.163.com")) header("Referer", "https://music.163.com/")
                headers.forEach { (k, v) -> header(k, v) }
            }
            .build()
        newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            response.body.string()
        }
    }

const val USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"
