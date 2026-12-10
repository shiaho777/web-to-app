package com.webtoapp.core.webview

import android.webkit.WebView

internal val textZoomRange = 50..200

internal fun supportedTextZoom(percent: Int?): Int? = percent?.takeIf { it in textZoomRange }

internal fun WebView.applyConfiguredTextZoom(percent: Int?) {
    supportedTextZoom(percent)?.let { settings.textZoom = it }
}
