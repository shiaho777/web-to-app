package com.webtoapp.ui.shared

import android.app.Activity
import android.graphics.Color
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowInsetsControllerCompat
import com.webtoapp.core.webview.PageEdgeColors
import kotlinx.coroutines.delay

data class StatusBarAppearance(
    val bandColor: Int?,
    val topMarginColor: Int,
    val navigation: NavigationBarAppearance,
    val imageAlpha: Float,
    val darkIcons: Boolean,
    val windowColor: Int
) {
    internal fun applyTo(activity: Activity) {
        val window = activity.window
        if (Build.VERSION.SDK_INT in 29..34) {
            window.isStatusBarContrastEnforced = false
        }
        window.applySystemBarColors(status = windowColor)
        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = darkIcons
    }
}

@Composable
internal fun PageEdgeColors.stableTopForeground(): String? = stableHeaderForeground(top, topForeground)

@Composable
internal fun <T> stableHeaderForeground(top: String?, topForeground: T): T {
    var settled by remember(top) { mutableStateOf(topForeground) }
    LaunchedEffect(top, topForeground) {
        if (settled != topForeground) {
            delay(120L)
            settled = topForeground
        }
    }
    return settled
}

internal fun resolveStatusBarAppearance(
    mode: String,
    customColor: String?,
    backgroundType: String,
    imageSamples: IntArray?,
    backgroundAlpha: Float,
    darkIcons: Boolean?,
    pageTop: String?,
    topTabs: TabBarAppearance?,
    themeColor: Int,
    pageBehindBar: Boolean,
    browserToolbarVisible: Boolean,
    classicWindow: Boolean,
    pageForeground: String? = null,
    pageBottom: String? = null,
    bottomTabs: TabBarAppearance? = null,
    navigationBehindContent: Boolean = true
): StatusBarAppearance {
    val image = backgroundType == "IMAGE" && !classicWindow
    val alpha = backgroundAlpha.coerceIn(0f, 1f)
    val sampledColor = PageEdgeChrome.parse(pageTop)
    val transparent = mode == "TRANSPARENT"
    val tabColor = PageEdgeChrome.parse(topTabs?.background).takeUnless { browserToolbarVisible }
    val contentColor = when {
        browserToolbarVisible -> themeColor
        tabColor != null -> tabColor
        else -> sampledColor ?: themeColor
    }
    val configuredColor = PageEdgeChrome.parse(customColor)
    val color = when {
        image -> if (pageBehindBar) contentColor else themeColor
        transparent -> if (classicWindow) themeColor else contentColor
        mode == "PAGE_TOP" -> sampledColor ?: configuredColor ?: themeColor
        mode == "CUSTOM" -> configuredColor ?: themeColor
        else -> themeColor
    }
    val surface = PageEdgeChrome.composite(color, if (transparent || image) 1f else alpha, themeColor)
    val visible = if (image && imageSamples != null && alpha > 0f) {
        imageBackdrop(imageSamples, alpha, surface)
    } else surface
    val drawBand = !classicWindow && !image && (!transparent || !pageBehindBar)
    val headerDark = when {
        browserToolbarVisible || (transparent && classicWindow) -> null
        image && visible != surface -> null
        !image && mode != "PAGE_TOP" && !transparent && (mode != "CUSTOM" || configuredColor == null) -> null
        tabColor != null -> topTabs?.darkContent.takeIf { visible == tabColor }
        visible == sampledColor -> readableHeaderIsDark(visible, pageForeground)
        else -> null
    }
    return StatusBarAppearance(
        bandColor = visible.takeIf { drawBand },
        topMarginColor = surface,
        navigation = PageEdgeChrome.resolveNavigationBar(
            mode, pageBottom, customColor, darkIcons, themeColor, classicWindow,
            bottomTabs, if (image) 1f else alpha, navigationBehindContent
        ),
        imageAlpha = alpha,
        darkIcons = darkIcons ?: headerDark ?: PageEdgeChrome.preferDarkIcons(visible),
        windowColor = if (classicWindow) visible else Color.TRANSPARENT
    )
}

internal fun imageBackdrop(samples: IntArray, alpha: Float, background: Int): Int {
    if (samples.isEmpty()) return background
    var red = 0
    var green = 0
    var blue = 0
    for (sample in samples) {
        val pixel = PageEdgeChrome.composite(sample, alpha, background)
        red += Color.red(pixel)
        green += Color.green(pixel)
        blue += Color.blue(pixel)
    }
    return Color.rgb(red / samples.size, green / samples.size, blue / samples.size)
}

private const val MIN_HEADER_CONTRAST = 3.0

internal fun readableHeaderIsDark(background: Int, pageForeground: String?): Boolean? {
    val foreground = PageEdgeChrome.parse(pageForeground)
    if (foreground != null && Color.alpha(foreground) == 255 &&
        ColorUtils.calculateContrast(foreground, background) >= MIN_HEADER_CONTRAST
    ) {
        return ColorUtils.calculateLuminance(foreground) < ColorUtils.calculateLuminance(background)
    }
    return null
}
