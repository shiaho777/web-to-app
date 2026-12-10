package com.webtoapp.core.webview

import android.net.Uri
import android.os.SystemClock
import android.webkit.WebView
import androidx.webkit.ScriptHandler
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONArray

internal class TappedPopupHandoff {
    private var expectedUrl: String? = null
    private var expectedAt = 0L
    private var handler: ScriptHandler? = null

    fun install(webView: WebView) {
        WebViewCompat.addWebMessageListener(webView, BRIDGE, setOf("*")) { _, message, origin, mainFrame, _ ->
            if (mainFrame && message.type == WebMessageCompat.TYPE_STRING && originMatches(origin, webView.url)) {
                expectedUrl = message.data
                expectedAt = SystemClock.uptimeMillis()
            }
        }
        val installer = webView.resources.assets.open(SCRIPT_ASSET).bufferedReader().use { it.readText() }
        val script = """
            (() => {
                if (window !== window.top || !window.$BRIDGE) return;
                $installer
                window.open = tappedTabOpen(window.open, (url, fallback) => {
                    window.$BRIDGE?.postMessage(url);
                    return fallback();
                }, ${JSONArray(OAuthProviderHosts.HOST_SUFFIXES)});
            })();
        """.trimIndent()
        handler = WebViewCompat.addDocumentStartJavaScript(webView, script, setOf("*"))
    }

    fun consume(url: String): Boolean {
        val expected = expectedUrl
        expectedUrl = null
        return expected == url && SystemClock.uptimeMillis() - expectedAt <= 2000L
    }

    fun clear() {
        expectedUrl = null
    }

    fun remove(webView: WebView) {
        handler?.remove()
        WebViewCompat.removeWebMessageListener(webView, BRIDGE)
    }

    private fun originMatches(origin: Uri, current: String?): Boolean {
        val page = current?.let(Uri::parse) ?: return false
        return origin.scheme.equals(page.scheme, ignoreCase = true) &&
            origin.host.equals(page.host, ignoreCase = true) && effectivePort(origin) == effectivePort(page)
    }

    private fun effectivePort(uri: Uri): Int = when {
        uri.port != -1 -> uri.port
        uri.scheme.equals("https", ignoreCase = true) -> 443
        uri.scheme.equals("http", ignoreCase = true) -> 80
        else -> -1
    }

    companion object {
        const val SCRIPT_ASSET = "web_extensions/wta_tapped_links/tab_open.js"
        private const val BRIDGE = "__wtaTappedPopup"

        fun supported(): Boolean =
            WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER) &&
                WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
    }
}
