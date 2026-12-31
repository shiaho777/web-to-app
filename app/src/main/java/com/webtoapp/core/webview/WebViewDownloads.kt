package com.webtoapp.core.webview

import android.net.Uri
import android.os.Build
import android.webkit.WebView
import androidx.annotation.RequiresApi
import androidx.webkit.internal.WebViewGlueCommunicator
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.util.DownloadHelper
import java.io.IOException
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy
import java.util.concurrent.Executor
import java.util.function.Consumer
import kotlinx.coroutines.CompletableDeferred

internal object WebViewDownloads {
    private const val FEATURE = "DOWNLOAD_HANDLER"
    private const val BOUNDARY = "org.chromium.support_lib_boundary."
    private val direct = Executor { it.run() }

    fun install(view: WebView, bridge: () -> DownloadBridge, accepted: (String) -> Unit): Boolean {
        if (Build.VERSION.SDK_INT < 28) return false
        return try {
            val factory = WebViewGlueCommunicator.getFactory()
            if (FEATURE !in factory.webViewFeatures) return false
            val loader = WebView.getWebViewClassLoader()
            val provider = factory.createWebView(view)
            val setter = loader.loadClass(BOUNDARY + "WebViewProviderBoundaryInterface")
                .getMethod("setDownloadHandler", Executor::class.java, InvocationHandler::class.java)
            val download = DownloadApi(loader.loadClass(BOUNDARY + "WebDownloadBoundaryInterface"))
            val handler = InvocationHandler { _, method, args ->
                when (method.name) {
                    "getSupportedFeatures" -> arrayOf(FEATURE)
                    "onDownloadRequested" -> {
                        download.receive(args[1] as InvocationHandler, bridge(), accepted)
                        null
                    }
                    else -> throw UnsupportedOperationException(method.name)
                }
            }
            Proxy.getInvocationHandler(provider).invoke(provider, setter, arrayOf(direct, handler))
            true
        } catch (e: Exception) {
            AppLogger.w("WebViewDownloads", "Provider does not implement the download contract", e)
            false
        }
    }

    @RequiresApi(28)
    private class DownloadApi(type: Class<*>) {
        private val url = type.getMethod("getUrl")
        private val name = type.getMethod("getSuggestedFilename")
        private val mime = type.getMethod("getMimeType")
        private val cancel = type.getMethod("cancel")
        private val save = type.getMethod(
            "saveTo", Uri::class.java, Executor::class.java, Consumer::class.java, Consumer::class.java
        )

        fun receive(request: InvocationHandler, bridge: DownloadBridge, accepted: (String) -> Unit) {
            try {
                val address = request.invoke(null, url, null) as String
                val contentType = (request.invoke(null, mime, null) as? String).orEmpty()
                val filename = (request.invoke(null, name, null) as? String).orEmpty().ifBlank {
                    DownloadHelper.parseFileName(address, null, contentType)
                }
                accepted(address)
                bridge.saveStream(filename) { file ->
                    val finished = CompletableDeferred<Long>()
                    val success = Consumer<Long> { finished.complete(it) }
                    val failure = Consumer<Int> { code ->
                        AppLogger.w("WebViewDownloads", "Provider download failed with code $code")
                        finished.completeExceptionally(IOException(Strings.downloadFailed))
                    }
                    request.invoke(null, save, arrayOf(Uri.fromFile(file), direct, success, failure))
                    if (finished.await() != file.length()) throw IOException(Strings.downloadFailed)
                    contentType
                }
            } catch (e: Exception) {
                request.invoke(null, cancel, null)
                AppLogger.e("WebViewDownloads", "Cannot accept browser download", e)
            }
        }
    }
}
