package com.webtoapp.ui.shell

import android.webkit.WebView

internal enum class TvCursorEvent(val type: String) {
    BACK("wta:tv-cursor-back"),
    SITE_PICKER("wta:tv-site-picker")
}

internal fun WebView.dispatchTvCursorEvent(event: TvCursorEvent, onUnhandled: () -> Unit) {
    evaluateJavascript(
        "document.dispatchEvent(new CustomEvent('${event.type}', { bubbles: true, cancelable: true }))"
    ) { result ->
        if (result != "false") onUnhandled()
    }
}

internal fun withTvCursorBack(androidTvMode: Boolean, webView: WebView?, onUnhandled: () -> Unit) {
    if (androidTvMode && webView != null) {
        webView.dispatchTvCursorEvent(TvCursorEvent.BACK, onUnhandled)
    } else {
        onUnhandled()
    }
}
