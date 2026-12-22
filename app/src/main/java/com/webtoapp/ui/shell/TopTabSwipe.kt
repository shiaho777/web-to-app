package com.webtoapp.ui.shell

import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.webkit.WebView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.webtoapp.core.webview.WebScrollTracker
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import com.webtoapp.ui.shared.BrowserDrag
import com.webtoapp.ui.shared.browserDrag
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job

internal fun siteDragEdge(x: Float, width: Int, density: Float, leftInset: Int, rightInset: Int): Int {
    val band = 28f * density
    return when {
        x <= leftInset + band -> 1
        width - x <= rightInset + band -> -1
        else -> 0
    }
}

internal enum class TopTabMove { IGNORE, CLAIM, DRAG }

internal object SiteTabSwipe {
    val handler = androidx.compose.runtime.staticCompositionLocalOf<TopTabSwipeHandler?> { null }
}

internal interface TopTabSwipeHandler {
    fun onDown(event: MotionEvent, view: View)
    fun onMove(event: MotionEvent, touchSlop: Int, view: View): TopTabMove
    fun onUp(event: MotionEvent): Boolean
    fun onCancel()
}

internal class TopTabPagerController(firstPosition: Float) : TopTabSwipeHandler {
    var position by mutableFloatStateOf(firstPosition)
    var pageCount: Int = 1
    var widthPx: Int = 0
    var layoutSign: Float = 1f
    var pagingEnabled: Boolean = false
    var loop = false
    var edgesOnly = false
    var preferSiteSwitch = false
    private var pageOwnsDrag: Boolean? = false
    var settledPage: Int = firstPosition.roundToInt()
    var holding: Boolean = false
    var epoch: Int = 0
    var pendingTarget: Int? = null
    var gestureStartPage: Int = settledPage
    var settleJob: Job? = null
    var onCommit: (Int) -> Unit = {}
    var requestSettle: (target: Int, velocityPages: Float, fromDrag: Boolean) -> Unit =
        { target, _, _ ->
            position = target.toFloat()
            pendingTarget = null
            onCommit(target)
        }

    private var tracker: VelocityTracker? = VelocityTracker.obtain()
    private var tracking = false
    private var claimed = false
    private var decidedScroll = false
    private var originRawX = 0f
    private var originRawY = 0f
    private var positionAtDown = firstPosition

    fun close() {
        settleJob?.cancel()
        settleJob = null
        tracker?.recycle()
        tracker = null
    }

    fun nextTicket(): Int {
        epoch += 1
        return epoch
    }

    fun realPage(page: Int): Int = sitePageIndex(page, pageCount, loop)

    fun step(delta: Int) {
        val next = settledPage + delta
        if (next !in 0 until pageCount && !loop) return
        if (pagingEnabled) requestSettle(next, 0f, false) else jumpTo(realPage(next))
    }

    fun isPageVisible(index: Int): Boolean {
        if (!pagingEnabled) return index == settledPage
        val max = (pageCount - 1).coerceAtLeast(0)
        return index == settledPage || index in visiblePages(position, max, loop)
    }

    fun jumpTo(index: Int) {
        val max = (pageCount - 1).coerceAtLeast(0)
        val target = index.coerceIn(0, max)
        val anchor = position.roundToInt().coerceIn(0, max)
        if (pagingEnabled && abs(target - position) <= 1.01f && abs(target - anchor) <= 1) {
            requestSettle(target, 0f, false)
        } else {
            holding = false
            epoch += 1
            settleJob?.cancel()
            position = target.toFloat()
            pendingTarget = null
            onCommit(target)
        }
    }

    override fun onDown(event: MotionEvent, view: View) {
        if (tracker == null) return
        settleJob?.cancel()
        epoch += 1
        holding = true
        tracking = true
        claimed = false
        decidedScroll = false
        val outsideEdge = if (edgesOnly) {
            val insets = ViewCompat.getRootWindowInsets(view)?.getInsets(WindowInsetsCompat.Type.systemGestures())
            siteDragEdge(event.x, view.width, view.resources.displayMetrics.density, insets?.left ?: 0, insets?.right ?: 0) == 0
        } else false
        pageOwnsDrag = outsideEdge
        if (!outsideEdge && !preferSiteSwitch && view is WebView && view.settings.javaScriptEnabled) {
            val gesture = epoch
            pageOwnsDrag = null
            WebScrollTracker.checkHorizontalTarget(view, event.x, event.y) { owned ->
                if (tracking && gesture == epoch && !claimed) pageOwnsDrag = owned
            }
        }
        originRawX = event.rawX
        originRawY = event.rawY
        positionAtDown = position
        gestureStartPage = realPage(position.roundToInt())
        tracker?.clear()
        track(event)
    }

