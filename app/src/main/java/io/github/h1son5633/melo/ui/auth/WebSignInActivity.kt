package io.github.h1son5633.melo.ui.auth

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import dagger.hilt.android.AndroidEntryPoint
import io.github.h1son5633.melo.data.local.SessionStore
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 网页登录/验证页（参考松果 PluginSignInActivity）：在 WebView 内完成平台登录或人机验证，
 * 结束后把对应域名的 cookie 交回（经加密存储），由音源 importWebCookies 导入会话。
 */
@AndroidEntryPoint
class WebSignInActivity : ComponentActivity() {

    @Inject lateinit var store: SessionStore

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = intent.getStringExtra(EXTRA_URL) ?: run { finish(); return }
        val sourceId = intent.getStringExtra(EXTRA_SOURCE_ID) ?: ""
        val cookieDomain = intent.getStringExtra(EXTRA_COOKIE_DOMAIN) ?: ""

        val webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, pageUrl: String?) {
                    super.onPageFinished(view, pageUrl)
                    val cookie = CookieManager.getInstance().getCookie(cookieDomain)
                    if (!cookie.isNullOrBlank() && (cookie.contains("MUSIC_U") || cookie.contains("KuGoo") || cookie.contains("userid"))) {
                        CoroutineScope(Dispatchers.IO).launch {
                            store.putSecret("web.cookies.$sourceId", cookie)
                        }
                        setResult(Activity.RESULT_OK, Intent().putExtra(EXTRA_SOURCE_ID, sourceId))
                        finish()
                    }
                }
            }
            loadUrl(url)
        }
        setContentView(webView)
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
