package com.webtoapp.data.model

import com.webtoapp.core.webview.pageZoomRange
import com.webtoapp.core.webview.pageZoomValue
import com.webtoapp.core.webview.supportedTextZoom

internal val viewportWidths = 320..3840
internal const val desktopViewportWidth = 980

internal val WebViewConfig.pageScale: Int
    get() {
        val value = pageZoomValue(pageZoomPercent, pageZoomBasisPoints)
        if (value != 10000 || initialScale <= 0 || pageZoomBasisPoints == 10000) {
            return value.coerceIn(pageZoomRange)
        }
        return initialScale.coerceIn(25, 500) * 100
    }

internal val WebViewConfig.activeViewport: ViewportMode
    get() = if (pageScale == 10000) viewportMode else ViewportMode.DEFAULT

internal val WebViewConfig.fixedViewportWidth: Int?
    get() = when (activeViewport) {
        ViewportMode.DESKTOP -> desktopViewportWidth
        ViewportMode.CUSTOM -> customViewportWidth.coerceIn(viewportWidths)
        else -> null
    }

internal fun WebViewConfig.withViewport(mode: ViewportMode, width: Int = customViewportWidth): WebViewConfig = copy(
    initialScale = 0,
    pageZoomPercent = 100,
    pageZoomBasisPoints = null,
    viewportMode = mode,
    customViewportWidth = if (mode == ViewportMode.CUSTOM) width.coerceIn(viewportWidths) else 0
)

internal val WebViewConfig.individualPadding: Boolean
    get() = fullscreenContentPaddingTopDp != null || fullscreenContentPaddingBottomDp != null ||
        fullscreenContentPaddingStartDp != null || fullscreenContentPaddingEndDp != null

internal fun WebViewConfig.withPaddingMode(individual: Boolean): WebViewConfig = copy(
    fullscreenContentPaddingTopDp = fullscreenPadTop.takeIf { individual },
    fullscreenContentPaddingBottomDp = fullscreenPadBottom.takeIf { individual },
    fullscreenContentPaddingStartDp = fullscreenPadStart.takeIf { individual },
    fullscreenContentPaddingEndDp = fullscreenPadEnd.takeIf { individual }
)

internal fun WebViewConfig.resolvedDisplaySettings(): WebViewConfig {
    val scale = pageScale
    val percent = (scale + 50) / 100
    val mode = activeViewport
    return copy(
        initialScale = 0,
        pageZoomPercent = percent,
        pageZoomBasisPoints = scale.takeIf { it != 10000 && (it % 100 != 0 || pageZoomBasisPoints == it) },
        textZoomPercent = supportedTextZoom(textZoomPercent),
        viewportMode = mode,
        customViewportWidth = if (mode == ViewportMode.CUSTOM) customViewportWidth.coerceIn(viewportWidths) else 0,
        fullscreenContentPaddingDp = fullscreenContentPaddingDp.coerceIn(0, 48),
        fullscreenContentPaddingTopDp = fullscreenContentPaddingTopDp?.coerceIn(0, 48),
        fullscreenContentPaddingBottomDp = fullscreenContentPaddingBottomDp?.coerceIn(0, 48),
        fullscreenContentPaddingStartDp = fullscreenContentPaddingStartDp?.coerceIn(0, 48),
        fullscreenContentPaddingEndDp = fullscreenContentPaddingEndDp?.coerceIn(0, 48)
    )
}

data class BrowserDisplaySettings(
    val manualZoom: Boolean,
    val initialScale: Int,
    val zoomPercent: Int,
    val preciseZoom: Int?,
    val textZoom: Int?,
    val viewport: ViewportMode,
    val width: Int,
    val fullscreen: Boolean,
    val padding: Int,
    val top: Int?,
    val bottom: Int?,
    val start: Int?,
    val end: Int?
) {
    fun applyTo(web: WebViewConfig) = web.copy(
        zoomEnabled = manualZoom,
        initialScale = initialScale,
        pageZoomPercent = zoomPercent,
        pageZoomBasisPoints = preciseZoom,
        textZoomPercent = textZoom,
        viewportMode = viewport,
        customViewportWidth = width,
        hideToolbar = fullscreen,
        fullscreenContentPaddingDp = padding,
        fullscreenContentPaddingTopDp = top,
        fullscreenContentPaddingBottomDp = bottom,
        fullscreenContentPaddingStartDp = start,
        fullscreenContentPaddingEndDp = end
    )
}

internal val WebViewConfig.displaySettings: BrowserDisplaySettings
    get() = BrowserDisplaySettings(
        manualZoom = zoomEnabled,
        initialScale = initialScale,
        zoomPercent = pageZoomPercent,
        preciseZoom = pageZoomBasisPoints,
        textZoom = textZoomPercent,
        viewport = viewportMode,
        width = customViewportWidth,
        fullscreen = hideToolbar,
        padding = fullscreenContentPaddingDp,
        top = fullscreenContentPaddingTopDp,
        bottom = fullscreenContentPaddingBottomDp,
        start = fullscreenContentPaddingStartDp,
        end = fullscreenContentPaddingEndDp
    )
