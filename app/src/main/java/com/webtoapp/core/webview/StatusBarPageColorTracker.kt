package com.webtoapp.core.webview

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.view.PixelCopy
import android.view.Window
import android.webkit.WebView
import androidx.annotation.RequiresApi
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import java.util.Locale
import org.json.JSONObject

object StatusBarPageColorSampler {
    private val sampleScript = """
        (function() {
            function clamp(v) {
                return Math.max(0, Math.min(255, Math.round(v || 0)));
            }
            function toHex(v) {
                var hex = clamp(v).toString(16).toUpperCase();
                return hex.length === 1 ? '0' + hex : hex;
            }
            function rgbaToHex(r, g, b, a) {
                if (a == null) a = 1;
                if (a <= 0.02) return null;
                return '#' + toHex(r) + toHex(g) + toHex(b);
            }
            function parseColor(value) {
                if (!value) return null;
                var color = String(value).trim();
                if (!color || color === 'transparent') return null;
                if (color[0] === '#') {
                    var hex = color.slice(1);
                    if (hex.length === 3 || hex.length === 4) {
                        var r = parseInt(hex[0] + hex[0], 16);
                        var g = parseInt(hex[1] + hex[1], 16);
                        var b = parseInt(hex[2] + hex[2], 16);
                        var a = hex.length === 4 ? parseInt(hex[3] + hex[3], 16) / 255 : 1;
                        return rgbaToHex(r, g, b, a);
                    }
                    if (hex.length === 6 || hex.length === 8) {
                        var r = parseInt(hex.slice(0, 2), 16);
                        var g = parseInt(hex.slice(2, 4), 16);
                        var b = parseInt(hex.slice(4, 6), 16);
                        var a = hex.length === 8 ? parseInt(hex.slice(6, 8), 16) / 255 : 1;
                        return rgbaToHex(r, g, b, a);
                    }
                    return null;
                }
                var match = color.match(/^rgba?\(([^)]+)\)$/i);
                if (!match) return null;
                var parts = match[1].split(',').map(function(part) { return part.trim(); });
                if (parts.length < 3) return null;
                var r = parseFloat(parts[0]);
                var g = parseFloat(parts[1]);
                var b = parseFloat(parts[2]);
                var a = parts.length > 3 ? parseFloat(parts[3]) : 1;
                if (isNaN(r) || isNaN(g) || isNaN(b) || isNaN(a)) return null;
                return rgbaToHex(r, g, b, a);
            }
            function colorFromElement(element, skipBackgroundImages) {
                var current = element;
                while (current) {
                    try {
                        var style = getComputedStyle(current);
                        if (skipBackgroundImages && style.backgroundImage && style.backgroundImage !== 'none') return null;
                        var color = parseColor(style.backgroundColor);
                        if (color) return color;
                    } catch (e) {
                    }
                    current = current.parentElement;
                }
                return null;
            }
            function sampleArea(y, skipBackgroundImages) {
                var width = Math.max(1, window.innerWidth || 0);
                var height = Math.max(1, window.innerHeight || 0);
                var sampleY = Math.max(1, Math.min(height - 1, Math.round(y)));
                var xs = [0.2, 0.5, 0.8].map(function(ratio) {
                    return Math.max(1, Math.min(width - 1, Math.round(width * ratio)));
                });
                for (var i = 0; i < xs.length; i++) {
                    var element = document.elementFromPoint(xs[i], sampleY);
                    var color = colorFromElement(element, skipBackgroundImages);
                    if (color) return color;
                }
                return null;
            }
            function metaThemeColor() {
                var tags = document.querySelectorAll('meta[name="theme-color" i]');
                for (var i = 0; i < tags.length; i++) {
                    var media = tags[i].getAttribute('media');
                    if (media && !window.matchMedia(media).matches) continue;
                    var color = parseColor(tags[i].getAttribute('content'));
                    if (color) return color;
                }
                return null;
            }
            var top = sampleArea(1, true) ||
                sampleArea(6, true) ||
                sampleArea(12, true) ||
                sampleArea(20, true) ||
                sampleArea((window.visualViewport && window.visualViewport.offsetTop) || 1, true) ||
                metaThemeColor() ||
                null;
            var bottom = sampleArea(heightEdge(-1)) ||
                sampleArea(heightEdge(-8)) ||
                sampleArea(heightEdge(-24)) ||
                top;
            function heightEdge(delta) {
                var height = Math.max(1, window.innerHeight || 0);
                return Math.max(1, Math.min(height - 1, height + delta));
            }
            var page = colorFromElement(document.body) ||
                colorFromElement(document.documentElement) ||
                top ||
                bottom;
            return JSON.stringify({ top: top, bottom: bottom, page: page });
        })();
    """.trimIndent()

