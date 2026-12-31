package com.webtoapp.core.floatingwindow

import androidx.compose.ui.graphics.toArgb
import com.webtoapp.ui.theme.RuntimeSurface
import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.graphics.BitmapFactory
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.data.model.FloatingBorderStyle
import com.webtoapp.data.model.FloatingWindowAspectRatioMode
import com.webtoapp.R
import com.webtoapp.data.model.FloatingWindowConfig
import kotlin.math.roundToInt

internal class WindowHeader(
    context: Context, title: String,
    goBack: () -> Unit, goForward: () -> Unit, minimize: () -> Unit, maximize: () -> Unit, close: () -> Unit,
    private val tones: androidx.compose.material3.ColorScheme
) : LinearLayout(context) {
    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()

    private fun action(icon: Int, description: String, emphasized: Boolean = false, click: () -> Unit) =
        ImageButton(context).apply {
            setImageResource(icon)
            contentDescription = description
            setPadding(0, 0, 0, 0)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            imageTintList = android.content.res.ColorStateList.valueOf(
                (if (emphasized) tones.onPrimaryContainer else tones.onSurfaceVariant).toArgb()
            )
            val shape = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(if (emphasized) tones.primaryContainer.toArgb() else android.graphics.Color.TRANSPARENT)
            }
            background = android.graphics.drawable.InsetDrawable(
                android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(tones.primary.copy(alpha = .18f).toArgb()), shape, null),
                dp(3), dp(7), dp(3), dp(7)
            )
            setOnClickListener { click() }
        }.also { addView(it, LayoutParams(dp(40), LayoutParams.MATCH_PARENT)) }

    init {
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(tones.surfaceContainer.toArgb())
        setPaddingRelative(dp(5), 0, dp(5), 0)
        contentDescription = Strings.floatingWindowDragHandle
    }

    val back = action(R.drawable.ic_window_back, Strings.goBack, click = goBack)
    val forward = action(R.drawable.ic_window_forward, Strings.goForward, click = goForward)

    init {
        addView(TextView(context).apply {
            text = title.ifBlank { "WebToApp" }
            setTextColor(tones.onSurface.toArgb())
            textSize = 14f
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            gravity = Gravity.CENTER
            ellipsize = android.text.TextUtils.TruncateAt.END
            setSingleLine(true)
            setPadding(dp(5), 0, dp(5), 0)
        }, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        action(R.drawable.ic_window_minimize, Strings.floatingWindowMinimize, click = minimize)
    }

    val fullscreen = action(R.drawable.ic_window_full, Strings.floatingWindowEnterFullscreen, click = maximize)

    init {
        action(R.drawable.ic_window_close, Strings.close, true, close)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val available = View.MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
        val compact = available < dp(220)
        back.visibility = if (!compact || back.isEnabled) VISIBLE else GONE
        forward.visibility = if (!compact || forward.isEnabled) VISIBLE else GONE
        val actions = (0 until childCount).map { getChildAt(it) }.filter { it.isClickable && it.visibility == VISIBLE }
        val buttonWidth = ((available - dp(20)) / actions.size).coerceIn(1, dp(40))
        actions.forEach { it.layoutParams.width = buttonWidth }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}

class FloatingWindowManager(private val context: Context) {
    internal var tones = RuntimeSurface.colors

    companion object {
        private const val TAG = "FloatingWindowManager"
        private const val PREFS_NAME = "floating_window_prefs"
        private const val KEY_POS_X = "position_x"
        private const val KEY_POS_Y = "position_y"

        private const val TITLE_BAR_HEIGHT_DP = 46

        private const val DRAG_STRIP_HEIGHT_DP = 22

        private const val MINI_BUTTON_SIZE_DP = 56

        private const val MINI_BUTTON_MIN_SIZE_PERCENT = 50

        private const val MINI_BUTTON_MAX_SIZE_PERCENT = 100

        private const val MINI_BUTTON_EDGE_VISIBLE_RATIO = 0.5f

        private const val RESIZE_HANDLE_SIZE_DP = 28

        private const val EDGE_SNAP_THRESHOLD_PX = 60

        private const val AUTO_HIDE_TITLE_DELAY_MS = 3000L

        private const val IME_BRIDGE_NAME = "__WTA_FW_IME__"

        private const val FLOATING_WINDOW_MINIMIZED_ICON_ASSET = "floating_window_minimized_icon.png"

        private const val IME_FOCUS_TRACKER_JS = """
            (function() {
              if (window.__WTA_FW_IME_INSTALLED__) return;
              window.__WTA_FW_IME_INSTALLED__ = true;
              var bridge = window.__WTA_FW_IME__;
              if (!bridge) return;
              function isEditable(el) {
                if (!el || el.nodeType !== 1) return false;
                if (el.isContentEditable) return true;
                var tag = el.tagName;
                if (tag === 'INPUT') {
                  var t = (el.type || '').toLowerCase();
                  return t !== 'button' && t !== 'submit' && t !== 'reset'
                      && t !== 'checkbox' && t !== 'radio' && t !== 'file'
                      && t !== 'image' && t !== 'color' && t !== 'range'
                      && t !== 'hidden';
                }
                return tag === 'TEXTAREA' || tag === 'SELECT';
              }
              document.addEventListener('focusin', function(e) {
                if (isEditable(e.target)) {
                  try { bridge.onEditableFocus(); } catch (err) {}
                }
              }, true);
              document.addEventListener('focusout', function(e) {
                if (isEditable(e.target)) {
                  try { bridge.onEditableBlur(); } catch (err) {}
                }
              }, true);
            })();
        """
    }

    private data class WindowBounds(
        val x: Int,
        val y: Int,
        val width: Int,
        val height: Int
    )

    private data class WindowSize(
        val width: Int,
        val height: Int
    )

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val handler = Handler(Looper.getMainLooper())

    private var floatingView: View? = null

    private var miniButton: View? = null

    private var webView: WebView? = null

    private var titleBarView: View? = null
    private var backButtonView: ImageButton? = null
    private var forwardButtonView: ImageButton? = null
    private var fullscreenButtonView: ImageButton? = null
    private var savedWindowBounds: WindowBounds? = null
    private var isFullscreen: Boolean = false

    private var config: FloatingWindowConfig = FloatingWindowConfig()

    private var windowParams: WindowManager.LayoutParams? = null

    private var miniParams: WindowManager.LayoutParams? = null

    private var isMinimized: Boolean = false
    private var isShowing: Boolean = false
    private var isTitleBarHidden: Boolean = false

    private val autoHideTitleRunnable = Runnable {
        if (config.autoHideTitleBar && config.showTitleBar && !isTitleBarHidden) {
            titleBarView?.animate()?.alpha(0f)?.translationY(-titleBarView!!.height.toFloat())
                ?.setDuration(250)?.withEndAction {
                    isTitleBarHidden = true
                }?.start()
        }
    }

    var onWebViewCreated: ((WebView) -> Unit)? = null
    var onWebViewPageFinished: ((WebView, String?) -> Unit)? = null
    var onDismiss: (() -> Unit)? = null

    var onWebViewConfigure: ((WebView) -> Unit)? = null

    private inner class ImeFocusBridge {
        @android.webkit.JavascriptInterface
        fun onEditableFocus() {
            handler.post { grantImeFocus() }
        }

        @android.webkit.JavascriptInterface
        fun onEditableBlur() {
            handler.post { releaseImeFocus() }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    fun show(config: FloatingWindowConfig, appName: String = "", url: String = "") {
        if (isShowing) return

        this.config = config
        isFullscreen = false
        savedWindowBounds = null

        val displayMetrics = context.resources.displayMetrics
        val screenWidth = displayMetrics.widthPixels
        val screenHeight = displayMetrics.heightPixels
        val windowSize = calculateInitialWindowSize(config, screenWidth, screenHeight)
        val width = windowSize.width
        val height = windowSize.height

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        windowParams = WindowManager.LayoutParams(
            width,
            height,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START

            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN

            if (config.rememberPosition) {
                x = prefs.getInt(KEY_POS_X, (screenWidth - width) / 2)
                y = prefs.getInt(KEY_POS_Y, (screenHeight - height) / 2)
            } else {
                x = (screenWidth - width) / 2
                y = (screenHeight - height) / 2
            }
            clampWindowParamsToScreen(this)
            alpha = config.opacity / 100f
        }

        try {
            floatingView = createFloatingLayout(appName)
            windowManager.addView(floatingView, windowParams)
            isShowing = true
            isMinimized = false

            if (url.isNotBlank()) {
                webView?.loadUrl(url)
            }

            if (config.startMinimized) {
                minimize()
            }

            scheduleAutoHideTitleBar()

            AppLogger.i(TAG, "悬浮窗已显示: width=${width}px, height=${height}px, opacity=${config.opacity}%")
        } catch (e: Exception) {
            AppLogger.e(TAG, "显示悬浮窗失败", e)
            releaseViews()
        }
    }

    fun getWebView(): WebView? = webView

    @SuppressLint("ClickableViewAccessibility", "SetJavaScriptEnabled")
    private fun createFloatingLayout(appName: String): View {
        val density = context.resources.displayMetrics.density
        val titleBarHeight = (TITLE_BAR_HEIGHT_DP * density).toInt()
        val cornerRadius = (config.cornerRadius * density)

        val rootLayout = FrameLayout(context).apply {
            background = createStyledBackground(cornerRadius)
            val inset = when (config.borderStyle) {
                FloatingBorderStyle.NONE -> 0
                FloatingBorderStyle.SUBTLE -> 2
                else -> 3
            }
            setPadding(inset, inset, inset, inset)
            clipToOutline = true
            elevation = 8 * density

            setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_OUTSIDE) {
                    releaseImeFocus()
                }
                false
            }
        }

        val contentLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        if (config.showTitleBar) {
            val titleBar = createTitleBar(appName)
            titleBarView = titleBar
            contentLayout.addView(titleBar, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                titleBarHeight
            ))
        } else if (!config.lockPosition) {
            val dragStrip = createDragHandleStrip(density)
            val stripHeight = (DRAG_STRIP_HEIGHT_DP * density).toInt()
            contentLayout.addView(dragStrip, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                stripHeight
            ))
        }

        val webViewContainer = FrameLayout(context)
        val browser = com.webtoapp.core.webview.WtaWebView(context)
        webView = browser
        browser.apply {

            val externalConfigurator = onWebViewConfigure
            if (externalConfigurator != null) {
                externalConfigurator.invoke(this)

            } else {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.setSupportZoom(true)
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        updateNavigationButtons()
                        view?.evaluateJavascript(IME_FOCUS_TRACKER_JS, null)
                        view?.let { onWebViewPageFinished?.invoke(it, url) }
                    }

                    override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                        super.doUpdateVisitedHistory(view, url, isReload)
                        updateNavigationButtons()
                    }
                }
            }

            addJavascriptInterface(ImeFocusBridge(), IME_BRIDGE_NAME)

            setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_DOWN) {
                    restoreTitleBarIfHidden()
                    scheduleAutoHideTitleBar()
                }
                false
            }
            post {
                updateNavigationButtons()
                updateFullscreenButton()
            }
        }
        webViewContainer.addView(webView, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        contentLayout.addView(webViewContainer, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            0,
            1f
        ))

        rootLayout.addView(contentLayout, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        if (config.showResizeHandle) {
            val resizeHandle = createResizeHandle(density)
            val handleSize = (RESIZE_HANDLE_SIZE_DP * density).toInt()
            val handleLp = FrameLayout.LayoutParams(handleSize, handleSize).apply {
                gravity = Gravity.BOTTOM or Gravity.END
                setMargins(0, 0, (4 * density).toInt(), (4 * density).toInt())
            }
            rootLayout.addView(resizeHandle, handleLp)
        }

        webView?.let { onWebViewCreated?.invoke(it) }

        return rootLayout
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createDragHandleStrip(density: Float): View {
        val strip = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setBackgroundColor(tones.surfaceContainer.toArgb())
            contentDescription = Strings.floatingWindowDragHandle
        }

        strip.addView(View(context).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = density * 2
                setColor(tones.onSurfaceVariant.copy(alpha = .65f).toArgb())
            }
        }, LinearLayout.LayoutParams((40 * density).roundToInt(), (4 * density).roundToInt()))

        setupDragHandler(strip)

        return strip
    }

    private fun createTitleBar(appName: String): View {
        val bar = WindowHeader(context, appName, ::navigateBack, ::navigateForward, ::minimize, ::toggleFullscreen, ::dismiss, tones)
        backButtonView = bar.back
        forwardButtonView = bar.forward
        fullscreenButtonView = bar.fullscreen
        updateNavigationButtons()
        updateFullscreenButton()
        if (!config.lockPosition) setupDragHandler(bar)
        return bar
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createResizeHandle(density: Float): View {
        val handle = ImageView(context).apply {
            setImageResource(R.drawable.ic_window_resize)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            imageTintList = android.content.res.ColorStateList.valueOf(tones.onPrimaryContainer.toArgb())
            contentDescription = Strings.fwResizeHandle

            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                setColor(tones.primaryContainer.toArgb())
                cornerRadius = 14 * density
            }
        }

        var initialWidth = 0
        var initialHeight = 0
        var initialTouchX = 0f
        var initialTouchY = 0f

        handle.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialWidth = windowParams?.width ?: 0
                    initialHeight = windowParams?.height ?: 0
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    val dm = context.resources.displayMetrics
                    val minW = (dm.widthPixels * 0.25f).toInt()
                    val minH = (dm.heightPixels * 0.2f).toInt()
                    val desiredW = initialWidth + dx
                    val desiredH = initialHeight + dy
                    val aspectRatio = resolveAspectRatio(config, dm.widthPixels, dm.heightPixels)
                    val resized = if (aspectRatio != null) {
                        calculateBoundedAspectSize(
                            desiredW.coerceAtLeast(minW),
                            desiredH.coerceAtLeast(minH),
                            aspectRatio,
                            minW,
                            minH,
                            dm.widthPixels,
                            dm.heightPixels
                        )
                    } else {
                        WindowSize(
                            desiredW.coerceIn(minW, dm.widthPixels),
                            desiredH.coerceIn(minH, dm.heightPixels)
                        )
                    }
                    val newW = resized.width
                    val newH = resized.height
                    windowParams?.width = newW
                    windowParams?.height = newH
                    windowParams?.let { clampWindowParamsToScreen(it) }
                    try {
                        windowManager.updateViewLayout(floatingView, windowParams)
                    } catch (e: Exception) {
                        AppLogger.w(TAG, "缩放窗口失败", e)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {

                    val dm = context.resources.displayMetrics
                    val wPercent = ((windowParams?.width ?: dm.widthPixels) * 100 / dm.widthPixels).coerceIn(30, 100)
                    val hPercent = ((windowParams?.height ?: dm.heightPixels) * 100 / dm.heightPixels).coerceIn(30, 100)
                    config = config.copy(widthPercent = wPercent, heightPercent = hPercent)
                    true
                }
                else -> false
            }
        }

        return handle
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupDragHandler(dragView: View) {
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var isDragging = false

        dragView.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = windowParams?.x ?: 0
                    initialY = windowParams?.y ?: 0
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isDragging = false

                    restoreTitleBarIfHidden()
                    scheduleAutoHideTitleBar()

                    releaseImeFocus()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - initialTouchX
                    val dy = event.rawY - initialTouchY

                    if (!isDragging && (dx * dx + dy * dy > 100)) {
                        isDragging = true
                    }

                    if (isDragging) {
                        windowParams?.let { params ->
                            params.x = initialX + dx.toInt()
                            params.y = initialY + dy.toInt()
                            clampWindowParamsToScreen(params)
                        }
                        try {
                            windowManager.updateViewLayout(floatingView, windowParams)
                        } catch (e: Exception) {
                            AppLogger.w(TAG, "更新窗口位置失败", e)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (isDragging) {

                        if (config.edgeSnapping) {
                            performEdgeSnap()
                        }

                        if (config.rememberPosition) {
                            savePosition()
                        }
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun performEdgeSnap() {
        val params = windowParams ?: return
        val dm = context.resources.displayMetrics
        val screenW = dm.widthPixels
        val screenH = dm.heightPixels
        val winW = params.width
        val winH = params.height

        var snapX = params.x
        var snapY = params.y
        var didSnap = false

        if (params.x < EDGE_SNAP_THRESHOLD_PX) {
            snapX = 0
            didSnap = true
        }

        if (params.x + winW > screenW - EDGE_SNAP_THRESHOLD_PX) {
            snapX = screenW - winW
            didSnap = true
        }

        if (params.y < EDGE_SNAP_THRESHOLD_PX) {
            snapY = 0
            didSnap = true
        }

        if (params.y + winH > screenH - EDGE_SNAP_THRESHOLD_PX) {
            snapY = screenH - winH
            didSnap = true
        }

        snapX = snapX.coerceIn(0, (screenW - winW).coerceAtLeast(0))
        snapY = snapY.coerceIn(0, (screenH - winH).coerceAtLeast(0))

        if (didSnap) {

            val startX = params.x
            val startY = params.y
            val finalX = snapX
            val finalY = snapY

            val animator = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 200
                interpolator = OvershootInterpolator(0.8f)
                addUpdateListener { anim ->
                    val fraction = anim.animatedValue as Float
                    params.x = (startX + (finalX - startX) * fraction).toInt()
                    params.y = (startY + (finalY - startY) * fraction).toInt()
                    clampWindowParamsToScreen(params)
                    try {
                        windowManager.updateViewLayout(floatingView, params)
                    } catch (_: Exception) {}
                }
            }
            animator.start()
        }
    }

    private fun savePosition() {
        prefs.edit()
            .putInt(KEY_POS_X, windowParams?.x ?: 0)
            .putInt(KEY_POS_Y, windowParams?.y ?: 0)
            .apply()
    }

    private fun scheduleAutoHideTitleBar() {
        handler.removeCallbacks(autoHideTitleRunnable)
        if (config.autoHideTitleBar && config.showTitleBar) {
            handler.postDelayed(autoHideTitleRunnable, AUTO_HIDE_TITLE_DELAY_MS)
        }
    }

    private fun restoreTitleBarIfHidden() {
        if (isTitleBarHidden && titleBarView != null) {
            titleBarView!!.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(200)
                .withEndAction {
                    isTitleBarHidden = false
                }
                .start()
        }
    }

    private fun grantImeFocus() {
        val params = windowParams ?: return
        val view = floatingView ?: return
        if ((params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) == 0) return
        params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        try {
            windowManager.updateViewLayout(view, params)
        } catch (e: Exception) {
            AppLogger.w(TAG, "授予 IME 焦点失败", e)
        }
    }

    private fun releaseImeFocus() {
        val params = windowParams ?: return
        val view = floatingView ?: return
        if ((params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) != 0) return
        params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        try {

            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE)
                as? android.view.inputmethod.InputMethodManager
            imm?.hideSoftInputFromWindow(view.windowToken, 0)
            windowManager.updateViewLayout(view, params)
        } catch (e: Exception) {
            AppLogger.w(TAG, "释放 IME 焦点失败", e)
        }
    }

    private fun navigateBack() {
        val currentWebView = webView ?: return
        if (!currentWebView.canGoBack()) return
        currentWebView.goBack()
        currentWebView.postDelayed({ updateNavigationButtons() }, 120)
    }

    private fun navigateForward() {
        val currentWebView = webView ?: return
        if (!currentWebView.canGoForward()) return
        currentWebView.goForward()
        currentWebView.postDelayed({ updateNavigationButtons() }, 120)
    }

    fun notifyNavigationStateChanged() {
        handler.post { updateNavigationButtons() }
    }

    fun reinjectImeFocusTracker() {
        webView?.evaluateJavascript(IME_FOCUS_TRACKER_JS, null)
    }

    private fun updateNavigationButtons() {
        val currentWebView = webView
        val canGoBack = currentWebView?.canGoBack() == true
        val canGoForward = currentWebView?.canGoForward() == true
        if (backButtonView?.isEnabled != canGoBack || forwardButtonView?.isEnabled != canGoForward) titleBarView?.requestLayout()

        backButtonView?.apply {
            isEnabled = canGoBack
            alpha = if (canGoBack) 1f else 0.35f
        }
        forwardButtonView?.apply {
            isEnabled = canGoForward
            alpha = if (canGoForward) 1f else 0.35f
        }
    }

    private fun updateFullscreenButton() {
        fullscreenButtonView?.apply {
            setImageResource(if (isFullscreen) R.drawable.ic_window_restore else R.drawable.ic_window_full)
            contentDescription = if (isFullscreen) {
                Strings.floatingWindowExitFullscreen
            } else {
                Strings.floatingWindowEnterFullscreen
            }
        }
    }

    private fun toggleFullscreen() {
        val params = windowParams ?: return
        val density = context.resources.displayMetrics
        if (!isFullscreen) {
            savedWindowBounds = WindowBounds(
                x = params.x,
                y = params.y,
                width = params.width,
                height = params.height
            )
            params.x = 0
            params.y = 0
            params.width = density.widthPixels
            params.height = density.heightPixels
            isFullscreen = true
        } else {
            savedWindowBounds?.let { bounds ->
                params.x = bounds.x
                params.y = bounds.y
                params.width = bounds.width
                params.height = bounds.height
                clampWindowParamsToScreen(params)
            }
            savedWindowBounds = null
            isFullscreen = false
        }

        try {
            windowManager.updateViewLayout(floatingView, params)
            updateFullscreenButton()
        } catch (e: Exception) {
            AppLogger.w(TAG, "切换悬浮窗全屏失败", e)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    fun minimize() {
        if (isMinimized || !isShowing) return

        releaseImeFocus()

        floatingView?.animate()?.scaleX(0.1f)?.scaleY(0.1f)?.alpha(0f)
            ?.setDuration(200)?.withEndAction {
                floatingView?.visibility = View.GONE
                floatingView?.scaleX = 1f
                floatingView?.scaleY = 1f
                floatingView?.alpha = 1f
            }?.start()

        val density = context.resources.displayMetrics.density
        val buttonSize = resolveMiniButtonSizePx(density)

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        miniParams = WindowManager.LayoutParams(
            buttonSize,
            buttonSize,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = windowParams?.x ?: 0
            y = windowParams?.y ?: 0
            clampMiniParamsToScreen(this)
            if (config.minimizedIconEdgeDocking) {
                dockMiniParamsToNearestEdge(this)
            }
            alpha = 0.9f
        }

        miniButton = createMiniButton(buttonSize, density)

        try {
            windowManager.addView(miniButton, miniParams)
            isMinimized = true

            miniButton?.scaleX = 0f
            miniButton?.scaleY = 0f
            miniButton?.animate()?.scaleX(1f)?.scaleY(1f)
                ?.setDuration(300)?.setInterpolator(OvershootInterpolator(1.2f))
                ?.start()

            AppLogger.d(TAG, "悬浮窗已最小化")
        } catch (e: Exception) {
            AppLogger.e(TAG, "最小化失败", e)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createMiniButton(size: Int, density: Float): View {
        val button = FrameLayout(context).apply {
            background = createCircleBackground()
            elevation = 12 * density
            contentDescription = Strings.floatingWindowRestoreWindow
        }

        val icon = createMiniIconView(density)
        button.addView(icon, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        button.setOnClickListener { restore() }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var isDragging = false

        button.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = miniParams?.x ?: 0
                    initialY = miniParams?.y ?: 0
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isDragging = false
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - initialTouchX
                    val dy = event.rawY - initialTouchY
                    if (!isDragging && (dx * dx + dy * dy > 100)) {
                        isDragging = true
                    }
                    if (isDragging) {
                        miniParams?.let { params ->
                            params.x = initialX + dx.toInt()
                            params.y = initialY + dy.toInt()
                            clampMiniParamsToScreen(params)
                        }
                        try {
                            windowManager.updateViewLayout(miniButton, miniParams)
                        } catch (_: Exception) {}
                        true
                    } else {
                        false
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (isDragging) {

                        windowParams?.x = miniParams?.x ?: 0
                        windowParams?.y = miniParams?.y ?: 0
                        windowParams?.let { clampWindowParamsToScreen(it) }
                        if (config.minimizedIconEdgeDocking) {
                            performMiniEdgeDock()
                        }
                        if (config.rememberPosition) {
                            savePosition()
                        }
                        true
                    } else {
                        false
                    }
                }
                else -> false
            }
        }

        return button
    }

    fun restore() {
        if (!isMinimized || !isShowing) return

        miniButton?.animate()?.scaleX(0f)?.scaleY(0f)?.alpha(0f)
            ?.setDuration(150)?.withEndAction {
                try {
                    miniButton?.let { windowManager.removeView(it) }
                } catch (_: Exception) {}
                miniButton = null
            }?.start()

        windowParams?.x = restoreWindowXFromMiniParams()
        windowParams?.y = miniParams?.y ?: windowParams?.y ?: 0
        windowParams?.let { clampWindowParamsToScreen(it) }

        floatingView?.visibility = View.VISIBLE
        floatingView?.scaleX = 0.1f
        floatingView?.scaleY = 0.1f
        floatingView?.alpha = 0f
        floatingView?.animate()?.scaleX(1f)?.scaleY(1f)?.alpha(1f)
            ?.setDuration(300)?.setInterpolator(OvershootInterpolator(1.0f))
            ?.start()

        try {
            windowManager.updateViewLayout(floatingView, windowParams)
        } catch (e: Exception) {
            AppLogger.w(TAG, "恢复窗口位置失败", e)
        }

        isMinimized = false
        scheduleAutoHideTitleBar()
        AppLogger.d(TAG, "悬浮窗已恢复")
    }

    fun updateSize(percent: Int) {
        val clamped = percent.coerceIn(30, 100)
        config = config.copy(widthPercent = clamped, heightPercent = clamped, windowSizePercent = clamped)

        val displayMetrics = context.resources.displayMetrics
        val size = calculateInitialWindowSize(config, displayMetrics.widthPixels, displayMetrics.heightPixels)
        windowParams?.width = size.width
        windowParams?.height = size.height
        windowParams?.let { clampWindowParamsToScreen(it) }

        try {
            if (!isMinimized) {
                windowManager.updateViewLayout(floatingView, windowParams)
            }
        } catch (e: Exception) {
            AppLogger.w(TAG, "更新窗口大小失败", e)
        }
    }

    fun updateOpacity(opacity: Int) {
        val clamped = opacity.coerceIn(30, 100)
        config = config.copy(opacity = clamped)

        windowParams?.alpha = clamped / 100f

        try {
            if (!isMinimized) {
                windowManager.updateViewLayout(floatingView, windowParams)
            }
        } catch (e: Exception) {
            AppLogger.w(TAG, "更新透明度失败", e)
        }
    }

    fun dismiss() {
        if (!isShowing) return
        cleanup { releaseImeFocus() }
        if (config.rememberPosition) cleanup { savePosition() }
        releaseViews()
        onDismiss?.invoke()
        AppLogger.i(TAG, "悬浮窗已关闭")
    }

    private inline fun cleanup(action: () -> Unit) {
        runCatching(action).onFailure { AppLogger.w(TAG, "Floating window cleanup failed", it) }
    }

    private fun releaseViews() {
        isShowing = false
        handler.removeCallbacksAndMessages(null)
        webView?.let { view ->
            cleanup { (view.parent as? ViewGroup)?.removeView(view) }
            cleanup { view.destroy() }
        }
        webView = null
        titleBarView = null
        backButtonView = null
        forwardButtonView = null
        fullscreenButtonView = null
        savedWindowBounds = null
        isFullscreen = false
        miniButton?.let { view -> cleanup { windowManager.removeView(view) } }
        miniButton = null
        floatingView?.let { view ->
            if (view.parent != null) cleanup { windowManager.removeView(view) }
        }
        floatingView = null
        isMinimized = false
        isTitleBarHidden = false
        onWebViewConfigure = null
        onWebViewCreated = null
        onWebViewPageFinished = null
    }

    fun isShowing(): Boolean = isShowing

    fun isMinimized(): Boolean = isMinimized

    private fun createStyledBackground(cornerRadius: Float): android.graphics.drawable.Drawable {
        return android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.RECTANGLE
            setColor(tones.surfaceContainer.toArgb())
            this.cornerRadius = cornerRadius

            when (config.borderStyle) {
                FloatingBorderStyle.NONE -> {  }
                FloatingBorderStyle.SUBTLE -> {
                    setStroke(2, tones.outlineVariant.toArgb())
                }
                FloatingBorderStyle.GLOW -> {
                    setStroke(3, tones.primaryContainer.toArgb())
                }
                FloatingBorderStyle.ACCENT -> {
                    setStroke(3, tones.primary.toArgb())
                }
            }
        }
    }

    private fun createCircleBackground(): android.graphics.drawable.Drawable {
        return android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setColor(tones.primary.toArgb())
        }
    }

    private fun calculateInitialWindowSize(
        config: FloatingWindowConfig,
        screenWidth: Int,
        screenHeight: Int
    ): WindowSize {
        val widthPercent = resolveWidthPercent(config)
        val heightPercent = resolveHeightPercent(config)
        val maxWidth = screenWidth.coerceAtLeast(1)
        val maxHeight = screenHeight.coerceAtLeast(1)
        val minWidth = (maxWidth * 0.25f).toInt().coerceAtLeast(1)
        val minHeight = (maxHeight * 0.2f).toInt().coerceAtLeast(1)
        val desiredWidth = (maxWidth * widthPercent / 100).coerceIn(minWidth, maxWidth)
        val desiredHeight = (maxHeight * heightPercent / 100).coerceIn(minHeight, maxHeight)
        val aspectRatio = resolveAspectRatio(config, maxWidth, maxHeight)
        return if (aspectRatio == null) {
            WindowSize(desiredWidth, desiredHeight)
        } else {
            calculateBoundedAspectSize(desiredWidth, desiredHeight, aspectRatio, minWidth, minHeight, maxWidth, maxHeight)
        }
    }

    private fun calculateBoundedAspectSize(
        desiredWidth: Int,
        desiredHeight: Int,
        aspectRatio: Float,
        minWidth: Int,
        minHeight: Int,
        maxWidth: Int,
        maxHeight: Int
    ): WindowSize {
        val widthDrivenHeight = (desiredWidth / aspectRatio).roundToInt()
        val heightDrivenWidth = (desiredHeight * aspectRatio).roundToInt()
        var width: Int
        var height: Int
        if (kotlin.math.abs(widthDrivenHeight - desiredHeight) <= kotlin.math.abs(heightDrivenWidth - desiredWidth)) {
            width = desiredWidth
            height = widthDrivenHeight
        } else {
            width = heightDrivenWidth
            height = desiredHeight
        }
        if (width > maxWidth) {
            width = maxWidth
            height = (width / aspectRatio).roundToInt()
        }
        if (height > maxHeight) {
            height = maxHeight
            width = (height * aspectRatio).roundToInt()
        }
        if (width < minWidth) {
            width = minWidth
            height = (width / aspectRatio).roundToInt()
        }
        if (height < minHeight) {
            height = minHeight
            width = (height * aspectRatio).roundToInt()
        }
        if (width > maxWidth) {
            width = maxWidth
            height = (width / aspectRatio).roundToInt()
        }
        if (height > maxHeight) {
            height = maxHeight
            width = (height * aspectRatio).roundToInt()
        }
        return WindowSize(
            width.coerceIn(1, maxWidth),
            height.coerceIn(1, maxHeight)
        )
    }

    private fun resolveWidthPercent(config: FloatingWindowConfig): Int {
        return if (config.widthPercent != config.windowSizePercent) {
            config.widthPercent
        } else {
            config.windowSizePercent
        }.coerceIn(30, 100)
    }

    private fun resolveHeightPercent(config: FloatingWindowConfig): Int {
        return if (config.heightPercent != config.windowSizePercent) {
            config.heightPercent
        } else {
            config.windowSizePercent
        }.coerceIn(30, 100)
    }

    private fun resolveAspectRatio(config: FloatingWindowConfig, screenWidth: Int, screenHeight: Int): Float? {
        val mode = if (!config.lockAspectRatio && config.aspectRatioMode == FloatingWindowAspectRatioMode.SCREEN) {
            FloatingWindowAspectRatioMode.FREE
        } else {
            config.aspectRatioMode
        }
        return when (mode) {
            FloatingWindowAspectRatioMode.FREE -> null
            FloatingWindowAspectRatioMode.SCREEN -> screenWidth.toFloat() / screenHeight.coerceAtLeast(1)
            FloatingWindowAspectRatioMode.RATIO_16_9 -> 16f / 9f
            FloatingWindowAspectRatioMode.RATIO_9_16 -> 9f / 16f
            FloatingWindowAspectRatioMode.RATIO_4_3 -> 4f / 3f
            FloatingWindowAspectRatioMode.SQUARE -> 1f
            FloatingWindowAspectRatioMode.CUSTOM -> {
                config.customAspectRatioWidth.coerceAtLeast(1).toFloat() /
                    config.customAspectRatioHeight.coerceAtLeast(1).toFloat()
            }
        }
    }

    private fun clampWindowParamsToScreen(params: WindowManager.LayoutParams) {
        val dm = context.resources.displayMetrics
        params.width = params.width.coerceIn(1, dm.widthPixels.coerceAtLeast(1))
        params.height = params.height.coerceIn(1, dm.heightPixels.coerceAtLeast(1))
        params.x = params.x.coerceIn(0, (dm.widthPixels - params.width).coerceAtLeast(0))
        params.y = params.y.coerceIn(0, (dm.heightPixels - params.height).coerceAtLeast(0))
    }

    private fun clampMiniParamsToScreen(params: WindowManager.LayoutParams) {
        val dm = context.resources.displayMetrics
        val hiddenWidth = miniHiddenWidth(params)
        val hiddenHeight = miniHiddenHeight(params)
        val minX = if (config.minimizedIconEdgeDocking) -hiddenWidth else 0
        val maxX = if (config.minimizedIconEdgeDocking) {
            (dm.widthPixels - params.width + hiddenWidth).coerceAtLeast(minX)
        } else {
            (dm.widthPixels - params.width).coerceAtLeast(0)
        }
        val minY = if (config.minimizedIconEdgeDocking) -hiddenHeight else 0
        val maxY = if (config.minimizedIconEdgeDocking) {
            (dm.heightPixels - params.height + hiddenHeight).coerceAtLeast(minY)
        } else {
            (dm.heightPixels - params.height).coerceAtLeast(0)
        }
        params.x = params.x.coerceIn(minX, maxX)
        params.y = params.y.coerceIn(minY, maxY)
    }

    private fun resolveMiniButtonSizePx(density: Float): Int {
        val percent = config.minimizedIconSizePercent.coerceIn(
            MINI_BUTTON_MIN_SIZE_PERCENT,
            MINI_BUTTON_MAX_SIZE_PERCENT
        )
        return (MINI_BUTTON_SIZE_DP * density * percent / 100f).roundToInt().coerceAtLeast(1)
    }

    private fun miniHiddenWidth(params: WindowManager.LayoutParams): Int {
        return (params.width * MINI_BUTTON_EDGE_VISIBLE_RATIO).roundToInt().coerceIn(1, params.width)
    }

    private fun miniHiddenHeight(params: WindowManager.LayoutParams): Int {
        return (params.height * MINI_BUTTON_EDGE_VISIBLE_RATIO).roundToInt().coerceIn(1, params.height)
    }

    private fun dockMiniParamsToNearestEdge(params: WindowManager.LayoutParams) {
        val dm = context.resources.displayMetrics
        val hiddenWidth = miniHiddenWidth(params)
        val centerX = params.x + params.width / 2
        val centerY = params.y + params.height / 2
        val leftDistance = centerX
        val rightDistance = dm.widthPixels - centerX
        val topDistance = centerY
        val bottomDistance = dm.heightPixels - centerY
        val nearest = minOf(leftDistance, rightDistance, topDistance, bottomDistance)
        when (nearest) {
            leftDistance -> params.x = -hiddenWidth
            rightDistance -> params.x = dm.widthPixels - params.width + hiddenWidth
            topDistance -> params.y = -miniHiddenHeight(params)
            else -> params.y = dm.heightPixels - params.height + miniHiddenHeight(params)
        }
        clampMiniParamsToScreen(params)
    }

    private fun performMiniEdgeDock() {
        val params = miniParams ?: return
        val button = miniButton ?: return
        val startX = params.x
        val startY = params.y
        dockMiniParamsToNearestEdge(params)
        val finalX = params.x
        val finalY = params.y
        params.x = startX
        params.y = startY
        val animator = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 180
            interpolator = OvershootInterpolator(0.8f)
            addUpdateListener { anim ->
                val fraction = anim.animatedValue as Float
                params.x = (startX + (finalX - startX) * fraction).toInt()
                params.y = (startY + (finalY - startY) * fraction).toInt()
                try {
                    windowManager.updateViewLayout(button, params)
                } catch (_: Exception) {}
            }
        }
        animator.start()
    }

    private fun restoreWindowXFromMiniParams(): Int {
        val params = windowParams ?: return miniParams?.x ?: 0
        val mini = miniParams ?: return params.x
        val dm = context.resources.displayMetrics
        val maxWindowX = (dm.widthPixels - params.width).coerceAtLeast(0)
        val centeredX = mini.x + mini.width / 2 - params.width / 2
        return centeredX.coerceIn(0, maxWindowX)
    }

    private fun createMiniIconView(density: Float): View {
        val bitmap = loadMinimizedIconBitmap(config.minimizedIconPath)
        return if (bitmap != null) {
            ImageView(context).apply {
                setImageBitmap(bitmap)
                scaleType = ImageView.ScaleType.CENTER_CROP
                setPadding((6 * density).toInt(), (6 * density).toInt(), (6 * density).toInt(), (6 * density).toInt())
                clipToOutline = true
            }
        } else {
            ImageView(context).apply {
                setImageResource(R.drawable.ic_type_web)
                imageTintList = android.content.res.ColorStateList.valueOf(tones.onPrimary.toArgb())
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                setPadding((6 * density).toInt(), (6 * density).toInt(), (6 * density).toInt(), (6 * density).toInt())
            }
        }
    }

    private fun loadMinimizedIconBitmap(iconPath: String?): android.graphics.Bitmap? {
        if (iconPath.isNullOrBlank()) return null
        return try {
            when {
                iconPath.startsWith("content://") -> {
                    context.contentResolver.openInputStream(Uri.parse(iconPath))?.use { stream ->
                        com.webtoapp.util.BoundedBitmaps.decodeBoundedBitmapStream(
                            stream,
                            com.webtoapp.util.BoundedBitmaps.ICON_MAX_DIMENSION
                        )
                    }
                }
                iconPath.startsWith("/") -> com.webtoapp.util.BoundedBitmaps.decodeBoundedBitmapFile(
                    iconPath,
                    com.webtoapp.util.BoundedBitmaps.ICON_MAX_DIMENSION
                )
                else -> {
                    val assetPath = iconPath.removePrefix("assets/")
                    context.assets.open(assetPath.ifBlank { FLOATING_WINDOW_MINIMIZED_ICON_ASSET }).use { stream ->
                        com.webtoapp.util.BoundedBitmaps.decodeBoundedBitmapStream(
                            stream,
                            com.webtoapp.util.BoundedBitmaps.ICON_MAX_DIMENSION
                        )
                    }
                }
            }
        } catch (e: Exception) {
            AppLogger.w(TAG, "加载悬浮窗最小化图标失败", e)
            null
        }
    }
}
