package com.webtoapp.data.model

fun HtmlConfig.withBrowserContent(web: WebViewConfig): HtmlConfig =
    if (enableJavaScript == web.javaScriptEnabled && enableLocalStorage == web.domStorageEnabled) this
    else copy(enableJavaScript = web.javaScriptEnabled, enableLocalStorage = web.domStorageEnabled)

fun WebApp.withProjectBrowser(web: WebViewConfig): WebApp {
    val html = if (appType == AppType.HTML || appType == AppType.FRONTEND) {
        htmlConfig?.withBrowserContent(web)
    } else htmlConfig
    return if (web == webViewConfig && html === htmlConfig) this else copy(webViewConfig = web, htmlConfig = html)
}

fun WebApp.unifyBrowserContent(): WebApp {
    if (appType != AppType.HTML && appType != AppType.FRONTEND) return this
    val html = htmlConfig ?: return this
    val web = webViewConfig
    if (web.javaScriptEnabled == html.enableJavaScript && web.domStorageEnabled == html.enableLocalStorage) return this
    return withProjectBrowser(web.copy(
        javaScriptEnabled = web.javaScriptEnabled && html.enableJavaScript,
        domStorageEnabled = web.domStorageEnabled && html.enableLocalStorage
    ))
}

enum class BackButtonPosition {
    HIDDEN, TOOLBAR, FLOATING
}

val WebViewConfig.backButtonPosition: BackButtonPosition
    get() = when {
        browserToolbarEnabled && toolbarShowBack -> BackButtonPosition.TOOLBAR
        showFloatingBackButton -> BackButtonPosition.FLOATING
        else -> BackButtonPosition.HIDDEN
    }

fun WebViewConfig.withBackButtonPosition(position: BackButtonPosition): WebViewConfig {
    val toolbar = position == BackButtonPosition.TOOLBAR
    val next = copy(
        browserToolbarEnabled = toolbar || browserToolbarEnabled,
        toolbarShowBack = toolbar,
        showFloatingBackButton = position == BackButtonPosition.FLOATING
    )
    return if (next.hasToolbarControls) next else next.copy(browserToolbarEnabled = false)
}

fun backBehavior(value: String?, scripts: Boolean): String = when (value) {
    WebViewConfig.BACK_EXIT -> WebViewConfig.BACK_EXIT
    WebViewConfig.BACK_GO_BACK_EXIT -> WebViewConfig.BACK_GO_BACK_EXIT
    WebViewConfig.BACK_JS -> if (scripts) WebViewConfig.BACK_JS else WebViewConfig.BACK_GO_BACK
    else -> WebViewConfig.BACK_GO_BACK
}

val WebViewConfig.effectiveBackBehavior: String
    get() = backBehavior(backButtonBehavior, javaScriptEnabled)

val WebViewConfig.backAtRoot: Boolean
    get() = backButtonPosition == BackButtonPosition.TOOLBAR || effectiveBackBehavior != WebViewConfig.BACK_GO_BACK

val WebViewConfig.preserveBackState: Boolean
    get() = javaScriptEnabled && effectiveBackBehavior != WebViewConfig.BACK_EXIT && enableBackStatePreservation

val WebViewConfig.refreshIntervalSeconds: Int
    get() = autoRefreshIntervalSec.coerceIn(5, 600)

private val sharedBrowserDefaults by lazy { WebViewConfig() }