    fun sample(webView: WebView, sampleRenderedTop: Boolean, onColors: (PageEdgeColors) -> Unit) {
        try {
            webView.evaluateJavascript(sampleScript) { result ->
                val colors = decodePageEdgeColors(result)
                if (sampleRenderedTop && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && usesWebViewDarkening(webView)) {
                    sampleRenderedTop(webView) { renderedTop ->
                        onColors(if (renderedTop == null) colors else colors.copy(top = renderedTop))
                    }
                } else {
                    onColors(colors)
                }
            }
        } catch (_: Exception) {
            onColors(PageEdgeColors(null, null))
        }
    }

    @Suppress("DEPRECATION")
    private fun usesWebViewDarkening(webView: WebView): Boolean =
        (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING) &&
            WebSettingsCompat.isAlgorithmicDarkeningAllowed(webView.settings)) ||
            (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK) &&
                WebSettingsCompat.getForceDark(webView.settings) == WebSettingsCompat.FORCE_DARK_ON)

    @RequiresApi(Build.VERSION_CODES.O)
    private fun sampleRenderedTop(webView: WebView, onColor: (String?) -> Unit) {
        val window = activityWindow(webView.context) ?: return onColor(null)
        val handler = webView.handler ?: return onColor(null)
        val bounds = Rect()
        if (!webView.getGlobalVisibleRect(bounds)) return onColor(null)
        val rootLocation = IntArray(2)
        webView.rootView.getLocationInWindow(rootLocation)
        bounds.offset(rootLocation[0], rootLocation[1])
        val statusBarHeight = ViewCompat.getRootWindowInsets(webView)
            ?.getInsets(WindowInsetsCompat.Type.statusBars())?.top ?: 0
        val top = maxOf(bounds.top, rootLocation[1] + statusBarHeight)
        val stripHeight = (20 * webView.resources.displayMetrics.density).toInt().coerceAtLeast(1)
        val horizontalMargin = bounds.width() / 10
        val strip = Rect(
            bounds.left + horizontalMargin,
            top,
            bounds.right - horizontalMargin,
            minOf(top + stripHeight, bounds.bottom)
        )
        if (strip.isEmpty) return onColor(null)

        val bitmap = Bitmap.createBitmap(24, 8, Bitmap.Config.ARGB_8888)
        try {
            PixelCopy.request(window, strip, bitmap, { result ->
                val color = if (result == PixelCopy.SUCCESS) {
                    val pixels = IntArray(bitmap.width * bitmap.height)
                    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                    representativeRenderedPageColor(pixels)
                } else {
                    null
                }
                bitmap.recycle()
                onColor(color)
            }, handler)
        } catch (_: IllegalArgumentException) {
            bitmap.recycle()
            onColor(null)
        }
    }

    private fun activityWindow(context: Context): Window? {
        var current = context
        while (current is ContextWrapper) {
            if (current is Activity) return current.window
            val base = current.baseContext
            if (base === current) break
            current = base
        }
        return null
    }

    fun decodePageEdgeColors(result: String?): PageEdgeColors {
        if (result.isNullOrBlank() || result == "null") return PageEdgeColors(null, null)
        val text = unwrapJsString(result) ?: return PageEdgeColors(null, null)
        if (text.startsWith("#")) return PageEdgeColors(text, text, text)
        val parsed = runCatching { JSONObject(text) }.getOrNull()
            ?: return PageEdgeColors(null, null)
        return PageEdgeColors(
            top = parsed.optString("top").takeIf { it.isNotBlank() && it != "null" },
            bottom = parsed.optString("bottom").takeIf { it.isNotBlank() && it != "null" },
            page = parsed.optString("page").takeIf { it.isNotBlank() && it != "null" }
        )
    }

    private fun unwrapJsString(result: String): String? {
        val trimmed = result.trim()
        if (trimmed.startsWith("\"")) {
            return runCatching {
                JSONObject("""{"value":$trimmed}""").optString("value").takeIf { it.isNotBlank() }
            }.getOrNull()
        }
        return trimmed
    }
}

