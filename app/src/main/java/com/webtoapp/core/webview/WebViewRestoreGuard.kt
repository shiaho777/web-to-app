package com.webtoapp.core.webview

import android.os.Bundle
import android.os.Parcel
import android.webkit.WebBackForwardList
import android.webkit.WebView
import com.webtoapp.core.logging.AppLogger

object WebViewRestoreGuard {

    internal const val ACTIVITY_STATE_KEY = "wta_webview_state"
    private const val RESTORE_URL_KEY = "wta_webview_restore_url"
    private const val MAX_HISTORY_BYTES = 256 * 1024
    private const val MAX_RESTORE_URL_LENGTH = 8192

    internal fun captureState(webView: WebView): Bundle? {
        val state = Bundle()
        val history = try {
            webView.saveState(state)
        } catch (e: Exception) {
            AppLogger.w("WebViewRestoreGuard", "Could not save WebView navigation history", e)
            return null
        } ?: return null
        val parcel = Parcel.obtain()
        val size = try {
            parcel.writeBundle(state)
            parcel.dataSize()
        } finally {
            parcel.recycle()
        }
        if (size <= MAX_HISTORY_BYTES) return state

        AppLogger.i("WebViewRestoreGuard", "WebView navigation history exceeds the saved-state budget ($size bytes)")
        return history.currentItem?.url
            ?.takeIf { it.length <= MAX_RESTORE_URL_LENGTH && isUsableRestoredUrl(it, null) }
            ?.let { url -> Bundle().apply { putString(RESTORE_URL_KEY, url) } }
    }

    internal fun readActivityState(state: Bundle?): Bundle? =
        if (state?.containsKey(ACTIVITY_STATE_KEY) == true) state.getBundle(ACTIVITY_STATE_KEY) else state

    internal fun fallbackUrl(state: Bundle): String? = state.getString(RESTORE_URL_KEY)

    internal fun restoreHistory(webView: WebView, state: Bundle): WebBackForwardList? {
        if (state.containsKey(RESTORE_URL_KEY)) return null
        return try {
            webView.restoreState(state)
        } catch (e: Exception) {
            AppLogger.w("WebViewRestoreGuard", "Could not restore WebView navigation history", e)
            null
        }
    }

    fun isUsableRestoredUrl(url: String?, externalJumpUrl: String?): Boolean {
        if (url.isNullOrBlank() || url == "about:blank") return false
        val isWebContent = url.startsWith("http://") ||
            url.startsWith("https://") ||
            url.startsWith("file://")
        if (!isWebContent) return false
        return url != externalJumpUrl
    }
}
