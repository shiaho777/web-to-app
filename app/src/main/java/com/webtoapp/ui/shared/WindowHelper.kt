package com.webtoapp.ui.shared

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.webkit.WebChromeClient
import android.widget.FrameLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsAnimationCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.webview.SafeAreaInsetsBridge
import com.webtoapp.core.webview.setFullscreenWebInsets
import com.webtoapp.data.model.DisplayCutoutMode
import com.webtoapp.data.model.KeyboardAdjustMode
import java.util.Collections
import java.util.WeakHashMap

internal fun needsPanelImePadding(mode: KeyboardAdjustMode?): Boolean =
    mode != KeyboardAdjustMode.RESIZE

internal fun cutoutModeFor(mode: DisplayCutoutMode, targetSdk: Int): Int =
    if (Build.VERSION.SDK_INT >= 35 && targetSdk >= 35) {
        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    } else when (mode) {
        DisplayCutoutMode.SHORT_EDGES -> WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        DisplayCutoutMode.DEFAULT -> WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
        DisplayCutoutMode.NEVER -> WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_NEVER
    }

object WindowHelper {

    private val imeResizeContentViews = Collections.synchronizedSet(
        Collections.newSetFromMap(WeakHashMap<View, Boolean>())
    )
    private var imeGapColor: Int? = null

    fun setImeGapColor(hex: String?) {
        val color = hex?.let {
            runCatching { Color.parseColor(it) }.getOrNull()
        }
        imeGapColor = color
        for (view in imeResizeContentViews.toList()) {
            view.post {
                view.background = color?.let { android.graphics.drawable.ColorDrawable(it) }
            }
        }
    }

    private val imeOcclusionListeners =
        java.util.concurrent.CopyOnWriteArrayList<(View, Int) -> Unit>()
    private val lastImeOcclusionPx =
        Collections.synchronizedMap(WeakHashMap<View, Int>())

    fun addImeOcclusionListener(listener: (View, Int) -> Unit): () -> Unit {
        imeOcclusionListeners.add(listener)
        return { imeOcclusionListeners.remove(listener) }
    }

    private fun publishImeOcclusion(contentView: View, px: Int) {
        val value = px.coerceAtLeast(0)
        if (lastImeOcclusionPx[contentView] == value) return
        lastImeOcclusionPx[contentView] = value
        for (listener in imeOcclusionListeners) {
            listener(contentView, value)
        }
    }

    fun isColorLight(color: Int): Boolean {
        val red = Color.red(color)
        val green = Color.green(color)
        val blue = Color.blue(color)
        val luminance = (0.299 * red + 0.587 * green + 0.114 * blue) / 255
        return luminance > 0.5
    }

