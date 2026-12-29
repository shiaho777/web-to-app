package com.webtoapp.ui.shared

import android.app.Activity
import android.view.View
import android.view.ViewTreeObserver
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.platform.LocalLayoutDirection
import com.webtoapp.data.model.WebViewConfig
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.webtoapp.data.model.KeyboardAdjustMode
import kotlin.math.max

object ScreenEdgePadding {
    fun effectiveBottomPx(configuredPx: Int, imeOcclusionPx: Int): Int {
        if (configuredPx <= 0) return 0
        return (configuredPx - imeOcclusionPx.coerceAtLeast(0)).coerceAtLeast(0)
    }

    fun imeOcclusionPx(
        imeInsetBottomPx: Int,
        belowDecorPx: Int,
        navigationBarPx: Int,
        classicResize: Boolean
    ): Int {
        val ime = imeInsetBottomPx.coerceAtLeast(0)
        if (!classicResize) return ime
        val fromDecor = (belowDecorPx.coerceAtLeast(0) - navigationBarPx.coerceAtLeast(0)).coerceAtLeast(0)
        return max(ime, fromDecor)
    }

    fun readImeOcclusionPx(view: View, classicResize: Boolean): Int {
        val rootInsets = ViewCompat.getRootWindowInsets(view)
        val ime = rootInsets?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0
        val nav = rootInsets?.getInsets(WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0
        val decor = view.rootView
        val loc = IntArray(2)
        decor.getLocationOnScreen(loc)
        val belowDecor = view.resources.displayMetrics.heightPixels - (loc[1] + decor.height)
        return imeOcclusionPx(ime, belowDecor, nav, classicResize)
    }

    fun viewBelongsTo(view: View, ancestor: View): Boolean {
        var current: View? = view
        while (current != null) {
            if (current === ancestor) return true
            current = current.parent as? View
        }
        return false
    }
}

@Composable
internal fun webViewScaffoldInsets(
    hideToolbar: Boolean,
    keyboardAdjustMode: KeyboardAdjustMode?
): WindowInsets {
    if (hideToolbar) return WindowInsets(0)
    val systemInsets = ScaffoldDefaults.contentWindowInsets
    return if (keyboardAdjustMode == KeyboardAdjustMode.RESIZE &&
        !WindowHelper.isClassicKeyboardResize(keyboardAdjustMode)
    ) {
        systemInsets.exclude(WindowInsets.ime.only(WindowInsetsSides.Bottom))
    } else {
        systemInsets
    }
}

@Composable
internal fun browserContentPadding(
    scaffold: PaddingValues,
    web: WebViewConfig?,
    fullscreen: Boolean,
    toolbar: Boolean,
    statusBar: Dp,
    overlay: Boolean
): PaddingValues {
    if (!fullscreen || web == null) return scaffold
    val direction = LocalLayoutDirection.current
    val base = if (toolbar) scaffold else PaddingValues(
        top = if (web.showStatusBarInFullscreen && !overlay) statusBar else 0.dp
    )
    val bottom = effectiveBottomContentPadding(web.fullscreenPadBottom.coerceIn(0, 48).dp, web.keyboardAdjustMode)
    return PaddingValues(
        start = base.calculateStartPadding(direction) + web.fullscreenPadStart.coerceIn(0, 48).dp,
        top = base.calculateTopPadding() + web.fullscreenPadTop.coerceIn(0, 48).dp,
        end = base.calculateEndPadding(direction) + web.fullscreenPadEnd.coerceIn(0, 48).dp,
        bottom = base.calculateBottomPadding() + bottom
    )
}

@Composable
fun effectiveBottomContentPadding(configured: Dp, keyboardAdjustMode: KeyboardAdjustMode?): Dp {
    if (configured <= 0.dp) return 0.dp
    if (keyboardAdjustMode != KeyboardAdjustMode.RESIZE) return configured
    val occlusionPx = rememberImeScreenOcclusionPx()
    val density = LocalDensity.current
    val configuredPx = with(density) { configured.roundToPx() }
    return with(density) { ScreenEdgePadding.effectiveBottomPx(configuredPx, occlusionPx).toDp() }
}

@Composable
private fun rememberImeScreenOcclusionPx(): Int {
    val view = LocalView.current
    val context = LocalContext.current
    val classic = (context as? Activity)?.let { WindowHelper.isClassicSystemBarsWindow(it) } ?: false
    var occlusion by remember { mutableIntStateOf(0) }
    DisposableEffect(view, classic) {
        fun publish(source: View?, px: Int?) {
            val next = if (source != null && px != null && ScreenEdgePadding.viewBelongsTo(view, source)) {
                px
            } else {
                ScreenEdgePadding.readImeOcclusionPx(view, classic)
            }
            if (next != occlusion) occlusion = next
        }
        val removeListener = WindowHelper.addImeOcclusionListener { contentView, px ->
            publish(contentView, px)
        }
        val layoutListener = ViewTreeObserver.OnGlobalLayoutListener { publish(null, null) }
        val observer = view.viewTreeObserver
        observer.addOnGlobalLayoutListener(layoutListener)
        publish(null, null)
        onDispose {
            removeListener()
            if (observer.isAlive) observer.removeOnGlobalLayoutListener(layoutListener)
            else view.viewTreeObserver.removeOnGlobalLayoutListener(layoutListener)
        }
    }
    return occlusion
}
