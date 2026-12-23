package com.webtoapp.ui.shell

import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.webtoapp.WebToAppApplication
import com.webtoapp.core.engine.BrowserSurface
import com.webtoapp.core.engine.EngineViewFactory
import com.webtoapp.core.shell.ShellConfig
import com.webtoapp.core.webview.WebViewCallbacks
import com.webtoapp.core.webview.WebViewManager
import com.webtoapp.core.webview.WebViewRestoreGuard
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.ui.components.WebSwipeRefreshLayout

internal fun View.installBrowserTouch(handler: TopTabSwipeHandler? = null, onLongPress: ((Float, Float) -> Boolean)? = null) {
    val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    var lastTouchX = 0f
    var lastTouchY = 0f
    var downFromFinger = false
    var paging = false
    setOnTouchListener { view, event ->
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastTouchX = event.x
                lastTouchY = event.y
                downFromFinger = event.getToolType(0) == MotionEvent.TOOL_TYPE_FINGER
                paging = false
                if (downFromFinger) handler?.onDown(event, view)
                if (event.isFromSource(android.view.InputDevice.SOURCE_MOUSE)) view.requestFocus()
                false
            }
            MotionEvent.ACTION_MOVE -> {
                lastTouchX = event.x
                lastTouchY = event.y
                if (handler == null || !downFromFinger) return@setOnTouchListener false
                when (handler.onMove(event, touchSlop, view)) {
                    TopTabMove.IGNORE -> return@setOnTouchListener false
                    TopTabMove.CLAIM -> {
                        paging = true
                        view.cancelLongPress()
                        view.parent?.requestDisallowInterceptTouchEvent(true)
                        val cancel = MotionEvent.obtain(event)
                        cancel.action = MotionEvent.ACTION_CANCEL
                        view.onTouchEvent(cancel)
                        cancel.recycle()
                    }
                    TopTabMove.DRAG -> Unit
                }
                true
            }
            MotionEvent.ACTION_UP -> {
                val consumed = downFromFinger && handler?.onUp(event) == true
                if (onLongPress != null && !consumed) view.performClick()
                downFromFinger = false
                paging = false
                consumed
            }
            MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> {
                if (downFromFinger) handler?.onCancel()
                downFromFinger = false
                paging = false
                false
            }
            else -> paging
        }
    }
    if (onLongPress != null) {
        setOnLongClickListener { downFromFinger && onLongPress(lastTouchX, lastTouchY) }
    }
}

internal val LocalLoginScope = androidx.compose.runtime.staticCompositionLocalOf<com.webtoapp.core.engine.LoginScope?> {
    com.webtoapp.core.engine.LoginScope(com.webtoapp.core.engine.LoginOwner.shell)
}

