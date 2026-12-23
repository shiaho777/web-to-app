package com.webtoapp.core.webview

import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.webtoapp.core.logging.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject
import java.util.WeakHashMap

internal object LocalMediaBridge {
    private const val CHANNEL = "__wtaMedia"
    private val runtimes = WeakHashMap<WebView, String>()

    fun bindRuntime(view: WebView, url: String) {
        runtimes[view] = url
    }

    internal fun allowed(expected: String, current: String, source: String): Boolean {
        if (expected.startsWith("file:///") && current.startsWith("file:///")) {
            return current.substringBefore('#').substringBefore('?') == expected.substringBefore('#').substringBefore('?') &&
                (source == "null" || source.startsWith("file:"))
        }
        val trusted = expected.toHttpUrlOrNull() ?: return false
        fun matches(url: String): Boolean {
            val actual = url.toHttpUrlOrNull() ?: return false
            return trusted.scheme == actual.scheme && trusted.host == actual.host && trusted.port == actual.port
        }
        return matches(current) && matches(source)
    }

    fun install(view: WebView, scope: CoroutineScope, library: LocalMediaLibrary, origin: String) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
        val origins = setOf("*")
        try {
            WebViewCompat.removeWebMessageListener(view, CHANNEL)
            WebViewCompat.addWebMessageListener(view, CHANNEL, origins) { sender, message, source, main, proxy ->
                if (!main || message.type != androidx.webkit.WebMessageCompat.TYPE_STRING) return@addWebMessageListener
                val raw = message.data?.takeIf { it.length <= 8192 } ?: return@addWebMessageListener
                val args = runCatching { JSONObject(raw) }.getOrNull() ?: return@addWebMessageListener
                val id = args.optInt("requestId")
                val url = sender.url.orEmpty()
                fun reply(result: JSONObject) {
                    runCatching { proxy.postMessage(result.put("requestId", id).toString()) }
                }
                if (!allowed(runtimes[sender] ?: origin, url, source.toString())) {
                    reply(mediaError("CALLER_NOT_ALLOWED"))
                    return@addWebMessageListener
                }
                val page = WebViewStreamRoutes.page(sender, url)
                if (page == null) {
                    reply(mediaError("CALLER_NOT_ALLOWED"))
                    return@addWebMessageListener
                }
                val kind = args.optString("kind")
                val action = args.optString("action")
                fun runQuery() {
                    scope.launch(Dispatchers.Main.immediate) {
                        val result = withContext(Dispatchers.IO) {
                            mediaResult {
                                when (action) {
                                    "request", "status" -> library.status()
                                    "scan" -> library.scan(kind, args.optLong("after", 0), args.optInt("limit", 100),
                                        args.optString("path"), args.optString("grantId"))
                                    "openUrl" -> {
                                        val file = library.file(kind, args.optString("id"), args.optString("path"), args.optString("grantId"))
                                        val stream = page.register(false, key = file.key) { request ->
                                            DirectoryFileResponse.create(file, request, url.startsWith("file:"))
                                        } ?: return@mediaResult mediaError("BUSY")
                                        JSONObject().put("ok", true).put("url", stream)
                                    }
                                    "closeUrl" -> {
                                        page.release(args.optString("url"))
                                        JSONObject().put("ok", true)
                                    }
                                    else -> mediaError("BAD_REQUEST")
                                }
                            }
                        }
                        if (WebViewStreamRoutes.isCurrent(sender, page)) reply(result)
                    }
                }
                if (action != "request" || library.access(kind) == "full") {
                    runQuery()
                } else {
                    val names = library.permissions(kind)
                    val host = DirectoryPickerRegistry.host
                    when {
                        names.isEmpty() -> reply(mediaError("DISABLED"))
                        host == null -> reply(mediaError("NO_ACTIVITY"))
                        !host.requestMedia(names, ::runQuery) -> reply(mediaError("BUSY"))
                    }
                }
            }
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                WebViewCompat.addDocumentStartJavaScript(view, SCRIPT, origins)
            }
            view.evaluateJavascript(SCRIPT, null)
        } catch (e: Exception) {
            AppLogger.w("LocalMedia", "WebView bridge unavailable", e)
        }
    }

    private const val SCRIPT = """
(function(channel) {
  if (window !== top || !channel || window.WtaMedia) return;
  var serial = 0, pending = new Map();
  channel.onmessage = function(event) {
    var response = JSON.parse(event.data), id = response.requestId;
    if (!pending.has(id)) return;
    var resolve = pending.get(id);
    pending.delete(id);
    delete response.requestId;
    resolve(response);
  };
  function call(action, kind, options) {
    return new Promise(function(resolve, reject) {
      var args = Object.assign({}, options, {action: action, kind: kind, requestId: ++serial});
      var raw = JSON.stringify(args);
      if (raw.length > 8192) return resolve({ok:false, error:'BAD_REQUEST'});
      pending.set(args.requestId, resolve);
      try { channel.postMessage(raw); }
      catch (err) { pending.delete(args.requestId); reject(err); }
    });
  }
  window.WtaMedia = {
    status: function() { return call('status'); },
    request: function(kind) { return call('request', kind); },
    scan: function(kind, options) { return call('scan', kind, options); },
    openUrl: function(kind, item) { return call('openUrl', kind, item); },
    closeUrl: function(url) { return call('closeUrl', '', {url:url}); }
  };
})(window.__wtaMedia);
"""
}
