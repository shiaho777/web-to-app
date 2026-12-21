package com.webtoapp.core.engine

import com.webtoapp.core.logging.AppLogger
import org.json.JSONObject
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.WebExtension

internal data class GeckoHttpStatusReport(
    val url: String,
    val method: String,
    val statusCode: Int,
    val statusLine: String,
    val headers: Map<String, String>
)

internal object GeckoHttpStatusExtension {

    private const val LOCATION = "resource://android/assets/web_extensions/wta_http_status/"
    private const val ID = "wta-http-status@webtoapp"
    private const val NATIVE_APP = "wta_http_status"
    private const val TAG = "GeckoHttpStatus"

    fun prepare(
        runtime: GeckoRuntime,
        session: GeckoSession,
        isCurrentSession: () -> Boolean,
        onStatus: (GeckoHttpStatusReport) -> Unit
    ): GeckoResult<Boolean> =
        runtime.webExtensionController.ensureBuiltIn(LOCATION, ID).map { extension ->
            if (extension == null || !isCurrentSession()) return@map false
            val messages = object : WebExtension.MessageDelegate {
                override fun onMessage(
                    nativeApp: String,
                    message: Any,
                    sender: WebExtension.MessageSender
                ): GeckoResult<Any>? {
                    if (sender.session !== session || !sender.isTopLevel() || !isCurrentSession()) {
                        return GeckoResult.fromValue(false)
                    }
                    val report = parse(message) ?: return GeckoResult.fromValue(false)
                    onStatus(report)
                    return GeckoResult.fromValue(true)
                }
            }
            session.webExtensionController.setMessageDelegate(extension, messages, NATIVE_APP)
            true
        }

    private fun parse(message: Any): GeckoHttpStatusReport? {
        val payload = when (message) {
            is String -> message
            else -> message.toString()
        }
        val json = try {
            JSONObject(payload)
        } catch (e: Exception) {
            AppLogger.w(TAG, "Bad HTTP status payload: ${e.message}")
            return null
        }
        val url = json.optString("url")
        val statusCode = json.optInt("statusCode", 0)
        if (url.isBlank() || statusCode < 400) return null
        val headers = LinkedHashMap<String, String>()
        val headerArray = json.optJSONArray("responseHeaders")
        if (headerArray != null) {
            for (index in 0 until headerArray.length()) {
                val header = headerArray.optJSONObject(index) ?: continue
                val name = header.optString("name")
                if (name.isBlank()) continue
                headers[name] = header.optString("value")
            }
        }
        return GeckoHttpStatusReport(
            url = url,
            method = json.optString("method"),
            statusCode = statusCode,
            statusLine = json.optString("statusLine"),
            headers = headers
        )
    }
}
