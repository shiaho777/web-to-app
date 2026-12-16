package com.webtoapp.core.webview

import android.view.View
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

internal class PageColorObservation(private val view: WtaWebView) {
    private val trackers = mutableSetOf<StatusBarPageColorTracker>()
    private var observing = false
    private val supported = WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)

    init {
        if (supported) {
            WebViewCompat.addWebMessageListener(view, CHANNEL, setOf("*")) { _, message, _, mainFrame, _ ->
                if (observing && mainFrame && message.type == WebMessageCompat.TYPE_STRING && message.data == "change") {
                    trackers.forEach { it.onPageColorChange() }
                }
            }
        }
    }

    fun add(tracker: StatusBarPageColorTracker) {
        if (trackers.isEmpty()) {
            view.setOnScrollChangeListener { _, _, y, _, _ ->
                trackers.toList().forEach { it.onScrollChanged(y) }
            }
        }
        trackers.add(tracker)
    }

    fun remove(tracker: StatusBarPageColorTracker) {
        trackers.remove(tracker)
        if (trackers.isEmpty()) view.setOnScrollChangeListener(null)
        refresh()
    }

    fun onVisibilityChanged(visible: Boolean) {
        if (!visible) stop()
        trackers.forEach { it.onVisibilityChanged(visible) }
    }

    fun refresh() {
        if (!supported) return
        if (view.windowVisibility != View.VISIBLE || !view.isShown || trackers.none { it.watchesPage() }) {
            stop()
            return
        }
        observing = true
        view.evaluateJavascript(installScript, null)
    }

    private fun stop() {
        if (!observing) return
        observing = false
        view.evaluateJavascript(stopScript, null)
    }

    fun dispose() {
        trackers.toList().forEach { it.detach() }
        if (supported) WebViewCompat.removeWebMessageListener(view, CHANNEL)
    }

    companion object {
        private const val CHANNEL = "__wtaPageEdge"
        internal const val stopScript = "if (typeof window.__wtaStopPageEdge === 'function') window.__wtaStopPageEdge()"
        internal val installScript = """
            (function() {
                var channel = window.$CHANNEL;
                if (!channel || window.__wtaStopPageEdge) return;
                var timer = null;
                var lastSignal = -Infinity;
                function changed() {
                    if (timer !== null || document.hidden) return;
                    timer = setTimeout(function() {
                        timer = null;
                        if (document.hidden) return;
                        lastSignal = performance.now();
                        channel.postMessage('change');
                    }, Math.max(120, lastSignal + 350 - performance.now()));
                }
                var observer = new MutationObserver(changed);
                var events = ['transitionend', 'transitioncancel', 'animationend', 'animationcancel', 'resize', 'pageshow'];
                function loaded(event) {
                    if (event.target.tagName === 'LINK' && event.target.rel === 'stylesheet') changed();
                }
                function pause() {
                    observer.disconnect();
                    document.removeEventListener('load', loaded, { capture: true });
                    clearTimeout(timer);
                    timer = null;
                    events.forEach(function(name) { window.removeEventListener(name, changed, { capture: true }); });
                }
                function resume() {
                    if (document.hidden) return pause();
                    document.addEventListener('load', loaded, { capture: true });
                    observer.observe(document, {
                        subtree: true, childList: true, attributes: true,
                        attributeFilter: ['class', 'style', 'hidden', 'open', 'content', 'media', 'id',
                            'data-theme', 'data-state', 'aria-hidden', 'aria-expanded']
                    });
                    events.forEach(function(name) { window.addEventListener(name, changed, { capture: true }); });
                }
                function visibility() {
                    resume();
                    changed();
                }
                document.addEventListener('visibilitychange', visibility);
                window.__wtaStopPageEdge = function() {
                    pause();
                    document.removeEventListener('visibilitychange', visibility);
                    delete window.__wtaStopPageEdge;
                };
                resume();
            })();
        """.trimIndent()
    }
}
