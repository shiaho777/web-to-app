package com.webtoapp.core.webview

import android.webkit.WebView
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.webtoapp.core.logging.AppLogger
import java.util.EnumMap
import java.util.WeakHashMap

internal enum class DocumentScript(val excludeChallengeFrames: Boolean = true) {
    SELECTION_COLOR,
    CONTROLLER,
    VIDEO_FIT,
    WASM_STREAM,
    KERNEL_FLAVOR(false),
    SAFE_AREA,
    IMAGE_REPAIR(false),
    PRIVATE_NETWORK,
    CLOUDFLARE,
    BACK_STATE,
    BACKGROUND_MEDIA,
    DOWNLOAD,
    BLOB_CACHE,
    FORM_DOWNLOAD,
    SHARE,
    SHARE_INBOX,
    CLIPBOARD,
    PRINT,
    NOTIFICATIONS,
    COSMETIC_FILTER,
    GEOLOCATION,
    DEVICE_DISGUISE(false)
}

internal class DocumentStartScripts(
    private val supported: () -> Boolean = {
        WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
    },
    private val register: (WebView, String) -> ScriptHandler = { view, script ->
        WebViewCompat.addDocumentStartJavaScript(view, script, setOf("*"))
    }
) {
    private val handlers = WeakHashMap<WebView, EnumMap<DocumentScript, ScriptHandler>>()

    fun contains(view: WebView, kind: DocumentScript): Boolean =
        handlers[view]?.containsKey(kind) == true

    fun install(view: WebView, kind: DocumentScript, source: () -> String) {
        if (contains(view, kind)) return
        try {
            if (!supported()) return
            val script = source()
            val body = if (kind.excludeChallengeFrames) CloudflareCompat.exemptChallengeFrames(script) else script
            val handler = register(view, body)
            handlers.getOrPut(view) { EnumMap(DocumentScript::class.java) }[kind] = handler
        } catch (e: Exception) {
            AppLogger.w("DocumentStartScripts", "Registration failed for $kind", e)
        }
    }

    fun remove(view: WebView) {
        handlers.remove(view)?.forEach { (kind, handler) ->
            runCatching { handler.remove() }
                .onFailure { AppLogger.w("DocumentStartScripts", "Removal failed for $kind", it) }
        }
    }

    fun clear() {
        handlers.keys.toList().forEach(::remove)
    }
}
