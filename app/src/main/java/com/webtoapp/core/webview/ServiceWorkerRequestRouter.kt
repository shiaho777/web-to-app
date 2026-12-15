package com.webtoapp.core.webview

import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import androidx.webkit.ServiceWorkerClientCompat
import androidx.webkit.ServiceWorkerControllerCompat
import com.webtoapp.core.logging.AppLogger

internal object ServiceWorkerRequestRouter {
    private val handlers = java.util.concurrent.CopyOnWriteArrayList<
        (WebResourceRequest) -> WebResourceResponse?
        >()

    @Volatile
    private var installed = false

    fun addHandler(handler: (WebResourceRequest) -> WebResourceResponse?): () -> Unit {
        handlers.add(handler)
        ensureInstalled()
        return { handlers.remove(handler) }
    }

    private fun ensureInstalled() {
        if (installed) return
        synchronized(this) {
            if (installed) return
            try {
                ServiceWorkerControllerCompat.getInstance().setServiceWorkerClient(
                    object : ServiceWorkerClientCompat() {
                        override fun shouldInterceptRequest(
                            request: WebResourceRequest
                        ): WebResourceResponse? {
                            for (handler in handlers) {
                                val response = try {
                                    handler(request)
                                } catch (e: Exception) {
                                    AppLogger.w(
                                        "ServiceWorkerRequestRouter",
                                        "Service worker intercept failed for ${request.url}",
                                        e
                                    )
                                    null
                                }
                                if (response != null) return response
                            }
                            return null
                        }
                    }
                )
                installed = true
            } catch (t: Throwable) {
                installed = true
                AppLogger.w(
                    "ServiceWorkerRequestRouter",
                    "Service worker intercept install failed",
                    t
                )
            }
        }
    }
}
