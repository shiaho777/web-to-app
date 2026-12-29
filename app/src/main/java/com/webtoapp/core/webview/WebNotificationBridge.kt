package com.webtoapp.core.webview

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets

internal object WebNotificationBridge {
    const val BRIDGE_PATH = "/__wta_sw_bridge__"
    const val NOTIFY_PATH = "/__wta_notify__"

    const val WRAPPER_VERSION = "2"


    @Volatile
    private var routingInstalled = false

    @Volatile
    private var enabled = false

    @Volatile
    private var appContext: Context? = null

    fun install(context: Context) {
        appContext = context.applicationContext
        enabled = true
        if (routingInstalled) return
        synchronized(this) {
            if (routingInstalled) return
            routingInstalled = true
            ServiceWorkerRequestRouter.addHandler { request ->
                if (!enabled) return@addHandler null
                val ctx = appContext ?: return@addHandler null
                val url = request.url?.toString() ?: return@addHandler null
                intercept(ctx, url)
            }
        }
    }

    fun intercept(context: Context, rawUrl: String): WebResourceResponse? {
        val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return null
        return when (uri.path) {
            BRIDGE_PATH -> bridgeResponse(uri)
            NOTIFY_PATH -> {
                notifyRequest(uri)?.let { request ->
                    post(context, request.title, request.body, request.tag, request.url, request.id)
                }
                emptyResponse()
            }
            else -> null
        }
    }

    fun bridgeScript(src: String): String {
        val quoted = jsString(src)
        val notifyPath = jsString(NOTIFY_PATH)
        return """
            importScripts($quoted);
            self.addEventListener('install', function () { self.skipWaiting(); });
            self.addEventListener('activate', function (event) {
              event.waitUntil(self.clients.claim());
            });
            ServiceWorkerRegistration.prototype.showNotification = function (title, options) {
              var opts = options || {};
              var payload = {
                __wtaShowNotification: 1,
                title: String(title || ''),
                body: String(opts.body || ''),
                tag: String(opts.tag || ''),
                data: opts.data || {},
                url: String(opts.openUrl || opts.url || opts.data?.openUrl || opts.data?.url || ''),
                id: String(opts.data?.messageId || opts.data?.id || '')
              };
              return self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then(function (clients) {
                var i;
                if (clients && clients.length) {
                  for (i = 0; i < clients.length; i++) {
                    try { clients[i].postMessage(payload); } catch (e) {}
                  }
                  return;
                }
                var q = $notifyPath + '?title=' + encodeURIComponent(payload.title)
                  + '&body=' + encodeURIComponent(payload.body)
                  + '&tag=' + encodeURIComponent(payload.tag)
                  + '&url=' + encodeURIComponent(payload.url) + '&id=' + encodeURIComponent(payload.id);
                return fetch(q, { cache: 'no-store' });
              });
            };
        """.trimIndent()
    }

    fun post(context: Context, title: String, body: String, tag: String, click: String = "", id: String = "") =
        com.webtoapp.core.notification.SmartNotifications.post(context,title,body,click,id,tag)

    private fun bridgeResponse(uri: Uri): WebResourceResponse? {
        val src = uri.getQueryParameter("src") ?: return null
        val srcUri = runCatching { Uri.parse(src) }.getOrNull() ?: return null
        if (!srcUri.scheme.equals("https", true) && !srcUri.scheme.equals("http", true)) return null
        if (!sameOrigin(uri, srcUri)) return null
        val bytes = bridgeScript(src).toByteArray(StandardCharsets.UTF_8)
        return WebResourceResponse(
            "application/javascript",
            "UTF-8",
            200,
            "OK",
            mapOf(
                "Cache-Control" to "no-store",
                "Service-Worker-Allowed" to "/"
            ),
            ByteArrayInputStream(bytes)
        )
    }

    private fun notifyRequest(uri: Uri): NotifyPayload? {
        val title = uri.getQueryParameter("title") ?: return null
        val body = uri.getQueryParameter("body").orEmpty()
        val tag = uri.getQueryParameter("tag").orEmpty()
        return NotifyPayload(title, body, tag, uri.getQueryParameter("url").orEmpty(),uri.getQueryParameter("id").orEmpty())
    }

    private fun emptyResponse(): WebResourceResponse {
        return WebResourceResponse(
            "text/plain",
            "UTF-8",
            200,
            "OK",
            mapOf("Cache-Control" to "no-store"),
            ByteArrayInputStream(ByteArray(0))
        )
    }

    private fun sameOrigin(page: Uri, script: Uri): Boolean {
        return page.scheme.equals(script.scheme, true) &&
            page.host.equals(script.host, true) &&
            effectivePort(page) == effectivePort(script)
    }

    private fun effectivePort(uri: Uri): Int {
        if (uri.port != -1) return uri.port
        return if (uri.scheme.equals("https", true)) 443 else 80
    }

    private fun jsString(value: String): String {
        val out = StringBuilder(value.length + 2)
        out.append('"')
        for (ch in value) {
            when (ch) {
                '\\', '"', '\'' -> out.append('\\').append(ch)
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '<' -> out.append("\\u003c")
                else -> if (ch.code < 0x20) {
                    out.append("\\u").append(ch.code.toString(16).padStart(4, '0'))
                } else {
                    out.append(ch)
                }
            }
        }
        out.append('"')
        return out.toString()
    }

    private data class NotifyPayload(val title: String, val body: String, val tag: String, val url: String, val id: String)
}
