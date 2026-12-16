package com.webtoapp.ui.components

import android.app.Application
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.webkit.ValueCallback
import android.webkit.WebView
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.engine.BrowserSurface
import com.webtoapp.data.model.SwipeRefreshZone
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "mdpi")
class WebSwipeRefreshLayoutTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val replies = mutableListOf<ValueCallback<String>>()
    private val layout by lazy { WebSwipeRefreshLayout(context) }
    private var nativeScrolled = false
    private val browser by lazy {
        object : WebView(context) {
            override fun evaluateJavascript(script: String, resultCallback: ValueCallback<String>?) {
                replies.add(requireNotNull(resultCallback))
            }

            override fun canScrollVertically(direction: Int) = nativeScrolled && direction < 0
        }
    }

    @Before
    fun attach() {
        browser.settings.javaScriptEnabled = true
        layout.tag = BrowserSurface.fromWebView(browser)
        layout.addView(browser)
        val size = View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY)
        layout.measure(size, size)
        layout.layout(0, 0, 800, 800)
        browser.right = 800
        browser.bottom = 800
        assertThat(browser.width).isEqualTo(800)
        assertThat(browser.height).isEqualTo(800)
        assertThat(browser.settings.javaScriptEnabled).isTrue()
        layout.bindRefresh(true, SwipeRefreshZone.ANYWHERE, false) {}
    }

    @After
    fun release() {
        layout.removeAllViews()
        browser.destroy()
    }

    private fun intercept(action: Int, y: Float, tool: Int = MotionEvent.TOOL_TYPE_FINGER): Boolean {
        val event = MotionEvent.obtain(
            1L, 2L, action, 1,
            arrayOf(MotionEvent.PointerProperties().apply { id = 0; toolType = tool }),
            arrayOf(MotionEvent.PointerCoords().apply { x = 400f; this.y = y }),
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0
        )
        return try {
            layout.onInterceptTouchEvent(event)
        } finally {
            event.recycle()
        }
    }

    private fun down(y: Float = 300f, tool: Int = MotionEvent.TOOL_TYPE_FINGER) {
        assertThat(intercept(MotionEvent.ACTION_DOWN, y, tool)).isFalse()
    }

    private fun move() = intercept(MotionEvent.ACTION_MOVE, 600f)

    @Test
    fun onlyConfirmedTopCanStartRefresh() {
        down()
        assertThat(move()).isFalse()
        replies.single().onReceiveValue("false")
        assertThat(move()).isFalse()
        down()
        replies.last().onReceiveValue("true")
        assertThat(move()).isTrue()
    }

    @Test
    fun delayedReplyCannotArmLaterGestureOrCancelledTouch() {
        down()
        intercept(MotionEvent.ACTION_CANCEL, 310f)
        down()
        replies.first().onReceiveValue("true")
        assertThat(move()).isFalse()
        replies.last().onReceiveValue("null")
        assertThat(move()).isFalse()
    }

    @Test
    fun dragStartingBelowTopCannotBecomeRefreshAsItScrollsBack() {
        nativeScrolled = true
        down()
        nativeScrolled = false
        assertThat(move()).isFalse()
        assertThat(replies).isEmpty()
    }

    @Test
    fun reusedBrowserHonorsZoneAndEnabledUpdates() {
        layout.bindRefresh(true, SwipeRefreshZone.TOP_EDGE, false) {}
        down()
        assertThat(move()).isFalse()
        down(32f)
        replies.single().onReceiveValue("true")
        layout.bindRefresh(false, SwipeRefreshZone.TOP_EDGE, false) {}
        assertThat(move()).isFalse()
        down(32f)
        assertThat(replies).hasSize(1)
        layout.bindRefresh(true, SwipeRefreshZone.ANYWHERE, false) {}
        down()
        replies.last().onReceiveValue("true")
        assertThat(move()).isTrue()
    }

    @Test
    fun excludedPointersAndStatusBarDoNotProbeThePage() {
        down(1f)
        down(tool = MotionEvent.TOOL_TYPE_MOUSE)
        down(tool = MotionEvent.TOOL_TYPE_STYLUS)
        assertThat(replies).isEmpty()
    }

    @Test
    fun pagesWithoutJavascriptKeepNativeTopDetection() {
        browser.settings.javaScriptEnabled = false
        down()
        assertThat(replies).isEmpty()
        assertThat(move()).isTrue()
    }
}