    fun applyImmersiveFullscreen(
        activity: Activity,
        enabled: Boolean,
        hideNavBar: Boolean = true,
        isDarkTheme: Boolean = false,
        showStatusBar: Boolean = false,
        statusBarColorMode: String = "THEME",
        statusBarCustomColor: String? = null,
        statusBarDarkIcons: Boolean? = null,
        statusBarBgType: String = "COLOR",
        keyboardAdjustMode: KeyboardAdjustMode? = null,
        displayCutoutMode: DisplayCutoutMode = DisplayCutoutMode.SHORT_EDGES,
        tag: String = "WindowHelper",
        statusBarAppearance: StatusBarAppearance? = null
    ) {
        try {

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val attributes = activity.window.attributes
                val targetCutoutMode = cutoutModeFor(displayCutoutMode, activity.applicationInfo.targetSdkVersion)
                if (attributes.layoutInDisplayCutoutMode != targetCutoutMode) {
                    attributes.layoutInDisplayCutoutMode = targetCutoutMode
                    activity.window.attributes = attributes
                }
            }

            val classicKeyboardResize = isClassicKeyboardResize(keyboardAdjustMode)
            val effectiveStatusBarColorMode =
                if (classicKeyboardResize && statusBarColorMode == "TRANSPARENT") "THEME" else statusBarColorMode
            val effectiveStatusBarBgType =
                if (classicKeyboardResize && statusBarBgType == "IMAGE") "COLOR" else statusBarBgType

            val window = activity.window
            val showStatus = !enabled || showStatusBar
            val showNavigation = !enabled || !hideNavBar
            window.decorView.setFullscreenWebInsets(!showStatus, displayCutoutMode)
            val themeColor = Color.parseColor(PageEdgeChrome.themeHex(isDarkTheme))
            val color = when {
                !showStatus -> if (classicKeyboardResize) themeColor else Color.TRANSPARENT
                statusBarAppearance != null -> statusBarAppearance.windowColor
                effectiveStatusBarBgType == "IMAGE" || effectiveStatusBarColorMode == "TRANSPARENT" ->
                    Color.TRANSPARENT
                effectiveStatusBarColorMode == "CUSTOM" ->
                    runCatching { Color.parseColor(statusBarCustomColor) }
                        .getOrDefault(Color.BLACK)
                else -> themeColor
            }

            if (enabled && !showStatus && classicKeyboardResize) {
                window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            }

            WindowCompat.setDecorFitsSystemWindows(window, classicKeyboardResize)
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            if (showStatus) {
                controller.show(WindowInsetsCompat.Type.statusBars())
                val darkIcons = statusBarAppearance?.darkIcons ?: statusBarDarkIcons
                    ?: if (Color.alpha(color) < 255) !isDarkTheme else PageEdgeChrome.preferDarkIcons(color)
                controller.isAppearanceLightStatusBars = darkIcons
                if (!enabled && statusBarAppearance == null) controller.isAppearanceLightNavigationBars = darkIcons
            } else {
                controller.hide(WindowInsetsCompat.Type.statusBars())
            }
            if (showNavigation) {
                controller.show(WindowInsetsCompat.Type.navigationBars())
            } else {
                controller.hide(WindowInsetsCompat.Type.navigationBars())
            }
            controller.systemBarsBehavior = if (showStatus) {
                WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
            } else {
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }

            if (Build.VERSION.SDK_INT in 29..34) window.isStatusBarContrastEnforced = false
            window.applySystemBarColors(
                status = color,
                navigation = if (classicKeyboardResize) color else Color.TRANSPARENT
            )
            if (!enabled) window.decorView.post { ViewCompat.requestApplyInsets(window.decorView) }
            applyKeyboardMode(activity, keyboardAdjustMode, tag, classicKeyboardResize)
            if (classicKeyboardResize && enabled) {
                listOf(350L, 900L, 1600L).forEach { delayMs ->
                    activity.window.decorView.postDelayed({
                        try {
                            reAssertImmersiveFlags(activity.window, hideNavBar, !showStatusBar)
                        } catch (e: Exception) {
                            AppLogger.w(tag, "re-assert immersive flags failed", e)
                        }
                    }, delayMs)
                }
            }
            activity.window.decorView.post {
                try {
                    SafeAreaInsetsBridge.publish(activity, displayCutoutMode)
                } catch (e: Exception) {
                    AppLogger.w(tag, "publish safe area insets failed", e)
                }
            }
        } catch (e: Exception) {
            AppLogger.w(tag, "applyImmersiveFullscreen failed", e)
        }
    }

    @Suppress("DEPRECATION")
    private fun reAssertImmersiveFlags(window: Window, hideNavBar: Boolean, hideStatusBar: Boolean) {
        val decorView = window.decorView
        val target = decorView.systemUiVisibility
        val required = (if (hideStatusBar) View.SYSTEM_UI_FLAG_FULLSCREEN else 0) or
            (if (hideNavBar) View.SYSTEM_UI_FLAG_HIDE_NAVIGATION else 0)
        if (required != 0 && (target and required) != required) {
            decorView.systemUiVisibility = target or required or
                View.SYSTEM_UI_FLAG_LOW_PROFILE or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        }
        if (hideStatusBar &&
            window.attributes.flags and WindowManager.LayoutParams.FLAG_FULLSCREEN == 0) {
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        }
    }

    internal fun isClassicKeyboardResize(keyboardAdjustMode: KeyboardAdjustMode?): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) return false
        return (keyboardAdjustMode ?: KeyboardAdjustMode.RESIZE) == KeyboardAdjustMode.RESIZE
    }

    private fun isClassicKeyboardResizeWindow(window: Window): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) return false
        return window.attributes.softInputMode and WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE != 0
    }

    fun isClassicSystemBarsWindow(activity: Activity): Boolean =
        isClassicKeyboardResizeWindow(activity.window)

    private fun applyKeyboardMode(
        activity: Activity,
        keyboardAdjustMode: KeyboardAdjustMode?,
        tag: String,
        decorFitsSystemWindows: Boolean
    ) {
        val contentView = activity.findViewById<View>(android.R.id.content) ?: return

        val mode = keyboardAdjustMode ?: KeyboardAdjustMode.RESIZE

        when (mode) {
            KeyboardAdjustMode.RESIZE -> {
                val useManualImeResize = !decorFitsSystemWindows &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

                if (!useManualImeResize) {
                    @Suppress("DEPRECATION")
                    activity.window.setSoftInputMode(
                        WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                            WindowManager.LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED
                    )
                    clearImePadding(contentView)
                    AppLogger.d(tag, "键盘模式: RESIZE (系统调整)")
                } else {
                    @Suppress("DEPRECATION")
                    activity.window.setSoftInputMode(
                        WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING or
                            WindowManager.LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED
                    )
                    installNativeImeResize(contentView)
                    AppLogger.d(tag, "键盘模式: RESIZE (原生 IME 高度)")
                }
            }

            KeyboardAdjustMode.NOTHING -> {

                @Suppress("DEPRECATION")
                activity.window.setSoftInputMode(
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING or
                    WindowManager.LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED
                )

                clearImePadding(contentView)

                AppLogger.d(tag, "键盘模式: NOTHING (覆盖)")
            }
        }
    }

    private fun installNativeImeResize(contentView: View) {
        var imeAnimating = false
        var settledBottom = 0
        imeResizeContentViews.add(contentView)
        imeGapColor?.let { contentView.background = android.graphics.drawable.ColorDrawable(it) }

        fun applyBottom(bottom: Int) {
            if (contentView.paddingBottom == bottom) return
                contentView.setPadding(
                    contentView.paddingLeft,
                    contentView.paddingTop,
                    contentView.paddingRight,
                    bottom
                )
        }

        ViewCompat.setWindowInsetsAnimationCallback(
            contentView,
            object : WindowInsetsAnimationCompat.Callback(
                WindowInsetsAnimationCompat.Callback.DISPATCH_MODE_CONTINUE_ON_SUBTREE
            ) {
                override fun onPrepare(animation: WindowInsetsAnimationCompat) {
                    if (animation.typeMask and WindowInsetsCompat.Type.ime() != 0) imeAnimating = true
                }

                override fun onProgress(
                    insets: WindowInsetsCompat,
                    runningAnimations: MutableList<WindowInsetsAnimationCompat>
                ): WindowInsetsCompat {
                    if (imeAnimating && runningAnimations.any {
                            it.typeMask and WindowInsetsCompat.Type.ime() != 0
                        }) {
                        applyBottom(insets.getInsets(WindowInsetsCompat.Type.ime()).bottom)
                    }
                    return insets
                }

                override fun onEnd(animation: WindowInsetsAnimationCompat) {
                    if (animation.typeMask and WindowInsetsCompat.Type.ime() == 0) return
                    imeAnimating = false
                    val rootInsets = ViewCompat.getRootWindowInsets(contentView)
                    val bottom = if (rootInsets?.isVisible(WindowInsetsCompat.Type.ime()) == true) {
                        rootInsets.getInsets(WindowInsetsCompat.Type.ime()).bottom
                    } else {
                        0
                    }
                    settledBottom = bottom
                    applyBottom(bottom)
                }
            }
        )

        ViewCompat.setOnApplyWindowInsetsListener(contentView) { _, windowInsets ->
            if (!imeAnimating) {
                val bottom = windowInsets.getInsets(WindowInsetsCompat.Type.ime()).bottom
                if (bottom != settledBottom) {
                    settledBottom = bottom
                    applyBottom(bottom)
                }
            }
            windowInsets
        }
        ViewCompat.requestApplyInsets(contentView)
    }

    private fun clearImePadding(contentView: View) {
        imeResizeContentViews.remove(contentView)
        contentView.background = null
        ViewCompat.setWindowInsetsAnimationCallback(contentView, null)
        ViewCompat.setOnApplyWindowInsetsListener(contentView, null)
        contentView.translationY = 0f
        contentView.clipBounds = null
        if (contentView.paddingBottom != 0) {
            contentView.setPadding(
                contentView.paddingLeft,
                contentView.paddingTop,
                contentView.paddingRight,
                0
            )
        }
        publishImeOcclusion(contentView, 0)
    }

    private fun findWebViewInHierarchy(view: View): android.webkit.WebView? {
        if (view is android.webkit.WebView) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val result = findWebViewInHierarchy(view.getChildAt(i))
                if (result != null) return result
            }
        }
        return null
    }

    fun showCustomView(
        activity: Activity,
        view: View
    ): Int {
        val originalOrientation = activity.requestedOrientation

        if (view.parent == null) {
            val decorView = activity.window.decorView as FrameLayout
            decorView.addView(
                view,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }
        return originalOrientation
    }

    private const val FULLSCREEN_VIDEO_DETECT_JS = """
        (function() {
          try {
            var fe = document.fullscreenElement
              || document.webkitFullscreenElement
              || document.webkitCurrentFullScreenElement;
            if (fe) {
              if (fe.tagName === 'VIDEO') return 'video';
              if (fe.querySelector && fe.querySelector('video')) return 'video';
              return 'other';
            }
            var vids = document.getElementsByTagName('video');
            for (var i = 0; i < vids.length; i++) {
              var v = vids[i];
              if (!v.paused && !v.ended && v.readyState > 2) return 'video';
            }
            return 'none';
          } catch (e) {
            return 'none';
          }
        })();
    """

    fun applyFullscreenVideoOrientation(
        activity: Activity,
        webView: android.webkit.WebView?,
        fullscreenOrientation: com.webtoapp.data.model.FullscreenVideoOrientation =
            com.webtoapp.data.model.FullscreenVideoOrientation.AUTO_SENSOR_LANDSCAPE
    ) {
        val targetOrientation = when (fullscreenOrientation) {
            com.webtoapp.data.model.FullscreenVideoOrientation.AUTO_SENSOR_LANDSCAPE ->
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            com.webtoapp.data.model.FullscreenVideoOrientation.FORCE_LANDSCAPE ->
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            com.webtoapp.data.model.FullscreenVideoOrientation.KEEP_CURRENT -> {
                AppLogger.d("WindowHelper", "Fullscreen: keeping current orientation")
                return
            }
        }

        if (webView == null) {
            activity.requestedOrientation = targetOrientation
            AppLogger.d("WindowHelper", "Fullscreen orientation applied without detection (no WebView)")
            return
        }

        webView.evaluateJavascript(FULLSCREEN_VIDEO_DETECT_JS) { result ->
            val isVideo = result != null && result.contains("video")
            if (isVideo) {
                activity.requestedOrientation = targetOrientation
                AppLogger.d("WindowHelper", "Fullscreen video detected, orientation -> $targetOrientation")
            } else {
                AppLogger.d("WindowHelper", "Fullscreen content is not a video ($result), orientation kept")
            }
        }
    }

    fun hideCustomView(
        activity: Activity,
        view: View,
        callback: WebChromeClient.CustomViewCallback?,
        originalOrientation: Int
    ) {
        val decorView = activity.window.decorView as FrameLayout
        if (view.parent === decorView) {
            decorView.removeView(view)
        }
        callback?.onCustomViewHidden()
        activity.requestedOrientation = originalOrientation
    }
}
