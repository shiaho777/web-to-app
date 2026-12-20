package com.webtoapp.core.webview

import android.os.Build
import android.view.View
import android.view.Window
import android.webkit.WebView

internal object SystemAutofill {
    fun configureWindow(window: Window, enabled: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            window.decorView.importantForAutofill = if (enabled) {
                View.IMPORTANT_FOR_AUTOFILL_AUTO
            } else {
                View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            }
        }
    }

    fun configure(webView: WebView, enabled: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            webView.importantForAutofill = if (enabled) {
                View.IMPORTANT_FOR_AUTOFILL_YES
            } else {
                View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            }
        }
    }

    fun inherit(popup: WebView, parent: WebView) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            popup.importantForAutofill = parent.importantForAutofill
        }
    }
}
