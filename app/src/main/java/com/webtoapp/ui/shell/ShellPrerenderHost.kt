package com.webtoapp.ui.shell

import android.os.CancellationSignal
import android.webkit.WebView
import androidx.core.content.ContextCompat
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.PrerenderException
import androidx.webkit.PrerenderOperationCallback
import androidx.webkit.Profile
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.webview.DocumentDownloadPolicy
import java.net.URI
import java.util.Locale
import org.json.JSONObject

internal fun prerenderHttpsOrigin(url: String): String? {
    val uri = runCatching { URI(url) }.getOrNull() ?: return null
    val host = uri.host?.lowercase(Locale.ROOT) ?: return null
    if (!uri.scheme.equals("https", ignoreCase = true) || uri.rawUserInfo != null ||
        uri.port != -1 && uri.port !in 1..65535
    ) return null
    val port = if (uri.port == -1 || uri.port == 443) "" else ":${uri.port}"
    return "https://$host$port"
}

internal fun prerenderTarget(origin: String, current: String, input: String): String? {
    if (input.isBlank() || input.length > 2048 || input.contains('\\')) return null
    if (prerenderHttpsOrigin(current) != origin) return null
    val resolved = runCatching { URI(current).resolve(input).normalize() }.getOrNull() ?: return null
    if (prerenderHttpsOrigin(resolved.toString()) != origin || resolved.rawFragment != null) return null
    val ascii = URI(resolved.toASCIIString())
    val target = origin + ascii.rawPath.ifEmpty { "/" } + (ascii.rawQuery?.let { "?$it" } ?: "")
    return target.takeIf { it != current && !DocumentDownloadPolicy.isUnrenderableDocumentUrl(it) }
}

@androidx.annotation.OptIn(Profile.ExperimentalUrlPrefetch::class)
internal class ShellPrerenderHost(private val origin: String) {
    private class Pending(val source: String, val url: String, val signal: CancellationSignal) {
        var activationRequested = false
    }

    private var view: WebView? = null
    private var pending: Pending? = null

    fun attach(webView: WebView) {
        if (webView === view || !WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
        close()
        WebViewCompat.addWebMessageListener(webView, CHANNEL, setOf(origin)) { sender, message, source, mainFrame, reply ->
            if (view !== sender || !mainFrame || prerenderHttpsOrigin(source.toString()) != origin ||
                message.type != WebMessageCompat.TYPE_STRING
            ) return@addWebMessageListener
            val input = message.data ?: return@addWebMessageListener
            if (input == "cancel") {
                cancelPending()
                reply.status("cancelled")
                return@addWebMessageListener
            }
            val current = sender.url.orEmpty()
            if (input.startsWith(NAVIGATE)) {
                val target = prerenderTarget(origin, current, input.removePrefix(NAVIGATE))
                val request = pending
                if (target == null || request == null || request.url != target || request.source != current) {
                    reply.status("navigateNormally")
                } else if (!request.activationRequested) {
                    request.activationRequested = true
                    sender.loadUrl(request.url)
                }
                return@addWebMessageListener
            }
            val target = prerenderTarget(origin, current, input)
            if (target == null) {
                reply.status("invalid")
                return@addWebMessageListener
            }
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.PRERENDER_WITH_URL)) {
                reply.status("unsupported")
                return@addWebMessageListener
            }
            if (pending != null) {
                reply.status(if (pending?.url == target) "pending" else "busy")
                return@addWebMessageListener
            }
            val request = Pending(current, target, CancellationSignal())
            pending = request
            try {
                WebViewCompat.prerenderUrlAsync(
                    sender,
                    target,
                    request.signal,
                    ContextCompat.getMainExecutor(sender.context),
                    object : PrerenderOperationCallback {
                        override fun onPrerenderActivated() {
                            if (pending !== request) return
                            pending = null
                            AppLogger.i("ShellPrerender", "Prerender activated")
                            reply.status("activated")
                        }

                        override fun onError(exception: PrerenderException) {
                            if (pending !== request) return
                            pending = null
                            AppLogger.w("ShellPrerender", "Prerender failed: ${exception.javaClass.simpleName}")
                            reply.status("failed")
                        }
                    }
                )
                if (pending === request) reply.status("requested")
            } catch (error: RuntimeException) {
                cancelPending()
                AppLogger.w("ShellPrerender", "Cannot request prerender: ${error.javaClass.simpleName}")
                reply.status("failed")
            }
        }
        view = webView
    }

    fun close() {
        cancelPending()
        view?.let { WebViewCompat.removeWebMessageListener(it, CHANNEL) }
        view = null
    }

    fun onNavigation(url: String?) {
        val request = pending ?: return
        if (url != request.url) cancelPending()
    }

    private fun cancelPending() {
        val previous = pending
        pending = null
        previous?.signal?.cancel()
    }

    private fun JavaScriptReplyProxy.status(event: String) {
        postMessage(JSONObject().put("event", event).toString())
    }

    private companion object {
        const val CHANNEL = "WebToAppPrerender"
        const val NAVIGATE = "navigate "
    }
}
