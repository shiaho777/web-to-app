package com.webtoapp.core.webview

import android.content.ComponentCallbacks2
import coil.ImageLoader
import com.webtoapp.core.logging.AppLogger

object WebViewMemoryTrimmer {

    private const val TAG = "WebViewMemoryTrimmer"

    @Volatile
    private var imageLoader: ImageLoader? = null

    fun onImageLoaderCreated(loader: ImageLoader) {
        imageLoader = loader
    }

    enum class TrimAction { NONE, LIGHT, HEAVY, TEARDOWN }

    fun actionFor(level: Int): TrimAction = when {
        level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> TrimAction.TEARDOWN
        level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> TrimAction.HEAVY
        level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> TrimAction.HEAVY
        level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> TrimAction.LIGHT
        else -> TrimAction.NONE
    }

    fun shouldTeardownWebView(level: Int): Boolean =
        actionFor(level) == TrimAction.TEARDOWN

    fun onTrimMemory(level: Int): Boolean {
        val action = actionFor(level)
        if (action == TrimAction.NONE) return false
        runCatching {
            val cache = imageLoader?.memoryCache
            if (action == TrimAction.LIGHT) cache?.trimMemory(level) else cache?.clear()
        }.onFailure {
            AppLogger.w(TAG, "Image cache trim failed: ${it.message}")
        }
        if (action == TrimAction.TEARDOWN) {
            runCatching { WebViewPool.release() }
                .onFailure { AppLogger.w(TAG, "WebView pool release failed", it) }
        }
        return action == TrimAction.TEARDOWN
    }
}
