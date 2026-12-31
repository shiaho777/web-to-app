package com.webtoapp.ui.shell

import android.annotation.SuppressLint
import android.content.pm.ActivityInfo
import android.net.Uri
import java.io.File
import android.view.View
import android.webkit.*
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.toArgb
import com.webtoapp.core.webview.PageEdgeColors
import com.webtoapp.core.announcement.toAnnouncement
import com.webtoapp.WebToAppApplication
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.shell.APP_AD_BLOCK_ASSET
import com.webtoapp.core.shell.ShellConfig
import com.webtoapp.core.shell.installBundledRules
import com.webtoapp.core.webview.LongPressHandler
import com.webtoapp.core.webview.WebViewCallbacks
import com.webtoapp.data.model.hasAnyToolbarItem
import com.webtoapp.data.model.isBrowserToolbarVisible
import com.webtoapp.ui.components.RemainingDaysNoticeDialog
import com.webtoapp.ui.components.StatusBarOverlay
import com.webtoapp.ui.components.rememberStatusBarImage
import com.webtoapp.ui.shared.PageEdgeChrome
import com.webtoapp.ui.shared.StatusBarAppearance
import com.webtoapp.ui.shared.VisibleTabs
import com.webtoapp.ui.shared.WindowHelper
import com.webtoapp.ui.shared.resolveStatusBarAppearance
import com.webtoapp.ui.shared.stableTopForeground
import com.webtoapp.util.TvUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val CONSOLE_LOG_CAP = 500

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShellScreen(
    config: ShellConfig,
    deepLinkUrl: String? = null,
    onWebViewCreated: (WebView) -> Unit,
    onBrowserSurfaceCreated: (com.webtoapp.core.engine.BrowserSurface) -> Unit = {},
    onPageScroll: ((Int) -> Unit)? = null,
    onStatusBarAppearanceChanged: (StatusBarAppearance) -> Unit,
    onFileChooser: (ValueCallback<Array<Uri>>?, WebChromeClient.FileChooserParams?) -> Boolean,
    onShowCustomView: (View, WebChromeClient.CustomViewCallback?) -> Unit,
    onHideCustomView: () -> Unit,
    onFullscreenModeChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activity = context as android.app.Activity
    val activation by remember { lazy { WebToAppApplication.activation } }
    val announcement by remember { lazy { WebToAppApplication.announcement } }
    val activeAnnouncement = remember(config) { if (config.announcementEnabled) config.toAnnouncement() else null }
    val adBlocker = remember(config.adBlockEnabled) {
        if (config.adBlockEnabled) WebToAppApplication.adBlock.also { it.holdRuleInstall() } else null
    }

    val appType = config.appType.trim().uppercase()

    AppLogger.d("ShellScreen", "appType='${config.appType}' (normalized='$appType'), targetUrl='${config.targetUrl}'")

    var isLoading by remember { mutableStateOf(true) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var currentUrl by remember { mutableStateOf("") }
    var pageTitle by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showActivationDialog by remember { mutableStateOf(false) }
    val showAnnouncementDialog = remember(activeAnnouncement) { mutableStateOf(false) }
    var remainingDaysNotice by remember {
        mutableStateOf<com.webtoapp.core.activation.RemainingDaysNotice?>(null)
    }
    var remainingDaysIncludeSplash by remember { mutableStateOf(false) }

    var showConsole by remember { mutableStateOf(false) }
    var consoleMessages by remember { mutableStateOf<List<ConsoleLogEntry>>(emptyList()) }

    var showFindBar by remember { mutableStateOf(false) }

    var isActivated by remember { mutableStateOf(!config.activationEnabled) }

    var isActivationChecked by remember { mutableStateOf(!config.activationEnabled) }

    if (com.webtoapp.BuildConfig.SHELL_RUNTIME_ONLY && config.activationEnabled && config.appDocuments?.enabled == true) {
        SideEffect {
            com.webtoapp.core.shell.AppDocumentsProvider.activated = isActivationChecked && isActivated
        }
    }

    if (activity is ShellActivity) {
        ShellLoginShortcut(
            activity,
            config.webViewConfig.webViewLoginsEnabled || config.webViewConfig.geckoLoginsEnabled,
            isActivationChecked && isActivated
        )
    }

    var dynamicUrl by remember { mutableStateOf<String?>(null) }

    var webViewRecreationKey by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var webViewRecreationPending by remember { mutableStateOf(false) }

    val splashMediaExists = remember {
        if (config.splashEnabled) {
            val assetPath = com.webtoapp.data.model.SplashType.assetPath(config.splashType)
            val encryptedPath = "$assetPath.enc"

            val hasEncrypted = try {
                context.assets.open(encryptedPath).close()
                true
            } catch (e: Exception) { false }

            val hasNormal = try {
                context.assets.open(assetPath).close()
                true
            } catch (e: Exception) { false }

            val hasPreviewPath = config.splashMediaPath?.let { File(it).exists() } ?: false

            val exists = hasEncrypted || hasNormal || hasPreviewPath
            AppLogger.d("ShellActivity", "同步检查: 启动画面媒体 encrypted=$hasEncrypted, normal=$hasNormal, previewPath=${config.splashMediaPath}, exists=$exists")
            exists
        } else false
    }

    var showSplash by remember { mutableStateOf(config.splashEnabled && splashMediaExists && !config.activationEnabled) }
    var splashCountdown by remember { mutableIntStateOf(if (showSplash) config.splashDuration else 0) }
    var originalOrientation by remember { mutableIntStateOf(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) }

    LaunchedEffect(showSplash) {
        if (showSplash && config.splashLandscape) {
            originalOrientation = activity.requestedOrientation
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
    }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var browserSurfaceRef by remember {
        mutableStateOf<com.webtoapp.core.engine.BrowserSurface?>(null)
    }
    var pageEdges by remember { mutableStateOf(PageEdgeColors(null, null)) }
    var visibleTabs by remember { mutableStateOf(VisibleTabs()) }
    var statusBarColorTracker by remember { mutableStateOf<com.webtoapp.core.webview.StatusBarPageColorTracker?>(null) }

    var showLongPressMenu by remember { mutableStateOf(false) }
    var longPressResult by remember { mutableStateOf<LongPressHandler.LongPressResult?>(null) }
    var longPressTouchX by remember { mutableFloatStateOf(0f) }
    var longPressTouchY by remember { mutableFloatStateOf(0f) }
    val longPressHandler = remember { LongPressHandler(context, scope) }

    fun shellActivationCodes(): List<com.webtoapp.core.activation.ActivationCode> =
        config.activationCodes.map { raw ->
            com.webtoapp.core.activation.ActivationCode.fromJson(raw)
                ?: com.webtoapp.core.activation.ActivationCode.fromLegacyString(raw)
        }

    var browserReady by remember(config) { mutableStateOf(false) }

    suspend fun openShellAnnouncement() {
        if (isActivated && activeAnnouncement != null && announcement.shouldShowAnnouncement(-1L, activeAnnouncement)) {
            showAnnouncementDialog.value = true
        }
        browserReady = isActivated
    }

    fun openShellSplash() {
        if (!isActivated) return
        showSplash = config.splashEnabled && splashMediaExists
        if (showSplash) {
            splashCountdown = config.splashDuration
        }
    }

    LaunchedEffect(Unit) {

        if (adBlocker != null) {
            try {
                adBlocker.installBundledRules(context, config.adBlockRules, APP_AD_BLOCK_ASSET)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.e("ShellScreen", "Failed to install ad-block rules", e)
            } finally {
                adBlocker.releaseRuleInstall()
            }
        }

        if (config.activationEnabled) {

            val activated = if (config.activationRemoteEnabled) {
                activation.resolveRemoteStartup(
                    -1L,
                    activation.buildRemoteRequest(
                        verifyUrl = config.activationRemoteVerifyUrl,
                        publicKeyBase64 = config.activationRemotePublicKey,
                        offlinePolicy = parseOfflinePolicy(config.activationRemoteOfflinePolicy),
                        deliverUrl = config.activationRemoteDeliverUrl,
                        encryptUrl = config.activationRemoteEncryptUrl,
                        aesKeyBase64 = config.activationRemoteAesKey,
                        deviceBound = config.activationRemoteDeviceBound,
                        trustMode = com.webtoapp.data.model.parseRemoteActivationTrustMode(
                            config.activationRemoteTrustMode
                        ),
                        pinnedCertificate = config.activationRemotePinnedCertificate,
                        pinnedCertHost = config.activationRemotePinnedCertHost
                    ),
                    reverifyEveryLaunch = config.activationRequireEveryTime
                )
            } else if (config.activationRequireEveryTime) {
                activation.resolveRelaunchActivation(-1L, shellActivationCodes())
            } else {
                activation.resolveStartupActivation(-1L)
            }
            isActivated = activated
            isActivationChecked = true
            if (activated && config.activationRemoteEnabled && config.activationRemoteDeliverUrl) {
                dynamicUrl = activation.getCachedRemoteUrl(-1L)
            }
            if (!activated) {
                showActivationDialog = true
            } else if (!config.activationRemoteEnabled) {
                val notice = activation.remainingDaysNoticeForLaunch(-1L, shellActivationCodes())
                if (notice != null) {
                    remainingDaysNotice = notice
                    remainingDaysIncludeSplash = true
                }
            }
        }

        if (remainingDaysNotice == null) {
            openShellAnnouncement()
        }

        val validOrientationModes = setOf("PORTRAIT", "LANDSCAPE", "REVERSE_PORTRAIT", "REVERSE_LANDSCAPE", "SENSOR_PORTRAIT", "SENSOR_LANDSCAPE", "AUTO")
        val orientModeFromConfig = config.webViewConfig.orientationMode.uppercase()
        val resolvedOrientationMode = if (orientModeFromConfig in validOrientationModes && orientModeFromConfig != "PORTRAIT") {

            orientModeFromConfig
        } else {

            val typeSpecificLandscape = when (appType) {
                "IMAGE", "VIDEO" -> config.mediaConfig.landscape
                "GALLERY" -> config.galleryConfig.orientation.uppercase() == "LANDSCAPE"
                else -> config.webViewConfig.landscapeMode
            }
            if (typeSpecificLandscape) "LANDSCAPE" else "PORTRAIT"
        }

        when (resolvedOrientationMode) {
            "LANDSCAPE" -> {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            }
            "REVERSE_PORTRAIT" -> {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT
            }
            "REVERSE_LANDSCAPE" -> {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
            }
            "SENSOR_PORTRAIT" -> {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            }
            "SENSOR_LANDSCAPE" -> {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
            "AUTO" -> {

                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER
            }
            else -> {
                if (TvUtils.isTv(context)) {

                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                } else {

                    @SuppressLint("SourceLockedOrientationActivity")
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                }
            }
        }

        if (remainingDaysNotice == null) {
            openShellSplash()
        }

        AppLogger.d("ShellActivity", "LaunchedEffect: showSplash=$showSplash, splashCountdown=$splashCountdown")

    }

    if (isActivationChecked && isActivated && activeAnnouncement != null) {
        AnnouncementEffects(announcement, -1L, activeAnnouncement, showAnnouncementDialog)
    }

    fun usesPageEdgeColor(): Boolean {
        val style = config.webViewConfig
        return PageEdgeChrome.usesPageEdges(style.statusBarColorMode, style.statusBarBackgroundType) ||
            PageEdgeChrome.usesPageEdges(style.statusBarColorModeDark, style.statusBarBackgroundTypeDark)
    }

    LaunchedEffect(showSplash, splashCountdown) {

        if (config.splashType != "IMAGE") return@LaunchedEffect

        if (showSplash && splashCountdown > 0) {
            delay(1000L)
            splashCountdown--
        } else if (showSplash && splashCountdown <= 0) {
            showSplash = false

            if (originalOrientation != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) {
                activity.requestedOrientation = originalOrientation
                originalOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    val bgmState = rememberBgmPlayerState(context, config, enabled = isActivationChecked && isActivated)

    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val webViewCallbacks = remember {
        createShellWebViewCallbacks(
            context = context,
            config = config,
            webViewRefProvider = { webViewRef },
            currentUrlProvider = { currentUrl },
            longPressHandler = longPressHandler,
            handleShowCustomView = onShowCustomView,
            handleHideCustomView = onHideCustomView,
            handleFileChooser = onFileChooser,
            updateLoading = { isLoading = it },
            updateUrl = { currentUrl = it },
            updateTitle = { pageTitle = it },
            updateProgress = { loadProgress = it },
            updateError = { errorMessage = it },
            updateNavigation = { back, forward -> canGoBack = back; canGoForward = forward },
            onWebViewRetired = { retired ->
                val wasCurrent = webViewRef === retired || browserSurfaceRef?.webView === retired
                if (webViewRef === retired) webViewRef = null
                if (browserSurfaceRef?.webView === retired) browserSurfaceRef = null
                (activity as? ShellActivity)?.clearWebViewRefs(retired)
                if (wasCurrent) {
                    statusBarColorTracker?.detach()
                    statusBarColorTracker = null
                    if (appType != "MULTI_WEB") {
                        if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                            webViewRecreationKey++
                        } else {
                            webViewRecreationPending = true
                        }
                    }
                }
            },
            notifyLongPressMenu = { result, x, y ->
                longPressResult = result
                longPressTouchX = x
                longPressTouchY = y
                showLongPressMenu = true
            },
            resetStatusBarAutoColor = {
                if (!usesPageEdgeColor()) return@createShellWebViewCallbacks
                statusBarColorTracker?.reset()
                pageEdges = PageEdgeColors(null, null)
            },
            scheduleStatusBarAutoColorSample = {
                statusBarColorTracker?.scheduleSample(56L, settle = true)
            },
            onRefreshFinished = { isRefreshing = false },
            onConsoleLog = { entry -> consoleMessages = (consoleMessages + entry).takeLast(CONSOLE_LOG_CAP) }
        )
    }

    val runtimeColors = com.webtoapp.ui.theme.LocalRuntimeColors.current
    val webViewConfig = remember(config, runtimeColors) { buildWebViewConfig(config, runtimeColors ?: config.runtimeColors) }

    val webViewManager = remember(context, adBlocker) {
        lazy { com.webtoapp.core.webview.WebViewManager(context, adBlocker) }
    }

    DisposableEffect(lifecycle) {
        var cancelProbe: (() -> Unit)? = null
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) {
                cancelProbe?.invoke()
                cancelProbe = null
            }
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                val skipProbe = com.webtoapp.core.webview.FileChooserLifetime.consumeResumeProbeSkip()
                if (webViewRecreationPending) {
                    webViewRecreationPending = false
                    webViewRecreationKey++
                    return@LifecycleEventObserver
                }
                if (com.webtoapp.core.webview.FileChooserLifetime.isOpen() || skipProbe) {
                    return@LifecycleEventObserver
                }
                val wv = webViewRef
                if (wv != null) {
                    cancelProbe = com.webtoapp.core.webview.RendererLivenessProbe.probe(
                        wv,
                        stillCurrent = {
                            webViewRef === wv &&
                                lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) &&
                                !com.webtoapp.core.webview.FileChooserLifetime.isOpen()
                        }
                    ) {
                        AppLogger.w("ShellScreen", "Renderer unresponsive after resume — recreating WebView")
                        webViewCallbacks.onRenderProcessGone(wv, false)
                        webViewManager.value.destroyRetiredWebView(wv)
                    }
                }
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            cancelProbe?.invoke()
            lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(lifecycle) {
        val componentCallbacks = object : android.content.ComponentCallbacks2 {
            override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {}
            override fun onLowMemory() {}
            override fun onTrimMemory(level: Int) {
                if (!com.webtoapp.core.webview.WebViewMemoryTrimmer.onTrimMemory(level)) return
                if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) return
                if (com.webtoapp.core.webview.FileChooserLifetime.isOpen()) {
                    AppLogger.w("ShellScreen", "WebView callback in flight — keeping the WebView through trim")
                    return
                }
                val wv = webViewRef ?: return
                if (webViewRecreationPending) return
                (activity as? ShellActivity)?.stashWebViewState(wv)
                AppLogger.w("ShellScreen", "TRIM_MEMORY_COMPLETE — tearing down WebView, will rebuild on resume")
                webViewRef = null
                browserSurfaceRef = null
                (activity as? ShellActivity)?.clearWebViewRefs(wv)
                statusBarColorTracker?.detach()
                statusBarColorTracker = null
                webViewRecreationPending = true
                webViewManager.value.destroyRetiredWebView(wv)
            }
        }
        context.registerComponentCallbacks(componentCallbacks)
        onDispose { context.unregisterComponentCallbacks(componentCallbacks) }
    }

    val statusConfig = config.webViewConfig
    val hideToolbar = statusConfig.hideToolbar
    val isDarkTheme = androidx.compose.foundation.isSystemInDarkTheme()
    val showToolbar = isBrowserToolbarVisible(
        statusConfig.browserToolbarEnabled,
        hasAnyToolbarItem(
            toolbarShowTitle = statusConfig.toolbarShowTitle,
            toolbarShowUrl = statusConfig.toolbarShowUrl,
            toolbarShowBack = statusConfig.toolbarShowBack,
            toolbarShowForward = statusConfig.toolbarShowForward,
            toolbarShowRefresh = statusConfig.toolbarShowRefresh,
            toolbarShowConsole = statusConfig.toolbarShowConsole,
            toolbarShowFind = statusConfig.toolbarShowFind
        )
    )

    LaunchedEffect(isDarkTheme) {
        statusBarColorTracker?.reset()
        statusBarColorTracker?.scheduleSample(56L, settle = true)
    }

    val swipeRefreshEnabled = config.webViewConfig.swipeRefreshEnabled

    LaunchedEffect(hideToolbar) {
        onFullscreenModeChanged(hideToolbar)
    }

    val closeSplash = {
        showSplash = false

        if (originalOrientation != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) {
            activity.requestedOrientation = originalOrientation
            originalOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            statusBarColorTracker?.detach()
            statusBarColorTracker = null
        }
    }

    val prerender = remember(config.appType, config.targetUrl, config.engineType, webViewConfig.openTappedLinksInBrowser) {
        if (config.appType == "WEB" && config.engineType == "SYSTEM_WEBVIEW" && !webViewConfig.openTappedLinksInBrowser && !webViewConfig.browserLaunch.external) {
            prerenderHttpsOrigin(config.targetUrl)?.let(::ShellPrerenderHost)
        } else null
    }
    DisposableEffect(prerender) {
        onDispose { prerender?.close() }
    }
    val navigationCallbacks = remember(webViewCallbacks, prerender) {
        if (prerender == null) webViewCallbacks else object : WebViewCallbacks by webViewCallbacks {
            override fun onPageStarted(url: String?) {
                prerender.onNavigation(url)
                webViewCallbacks.onPageStarted(url)
            }
        }
    }
    val pageScrollCallback = androidx.compose.runtime.rememberUpdatedState(onPageScroll)
    val sampleRenderedTop = rememberUpdatedState(
        usesPageEdgeColor() && (!hideToolbar || showToolbar || statusConfig.showStatusBarInFullscreen ||
            statusConfig.showNavigationBarInFullscreen || statusConfig.fullscreenPadTop > 0 ||
            statusConfig.fullscreenPadBottom > 0 || statusConfig.fullscreenPadStart > 0 || statusConfig.fullscreenPadEnd > 0)
    )
    val sampleRenderedBottom = rememberUpdatedState(
        PageEdgeChrome.needsBottomSample(
            if (isDarkTheme) statusConfig.statusBarColorModeDark else statusConfig.statusBarColorMode,
            !hideToolbar || statusConfig.showNavigationBarInFullscreen,
            statusConfig.fullscreenPadBottom
        )
    )
    val handleWebViewCreated: (WebView) -> Unit = remember(onWebViewCreated, config, prerender) {
        { webView ->
            prerender?.attach(webView)
            statusBarColorTracker?.detach()
            val tracker = com.webtoapp.core.webview.StatusBarPageColorTracker(
                webView = webView,
                shouldSample = { true },
                shouldSampleRenderedTop = { sampleRenderedTop.value },
                shouldSampleRenderedBottom = { sampleRenderedBottom.value },
                onScroll = { y -> pageScrollCallback.value?.invoke(y) },
                onColors = { colors ->
                    com.webtoapp.ui.shared.WindowHelper.setImeGapColor(colors.page)
                    if (usesPageEdgeColor()) {
                        pageEdges = colors
                    }
                }
            )
            tracker.attach()
            statusBarColorTracker = tracker
            onWebViewCreated(webView)
            tracker.scheduleSample(80L, settle = true)
        }
    }

    val classicSystemBars = WindowHelper.isClassicKeyboardResize(webViewConfig.keyboardAdjustMode)
    val backgroundType = if (isDarkTheme) statusConfig.statusBarBackgroundTypeDark else statusConfig.statusBarBackgroundType
    val imagePath = if (isDarkTheme) statusConfig.statusBarBackgroundImageDark else statusConfig.statusBarBackgroundImage
    val statusImage = rememberStatusBarImage(
        imagePath.takeIf { backgroundType == "IMAGE" && !classicSystemBars && (!hideToolbar || statusConfig.showStatusBarInFullscreen) },
        statusConfig.statusBarHeightDp
    )
    val appearance = resolveStatusBarAppearance(
        mode = if (isDarkTheme) statusConfig.statusBarColorModeDark else statusConfig.statusBarColorMode,
        customColor = if (isDarkTheme) statusConfig.statusBarColorDark else statusConfig.statusBarColor,
        backgroundType = backgroundType,
        imageSamples = statusImage?.samples,
        backgroundAlpha = if (isDarkTheme) statusConfig.statusBarBackgroundAlphaDark else statusConfig.statusBarBackgroundAlpha,
        darkIcons = if (isDarkTheme) statusConfig.statusBarDarkIconsDark else statusConfig.statusBarDarkIcons,
        pageTop = pageEdges.top,
        pageForeground = pageEdges.stableTopForeground(),
        topTabs = visibleTabs.top,
        bottomTabs = visibleTabs.bottom,
        pageBottom = pageEdges.bottom,
        navigationBehindContent = hideToolbar,
        themeColor = (if (showToolbar) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.background).toArgb(),
        pageBehindBar = hideToolbar && !showToolbar,
        browserToolbarVisible = showToolbar,
        classicWindow = classicSystemBars
    )

    Box(modifier = Modifier.fillMaxSize()) {
    androidx.compose.runtime.CompositionLocalProvider(
        LocalPageScrollTracker provides statusBarColorTracker
    ) {

    if (appType == "WEB" && webViewConfig.browserLaunch.external && isActivated && isActivationChecked) {
        if (browserReady && !showSplash && !showAnnouncementDialog.value) {
            BrowserLaunchScreen(
                activity, webViewConfig.browserLaunch,
                (activity as? ShellActivity)?.notificationDestination(config.targetUrl) ?: dynamicUrl ?: config.targetUrl,
                config.webViewConfig.orientationMode, false
            )
        }
    } else ShellScaffoldLayout(
        config = config,
        appType = appType,
        hideToolbar = hideToolbar,
        showToolbar = showToolbar,
        isLoading = isLoading,
        loadProgress = loadProgress,
        pageTitle = pageTitle,
        currentUrl = currentUrl,
        errorMessage = errorMessage,
        isActivationChecked = isActivationChecked,
        isActivated = isActivated,
        canGoBack = canGoBack,
        canGoForward = canGoForward,
        webViewRecreationKey = webViewRecreationKey,
        webViewRef = webViewRef,
        browserSurface = browserSurfaceRef,
        webViewConfig = webViewConfig,
        webViewCallbacks = navigationCallbacks,
        webViewManager = webViewManager,
        deepLinkUrl = deepLinkUrl ?: dynamicUrl,
        bgmState = bgmState,
        swipeRefreshEnabled = swipeRefreshEnabled,
        isRefreshing = isRefreshing,
        onRefresh = { isRefreshing = true },
        onWebViewCreated = handleWebViewCreated,
        onBrowserSurfaceCreated = { surface ->
            browserSurfaceRef = surface
            onBrowserSurfaceCreated(surface)
        },
        onWebViewRefUpdated = { webViewRef = it },
        onShowActivationDialog = { showActivationDialog = true },
        onErrorDismiss = { errorMessage = null },
        onActivityFinish = { activity.finish() },
        showConsole = showConsole,
        onToggleConsole = { showConsole = !showConsole },
        consoleMessages = consoleMessages,
        onClearConsole = { consoleMessages = emptyList() },
        showFindBar = showFindBar,
        onToggleFindBar = { showFindBar = !showFindBar },
        onRunScript = { script ->
            val surface = browserSurfaceRef
            val appendResult: (String?) -> Unit = { result ->
                consoleMessages = (consoleMessages + ConsoleLogEntry(
                    level = ConsoleLevel.LOG,
                    message = "=> $result",
                    source = "eval",
                    lineNumber = 0,
                    timestamp = System.currentTimeMillis()
                )).takeLast(CONSOLE_LOG_CAP)
            }
            if (surface != null) {
                surface.evaluateJavascript(script, appendResult)
            } else {
                webViewRef?.evaluateJavascript(script, appendResult)
            }
        },
        statusBarHeightDp = statusConfig.statusBarHeightDp,
        appearance = appearance,
        onVisibleTabsChanged = { visibleTabs = it }
    )

    if (showActivationDialog) {
        ShellActivationDialog(
            config = config,
            onDismiss = { showActivationDialog = false },
            onActivated = { url ->
                isActivated = true
                showActivationDialog = false
                if (config.activationRemoteEnabled && config.activationRemoteDeliverUrl) {
                    dynamicUrl = url
                }

                scope.launch {
                    val notice = if (!config.activationRemoteEnabled) {
                        activation.remainingDaysNoticeForLaunch(-1L, shellActivationCodes())
                    } else {
                        null
                    }
                    if (notice != null) {
                        remainingDaysNotice = notice
                        remainingDaysIncludeSplash = false
                    } else {
                        openShellAnnouncement()
                    }
                }
            }
        )
    }

    remainingDaysNotice?.let { notice ->
        RemainingDaysNoticeDialog(
            notice = notice,
            onDismiss = {
                val includeSplash = remainingDaysIncludeSplash
                remainingDaysNotice = null
                scope.launch {
                    openShellAnnouncement()
                    if (includeSplash) openShellSplash()
                }
            }
        )
    }

    if (showAnnouncementDialog.value && activeAnnouncement != null) {
        ShellAnnouncementDialog(
            shellAnnouncement = activeAnnouncement,
            hasCustomIcon = config.announcementHasCustomIcon,
            onDismiss = { showAnnouncementDialog.value = false }
        )
    }

    AnimatedVisibility(
        visible = showSplash,
        enter = com.webtoapp.ui.design.WtaFadeIn,
        exit = com.webtoapp.ui.design.WtaFadeOut
    ) {
        ShellSplashOverlay(
            splashType = config.splashType,
            lottie = config.splashLottie,
            countdown = splashCountdown,
            videoStartMs = config.splashVideoStartMs,
            videoEndMs = config.splashVideoEndMs,
            fillScreen = config.splashFillScreen,
            enableAudio = config.splashEnableAudio,
            mediaPath = config.splashMediaPath,
            showCountdown = config.splashShowCountdown,

            onSkip = if (config.splashClickToSkip) { closeSplash } else null,

            onComplete = closeSplash
        )
    }

    if (showLongPressMenu && longPressResult != null) {
        ShellLongPressMenu(
            menuStyle = config.webViewConfig.longPressMenuStyle,
            result = longPressResult!!,
            touchX = longPressTouchX,
            touchY = longPressTouchY,
            longPressHandler = longPressHandler,
            onDismiss = {
                showLongPressMenu = false
                longPressResult = null
            }
        )
    }

    SideEffect { onStatusBarAppearanceChanged(appearance) }
    if (!hideToolbar || statusConfig.showStatusBarInFullscreen) {
        StatusBarOverlay(appearance, statusConfig.statusBarHeightDp, Modifier.align(Alignment.TopStart), statusImage)
    }

    }
    }
}
