package com.webtoapp.ui.components

import android.app.Application
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.webkit.ValueCallback
import android.webkit.WebView
import android.widget.FrameLayout
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.engine.BrowserSurface
import com.webtoapp.data.model.SwipeRefreshZone
import com.webtoapp.ui.shell.TopTabPagerController
import com.webtoapp.ui.shell.installBrowserTouch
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
    private var horizontalScrollDirection = 0
    private var horizontalReply: String? = "false"
    private var delayed: ValueCallback<String>? = null
    private val pager = TopTabPagerController(1f).apply {
        widthPx = 800
        pageCount = 3
        pagingEnabled = true
    }
    private var time = 0L
    private val browser by lazy {
        object : WebView(context) {
            override fun evaluateJavascript(script: String, resultCallback: ValueCallback<String>?) {
                if ("function horizontalTarget" in script) {
                    val answer = horizontalReply
                    if (answer == null) delayed = resultCallback else resultCallback?.onReceiveValue(answer)
                } else replies.add(requireNotNull(resultCallback))
            }

            override fun canScrollVertically(direction: Int) = nativeScrolled && direction < 0

            override fun canScrollHorizontally(direction: Int) = direction == horizontalScrollDirection

            override fun onTouchEvent(event: MotionEvent) = true
        }
    }

    @Before
    fun attach() {
        FrameLayout(context).addView(layout)
        browser.installBrowserTouch(pager)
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
        pager.close()
        layout.removeAllViews()
        browser.destroy()
    }

    private fun touch(
        action: Int,
        x: Float,
        y: Float,
        tool: Int = MotionEvent.TOOL_TYPE_FINGER,
        dispatch: (MotionEvent) -> Boolean = layout::dispatchTouchEvent
    ): Boolean {
        time += 16
        val event = MotionEvent.obtain(
            1L, time, action, 1,
            arrayOf(MotionEvent.PointerProperties().apply { id = 0; toolType = tool }),
            arrayOf(MotionEvent.PointerCoords().apply { this.x = x; this.y = y }),
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0
        )
        return try {
            dispatch(event)
        } finally {
            event.recycle()
        }
    }

    private fun intercept(action: Int, y: Float, tool: Int = MotionEvent.TOOL_TYPE_FINGER) =
        touch(action, 400f, y, tool, layout::onInterceptTouchEvent)

    private fun swipeLeft(start: Float = 600f) {
        touch(MotionEvent.ACTION_DOWN, start, 300f)
        touch(MotionEvent.ACTION_MOVE, 103f, 300f)
        touch(MotionEvent.ACTION_UP, 103f, 300f)
    }

    @Test
    fun noHandlerLeavesThePageInControlAndEdgeOnlyRequiresEdgeStart() {
        browser.installBrowserTouch()
        swipeLeft()
        assertThat(pager.position).isEqualTo(1f)
        browser.installBrowserTouch(pager)
        pager.edgesOnly = true
        swipeLeft()
        assertThat(pager.position).isEqualTo(1f)
        swipeLeft(792f)
        assertThat(pager.position).isEqualTo(2f)
    }

    @Test
    fun nestedGalleryOwnsDragEvenWhenTheWholeWebViewCannotScroll() {
        horizontalReply = "true"
        swipeLeft()
        assertThat(pager.position).isEqualTo(1f)
        horizontalReply = null
        swipeLeft()
        assertThat(pager.position).isEqualTo(1f)
        horizontalReply = "false"
        touch(MotionEvent.ACTION_DOWN, 600f, 300f)
        requireNotNull(delayed).onReceiveValue("true")
        touch(MotionEvent.ACTION_MOVE, 103f, 300f)
        touch(MotionEvent.ACTION_UP, 103f, 300f)
        assertThat(pager.position).isEqualTo(2f)
    }

    @Test
    fun sitePriorityCanOverrideHorizontalWebScrolling() {
        horizontalScrollDirection = 1
        swipeLeft()
        assertThat(pager.position).isEqualTo(1f)
        pager.preferSiteSwitch = true
        swipeLeft()
        assertThat(pager.position).isEqualTo(2f)
    }

    @Test
    fun downwardDriftCannotCancelAnOngoingTabSwipeAfterRefresh() {
        layout.bindRefresh(true, SwipeRefreshZone.ANYWHERE, true) {}
        layout.bindRefresh(true, SwipeRefreshZone.ANYWHERE, false) {}
        touch(MotionEvent.ACTION_DOWN, 600f, 300f)
        replies.single().onReceiveValue("true")
        touch(MotionEvent.ACTION_MOVE, 540f, 303f)
        assertThat(pager.position).isGreaterThan(1f)
        touch(MotionEvent.ACTION_MOVE, 400f, 324f)
        touch(MotionEvent.ACTION_MOVE, 120f, 344f)
        touch(MotionEvent.ACTION_UP, 120f, 344f)
        assertThat(pager.position).isEqualTo(2f)
        assertThat(layout.isRefreshing).isFalse()
    }

    @Test
    fun firstDiagonalMoveUsesDominantAxisEvenNearFortyFiveDegrees() {
        touch(MotionEvent.ACTION_DOWN, 180f, 300f)
        replies.single().onReceiveValue("true")
        touch(MotionEvent.ACTION_MOVE, 182f, 305f)
        touch(MotionEvent.ACTION_MOVE, 202f, 320f)
        assertThat(pager.position).isLessThan(1f)
        touch(MotionEvent.ACTION_MOVE, 700f, 368f)
        touch(MotionEvent.ACTION_UP, 700f, 368f)
        assertThat(pager.position).isEqualTo(0f)
    }

    @Test
    fun delayedTopReplyCannotReclaimHorizontalDragEvenWhenItTurnsDownward() {
        touch(MotionEvent.ACTION_DOWN, 600f, 200f)
        touch(MotionEvent.ACTION_MOVE, 540f, 204f)
        replies.single().onReceiveValue("true")
        touch(MotionEvent.ACTION_MOVE, 530f, 410f)
        assertThat(pager.position).isGreaterThan(1f)
        touch(MotionEvent.ACTION_CANCEL, 530f, 410f)
        assertThat(pager.position).isEqualTo(1f)
        touch(MotionEvent.ACTION_DOWN, 400f, 250f)
        replies.last().onReceiveValue("true")
        touch(MotionEvent.ACTION_MOVE, 412f, 310f)
        touch(MotionEvent.ACTION_MOVE, 430f, 650f)
        touch(MotionEvent.ACTION_UP, 430f, 650f)
        assertThat(layout.isRefreshing).isTrue()
        assertThat(pager.position).isEqualTo(1f)
    }

    @Test
    fun pageKeepsHorizontalDragUntilReleaseEvenIfItReachesTheEdge() {
        horizontalScrollDirection = 1
        touch(MotionEvent.ACTION_DOWN, 600f, 300f)
        replies.single().onReceiveValue("true")
        touch(MotionEvent.ACTION_MOVE, 480f, 330f)
        horizontalScrollDirection = 0
        touch(MotionEvent.ACTION_MOVE, 80f, 570f)
        touch(MotionEvent.ACTION_UP, 80f, 570f)
        assertThat(pager.position).isEqualTo(1f)
        assertThat(layout.isRefreshing).isFalse()
    }

    @Test
    fun verticalScrollCannotBecomeATabSwipeWhenRefreshIsDisabled() {
        layout.bindRefresh(false, SwipeRefreshZone.ANYWHERE, false) {}
        touch(MotionEvent.ACTION_DOWN, 600f, 300f)
        touch(MotionEvent.ACTION_MOVE, 582f, 275f)
        touch(MotionEvent.ACTION_MOVE, 80f, 200f)
        touch(MotionEvent.ACTION_UP, 80f, 200f)
        assertThat(pager.position).isEqualTo(1f)
    }

    @Test
    fun secondFingerDisarmsBothGesturesUntilTheNextDown() {
        touch(MotionEvent.ACTION_DOWN, 600f, 300f)
        val second = MotionEvent.obtain(
            1L, time + 8, MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), 2,
            Array(2) { index ->
                MotionEvent.PointerProperties().apply { id = index; toolType = MotionEvent.TOOL_TYPE_FINGER }
            },
            Array(2) { index -> MotionEvent.PointerCoords().apply { x = 600f - index * 100f; y = 300f } },
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0
        )
        try {
            layout.dispatchTouchEvent(second)
            second.action = MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
            layout.dispatchTouchEvent(second)
        } finally {
            second.recycle()
        }
        replies.single().onReceiveValue("true")
        touch(MotionEvent.ACTION_MOVE, 100f, 305f)
        touch(MotionEvent.ACTION_MOVE, 80f, 580f)
        touch(MotionEvent.ACTION_UP, 80f, 580f)
        assertThat(pager.position).isEqualTo(1f)
        assertThat(layout.isRefreshing).isFalse()
        touch(MotionEvent.ACTION_DOWN, 600f, 300f)
        replies.last().onReceiveValue("true")
        touch(MotionEvent.ACTION_MOVE, 100f, 380f)
        touch(MotionEvent.ACTION_UP, 100f, 380f)
        assertThat(pager.position).isEqualTo(2f)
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
