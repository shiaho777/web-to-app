package com.webtoapp.core.webview

import android.graphics.Bitmap
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.webtoapp.ui.MainActivity
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PageZoomInstrumentedTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val finishedUrls = ArrayBlockingQueue<String>(8)
    private lateinit var webView: WtaWebView
    private var scenario: ActivityScenario<MainActivity>? = null

    @After
    fun destroyWebView() {
        if (::webView.isInitialized) instrumentation.runOnMainSync {
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.destroy()
        }
        scenario?.close()
    }

    @Test
    fun zoomOutSurvivesLateViewportChangesAndFillsTheWindow() {
        loadPage(70)

        val report = viewportReport()
        assertScaleAndHeight(report.getJSONObject("first"), 0.7)
        assertScaleAndHeight(report.getJSONObject("settled"), 0.7)
        assertTrue(report.getBoolean("isTopLevel"))
        assertEquals(12, report.getInt("writes"))
        assertEquals("width=device-width,initial-scale=1", report.getString("viewport"))
    }

    @Test
    fun textZoomIsIndependentOfWholePageZoom() {
        loadPage(70, textZoomPercent = 120)
        instrumentation.runOnMainSync { assertEquals(120, webView.settings.textZoom) }
        assertSettledScale(0.7)
    }

    @Test
    fun zoomInPersistsAcrossNativeNavigationAndReload() {
        loadPage(150)
        assertSettledScale(1.5)

        val nextUrl = LANDING_URL.replace("/start", "/next")
        instrumentation.runOnMainSync { webView.loadUrl(nextUrl) }
        awaitPage(nextUrl)
        assertSettledScale(1.5)

        instrumentation.runOnMainSync { webView.reload() }
        awaitPage(nextUrl)
        assertSettledScale(1.5)

        instrumentation.runOnMainSync {
            assertTrue("The first top-level URL should remain in WebView history", webView.canGoBack())
            webView.goBack()
        }
        awaitPage(LANDING_URL)
        assertSettledScale(1.5)
    }

    @Test
    fun fractionalZoomOutSurvivesReload() {
        loadPage(100, preciseZoom = 9999)
        assertPreciseScale(0.9999)
        instrumentation.runOnMainSync { webView.reload() }
        awaitPage(LANDING_URL)
        assertPreciseScale(0.9999)
    }

    @Test
    fun fractionalZoomInSurvivesLateViewportChanges() {
        loadPage(100, preciseZoom = 10001)
        assertPreciseScale(1.0001)
    }

    @Test
    fun customZoomNearUpperLimitLeavesRoomForLayoutRounding() {
        loadPage(500, preciseZoom = 49999)
        assertPreciseScale(4.9999)
    }

    private fun assertPreciseScale(expected: Double) {
        val report = viewportReport(expected)
        assertEquals("visual viewport scale", expected, report.getDouble("currentScale"), 0.00004)
    }

    private fun loadPage(zoomPercent: Int, textZoomPercent: Int? = null, preciseZoom: Int? = null) {
        var host: MainActivity? = null
        if (preciseZoom != null) {
            scenario = ActivityScenario.launch(MainActivity::class.java).onActivity { host = it }
        }
        instrumentation.runOnMainSync {
            webView = WtaWebView(host ?: instrumentation.targetContext).apply {
                settings.javaScriptEnabled = true
                settings.useWideViewPort = true
                applySystemPageZoom(zoomPercent, preciseZoom)
                applyConfiguredTextZoom(textZoomPercent)
                webViewClient = object : WebViewClient() {
                    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                        pageZoomCorrection = preciseZoom?.let(::PageZoomCorrection)
                    }

                    override fun onPageCommitVisible(view: WebView, url: String) {
                        pageZoomCorrection?.onVisible(this@apply)
                    }

                    override fun shouldInterceptRequest(
                        view: WebView,
                        request: WebResourceRequest
                    ): WebResourceResponse? {
                        if (request.url.host != "zoom.example.test" || !request.isForMainFrame) {
                            return null
                        }
                        return WebResourceResponse(
                            "text/html",
                            "UTF-8",
                            200,
                            "OK",
                            mapOf("Content-Security-Policy" to "frame-ancestors 'none'"),
                            PAGE.byteInputStream()
                        )
                    }

                    override fun onPageFinished(view: WebView, url: String) {
                        pageZoomCorrection?.onVisible(this@apply)
                        finishedUrls.offer(url)
                    }
                }
                measure(
                    View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY)
                )
                layout(0, 0, measuredWidth, measuredHeight)
                host?.addContentView(this, ViewGroup.LayoutParams(600, 800))
                loadUrl(LANDING_URL)
            }
        }
        awaitPage(LANDING_URL)
    }

    private fun awaitPage(url: String) {
        assertEquals(url, finishedUrls.poll(20, TimeUnit.SECONDS))
        instrumentation.runOnMainSync { assertEquals(url, webView.url) }
    }

    private fun viewportReport(expectedScale: Double? = null): JSONObject {
        val deadline = SystemClock.uptimeMillis() + 10_000
        var latest: JSONObject? = null
        while (SystemClock.uptimeMillis() < deadline) {
            val ready = CountDownLatch(1)
            var result: String? = null
            instrumentation.runOnMainSync {
                webView.evaluateJavascript("window.zoomReport && Object.assign({currentScale:visualViewport.scale}, window.zoomReport)") {
                    result = it
                    ready.countDown()
                }
            }
            assertTrue(ready.await(3, TimeUnit.SECONDS))
            val json = result
            if (json != null && json.startsWith("{")) {
                latest = JSONObject(json)
                if (expectedScale == null || kotlin.math.abs(latest.getDouble("currentScale") - expectedScale) < 0.00004) {
                    return latest
                }
            }
            SystemClock.sleep(40)
        }
        return latest ?: error("WebView did not report its viewport")
    }

    private fun assertScaleAndHeight(report: JSONObject, scale: Double) {
        assertEquals("visual viewport scale", scale, report.getDouble("scale"), 0.02)
        assertEquals("100dvh element height", report.getDouble("viewportHeight"), report.getDouble("height"), 3.0)
    }

    private fun assertSettledScale(scale: Double) {
        val settled = viewportReport().getJSONObject("settled")
        assertEquals("visual viewport scale", scale, settled.getDouble("scale"), 0.02)
    }

    private companion object {
        const val LANDING_URL = "https://zoom.example.test/start"

        val PAGE = """
            <!doctype html>
            <style>body{margin:0}main{height:100vh;height:100dvh}</style>
            <main></main>
            <script>
            const measure = () => ({
              scale: visualViewport.scale,
              viewportHeight: visualViewport.height,
              height: document.querySelector('main').getBoundingClientRect().height
            });
            requestAnimationFrame(() => {
              const first = measure();
              const meta = document.createElement('meta');
              meta.name = 'viewport';
              document.head.appendChild(meta);
              let writes = 0;
              const timer = setInterval(() => {
                writes++;
                meta.content = 'width=device-width,initial-scale=' + (writes % 2 ? '0.9' : '1');
                if (writes === 12) {
                  clearInterval(timer);
                  requestAnimationFrame(() => {
                    window.zoomReport = {first, settled: measure(), writes,
                      isTopLevel: window.top === window, viewport: meta.content};
                  });
                }
              }, 20);
            });
            </script>
        """.trimIndent()
    }
}
