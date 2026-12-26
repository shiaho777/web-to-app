package com.webtoapp.ui.shared

import android.app.Activity
import android.graphics.Color
import android.os.Build
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowInsetsControllerCompat
import kotlin.math.roundToInt

data class NavigationBarAppearance(
    val visibleColor: Int,
    val windowColor: Int,
    val darkIcons: Boolean,
    val enforceContrast: Boolean
) {
    internal fun applyTo(activity: Activity) {
        val window = activity.window
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = Build.VERSION.SDK_INT < 35 && enforceContrast
        }
        window.applySystemBarColors(navigation = windowColor)
        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightNavigationBars = darkIcons
    }
}

object PageEdgeChrome {
    const val LIGHT = "#FFFBFE"
    const val DARK = "#1C1B1F"
    private const val MIN_WHITE_CONTRAST = 4.0
    private const val MIN_SATURATION = 0.5f

    fun themeHex(isDark: Boolean): String = if (isDark) DARK else LIGHT

    internal fun parse(hex: String?): Int? =
        hex?.takeIf { it.isNotBlank() }?.let { runCatching { Color.parseColor(it) }.getOrNull() }

    internal fun composite(color: Int, alpha: Float, backdrop: Int): Int =
        ColorUtils.compositeColors(
            ColorUtils.setAlphaComponent(color, (alpha.coerceIn(0f, 1f) * Color.alpha(color)).roundToInt()),
            backdrop
        )

    internal fun usesPageEdges(mode: String, backgroundType: String): Boolean =
        backgroundType == "IMAGE" || mode == "PAGE_TOP" || mode == "TRANSPARENT" || mode == "CUSTOM"

    internal fun needsBottomSample(mode: String?, navigationVisible: Boolean, bottomPadding: Int): Boolean =
        (navigationVisible || bottomPadding > 0) && (mode == "PAGE_TOP" || mode == "TRANSPARENT")

    internal fun preferDarkIcons(background: Int): Boolean =
        ColorUtils.calculateContrast(Color.BLACK, background) >= ColorUtils.calculateContrast(Color.WHITE, background) &&
            !prefersLightAccent(background)

    internal fun prefersLightAccent(background: Int): Boolean {
        val white = ColorUtils.calculateContrast(Color.WHITE, background)
        if (white < MIN_WHITE_CONTRAST || white >= ColorUtils.calculateContrast(Color.BLACK, background)) return false
        if (WindowHelper.isColorLight(background)) return false
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(background, hsl)
        return hsl[1] >= MIN_SATURATION
    }

    internal fun resolveNavigationBar(
        mode: String,
        sampleBottom: String?,
        custom: String?,
        darkIcons: Boolean?,
        themeColor: Int,
        classicWindow: Boolean,
        bottomTabs: TabBarAppearance? = null,
        alpha: Float = 1f,
        contentBehindBar: Boolean = true
    ): NavigationBarAppearance {
        val transparent = mode == "TRANSPARENT" && !classicWindow
        val followsContent = mode == "PAGE_TOP" || (transparent && contentBehindBar)
        val tabColor = parse(bottomTabs?.background)
        val color = when {
            followsContent -> tabColor ?: parse(sampleBottom) ?: themeColor
            mode == "CUSTOM" -> parse(custom) ?: themeColor
            else -> themeColor
        }
        val visible = composite(color, if (transparent) 1f else alpha, themeColor)
        val tabDark = bottomTabs?.darkContent?.takeIf { visible == tabColor && (followsContent || mode == "CUSTOM") }
        return NavigationBarAppearance(
            visibleColor = visible,
            windowColor = if (transparent) Color.TRANSPARENT else visible,
            darkIcons = darkIcons ?: tabDark ?: preferDarkIcons(visible),
            enforceContrast = !transparent && mode != "PAGE_TOP"
        )
    }
}