    override fun onMove(event: MotionEvent, touchSlop: Int, view: View): TopTabMove {
        if (!tracking || tracker == null) return TopTabMove.IGNORE
        track(event)
        if (decidedScroll) return TopTabMove.IGNORE
        val totalDx = event.rawX - originRawX
        val totalDy = event.rawY - originRawY
        if (!claimed) {
            val direction = browserDrag(totalDx, totalDy, touchSlop)
            if (direction == BrowserDrag.PENDING) return TopTabMove.IGNORE
            if (!pagingEnabled || widthPx <= 0 || pageCount < 2 ||
                direction != BrowserDrag.HORIZONTAL ||
                pageOwnsDrag != false ||
                (!preferSiteSwitch && view.canScrollHorizontally(if (totalDx < 0f) 1 else -1))
            ) {
                decidedScroll = true
                return TopTabMove.IGNORE
            }
            claimed = true
            applyFinger(totalDx)
            return TopTabMove.CLAIM
        }
        applyFinger(totalDx)
        return TopTabMove.DRAG
    }

    override fun onUp(event: MotionEvent): Boolean {
        if (!tracking) return false
        tracking = false
        holding = false
        track(event)
        val wasClaimed = claimed
        claimed = false
        if (!wasClaimed) {
            pendingTarget?.let { requestSettle(it, 0f, false) }
            return false
        }
        val velocityX = velocityX()
        val max = (pageCount - 1).coerceAtLeast(0)
        val extra = if (loop) 1 else 0
        val target = TopTabPager.targetPage(
            startPage = gestureStartPage + extra,
            position = position + extra,
            velocityXPx = velocityX,
            widthPx = widthPx.toFloat(),
            maxPage = max + extra * 2,
            layoutSign = layoutSign
        )
        val velocityPages = if (widthPx > 0) -velocityX / widthPx * layoutSign else 0f
        requestSettle(target - extra, velocityPages, true)
        return true
    }

    override fun onCancel() {
        if (!tracking) return
        tracking = false
        holding = false
        val wasClaimed = claimed
        claimed = false
        if (wasClaimed) {
            requestSettle(gestureStartPage, 0f, true)
        } else {
            pendingTarget?.let { requestSettle(it, 0f, false) }
        }
    }

    private fun applyFinger(totalDx: Float) {
        val fingerPages = -totalDx / widthPx.toFloat() * layoutSign
        position = if (loop) TopTabPager.follow(positionAtDown + 1, fingerPages, pageCount + 1).coerceIn(0f, pageCount + 1f) - 1
            else TopTabPager.follow(positionAtDown, fingerPages, pageCount - 1)
    }

    private fun track(event: MotionEvent) {
        val pool = tracker ?: return
        val copy = MotionEvent.obtain(event)
        copy.setLocation(event.rawX, event.rawY)
        pool.addMovement(copy)
        copy.recycle()
    }

    private fun velocityX(): Float {
        val pool = tracker ?: return 0f
        pool.computeCurrentVelocity(1000)
        return pool.xVelocity
    }
}

internal fun sitePageIndex(page: Int, count: Int, loop: Boolean): Int = when {
    count <= 1 -> 0
    loop -> page.mod(count)
    else -> page.coerceIn(0, count - 1)
}

internal fun visiblePages(position: Float, max: Int, loop: Boolean): Set<Int> = when {
    loop && (position < 0f || position > max) -> setOf(0, max)
    else -> TopTabPager.visibleRange(position, max).toSet()
}

internal fun pageSlot(index: Int, position: Float, max: Int, loop: Boolean): Int = when {
    loop && position < 0f && index == max -> -1
    loop && position > max && index == 0 -> max + 1
    else -> index
}
