package com.webtoapp.core.webview

import android.os.Handler
import android.os.Looper
import android.webkit.WebView

object RendererLivenessProbe {

    const val DEFAULT_TIMEOUT_MS = 2000L

    fun probe(
        webView: WebView?,
        stillCurrent: () -> Boolean,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
        handler: Handler = Handler(Looper.getMainLooper()),
        onDead: () -> Unit
    ): (() -> Unit)? {
        val wv = webView ?: return null

        var pending = true
        val timeout = Runnable {
            if (pending) {
                pending = false
                if (stillCurrent()) onDead()
            }
        }
        val cancel = {
            pending = false
            handler.removeCallbacks(timeout)
        }
        try {
            val url = wv.url
            if (url.isNullOrBlank() || url == "about:blank") return null

            wv.evaluateJavascript("void 0") { cancel() }
        } catch (e: Exception) {
            timeout.run()
            return null
        }

        if (!pending) return null
        handler.postDelayed(timeout, timeoutMs)
        return cancel
    }
}
