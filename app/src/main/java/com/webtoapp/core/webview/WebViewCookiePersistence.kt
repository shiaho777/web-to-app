package com.webtoapp.core.webview

import android.webkit.CookieManager
import com.webtoapp.core.logging.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

internal object WebViewCookiePersistence {
    private val flushRequests = Channel<CookieManager>(Channel.CONFLATED)

    init {
        CoroutineScope(Dispatchers.IO).launch {
            for (cookies in flushRequests) {
                try {
                    cookies.flush()
                } catch (e: Exception) {
                    AppLogger.w("WebViewCookiePersistence", "Failed to flush WebView cookies", e)
                }
            }
        }
    }

    fun requestFlush() {
        flushRequests.trySend(CookieManager.getInstance())
    }
}
