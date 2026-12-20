package com.webtoapp.core.engine

import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.webkit.WebBackForwardList
import android.webkit.WebView

class BrowserSurface private constructor(
    val view: View,
    val webView: WebView?,
    val engine: BrowserEngine?
) {
    val isGecko: Boolean
        get() = engine != null

    val engineType: EngineType
        get() = engine?.engineType ?: EngineType.SYSTEM_WEBVIEW

    fun loadUrl(url: String) {
        engine?.loadUrl(url) ?: webView?.loadUrl(url)
    }

    fun reload() {
        engine?.reload() ?: webView?.reload()
    }

    fun goBack() {
        engine?.goBack() ?: webView?.goBack()
    }

    fun goForward() {
        engine?.goForward() ?: webView?.goForward()
    }

    fun canGoBack(): Boolean = engine?.canGoBack() ?: (webView?.canGoBack() == true)

    fun canGoForward(): Boolean = engine?.canGoForward() ?: (webView?.canGoForward() == true)

    fun stopLoading() {
        engine?.stopLoading() ?: webView?.stopLoading()
    }

    fun getCurrentUrl(): String? = engine?.getCurrentUrl() ?: webView?.url

    fun getTitle(): String? = engine?.getTitle() ?: webView?.title

    fun evaluateJavascript(script: String, resultCallback: ((String?) -> Unit)? = null) {
        if (engine != null) {
            engine.evaluateJavascript(script, resultCallback)
        } else {
            webView?.evaluateJavascript(script) { resultCallback?.invoke(it) }
        }
    }

    fun requestFocus() {
        engine?.requestFocus() ?: webView?.requestFocus()
    }

    fun dispatchKeyEvent(event: KeyEvent): Boolean = view.dispatchKeyEvent(event)

    fun findInPage(text: String, forward: Boolean?, onResult: (activeMatch: Int, totalMatches: Int) -> Unit) {
        val wv = webView
        if (wv != null) {
            try {
                wv.setFindListener { active, total, done ->
                    if (done) onResult(if (total > 0) active else -1, total)
                }
                if (forward == null) wv.findAllAsync(text) else wv.findNext(forward)
            } catch (_: Exception) {
                onResult(-1, 0)
            }
            return
        }
        (engine as? GeckoViewEngine)?.findInPage(text, forward, onResult) ?: onResult(-1, 0)
    }

    fun clearFindMatches() {
        val wv = webView
        if (wv != null) {
            try {
                wv.setFindListener(null)
                wv.clearMatches()
            } catch (_: Exception) {
            }
            return
        }
        (engine as? GeckoViewEngine)?.clearFindMatches()
    }

    fun onResume() {
        if (webView?.visibility == View.INVISIBLE) webView.visibility = View.VISIBLE
        webView?.onResume()
        webView?.resumeTimers()
        (engine as? GeckoViewEngine)?.setDisplayVisible(true)
    }

    fun onPause() {
        webView?.onPause()
        (engine as? GeckoViewEngine)?.setDisplayVisible(false)
    }

    fun onCovered() {
        (webView as? com.webtoapp.core.webview.WtaWebView)?.logins?.cancel()
        webView?.onPause()
        if ((webView as? com.webtoapp.core.webview.WtaWebView)?.keepPlayingInBackground != true) {
            webView?.visibility = View.INVISIBLE
        }
        (engine as? GeckoViewEngine)?.setDisplayVisible(false, collapseSurface = true)
    }

    fun resumeTimers() {
        webView?.resumeTimers()
    }

    fun saveState(outState: Bundle): WebBackForwardList? = webView?.saveState(outState)

    fun restoreState(inState: Bundle): WebBackForwardList? = webView?.restoreState(inState)

    fun addJavascriptInterface(obj: Any, name: String) {
        webView?.addJavascriptInterface(obj, name)
    }

    fun destroy() {
        engine?.destroy()
        webView?.let { wv ->
            try {
                wv.stopLoading()
                wv.clearHistory()
                wv.removeAllViews()
                wv.destroy()
            } catch (_: Exception) {
            }
        }
    }

    companion object {
        fun fromWebView(webView: WebView): BrowserSurface =
            BrowserSurface(view = webView, webView = webView, engine = null)

        fun fromEngine(engine: BrowserEngine, view: View): BrowserSurface =
            BrowserSurface(view = view, webView = null, engine = engine)
    }
}
