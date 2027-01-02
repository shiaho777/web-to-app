package com.webtoapp.ui.webview

import android.app.Activity
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.webtoapp.data.model.ScreenAwakeMode
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.data.model.awakeMode
import com.webtoapp.ui.shared.projectOrientation
import com.webtoapp.util.TvUtils
import kotlinx.coroutines.delay

internal fun WebApp.canReusePreview(next: WebApp): Boolean {
    if (this == next) return true
    val web = next.webViewConfig
    if (web.browserLaunch.external && web.orientationMode != webViewConfig.orientationMode) return false
    return copy(
        updatedAt = next.updatedAt,
        homeSortIndex = next.homeSortIndex,
        categoryId = next.categoryId,
        entryId = next.entryId,
        entrySigner = next.entrySigner,
        isActivated = next.isActivated,
        webViewConfig = webViewConfig.copy(
            orientationMode = web.orientationMode,
            landscapeMode = web.landscapeMode,
            fullscreenVideoOrientation = web.fullscreenVideoOrientation,
            keepScreenOn = web.keepScreenOn,
            screenAwakeMode = web.screenAwakeMode,
            screenAwakeTimeoutMinutes = web.screenAwakeTimeoutMinutes,
            screenBrightness = web.screenBrightness,
            swipeRefreshEnabled = web.swipeRefreshEnabled,
            swipeRefreshZone = web.swipeRefreshZone
        )
    ) == next
}

@Composable
internal fun PreviewWindowSettings(
    activity: Activity,
    config: WebViewConfig,
    landscapeSplash: Boolean = false,
    legacyLandscape: Boolean = config.landscapeMode,
    mediaKeepAwake: Boolean = false
) {
    LaunchedEffect(activity, config.orientationMode, legacyLandscape, landscapeSplash) {
        val orientation = projectOrientation(
            config.orientationMode, legacyLandscape, TvUtils.isTv(activity), landscapeSplash
        )
        if (activity is WebViewActivity) activity.applyProjectOrientation(orientation)
        else activity.requestedOrientation = orientation
    }
    LaunchedEffect(activity, config.fullscreenVideoOrientation) {
        (activity as? WebViewActivity)?.fullscreenVideoOrientation = config.fullscreenVideoOrientation
    }
    val awake = if (mediaKeepAwake && config.awakeMode == ScreenAwakeMode.OFF) ScreenAwakeMode.ALWAYS else config.awakeMode
    LaunchedEffect(activity, awake, config.screenAwakeTimeoutMinutes) {
        val flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        when (awake) {
            ScreenAwakeMode.OFF -> activity.window.clearFlags(flag)
            ScreenAwakeMode.ALWAYS -> activity.window.addFlags(flag)
            ScreenAwakeMode.TIMED -> {
                activity.window.addFlags(flag)
                delay((config.screenAwakeTimeoutMinutes.takeIf { it > 0 } ?: 30) * 60_000L)
                activity.window.clearFlags(flag)
            }
        }
    }
    LaunchedEffect(activity, config.screenBrightness) {
        activity.window.attributes = activity.window.attributes.apply {
            screenBrightness = if (config.screenBrightness in 0..100) config.screenBrightness / 100f
            else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        }
    }
}