private fun WebViewConfig.withSharedFieldsFrom(source: WebViewConfig): WebViewConfig =
    source.displaySettings.applyTo(this).copy(
        javaScriptEnabled = source.javaScriptEnabled,
        domStorageEnabled = source.domStorageEnabled,
        browserToolbarEnabled = source.browserToolbarEnabled,
        toolbarShowTitle = source.toolbarShowTitle,
        toolbarShowUrl = source.toolbarShowUrl,
        toolbarShowBack = source.toolbarShowBack,
        toolbarShowForward = source.toolbarShowForward,
        toolbarShowRefresh = source.toolbarShowRefresh,
        toolbarShowConsole = source.toolbarShowConsole,
        toolbarShowFind = source.toolbarShowFind,
        showFloatingBackButton = source.backButtonPosition == BackButtonPosition.FLOATING,
        backButtonBehavior = source.backButtonBehavior,
        enableBackStatePreservation = source.enableBackStatePreservation,
        swipeRefreshEnabled = source.swipeRefreshEnabled,
        swipeRefreshZone = source.swipeRefreshZone,
        autoRefreshEnabled = source.autoRefreshEnabled,
        autoRefreshIntervalSec = source.refreshIntervalSeconds,
        autoRefreshShowCountdown = source.autoRefreshShowCountdown,
        performanceOptimization = source.performanceOptimization,
        systemAutofillEnabled = source.systemAutofillEnabled,
        geckoLoginsEnabled = source.geckoLoginsEnabled,
        kernelFlavor = source.kernelFlavor,
        userAgentMode = source.userAgentMode,
        customUserAgent = source.customUserAgent,
        desktopMode = source.desktopMode,
        userAgent = source.userAgent,
        enableKernelDisguise = source.enableKernelDisguise,
        kernelDisguiseLevel = source.kernelDisguiseLevel,
        downloadEnabled = source.downloadEnabled,
        downloadLocationMode = source.downloadLocationMode,
        enableBlobDownloadInterception = source.enableBlobDownloadInterception,
        blobInterceptScope = source.blobInterceptScope,
        blobInterceptThresholdMb = source.blobInterceptThresholdMb,
        javaScriptCanOpenWindows = source.javaScriptCanOpenWindows,
        jsOpenWindowsPolicy = source.jsOpenWindowsPolicy,
        newWindowBehavior = source.newWindowBehavior,
        popupBlockerEnabled = source.popupBlockerEnabled,
        acceptThirdPartyCookies = source.acceptThirdPartyCookies,
        thirdPartyCookieMode = source.thirdPartyCookieMode,
        allowMixedContent = source.allowMixedContent,
        mixedContentMode = source.mixedContentMode,
        clearBrowsingDataOnLaunch = source.clearBrowsingDataOnLaunch,
        enableCookiePersistence = source.enableCookiePersistence,
        enableScrollMemory = source.enableScrollMemory,
        resumeLastPageOnLaunch = source.resumeLastPageOnLaunch,
        cacheEnabled = source.cacheEnabled,
        pwaOfflineEnabled = source.pwaOfflineEnabled,
        pwaOfflineStrategy = source.pwaOfflineStrategy,
        staticAssetPackEnabled = source.staticAssetPackEnabled,
        staticAssetPackMaxAgeDays = source.staticAssetPackMaxAgeDays,
        staticAssetPackIncludeImages = source.staticAssetPackIncludeImages,
        staticAssetPackIncludeCdn = source.staticAssetPackIncludeCdn,
        staticAssetPackMaxTotalSizeMb = source.staticAssetPackMaxTotalSizeMb,
        geolocationEnabled = source.geolocationEnabled,
        geolocationPolicy = source.geolocationPolicy,
        geolocationAccuracy = source.geolocationAccuracy,
        enableCompatPolyfills = source.enableCompatPolyfills,
        enableImageRepair = source.enableImageRepair,
        followSystemDarkMode = source.followSystemDarkMode,
        openExternalLinks = source.openExternalLinks,
        openTappedLinksInBrowser = source.openTappedLinksInBrowser,
        forwardVolumeKeys = source.forwardVolumeKeys,
        consumeVolumeKeys = source.consumeVolumeKeys,
        virtualController = virtualController.copy(enabled = source.virtualController.enabled),
        enableNativeBridge = source.enableNativeBridge,
        nativeBridgeCapabilities = source.nativeBridgeCapabilities.copy(
            notification = nativeBridgeCapabilities.notification,
            notificationScheduled = nativeBridgeCapabilities.notificationScheduled,
            notificationPersistent = nativeBridgeCapabilities.notificationPersistent,
            googleSignInClientId = nativeBridgeCapabilities.googleSignInClientId,
            privateNetwork = nativeBridgeCapabilities.privateNetwork
        ),
        enableClipboardPolyfill = source.enableClipboardPolyfill,
        enableOrientationPolyfill = source.enableOrientationPolyfill,
        enablePrintBridge = source.enablePrintBridge,
        enableShareBridge = source.enableShareBridge,
        receiveShareImages = source.receiveShareImages,
        receiveShareText = source.receiveShareText,
        openWithEnabled = source.openWithEnabled,
        shareDeliveryMode = source.shareDeliveryMode,
        sharePromptBeforeUse = source.sharePromptBeforeUse,
        shareShowReceivedToast = source.shareShowReceivedToast,
        mediaAutoplayEnabled = source.mediaAutoplayEnabled,
        enableMediaSession = source.enableMediaSession,
        backgroundMediaPlayback = source.backgroundMediaPlayback,
        fullscreenEnabled = source.fullscreenEnabled,
        fullscreenVideoOrientation = source.fullscreenVideoOrientation,
        screenAwakeMode = source.screenAwakeMode,
        keepScreenOn = source.keepScreenOn,
        screenAwakeTimeoutMinutes = source.screenAwakeTimeoutMinutes
    )

data class SharedBrowserSettings internal constructor(
    private val browser: WebViewConfig,
    private val deviceEnabled: Boolean?,
    private val deviceUserAgent: String?,
    private val splashEnabled: Boolean,
    private val bgmEnabled: Boolean,
    private val announcementEnabled: Boolean,
    private val announcementActive: Boolean?,
    private val mediaKeepScreenOn: Boolean?
) {
    fun applyTo(project: WebApp): WebApp {
        val updated = project.withProjectBrowser(project.webViewConfig.withSharedFieldsFrom(browser))
        return updated.copy(
            deviceDisguiseConfig = updated.deviceDisguiseConfig?.let { device ->
                if (deviceEnabled == null) device else device.copy(enabled = deviceEnabled, customUserAgent = deviceUserAgent)
            },
            splashEnabled = splashEnabled,
            bgmEnabled = bgmEnabled,
            announcementEnabled = announcementEnabled,
            announcement = updated.announcement?.let { it.copy(enabled = announcementActive ?: it.enabled) },
            mediaConfig = updated.mediaConfig?.let { it.copy(keepScreenOn = mediaKeepScreenOn ?: it.keepScreenOn) }
        )
    }
}

val WebApp.sharedBrowserSettings: SharedBrowserSettings
    get() = SharedBrowserSettings(
        browser = sharedBrowserDefaults.withSharedFieldsFrom(webViewConfig),
        deviceEnabled = deviceDisguiseConfig?.enabled,
        deviceUserAgent = deviceDisguiseConfig?.customUserAgent,
        splashEnabled = splashEnabled,
        bgmEnabled = bgmEnabled,
        announcementEnabled = announcementEnabled,
        announcementActive = announcement?.enabled,
        mediaKeepScreenOn = mediaConfig?.keepScreenOn
    )
