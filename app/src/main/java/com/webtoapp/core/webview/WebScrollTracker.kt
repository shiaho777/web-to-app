package com.webtoapp.core.webview

import android.webkit.WebView

internal object WebScrollTracker {
    fun checkTop(view: WebView, x: Float, y: Float, result: (Boolean) -> Unit) {
        if (view.width <= 0 || view.height <= 0 || !x.isFinite() || !y.isFinite()) {
            result(false)
            return
        }
        val rx = ((x - view.left) / view.width).coerceIn(0f, 1f)
        val ry = ((y - view.top) / view.height).coerceIn(0f, 1f)
        view.evaluateJavascript("$probe($rx,$ry)") { result(it == "true") }
    }

    private val probe = """
        (function(x, y) {
            var viewport = window.visualViewport;
            if (window.scrollY > 0 || (viewport && viewport.pageTop > 0)) return false;
            var w = viewport ? viewport.width : window.innerWidth;
            var h = viewport ? viewport.height : window.innerHeight;
            function scrolledAt(rx, ry, primary) {
                var el = document.elementFromPoint(rx * w, ry * h);
                while (el && el.shadowRoot && el.shadowRoot.elementFromPoint) {
                    var inner = el.shadowRoot.elementFromPoint(rx * w, ry * h);
                    if (!inner || inner === el) break;
                    el = inner;
                }
                while (el) {
                    if (el.scrollTop > 0 && /^(auto|scroll|overlay)$/.test(getComputedStyle(el).overflowY)) {
                        if (!primary) return true;
                        var rect = el.getBoundingClientRect();
                        if (rect.width >= w / 2 && rect.height >= h / 3) return true;
                    }
                    el = el.assignedSlot || el.parentElement || el.getRootNode().host;
                }
                return false;
            }
            return !scrolledAt(x, y, false) && !scrolledAt(0.5, 0.5, true);
        })
    """.trimIndent()
}