data class PageEdgeColors(val top: String?, val bottom: String?, val page: String? = null)

internal fun representativeRenderedPageColor(pixels: IntArray): String? {
    val mostCommon = pixels.asIterable()
        .filter { it ushr 24 == 255 }
        .groupingBy { it }
        .eachCount()
        .maxByOrNull { it.value }
        ?.takeIf { it.value > pixels.size / 2 }
        ?.key ?: return null
    return String.format(Locale.ROOT, "#%06X", mostCommon and 0xFFFFFF)
}

internal fun statusBarSampleDelays(firstDelayMs: Long, settle: Boolean): LongArray {
    val first = firstDelayMs.coerceAtLeast(0L)
    return if (settle) longArrayOf(first, first + 350L, first + 1200L) else longArrayOf(first)
}

internal class PageColorSampleGate {
    private var generation = 0
    private var nextId = 0
    private var lastDelivered = 0

    fun begin(): Int {
        generation += 1
        return generation
    }

    fun open(burst: Int): Int? {
        if (burst != generation) return null
        nextId += 1
        return nextId
    }

    fun accept(burst: Int, sampleId: Int): Boolean {
        if (burst != generation || sampleId <= lastDelivered) return false
        lastDelivered = sampleId
        return true
    }
}

class StatusBarPageColorTracker(
    private val webView: WebView,
    private val shouldSample: () -> Boolean,
    private val onColors: (PageEdgeColors) -> Unit,
    private val onScroll: ((Int) -> Unit)? = null,
    private val shouldSampleRenderedTop: () -> Boolean = { true }
) {
    private val gate = PageColorSampleGate()
    private val pending = ArrayList<Runnable>(3)
    private val scrollListeners = java.util.concurrent.CopyOnWriteArrayList<(Int) -> Unit>()

    fun addScrollListener(listener: (Int) -> Unit) {
        scrollListeners.addIfAbsent(listener)
    }

    fun removeScrollListener(listener: (Int) -> Unit) {
        scrollListeners.remove(listener)
    }

    fun attach() {
        webView.setOnScrollChangeListener { _, _, _, _, _ ->
            val y = webView.scrollY
            onScroll?.invoke(y)
            scrollListeners.forEach { it(y) }
            scheduleSample(48L)
        }
    }

    fun detach() {
        cancelPending()
        webView.setOnScrollChangeListener(null)
    }

    fun reset() {
        cancelPending()
        onColors(PageEdgeColors(null, null))
    }

    fun scheduleSample(delayMs: Long = 0L, settle: Boolean = false) {
        val burst = cancelPending()
        if (!shouldSample()) {
            onColors(PageEdgeColors(null, null))
            return
        }
        for (delay in statusBarSampleDelays(delayMs, settle)) {
            val task = Runnable {
                val sampleId = gate.open(burst) ?: return@Runnable
                if (!shouldSample()) {
                    if (gate.accept(burst, sampleId)) onColors(PageEdgeColors(null, null))
                    return@Runnable
                }
                StatusBarPageColorSampler.sample(webView, shouldSampleRenderedTop()) { colors ->
                    if (gate.accept(burst, sampleId)) onColors(colors)
                }
            }
            pending.add(task)
            webView.postDelayed(task, delay)
        }
    }

    private fun cancelPending(): Int {
        val burst = gate.begin()
        for (task in pending) webView.removeCallbacks(task)
        pending.clear()
        return burst
    }
}
