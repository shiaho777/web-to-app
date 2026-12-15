package com.webtoapp.core.webview

import android.annotation.SuppressLint
import android.content.Context
import android.content.MutableContextWrapper
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import com.webtoapp.core.logging.AppLogger

object WebViewPool {

    private const val TAG = "WebViewPool"
    private const val MAX_POOL_SIZE = 2

    private val mainHandler = Handler(Looper.getMainLooper())
    private val pool = ArrayDeque<WebView>(MAX_POOL_SIZE)

    private val borrowed = java.util.WeakHashMap<WebView, Boolean>()

    fun prewarm(context: Context) {
        val appContext = context.applicationContext
        mainHandler.post {
            if (pool.isEmpty()) replenish(appContext)
        }
    }

    @androidx.annotation.MainThread
    fun acquire(context: Context): WebView {
        val pooled = pool.removeLastOrNull()
        val view = pooled ?: WebView(MutableContextWrapper(context))
        if (pooled != null) {
            (view.context as MutableContextWrapper).baseContext = context
            val appContext = context.applicationContext
            mainHandler.post { replenish(appContext) }
        }
        borrowed[view] = true
        return view
    }

    @androidx.annotation.MainThread
    fun recycle(webView: WebView) {
        val reusable = borrowed.remove(webView) ?: return
        if (reusable && pool.size < MAX_POOL_SIZE && webView.context is MutableContextWrapper) {
            try {
                webView.stopLoading()
                webView.loadUrl("about:blank")
                webView.clearHistory()
                webView.removeAllViews()
                val wrapper = webView.context as MutableContextWrapper
                wrapper.baseContext = wrapper.applicationContext
                pool.addLast(webView)
                return
            } catch (e: Exception) {
                AppLogger.e(TAG, "WebView recycle failed", e)
            }
        }
        destroy(webView)
    }

    @androidx.annotation.MainThread
    fun release() {
        mainHandler.removeCallbacksAndMessages(null)
        borrowed.entries.forEach { it.setValue(false) }
        while (pool.isNotEmpty()) destroy(pool.removeLast())
    }

    private fun destroy(view: WebView) {
        runCatching { view.destroy() }
            .onFailure { AppLogger.w(TAG, "WebView destruction failed", it) }
    }

    @androidx.annotation.MainThread
    fun poolSize(): Int = pool.size

    private fun replenish(appContext: Context) {
        if (pool.size >= MAX_POOL_SIZE) return
        try {
            pool.addLast(createPrewarmedWebView(appContext))
        } catch (e: Exception) {
            AppLogger.e(TAG, "WebView prewarm failed", e)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createPrewarmedWebView(appContext: Context): WebView {
        val contextWrapper = MutableContextWrapper(appContext)
        val webView = WebView(contextWrapper)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true

            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            @Suppress("DEPRECATION")
            setRenderPriority(android.webkit.WebSettings.RenderPriority.HIGH)
        }

        webView.isScrollbarFadingEnabled = true

        return webView
    }
}
