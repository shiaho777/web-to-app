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
    internal val sampleScript = """
        (function() {
            function clamp(v) {
                return Math.max(0, Math.min(255, Math.round(v || 0)));
            }
            function toHex(v) {
                var hex = clamp(v).toString(16).toUpperCase();
                return hex.length === 1 ? '0' + hex : hex;
            }
            var renderTop = false;
            var samplingTop = true;
            var samplingBottom = false;
            var renderBottom = false;
            function rgbaToHex(r, g, b, a) {
                if (a == null) a = 1;
                if (a <= 0.02) return null;
                if (samplingTop && a < 1) renderTop = true;
                return '#' + toHex(r) + toHex(g) + toHex(b);
            }
            function parseColor(value, convert) {
                convert = convert || rgbaToHex;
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
                        return convert(r, g, b, a);
                    }
                    if (hex.length === 6 || hex.length === 8) {
                        var r = parseInt(hex.slice(0, 2), 16);
                        var g = parseInt(hex.slice(2, 4), 16);
                        var b = parseInt(hex.slice(4, 6), 16);
                        var a = hex.length === 8 ? parseInt(hex.slice(6, 8), 16) / 255 : 1;
                        return convert(r, g, b, a);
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
                return convert(r, g, b, a);
            }
            var topSurface = null;
            function colorFromElement(element, paint) {
                var color = null;
                for (var current = element; current; current = current.parentElement) {
                    var style = getComputedStyle(current);
                    if (style.opacity === '0') return null;
                    if (samplingTop && Number(style.opacity) < 1) renderTop = true;
                    if (color) continue;
                    if (samplingTop && style.backgroundImage && style.backgroundImage !== 'none') {
                        renderTop = true;
                        return null;
                    }
                    color = parseColor(style.backgroundColor);
                    if (color && paint) paint.surface = current;
                }
                return color;
            }
            function bottomPoint(stack) {
                var r = 0, g = 0, b = 0, remaining = 1, opacity = 1;
                function composite(red, green, blue, alpha) {
                    var weight = remaining * alpha * opacity;
                    r += weight * red;
                    g += weight * green;
                    b += weight * blue;
                    remaining -= weight;
                    if (alpha > 0 && alpha < 1) renderBottom = true;
                }
                for (var i = 0; i < stack.length && remaining > 0; i++) {
                    var element = stack[i];
                    if (!element) continue;
                    var style = getComputedStyle(element);
                    opacity = style.opacity == null ? 1 : Number(style.opacity);
                    if (opacity === 0) continue;
                    if (opacity < 1 || (style.backgroundImage && style.backgroundImage !== 'none') ||
                        (style.filter && style.filter !== 'none') || /^(IMG|VIDEO|CANVAS|IFRAME|SVG)$/i.test(element.tagName)) {
                        renderBottom = true;
                    }
                    parseColor(style.backgroundColor, composite);
                }
                if (remaining === 1) return null;
                if (!renderBottom) {
                    for (var parent = element.parentElement; parent; parent = parent.parentElement) {
                        var ancestor = getComputedStyle(parent);
                        if (Number(ancestor.opacity) < 1 || (ancestor.filter && ancestor.filter !== 'none')) {
                            renderBottom = true;
                            break;
                        }
                    }
                }
                var canvas = 255 * remaining;
                return rgbaToHex(r + canvas, g + canvas, b + canvas, 1);
            }
            function samplePoint(x, y, paint) {
                var stack = document.elementsFromPoint ? document.elementsFromPoint(x, y) : [document.elementFromPoint(x, y)];
                if (samplingBottom) {
                    if (!document.elementsFromPoint) {
                        for (var parent = stack[0] && stack[0].parentElement; parent; parent = parent.parentElement) {
                            stack.push(parent);
                        }
                    }
                    return bottomPoint(stack);
                }
                for (var i = 0; i < stack.length; i++) {
                    var color = colorFromElement(stack[i], paint);
                    if (color) return color;
                }
                return null;
            }
            function sampleArea(y) {
                var width = Math.max(1, window.innerWidth || 0);
                var height = Math.max(1, window.innerHeight || 0);
                var sampleY = Math.max(1, Math.min(height - 1, Math.round(y)));
                var paints = [{}, {}, {}];
                var colors = [0.2, 0.5, 0.8].map(function(ratio, index) {
                    return samplePoint(Math.max(1, Math.min(width - 1, Math.round(width * ratio))), sampleY, paints[index]);
                });
                var color = colors[0] && colors[0] === colors[2] ? colors[0] : colors[1] || colors[0] || colors[2];
                if (samplingBottom && (colors[0] !== colors[1] || colors[1] !== colors[2])) renderBottom = true;
                if (samplingTop && color) {
                    var left = paints[0].surface, center = paints[1].surface, right = paints[2].surface;
                    if (left && left === right) topSurface = left;
                    else if (center && (center === left || center === right)) topSurface = center;
                }
                return color;
            }
            function onHeaderSurface(element) {
                for (var current = element; current; current = current.parentElement) {
                    var style = getComputedStyle(current);
                    if (Number(style.opacity) < 1 || style.visibility === 'hidden' ||
                        (style.filter && style.filter !== 'none') ||
                        (style.mixBlendMode && style.mixBlendMode !== 'normal')) return false;
                    if (current === topSurface) return true;
                    if (style.backgroundImage && style.backgroundImage !== 'none') return false;
                    if (parseColor(style.backgroundColor)) return false;
                }
                return false;
            }
            function headerForeground() {
                if (renderTop || !topSurface || topSurface === document.body ||
                    topSurface === document.documentElement || !document.createTreeWalker) return;
                var walker = document.createTreeWalker(topSurface, NodeFilter.SHOW_ELEMENT | NodeFilter.SHOW_TEXT);
                var range = document.createRange();
                var foreground;
                var measured = 0;
                for (var i = 0; i < 40 && measured < 8; i++) {
                    var node = walker.nextNode();
                    if (!node) break;
                    if (node.nodeType !== 3 || !node.nodeValue.trim()) continue;
                    measured++;
                    range.selectNodeContents(node);
                    var rect = range.getBoundingClientRect();
                    var x = (rect.left + rect.right) / 2;
                    var y = (rect.top + rect.bottom) / 2;
                    if (rect.width < 2 || rect.height < 2 || x < 0 || x >= window.innerWidth || y < 0 || y > 64) continue;
                    var element = node.parentElement;
                    if (document.elementFromPoint(x, y) !== element || !onHeaderSurface(element)) continue;
                    var style = getComputedStyle(element);
                    var text = style.webkitTextFillColor || style.color;
                    if (!text || text.indexOf('rgb(') !== 0) continue;
                    var color = parseColor(text);
                    if (foreground && foreground !== color) return;
                    foreground = color;
                }
                return foreground;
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
            var top = sampleArea(1) ||
                sampleArea(6) ||
                sampleArea(12) ||
                sampleArea(20) ||
                sampleArea((window.visualViewport && window.visualViewport.offsetTop) || 1) ||
                metaThemeColor() ||
                null;
            samplingTop = false;
            var topForeground = headerForeground();
            samplingBottom = true;
            var bottom = sampleArea(heightEdge(-1));
            if (!bottom) {
                renderBottom = true;
                bottom = sampleArea(heightEdge(-8)) || sampleArea(heightEdge(-24)) ||
                    bottomPoint([document.body, document.documentElement]);
            }
            samplingBottom = false;
            function heightEdge(delta) {
                var height = Math.max(1, window.innerHeight || 0);
                return Math.max(1, Math.min(height - 1, height + delta));
            }
            var page = colorFromElement(document.body) ||
                colorFromElement(document.documentElement) ||
                top ||
                bottom;
            return JSON.stringify({
                top: top, bottom: bottom, page: page, topForeground: topForeground,
                renderTop: renderTop, renderBottom: renderBottom
            });
        })();
    """.trimIndent()

    fun sample(
        webView: WebView,
        sampleRenderedTop: Boolean,
        sampleRenderedBottom: Boolean,
        onColors: (PageEdgeColors) -> Unit
    ) {
        try {
            webView.evaluateJavascript(sampleScript) { result ->
                val sample = decodeSample(result)
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || (!sampleRenderedTop && !sampleRenderedBottom)) {
                    onColors(sample.colors)
                    return@evaluateJavascript
                }
                val darkening = usesWebViewDarkening(webView)
                val top = sampleRenderedTop && (sample.renderTop || darkening)
                if (top || sampleRenderedBottom) {
                    sampleRenderedEdges(webView, sample, top, sampleRenderedBottom, darkening, onColors)
                } else {
                    onColors(sample.colors)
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
    private fun sampleRenderedEdges(
        webView: WebView,
        sample: Sample,
        top: Boolean,
        bottom: Boolean,
        darkening: Boolean,
        onColors: (PageEdgeColors) -> Unit
    ) {
        val window = activityWindow(webView.context) ?: return onColors(sample.colors)
        val handler = webView.handler ?: return onColors(sample.colors)
        val bounds = Rect()
        if (!webView.getGlobalVisibleRect(bounds)) return onColors(sample.colors)
        val root = webView.rootView
        val origin = IntArray(2)
        root.getLocationInWindow(origin)
        bounds.offset(origin[0], origin[1])
        val insets = ViewCompat.getRootWindowInsets(webView)?.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime() or WindowInsetsCompat.Type.displayCutout()
        ) ?: androidx.core.graphics.Insets.NONE
        val content = Rect(
            origin[0] + insets.left, origin[1] + insets.top,
            origin[0] + root.width - insets.right, origin[1] + root.height - insets.bottom
        )
        val copyBottom = bottom && (sample.renderBottom || darkening || bounds.bottom > content.bottom)
        if (!top && !copyBottom) return onColors(sample.colors)
        val stripHeight = (20 * webView.resources.displayMetrics.density).toInt().coerceAtLeast(1)
        val visible = Rect(bounds)
        if (!visible.intersect(content)) return onColors(sample.colors)
        var colors = sample.colors
        var pending = if (top && copyBottom) 2 else 1
        fun deliver() {
            if (--pending == 0) onColors(colors)
        }
        if (top) {
            copyStrip(window, handler, pageEdgeStrip(visible, stripHeight, false), sample.renderTop) { rendered ->
                colors = colors.withRenderedTop(rendered)
                deliver()
            }
        }
        if (copyBottom) {
            copyStrip(window, handler, pageEdgeStrip(visible, stripHeight, true), true) { rendered ->
                if (rendered != null) colors = colors.copy(bottom = rendered)
                deliver()
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun copyStrip(
        window: Window,
        handler: android.os.Handler,
        strip: Rect,
        useMedian: Boolean,
        onColor: (String?) -> Unit
    ) {
        val bitmap = Bitmap.createBitmap(24, 8, Bitmap.Config.ARGB_8888)
        try {
            PixelCopy.request(window, strip, bitmap, { result ->
                val color = if (result == PixelCopy.SUCCESS) {
                    val pixels = IntArray(bitmap.width * bitmap.height)
                    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                    representativeRenderedPageColor(pixels, useMedian)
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

    internal data class Sample(
        val colors: PageEdgeColors,
        val renderTop: Boolean = false,
        val renderBottom: Boolean = false
    )

    fun decodePageEdgeColors(result: String?): PageEdgeColors = decodeSample(result).colors

    internal fun decodeSample(result: String?): Sample {
        val empty = Sample(PageEdgeColors(null, null))
        if (result.isNullOrBlank() || result == "null") return empty
        val text = unwrapJsString(result) ?: return empty
        if (text.startsWith("#")) return Sample(PageEdgeColors(text, text, text))
        val parsed = runCatching { JSONObject(text) }.getOrNull() ?: return empty
        return Sample(
            PageEdgeColors(
                top = parsed.optString("top").takeIf { it.isNotBlank() && it != "null" },
                bottom = parsed.optString("bottom").takeIf { it.isNotBlank() && it != "null" },
                page = parsed.optString("page").takeIf { it.isNotBlank() && it != "null" },
                topForeground = parsed.optString("topForeground").takeIf { it.isNotBlank() && it != "null" }
            ),
            parsed.optBoolean("renderTop"),
            parsed.optBoolean("renderBottom")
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

data class PageEdgeColors(
    val top: String?,
    val bottom: String?,
    val page: String? = null,
    val topForeground: String? = null
) {
    internal fun withRenderedTop(rendered: String?): PageEdgeColors =
        if (rendered == null || rendered == top) this else copy(top = rendered, topForeground = null)
}

internal fun pageEdgeStrip(visible: Rect, height: Int, bottom: Boolean): Rect {
    val margin = visible.width() / 10
    val size = minOf(height, visible.height())
    val y = if (bottom) visible.bottom - size else visible.top
    return Rect(visible.left + margin, y, visible.right - margin, y + size)
}

internal fun representativeRenderedPageColor(pixels: IntArray, useMedian: Boolean = false): String? {
    val opaque = pixels.filter { it ushr 24 == 255 }
    if (opaque.size <= pixels.size / 2) return null
    val dominant = opaque.groupingBy { it }.eachCount().maxByOrNull { it.value }
    val rgb = when {
        dominant != null && dominant.value > pixels.size / 2 -> dominant.key and 0xFFFFFF
        useMedian -> {
            fun median(shift: Int) = opaque.map { (it ushr shift) and 255 }.sorted()[opaque.size / 2]
            (median(16) shl 16) or (median(8) shl 8) or median(0)
        }
        else -> return null
    }
    return String.format(Locale.ROOT, "#%06X", rgb)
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
    private val shouldSampleRenderedTop: () -> Boolean = { true },
    private val shouldSampleRenderedBottom: () -> Boolean = { false }
) {
    private val gate = PageColorSampleGate()
    private var burst = gate.begin()
    private var attached = false
    private var ready = false
    private var changePending = false
    private val observation get() = (webView as? WtaWebView)?.pageColors
    private val change = Runnable {
        changePending = false
        if (ready) sample(burst)
    }
    private val pending = ArrayList<Runnable>(3)
    private val scrollListeners = java.util.concurrent.CopyOnWriteArrayList<(Int) -> Unit>()

    fun addScrollListener(listener: (Int) -> Unit) {
        scrollListeners.addIfAbsent(listener)
    }

    fun removeScrollListener(listener: (Int) -> Unit) {
        scrollListeners.remove(listener)
    }

    fun attach() {
        if (attached) return
        attached = true
        val source = observation
        if (source != null) source.add(this)
        else webView.setOnScrollChangeListener { _, _, y, _, _ -> onScrollChanged(y) }
    }

    fun detach() {
        if (!attached) return
        attached = false
        cancelPending()
        observation?.remove(this) ?: webView.setOnScrollChangeListener(null)
    }

    fun reset() {
        ready = false
        cancelPending()
        observation?.refresh()
        onColors(PageEdgeColors(null, null))
    }

    internal fun watchesPage() = attached && ready && shouldSample() && (shouldSampleRenderedTop() || shouldSampleRenderedBottom())

    internal fun onVisibilityChanged(visible: Boolean) {
        if (visible) scheduleSample(48L, settle = true) else cancelPending()
    }

    internal fun onPageColorChange() {
        if (watchesPage()) queueChange()
    }

    internal fun onScrollChanged(y: Int) {
        onScroll?.invoke(y)
        scrollListeners.forEach { it(y) }
        queueChange()
    }

    private fun queueChange() {
        if (!attached || !ready || changePending) return
        changePending = true
        webView.postDelayed(change, 48L)
    }

    fun scheduleSample(delayMs: Long = 0L, settle: Boolean = false) {
        if (!attached) return
        cancelPending()
        ready = shouldSample()
        if (!ready) {
            observation?.refresh()
            onColors(PageEdgeColors(null, null))
            return
        }
        val generation = burst
        for (delay in statusBarSampleDelays(delayMs, settle)) {
            val task = Runnable {
                if (generation != burst) return@Runnable
                observation?.refresh()
                sample(generation)
            }
            pending.add(task)
            webView.postDelayed(task, delay)
        }
    }

    private fun sample(generation: Int) {
        if (!webView.isShown || webView.windowVisibility != android.view.View.VISIBLE) return
        val sampleId = gate.open(generation) ?: return
        if (!shouldSample()) {
            if (gate.accept(generation, sampleId)) onColors(PageEdgeColors(null, null))
            return
        }
        StatusBarPageColorSampler.sample(webView, shouldSampleRenderedTop(), shouldSampleRenderedBottom()) { colors ->
            if (gate.accept(generation, sampleId)) onColors(colors)
        }
    }

    private fun cancelPending() {
        burst = gate.begin()
        webView.removeCallbacks(change)
        changePending = false
        for (task in pending) webView.removeCallbacks(task)
        pending.clear()
    }
}
