package com.webtoapp.ui.shared

import android.app.Activity
import android.graphics.Color
import android.os.Build
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowInsetsControllerCompat

object PageEdgeChrome {
    const val LIGHT = "#FFFBFE"
    const val DARK = "#1C1B1F"

    fun topBandHex(mode: String, sampleTop: String?, custom: String?, isDark: Boolean): String? = when (mode) {
        "TRANSPARENT", "PAGE_TOP" -> sampleTop?.takeIf { it.isNotBlank() }
        "CUSTOM" -> custom?.takeIf { it.isNotBlank() } ?: themeHex(isDark)
        "THEME" -> themeHex(isDark)
        else -> null
    }

    fun bottomBandHex(
        mode: String,
        sampleBottom: String?,
        custom: String?,
        isDark: Boolean
    ): String? = when (mode) {
        "TRANSPARENT", "PAGE_TOP" -> sampleBottom?.takeIf { it.isNotBlank() } ?: themeHex(isDark)
        "CUSTOM" -> custom?.takeIf { it.isNotBlank() } ?: themeHex(isDark)
        "THEME" -> themeHex(isDark)
        else -> null
    }

    fun navigationBarHex(
        mode: String,
        sampleBottom: String?,
        custom: String?,
        isDark: Boolean
    ): String? = when (mode) {
        "TRANSPARENT" -> null
        else -> bottomBandHex(mode, sampleBottom, custom, isDark) ?: themeHex(isDark)
    }

    fun themeHex(isDark: Boolean): String = if (isDark) DARK else LIGHT

    internal fun needsBottomSample(mode: String?, navigationVisible: Boolean, bottomPadding: Int): Boolean =
        (navigationVisible || bottomPadding > 0) && (mode == "PAGE_TOP" || mode == "TRANSPARENT")

    internal fun preferDarkIcons(background: Int): Boolean =
        ColorUtils.calculateContrast(Color.BLACK, background) >= ColorUtils.calculateContrast(Color.WHITE, background)

    fun applyNavigationBar(
        activity: Activity,
        mode: String,
        sampleBottom: String?,
        custom: String?,
        darkIcons: Boolean?,
        isDark: Boolean
    ) {
        val effectiveMode = if (
            mode == "TRANSPARENT" && WindowHelper.isClassicSystemBarsWindow(activity)
        ) {
            "THEME"
        } else {
            mode
        }
        val hex = navigationBarHex(effectiveMode, sampleBottom, custom, isDark)
        val backdrop = hex ?: sampleBottom
        val visible = backdrop?.let { runCatching { Color.parseColor(it) }.getOrNull() }
            ?: Color.parseColor(themeHex(isDark))
        val color = if (hex == null) Color.TRANSPARENT else visible
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            activity.window.isNavigationBarContrastEnforced =
                Build.VERSION.SDK_INT < 35 && effectiveMode != "TRANSPARENT" && effectiveMode != "PAGE_TOP"
        }
        activity.window.applySystemBarColors(navigation = color)
        val controller = WindowInsetsControllerCompat(activity.window, activity.window.decorView)
        controller.isAppearanceLightNavigationBars = darkIcons ?: when {
            Color.alpha(visible) != 255 -> !isDark
            effectiveMode == "TRANSPARENT" || effectiveMode == "PAGE_TOP" -> preferDarkIcons(visible)
            else -> WindowHelper.isColorLight(visible)
        }
    }
}