@Composable
internal fun ShellBrowserAndroidView(
    config: ShellConfig,
    webViewRecreationKey: Int,
    webViewConfig: WebViewConfig,
    webViewCallbacks: WebViewCallbacks,
    webViewManager: WebViewManager,
    swipeRefreshEnabled: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onWebViewCreated: (WebView) -> Unit,
    onWebViewRefUpdated: (WebView) -> Unit,
    initialUrl: String? = null,
    enableLongPress: Boolean = true,
    onSurfaceCreated: ((BrowserSurface) -> Unit)? = null,
    webProfileName: String? = null,
    modifier: Modifier = Modifier.fillMaxSize(),
    takeSuspendedPage: (() -> SuspendedTabPage?)? = null,
    deferInitialNavigation: Boolean = false
) {
    val tabSwipe = SiteTabSwipe.handler.current
    val currentLoginScope = LocalLoginScope.current
    key(webViewRecreationKey) {
        val context = LocalContext.current
        val scene = remember(context, config.nativeLaunchScenesEnabled, config.siteId, initialUrl) {
            if (config.nativeLaunchScenesEnabled &&
                com.webtoapp.core.shell.NativeLaunchScenes.keyUrl(initialUrl) ==
                com.webtoapp.core.shell.NativeLaunchScenes.keyUrl(config.targetUrl)
            ) readNativeLaunchScene(context, config.siteId, initialUrl) else null
        }
        var mounted by remember(scene, deferInitialNavigation) {
            mutableStateOf(scene == null && !deferInitialNavigation)
        }
        var visible by remember(scene) { mutableStateOf(scene != null) }
        var selectedUrl by remember(scene) { mutableStateOf<String?>(null) }
        var deferredNavigation by remember { mutableStateOf<((String) -> Unit)?>(null) }
        if (deferInitialNavigation) LaunchedEffect(initialUrl, deferredNavigation) {
            if (!initialUrl.isNullOrBlank()) deferredNavigation?.invoke(initialUrl)
        }
        var navigate by remember(scene) { mutableStateOf<((String) -> Unit)?>(null) }
        var sceneWebView by remember(scene) { mutableStateOf<WebView?>(null) }
        if (scene != null || deferInitialNavigation) LaunchedEffect(scene, deferInitialNavigation) {
            withFrameNanos { }
            withFrameNanos { }
            mounted = true
        }
        val callbacks = remember(scene, webViewCallbacks) {
            if (scene == null) webViewCallbacks else object : WebViewCallbacks by webViewCallbacks {
                override fun onPageCommitVisible(url: String?) {
                    if (url != null && url != "about:blank" &&
                        (selectedUrl == null || selectedUrl == scene.entry ||
                            com.webtoapp.core.shell.NativeLaunchScenes.keyUrl(url) != scene.entry)
                    ) visible = false
                    webViewCallbacks.onPageCommitVisible(url)
                }

                override fun onPageFinished(url: String?) {
                    val webView = sceneWebView
                    if (visible && url != null && url != "about:blank") {
                        if (webView == null) {
                            visible = false
                        } else {
                            webView.postVisualStateCallback(0, object : WebView.VisualStateCallback() {
                                override fun onComplete(requestId: Long) {
                                    if (sceneWebView === webView && webView.url == url) visible = false
                                }
                            })
                        }
                    }
                    webViewCallbacks.onPageFinished(url)
                }

                override fun onError(errorCode: Int, description: String) {
                    visible = false
                    webViewCallbacks.onError(errorCode, description)
                }
            }
        }
        Box(modifier) {
        if (mounted) AndroidView(
            factory = factory@{ ctx ->
                val parked = com.webtoapp.core.webview.FileChooserLifetime.takeDetachedWebView()
                if (parked != null) {
                    return@factory WebSwipeRefreshLayout(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        val surface = BrowserSurface.fromWebView(parked)
                        tag = surface
                        if (enableLongPress) {
                            parked.installBrowserTouch(tabSwipe) { x, y -> webViewCallbacks.onLongPress(parked, x, y) }
                        } else parked.installBrowserTouch(tabSwipe)
                        onSurfaceCreated?.invoke(surface)
                        onWebViewCreated(parked)
                        onWebViewRefUpdated(parked)
                        WebViewManager.runWhenFreshSessionReady {
                            if (tag === surface) (ctx as? ShellActivity)?.openPendingNotification(surface, initialUrl)
                        }
                        addView(
                            parked,
                            ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        )
                    }
                }
                WebSwipeRefreshLayout(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    setColorSchemeColors(
                        android.graphics.Color.parseColor("#6750A4"),
                        android.graphics.Color.parseColor("#7F67BE")
                    )
                    val surface = EngineViewFactory.create(
                        context = ctx,
                        engineTypeName = config.engineType,
                        config = webViewConfig,
                        webViewManager = webViewManager,
                        callbacks = callbacks,
                        adBlocker = { WebToAppApplication.adBlock },
                        pluginPayloads = config.embeddedPlugins
                            .map { it.toResolved() },
                        pluginsEnabled = config.pluginsEnabled,
                        pluginEntryStyle = com.webtoapp.core.plugin.PluginEntryStyle.parse(config.pluginEntryStyle),
                        pluginPanelStyle = com.webtoapp.core.plugin.PluginPanelStyle.parse(config.pluginPanelStyle),
                        browserDisguiseConfig = config.browserDisguiseConfig,
                        deviceDisguiseConfig = config.deviceDisguiseConfig,
                        appOriginUrl = config.targetUrl,
                        webProfileName = webProfileName,
                        loginScope = currentLoginScope
                    )
                    tag = surface
                    onSurfaceCreated?.invoke(surface)

                    val wv = surface.webView
                    if (scene != null) sceneWebView = wv
                    if (wv != null && enableLongPress) {
                        wv.installBrowserTouch(tabSwipe) { x, y -> webViewCallbacks.onLongPress(wv, x, y) }
                    } else {
                        surface.view.installBrowserTouch(tabSwipe)
                    }
                    if (wv != null) {
                        onWebViewCreated(wv)
                        onWebViewRefUpdated(wv)
                    }
                    val restoredStartUrl = (wv as? com.webtoapp.core.webview.WtaWebView)?.run {
                        this.restoredStartUrl.also { this.restoredStartUrl = null }
                    }
                    val navigateInitial: (String?) -> Unit = { target ->
                        WebViewManager.runWhenFreshSessionReady {
                            webViewManager.runWhenAdBlockRulesReady {
                                if (tag === surface && (wv == null || !webViewManager.isWebViewRetired(wv))) {
                                    val suspended = if (wv == null) null else takeSuspendedPage?.invoke()
                                    if (scene != null) navigate = surface::loadUrl
                                    val chosen = selectedUrl
                                    if ((ctx as? ShellActivity)?.openPendingNotification(surface, target) == true) {
                                        visible = false
                                        return@runWhenAdBlockRulesReady
                                    }
                                    when {
                                        chosen != null -> surface.loadUrl(chosen)
                                        wv?.tag == "state_restored" -> surface.reload()
                                        restoredStartUrl != null -> surface.loadUrl(restoredStartUrl)
                                        wv != null && suspended != null -> {
                                            val history = suspended.history?.let { WebViewRestoreGuard.restoreHistory(wv, it) }
                                            if (history?.currentItem?.url == suspended.url) surface.reload()
                                            else surface.loadUrl(suspended.url)
                                        }
                                        !target.isNullOrBlank() ->
                                            surface.loadUrl((ctx as? ShellActivity)?.resolveBrowserStartUrl(target) ?: target)
                                    }
                                }
                            }
                        }
                    }
                    if (deferInitialNavigation) {
                        deferredNavigation = { route ->
                            if (wv != null) com.webtoapp.core.webview.LocalMediaBridge.bindRuntime(wv, route)
                            navigateInitial(route)
                        }
                    } else {
                        navigateInitial(initialUrl)
                    }

                    addView(
                        surface.view,
                        ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    )
                }
            },
            update = { swipeLayout ->
                swipeLayout.bindRefresh(swipeRefreshEnabled, webViewConfig.swipeRefreshZone, isRefreshing, onRefresh)
            },
            onRelease = { swipeLayout ->
                deferredNavigation = null
                navigate = null
                sceneWebView = null
                val surface = swipeLayout.tag as? BrowserSurface
                swipeLayout.tag = null
                val retained = surface?.webView
                val retired = retained != null && webViewManager.isWebViewRetired(retained)
                if (!retired && retained != null &&
                    com.webtoapp.core.webview.FileChooserLifetime.shouldRetain(retained)
                ) {
                    (retained.parent as? ViewGroup)?.removeView(retained)
                    swipeLayout.removeAllViews()
                } else {
                    swipeLayout.removeAllViews()
                    if (!retired) {
                        surface?.webView?.let { webViewManager.discardWebView(it) }
                        surface?.destroy()
                    }
                    (swipeLayout.context as? ShellActivity)?.releaseSurfaceRefs(surface)
                }
            },
            modifier = if (visible) Modifier.fillMaxSize().semantics { hideFromAccessibility() }
            else Modifier.fillMaxSize()
        )
        if (visible && scene != null) {
            NativeLaunchSceneContent(scene) { target ->
                selectedUrl = target
                navigate?.invoke(target)
            }
        }
        }
    }
}
