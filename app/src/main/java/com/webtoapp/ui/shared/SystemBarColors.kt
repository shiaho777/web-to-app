package com.webtoapp.ui.shared

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat.Side
import androidx.core.view.children
import androidx.core.view.insets.ColorProtection
import androidx.core.view.insets.ProtectionLayout

internal fun ComponentActivity.configureEdgeToEdge(background: Int? = null) {
    val lightSurface = background?.let(WindowHelper::isColorLight)
        ?: (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK != Configuration.UI_MODE_NIGHT_YES)
    if (Build.VERSION.SDK_INT < 35) {
        if (background == null) {
            enableEdgeToEdge()
        } else {
            val style = if (lightSurface) SystemBarStyle.light(background, background) else SystemBarStyle.dark(background)
            enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        }
    } else {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.applySystemBarColors(status = background ?: Color.TRANSPARENT, navigation = background ?: Color.TRANSPARENT)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = lightSurface
            isAppearanceLightNavigationBars = lightSurface
        }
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
