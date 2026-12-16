package com.webtoapp.core.webview

import android.view.View
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WebScrollTrackerInstrumentedTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private lateinit var browser: WebView

    @Before
    fun loadDashboard() {
        val loaded = CountDownLatch(1)
        instrumentation.runOnMainSync {
            browser = WebView(instrumentation.targetContext).apply {
                settings.javaScriptEnabled = true
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String) {
                        loaded.countDown()
                    }
                }
                measure(
                    View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.EXACTLY)
                )
                layout(0, 0, measuredWidth, measuredHeight)
                loadDataWithBaseURL("https://refresh.example.test/", page, "text/html", "utf-8", null)
            }
        }
        assertTrue(loaded.await(15, TimeUnit.SECONDS))
    }

    @After
    fun destroy() {
        if (::browser.isInitialized) instrumentation.runOnMainSync { browser.destroy() }
    }

    private fun evaluate(expression: String): String? {
        val result = ArrayBlockingQueue<String>(1)
        instrumentation.runOnMainSync {
            browser.evaluateJavascript(expression) { result.offer(it) }
        }
        return result.poll(5, TimeUnit.SECONDS)
    }

    private fun assertTop(expected: Boolean, x: Float, y: Float) {
        val result = ArrayBlockingQueue<Boolean>(1)
        instrumentation.runOnMainSync {
            WebScrollTracker.checkTop(browser, x, y) { result.offer(it) }
        }
        assertEquals(expected, result.poll(5, TimeUnit.SECONDS))
    }

    @Test
    fun headerAndContentFollowTheSameScrollablePanelAfterReplacement() {
        assertTop(true, 300f, 72f)
        assertTop(true, 300f, 640f)
        assertEquals("true", evaluate("panel.scrollTop = 500; panel.scrollTop > 0 && scrollY === 0"))
        assertTop(false, 300f, 72f)
        assertTop(false, 300f, 72f)
        assertTop(false, 300f, 640f)
        assertEquals("0", evaluate("panel.scrollTop = 0"))
        assertTop(true, 300f, 640f)
        assertEquals("true", evaluate("panel.scrollTop = 400; panel.replaceWith(panel.cloneNode(true)); panel.scrollTop === 0"))
        assertTop(true, 300f, 72f)
    }

    @Test
    fun independentlyScrolledSidebarOnlyBlocksPullsInsideIt() {
        assertEquals("true", evaluate("side.scrollTop = 500; side.scrollTop > 0"))
        assertTop(false, 40f, 640f)
        assertTop(true, 300f, 640f)
        assertTop(true, 300f, 72f)
    }

    private val page = """
        <!doctype html><meta name="viewport" content="width=device-width,initial-scale=1">
        <style>
            body { margin:0; overflow:hidden }
            header { height:20vh }
            section { display:flex; height:80vh; overflow:hidden }
            aside, main { overflow-y:auto }
            aside { width:20% }
            main { flex:1 }
            div { height:3000px }
        </style>
        <header>Dashboard</header>
        <section><aside id="side"><div>Filters</div></aside><main id="panel"><div>List</div></main></section>
    """.trimIndent()
}
