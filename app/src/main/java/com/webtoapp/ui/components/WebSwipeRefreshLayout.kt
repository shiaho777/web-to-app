package com.webtoapp.ui.components

import androidx.compose.ui.graphics.toArgb
import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.webtoapp.core.engine.BrowserSurface
import com.webtoapp.core.webview.WebScrollTracker
import com.webtoapp.data.model.SwipeRefreshZone
import com.webtoapp.ui.shared.BrowserDrag
import com.webtoapp.ui.shared.browserDrag
import kotlin.math.roundToInt

class WebSwipeRefreshLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : SwipeRefreshLayout(context, attrs) {

    private var tones: androidx.compose.material3.ColorScheme? = null

    internal fun applyTheme(colors: androidx.compose.material3.ColorScheme) {
        if (tones === colors) return
        tones = colors
        setProgressBackgroundColorSchemeColor(colors.surfaceContainerLowest.toArgb())
        setColorSchemeColors(colors.primary.toArgb())
    }

    private var gestureZone: SwipeRefreshZone = SwipeRefreshZone.TOP_EDGE

    var topExclusionDp: Float = 12f
    var edgeBandDp: Float = 48f
    var indicatorTravelDp: Float = 96f
    var triggerDistanceDp: Float = 64f

    private class Pull(val x: Float, val y: Float, var ready: Boolean) {
        var downward = false
    }

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var pull: Pull? = null
    private var lastAppliedStart = Int.MIN_VALUE
    private var lastAppliedEnd = Int.MIN_VALUE

    private val density: Float
        get() = resources.displayMetrics.density

    private val topExclusionPx: Float
        get() = topExclusionDp * density

    private val edgeBandPx: Float
        get() = edgeBandDp * density

    private val indicatorTravelPx: Float
        get() = indicatorTravelDp * density

    private val triggerDistancePx: Float
        get() = triggerDistanceDp * density

    init {
        setDistanceToTriggerSync(triggerDistancePx.roundToInt())
    }

    private fun topExclusionLowerBoundPx(): Float {
        val rootInsets = ViewCompat.getRootWindowInsets(this)
        val visibleTop = rootInsets?.getInsets(WindowInsetsCompat.Type.systemBars())?.top ?: 0
        val location = IntArray(2)
        getLocationOnScreen(location)
        val overlapTopInset = if (visibleTop > 0) {
            (visibleTop - location[1]).coerceAtLeast(0)
        } else {
            0
        }
        return overlapTopInset + topExclusionPx
    }

    private fun refreshIndicatorOffsetIfNeeded() {
        if (isRefreshing) return
        val lowerBound = topExclusionLowerBoundPx()
        val start = lowerBound.roundToInt()
        val end = (lowerBound + indicatorTravelPx).roundToInt()
        if (start == lastAppliedStart && end == lastAppliedEnd) return
        lastAppliedStart = start
        lastAppliedEnd = end
        setProgressViewOffset(false, start, end)
    }

    internal fun bindRefresh(
        enabled: Boolean,
        zone: SwipeRefreshZone,
        refreshing: Boolean,
        onRefresh: () -> Unit
    ) {
        if (!enabled || gestureZone != zone) pull = null
        gestureZone = zone
        if (isEnabled != enabled) isEnabled = enabled
        if (isRefreshing != refreshing) isRefreshing = refreshing
        setOnRefreshListener {
            val surface = tag as? BrowserSurface ?: return@setOnRefreshListener
            onRefresh()
            surface.reload()
        }
    }

    private fun beginPull(ev: MotionEvent) {
        pull = null
        if (!isEnabled || isRefreshing || ev.getToolType(0) != MotionEvent.TOOL_TYPE_FINGER) return
        val start = topExclusionLowerBoundPx()
        if (ev.y < start || (gestureZone == SwipeRefreshZone.TOP_EDGE && ev.y > start + edgeBandPx)) return
        val surface = tag as? BrowserSurface ?: return
        if (surface.view.canScrollVertically(-1)) return
        refreshIndicatorOffsetIfNeeded()
        val webView = surface.webView
        val gesture = Pull(ev.rawX, ev.rawY, ready = webView == null || !webView.settings.javaScriptEnabled)
        pull = gesture
        if (webView != null && !gesture.ready) {
            WebScrollTracker.checkTop(webView, ev.x, ev.y) { atTop ->
                if (pull === gesture && tag === surface) gesture.ready = atTop
            }
        }
    }

    private fun canPull(ev: MotionEvent): Boolean {
        val gesture = pull ?: return false
        if (!gesture.downward) {
            when (browserDrag(ev.rawX - gesture.x, ev.rawY - gesture.y, touchSlop)) {
                BrowserDrag.PENDING -> return false
                BrowserDrag.DOWN -> gesture.downward = true
                BrowserDrag.HORIZONTAL, BrowserDrag.UP -> {
                    pull = null
                    return false
                }
            }
        }
        if (canChildScrollUp()) {
            pull = null
            return false
        }
        return gesture.ready
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> beginPull(ev)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> pull = null
            MotionEvent.ACTION_MOVE -> if (!canPull(ev)) return false
        }
        return pull != null && super.onInterceptTouchEvent(ev)
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_MOVE && !canPull(ev)) return false
        val handled = pull?.ready == true && super.onTouchEvent(ev)
        if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) pull = null
        return handled
    }

    override fun onDetachedFromWindow() {
        pull = null
        super.onDetachedFromWindow()
    }
}
