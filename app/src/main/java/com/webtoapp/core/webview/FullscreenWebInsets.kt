package com.webtoapp.core.webview

import android.graphics.Insets
import android.os.Build
import android.view.View
import android.view.WindowInsets
import com.webtoapp.R
import com.webtoapp.data.model.DisplayCutoutMode

internal fun View.setFullscreenWebInsets(hideStatusBar: Boolean, mode: DisplayCutoutMode) {
    if (Build.VERSION.SDK_INT < 28) return
    val extend = hideStatusBar && mode == DisplayCutoutMode.SHORT_EDGES
    if ((getTag(R.id.wta_extend_web_top) == true) == extend) return
    setTag(R.id.wta_extend_web_top, extend)
    requestApplyInsets()
}

@Suppress("DEPRECATION")
internal fun View.webContentInsets(insets: WindowInsets): WindowInsets {
    if (Build.VERSION.SDK_INT < 28 || rootView.getTag(R.id.wta_extend_web_top) != true) return insets
    val cutout = insets.displayCutout
    val top = cutout?.safeInsetTop ?: 0
    if (Build.VERSION.SDK_INT >= 30) {
        val type = WindowInsets.Type.displayCutout()
        val visible = insets.getInsets(type)
        val stable = insets.getInsetsIgnoringVisibility(type)
        if (top == 0 && visible.top == 0 && stable.top == 0) return insets
        return WindowInsets.Builder(insets)
            .setDisplayCutout(if (top > 0) insets.inset(0, top, 0, 0).displayCutout else cutout)
            .setInsets(type, Insets.of(visible.left, 0, visible.right, visible.bottom))
            .setInsetsIgnoringVisibility(type, Insets.of(stable.left, 0, stable.right, stable.bottom))
            .build()
    }
    if (cutout == null || top == 0) return insets
    if (Build.VERSION.SDK_INT == 29) return WindowInsets.Builder(insets)
        .setDisplayCutout(insets.inset(0, top, 0, 0).displayCutout).build()
    return if (cutout.safeInsetLeft == 0 && cutout.safeInsetRight == 0 && cutout.safeInsetBottom == 0) {
        insets.consumeDisplayCutout()
    } else insets
}
