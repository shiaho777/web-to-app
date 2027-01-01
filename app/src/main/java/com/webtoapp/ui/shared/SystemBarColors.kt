package com.webtoapp.ui.shared

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import com.webtoapp.data.model.DisplayCutoutMode
import androidx.activity.ComponentActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat.Side
import androidx.core.view.children
import androidx.core.view.insets.ColorProtection
import androidx.core.view.insets.ProtectionLayout

internal fun ComponentActivity.configureEdgeToEdge(background: Int? = null) {
    val lightSurface = background?.let(WindowHelper::isColorLight)
        ?: (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK != Configuration.UI_MODE_NIGHT_YES)
    WindowCompat.setDecorFitsSystemWindows(window, false)
    if (Build.VERSION.SDK_INT >= 28) {
        val mode = if (Build.VERSION.SDK_INT >= 30) {
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else {
            cutoutModeFor(DisplayCutoutMode.SHORT_EDGES, applicationInfo.targetSdkVersion)
        }
        val params = window.attributes
        if (params.layoutInDisplayCutoutMode != mode) {
            params.layoutInDisplayCutoutMode = mode
            window.attributes = params
        }
    }
    val navigation = when {
        Build.VERSION.SDK_INT < 26 && lightSurface -> 0x801B1B1B.toInt()
        background != null -> background
        Build.VERSION.SDK_INT >= 29 -> Color.TRANSPARENT
        lightSurface -> 0xE6FFFFFF.toInt()
        else -> 0x801B1B1B.toInt()
    }
    window.applySystemBarColors(background ?: Color.TRANSPARENT, navigation)
    WindowCompat.getInsetsController(window, window.decorView).apply {
        isAppearanceLightStatusBars = lightSurface
        isAppearanceLightNavigationBars = lightSurface
    }
    if (Build.VERSION.SDK_INT >= 29) {
        window.isNavigationBarContrastEnforced = background == null
    }
}

internal fun Window.applySystemBarColors(status: Int? = null, navigation: Int? = null) {
    if (Build.VERSION.SDK_INT < 35) {
        @Suppress("DEPRECATION")
        if (status != null) statusBarColor = status
        @Suppress("DEPRECATION")
        if (navigation != null) navigationBarColor = navigation
        return
    }

    val decor = decorView as ViewGroup
    val existing = decor.children.filterIsInstance<SystemBarProtections>().firstOrNull()
    if (existing == null && (status ?: Color.TRANSPARENT) == Color.TRANSPARENT &&
        (navigation ?: Color.TRANSPARENT) == Color.TRANSPARENT
    ) return

    val layout = existing ?: SystemBarProtections(context).also { decor.addView(it) }
    layout.updateColors(status, navigation)
}

private class SystemBarProtections(context: Context) : ProtectionLayout(context) {
    private val statusBar = ColorProtection(Side.TOP, Color.TRANSPARENT)
    private val navigationBars = listOf(Side.LEFT, Side.RIGHT, Side.BOTTOM).map {
        ColorProtection(it, Color.TRANSPARENT)
    }

    init {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        setProtections(navigationBars + statusBar)
    }

    fun updateColors(status: Int?, navigation: Int?) {
        if (status != null) statusBar.color = status
        if (navigation != null) navigationBars.forEach { it.color = navigation }
    }
}
