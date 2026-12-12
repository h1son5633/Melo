package io.github.h1son5633.melo.ui.auth

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import io.github.h1son5633.melo.data.local.SessionStore
import javax.inject.Inject
import kotlinx.coroutines.launch

/**
 * 网页登录页（照松果 PluginSignInActivity 机制适配）：
 * 先清旧 cookie 防过期 MUSIC_U 误触发，600ms 轮询登录 cookie，
 * cookie 加密落盘完成（await putSecret 并回读校验）后才 setResult+finish，
 * 杜绝异步落盘未完成就返回、主界面读不到 cookie 的竞态。
 */
@AndroidEntryPoint
class WebSignInActivity : ComponentActivity() {

    @Inject lateinit var store: SessionStore

    private var webView: WebView? = null
    private val handler = Handler(Looper.getMainLooper())
    private var returning = false
    private var sourceId = ""
    private var cookieUrls: List<String> = emptyList()

    private val poll = object : Runnable {
        override fun run() {
            if (returning) return
            val cookie = collectCookies()
            if (hasLoginCookie(sourceId, cookie)) {
                complete(cookie)
            } else {
                handler.postDelayed(this, 600)
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = intent.getStringExtra(EXTRA_URL) ?: run { finish(); return }
        sourceId = intent.getStringExtra(EXTRA_SOURCE_ID) ?: ""
        val cookieDomain = intent.getStringExtra(EXTRA_COOKIE_DOMAIN) ?: ""
        // cookie 可能落在多个子域（music.163.com / www.kugou.com / h5.kugou.com），
        // 逐个域收集合并，不能只查一个域漏掉登录凭证。
        cookieUrls = listOf(
            cookieDomain, url,
            "https://music.163.com", "https://www.kugou.com",
            "https://h5.kugou.com", "https://login-user.kugou.com",
        ).filter { it.isNotBlank() }.distinct()

        val view = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): Boolean = request?.url?.scheme !in setOf("https", "http")

                override fun onPageFinished(view: WebView?, pageUrl: String?) {
                    super.onPageFinished(view, pageUrl)
                    // 页面跳转后 cookie 可能刚写入，立即查一次，不等下一轮轮询
                    if (!returning) {
                        val cookie = collectCookies()
                        if (hasLoginCookie(sourceId, cookie)) complete(cookie)
                    }
                }
            }
        }
        webView = view
        setContentView(view)

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(view, true)
        // 清旧 cookie 再加载：过期 MUSIC_U 在首帧就会误触发完成，导入后账号校验必失败
        cookieManager.removeAllCookies {
            if (!returning && !isFinishing) {
                cookieManager.flush()
                view.loadUrl(url)
                handler.postDelayed(poll, 600)
            }
        }
    }

    /** 合并各域 cookie（同名后到覆盖先到），返回 name=value; 串。 */
    private fun collectCookies(): String {
        val values = linkedMapOf<String, String>()
        val manager = CookieManager.getInstance()
        cookieUrls.forEach { cookieUrl ->
            manager.getCookie(cookieUrl)?.split(";")?.forEach { part ->
                val pair = part.trim()
                val idx = pair.indexOf('=')
                if (idx > 0) {
                    val name = pair.take(idx).trim()
                    val value = pair.substring(idx + 1).trim()
                    if (name.isNotBlank() && value.isNotBlank()) values[name] = value
                }
            }
        }
        return values.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    private fun hasLoginCookie(sourceId: String, cookie: String): Boolean {
        val names = cookie.split(";").mapNotNull { part ->
            val pair = part.trim()
            val idx = pair.indexOf('=')
            if (idx > 0 && pair.substring(idx + 1).isNotBlank()) pair.take(idx).trim() else null
        }.toSet()
        return when (sourceId) {
            "netease" -> "MUSIC_U" in names
            "kugou" -> "KuGoo" in names || ("userid" in names && "kg_mid" in names)
            else -> names.isNotEmpty()
        }
    }

    private fun complete(cookie: String) {
        if (returning) return
        returning = true
        handler.removeCallbacks(poll)
        CookieManager.getInstance().flush()
        // 落盘完成并回读校验后才返回，修复 putSecret 异步未完成就 finish 的竞态
        lifecycleScope.launch {
            val saved = store.putSecret("web.cookies.$sourceId", cookie) &&
                store.getSecret("web.cookies.$sourceId") == cookie
            setResult(
                if (saved) Activity.RESULT_OK else Activity.RESULT_CANCELED,
                Intent().putExtra(EXTRA_SOURCE_ID, sourceId),
            )
            finish()
        }
    }

    override fun onDestroy() {
        returning = true
        handler.removeCallbacks(poll)
        webView?.destroy()
        webView = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_URL = "url"
        const val EXTRA_SOURCE_ID = "sourceId"
        const val EXTRA_COOKIE_DOMAIN = "cookieDomain"

        fun intent(context: Context, url: String, sourceId: String, cookieDomain: String): Intent =
            Intent(context, WebSignInActivity::class.java).apply {
                putExtra(EXTRA_URL, url)
                putExtra(EXTRA_SOURCE_ID, sourceId)
                putExtra(EXTRA_COOKIE_DOMAIN, cookieDomain)
            }
    }
}
