package com.webtoapp.core.webview

import android.graphics.Point
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.ViewTreeObserver
import android.webkit.WebView
import com.webtoapp.core.engine.BrowserSurface
import com.webtoapp.core.webview.WebViewResumeStore.ReadingPage
import org.json.JSONObject
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.PanZoomController
import org.mozilla.geckoview.ScreenLength
import kotlin.math.roundToInt

internal class WebPageResume(
    private val store: WebViewResumeStore,
    private val key: String,
    private val baseUrl: String,
    private val javaScriptEnabled: Boolean
) {
    private val handler = Handler(Looper.getMainLooper())
    private val savePosition = Runnable { save() }
    private val webViewScrollListener = ViewTreeObserver.OnScrollChangedListener { scheduleSave() }
    private var surface: BrowserSurface? = null
    private var geckoSession: GeckoSession? = null
    private val geckoScroll = Point()
    private var startResolved = false
    private var pendingPage: ReadingPage? = null
    private var pageReady = false
    private var pageFailed = false
    private var restoreDeadline = 0L

    fun attach(browser: BrowserSurface) {
        if (surface?.view !== browser.view) {
            detach()
            surface = browser
            browser.webView?.viewTreeObserver?.addOnScrollChangedListener(webViewScrollListener)
            onPageStarted()
        }
        attachGeckoScroll()
    }

    private fun attachGeckoScroll() {
        val session = (surface?.view as? GeckoView)?.session
        if (session === geckoSession) return
        geckoSession?.scrollDelegate = null
        geckoSession = session
        session?.scrollDelegate = object : GeckoSession.ScrollDelegate {
            override fun onScrollChanged(session: GeckoSession, scrollX: Int, scrollY: Int) {
                geckoScroll.set(scrollX, scrollY)
                scheduleSave()
            }
        }
    }

    fun detach() {
        handler.removeCallbacks(savePosition)
        surface?.webView?.viewTreeObserver?.takeIf { it.isAlive }
            ?.removeOnScrollChangedListener(webViewScrollListener)
        geckoSession?.scrollDelegate = null
        geckoSession = null
        surface = null
    }

    fun startUrl(fallback: String, allowResume: Boolean = true): String {
        if (startResolved) return fallback
        startResolved = true
        pendingPage = if (allowResume) store.readingPage(key, baseUrl) else null
        return pendingPage?.url ?: fallback
    }

    fun restoreFromHistory(url: String?) {
        startResolved = true
        pendingPage = store.readingPage(key, baseUrl)?.takeIf { it.url == url }
    }

    fun onPageStarted() {
        handler.removeCallbacks(savePosition)
        pageReady = false
        pageFailed = false
        restoreDeadline = 0
        geckoScroll.set(0, 0)
        attachGeckoScroll()
    }

    fun onPageFailed() {
        pageReady = false
        pageFailed = true
    }

    fun onPageCommitVisible(url: String?) {
        if (surface?.webView != null) onPageReady(url)
    }

    fun onPageFinished(url: String?) {
        if (surface?.webView == null) onPageReady(url)
    }

    private fun onPageReady(url: String?) {
        val browser = surface ?: return
        if (pageFailed || url == null || url != browser.getCurrentUrl()) return
        val page = pendingPage
        pendingPage = null
        pageReady = true
        if (page?.url == url && (page.scrollX != 0 || page.scrollY != 0)) {
            restoreDeadline = SystemClock.uptimeMillis() + RESTORE_TIMEOUT_MS
            restoreScroll(browser, page)
        } else {
            save()
        }
    }

    private fun scheduleSave() {
        if (!pageReady) return
        handler.removeCallbacks(savePosition)
        handler.postDelayed(savePosition, CHECKPOINT_DELAY_MS)
    }

    fun save() {
        handler.removeCallbacks(savePosition)
        val browser = surface ?: return
        if (!pageReady) return
        val url = browser.getCurrentUrl() ?: return
        val scroll = browser.webView?.let {
            val scale = webViewScale(it)
            Point((it.scrollX / scale).roundToInt(), (it.scrollY / scale).roundToInt())
        } ?: geckoScroll
        if (SystemClock.uptimeMillis() < restoreDeadline && scroll.x == 0 && scroll.y == 0) return
        store.saveReadingPage(key, baseUrl, ReadingPage(url, scroll.x, scroll.y))
    }

    private fun restoreScroll(browser: BrowserSurface, page: ReadingPage) {
        if (javaScriptEnabled) {
            browser.evaluateJavascript(restoreScript(page))
            return
        }
        val webView = browser.webView
        if (webView != null) {
            webView.postVisualStateCallback(0L, object : WebView.VisualStateCallback() {
                override fun onComplete(requestId: Long) {
                    if (surface?.view === webView && webView.url == page.url && pageReady) {
                        val scale = webViewScale(webView)
                        webView.scrollTo((page.scrollX * scale).roundToInt(), (page.scrollY * scale).roundToInt())
                    }
                }
            })
        } else {
            val x = ScreenLength.fromPixels(page.scrollX.toDouble())
            val y = ScreenLength.fromPixels(page.scrollY.toDouble())
            geckoSession?.panZoomController?.scrollTo(x, y, PanZoomController.SCROLL_BEHAVIOR_AUTO)
        }
    }

    @Suppress("DEPRECATION")
    private fun webViewScale(webView: WebView): Float = webView.scale.takeIf { it > 0f } ?: 1f

    private fun restoreScript(page: ReadingPage): String = """
        (() => {
            const url = new URL(${JSONObject.quote(page.url)}).href;
            const x = ${page.scrollX};
            const y = ${page.scrollY};
            const events = ['pointerdown', 'wheel', 'keydown', 'pagehide'];
            const observer = typeof ResizeObserver === 'function'
                ? new ResizeObserver(() => restore(false))
                : null;
            const timer = setTimeout(() => restore(true), ${RESTORE_TIMEOUT_MS});
            function stop() {
                if (observer) observer.disconnect();
                clearTimeout(timer);
                events.forEach(event => window.removeEventListener(event, stop, true));
            }
            function restore(expired) {
                if (location.href !== url) {
                    stop();
                    return;
                }
                const root = document.scrollingElement;
                if (expired || (root && root.scrollWidth - root.clientWidth >= Math.abs(x) &&
                                        root.scrollHeight - root.clientHeight >= y)) {
                    stop();
                    window.scrollTo({left: x, top: y, behavior: 'instant'});
                }
            }
            events.forEach(event => window.addEventListener(event, stop, true));
            if (observer) {
                observer.observe(document.documentElement);
                if (document.body) observer.observe(document.body);
            }
            restore(false);
        })();
    """.trimIndent()

    private companion object {
        const val CHECKPOINT_DELAY_MS = 300L
        const val RESTORE_TIMEOUT_MS = 2000L
    }
}
