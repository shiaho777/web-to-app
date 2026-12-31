package com.webtoapp.core.apkbuilder

import com.webtoapp.data.model.unifyBrowserContent
import com.webtoapp.data.model.resolvedNetworkSettings
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.data.model.legacyNotifications
import com.webtoapp.data.model.unifyNotifications
import com.webtoapp.data.model.awakeMode
import com.webtoapp.data.model.ScreenAwakeMode
import com.webtoapp.data.model.readingPolicy
import com.webtoapp.data.model.resolvedBrowserSettings
import android.content.Context
import com.webtoapp.core.announcement.enabledAnnouncement
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.shell.BgmShellItem
import com.webtoapp.core.shell.LrcShellTheme
import com.webtoapp.core.shell.ShellConfig
import com.webtoapp.core.shell.cleartextTargets
import com.webtoapp.data.model.AnnouncementTemplateType
import com.webtoapp.data.model.ApkRuntimePermissions
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.BgmItem
import com.webtoapp.data.model.CleartextPolicy
import com.webtoapp.data.model.HtmlLoadMode
import com.webtoapp.data.model.NetworkTrustConfig
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.PresetLrcThemes
import com.webtoapp.data.model.getActivationCodeStrings
import com.webtoapp.data.model.resolveCleartext
import com.webtoapp.data.model.notificationCapabilities
import com.webtoapp.data.model.withRuntimePermissionsSyncedFromFeatures
import com.webtoapp.ui.shell.buildPackagedHtmlShellEntryUrl
import com.webtoapp.ui.theme.ThemeManager

internal fun WebApp.httpTargets(context: Context?): Set<String> {
    if (appType == AppType.MULTI_WEB) {
        return cleartextTargets(appType.name, url, false, buildMultiWebBlock(context, "preview", isPreview = true).sites)
    }
    val fileScheme = (appType == AppType.HTML || appType == AppType.FRONTEND) &&
        apkExportConfig?.encryptionConfig?.enabled != true && computeHtmlUsesFileScheme(context)
    return CleartextPolicy.targets(appType.name, url, fileScheme)
}

internal fun WebApp.previewCleartextPolicy(fileScheme: Boolean = false): CleartextPolicy {
    val trust = apkExportConfig?.networkTrustConfig ?: NetworkTrustConfig()
    val targets = if (appType == AppType.MULTI_WEB) {
        multiWebConfig?.sites.orEmpty().filter { it.enabled }.flatMapTo(mutableSetOf()) { site ->
            if (site.type == "LOCAL" || site.type == "INLINE_HTML" || site.localFilePath.isNotBlank() ||
                site.appType in setOf("HTML", "FRONTEND")) CleartextPolicy.loopback
            else CleartextPolicy.targets("WEB", site.url, false)
        }
    } else CleartextPolicy.targets(appType.name, url, fileScheme)
    return trust.resolveCleartext(targets)
}

fun WebApp.toApkConfig(packageName: String, context: Context? = null): ApkConfig =
    unifyBrowserContent().unifyNotifications().mappedApkConfig(packageName, context)

internal fun WebApp.androidNetworkTrust(): NetworkTrustConfig {
    val trust = apkExportConfig?.networkTrustConfig ?: NetworkTrustConfig()
    return if (webViewConfig.antiCapture && trust.trustUserCa) trust.copy(trustUserCa = false) else trust
}

private fun WebApp.mappedApkConfig(packageName: String, context: Context?): ApkConfig {
    val htmlUsesFileScheme = computeHtmlUsesFileScheme(context) &&
        apkExportConfig?.encryptionConfig?.enabled != true
    val effectiveTargetUrl = computeEffectiveTargetUrl(packageName)
    val bakedDarkMode = context?.let { ThemeManager.getInstance(it).currentDarkMode.name } ?: "SYSTEM"
    val meta = buildMetaBlock(packageName, effectiveTargetUrl, htmlUsesFileScheme, bakedDarkMode)
    return buildBrowserConfig(meta, context).copy(
        activation = buildActivationBlock(),
        adBlock = buildAdBlockBlock(),
        announcement = buildAnnouncementBlock(),
        splash = buildSplashBlock(),
        media = buildMediaBlock(),
        html = buildHtmlBlock(),
        gallery = buildGalleryBlock(),
        bgm = buildBgmBlock(),
        translate = buildTranslateBlock(),
        plugin = buildPluginBlock(context),
        autoStart = buildAutoStartBlock(),
        optionalServices = buildOptionalServicesBlock(),
        disguise = buildDisguiseBlock(),
        deepLink = buildDeepLinkBlock(packageName),
        wordpress = buildWordpressBlock(),
        nodejs = buildNodejsBlock(),
        phpApp = buildPhpAppBlock(),
        pythonApp = buildPythonAppBlock(),
        goApp = buildGoAppBlock(),
        multiWeb = buildMultiWebBlock(context, packageName)
    )
}

private fun WebApp.buildBrowserConfig(meta: MetaBlock, context: Context?, preview: Boolean = false): ApkConfig {
    val network = webViewConfig.resolvedNetworkSettings()
    return ApkConfig(
        meta = meta,
        webView = buildWebViewBlock(context),
        webViewBehavior = buildWebViewBehaviorBlock(),
        screenAwake = buildScreenAwakeBlock(),
        statusBar = buildStatusBarBlock(),
        floatingWindow = buildFloatingWindowBlock(),
        proxy = network.buildProxyBlock(),
        dns = buildDnsBlock(),
        tlsFingerprint = network.buildTlsFingerprintBlock(),
        errorPage = buildErrorPageBlock(preview),
        shareReceive = buildShareReceiveBlock(),
        openWith = buildOpenWithBlock(),
    )
}

internal fun WebApp.buildMultiWebPreview(context: Context?): com.webtoapp.core.shell.ShellConfig {
    val meta = buildMetaBlock("preview", url, false, "SYSTEM")
    val browser = buildBrowserConfig(meta, null, preview = true)
    val sites = buildMultiWebBlock(context, meta.packageName, isPreview = true)
    return ApkConfigJsonFactory.multiWebPreview(browser.copy(multiWeb = sites))
}

private fun WebApp.computeEffectiveTargetUrl(packageName: String): String = when (appType) {
    com.webtoapp.data.model.AppType.HTML -> {
        val entryFile = htmlConfig?.getValidEntryFile() ?: "index.html"
        buildPackagedHtmlShellEntryUrl(packageName, entryFile)
    }
    com.webtoapp.data.model.AppType.IMAGE,
    com.webtoapp.data.model.AppType.VIDEO -> "asset://media_content"
    com.webtoapp.data.model.AppType.GALLERY -> "gallery://content"
    com.webtoapp.data.model.AppType.WORDPRESS -> "wordpress://localhost"
    com.webtoapp.data.model.AppType.NODEJS_APP -> when (nodejsConfig?.buildMode) {
        com.webtoapp.data.model.NodeJsBuildMode.STATIC ->
            "nodejs://localhost"
        com.webtoapp.data.model.NodeJsBuildMode.API_BACKEND,
        com.webtoapp.data.model.NodeJsBuildMode.FULLSTACK,
        com.webtoapp.data.model.NodeJsBuildMode.SSR ->
            "nodejs://localhost"
        else -> "file:///android_asset/nodejs_app/index.html"
    }
    com.webtoapp.data.model.AppType.FRONTEND -> {
        val entryFile = htmlConfig?.getValidEntryFile() ?: "index.html"
        buildPackagedHtmlShellEntryUrl(packageName, entryFile)
    }
    com.webtoapp.data.model.AppType.PHP_APP -> "phpapp://localhost"
    com.webtoapp.data.model.AppType.PYTHON_APP -> "pythonapp://localhost"
    com.webtoapp.data.model.AppType.GO_APP -> "goapp://localhost"
    com.webtoapp.data.model.AppType.MULTI_WEB -> "multiweb://localhost"
    else -> url
}

private fun com.webtoapp.data.model.HtmlConfig?.computeHtmlUsesFileScheme(
    context: Context?,
    crossOriginIsolation: Boolean
): Boolean {
    val mode = this?.loadMode ?: com.webtoapp.data.model.HtmlLoadMode.AUTO
    val explicitDir = this?.projectDir?.let { java.io.File(it) }?.takeIf { it.isDirectory }
    val storedDir = if (explicitDir == null && context != null) {
        this?.projectId?.takeIf { it.isNotBlank() }
            ?.let { java.io.File(context.filesDir, "html_projects/$it") }
            ?.takeIf { it.isDirectory }
    } else {
        null
    }
    if (mode == HtmlLoadMode.FILE && explicitDir == null && storedDir == null && context != null) {
        return this?.files.orEmpty().none {
            com.webtoapp.core.webview.HtmlRuntimeLoadInspector.requiresRealOrigin(java.io.File(it.path), it.name.substringAfterLast('/'))
        }
    }
    return com.webtoapp.core.webview.HtmlRuntimeLoadInspector.useFileScheme(
        mode = mode,
        rootDir = explicitDir ?: storedDir,
        crossOriginIsolation = crossOriginIsolation
    )
}

private fun WebApp.computeHtmlUsesFileScheme(context: Context?): Boolean =
    htmlConfig.computeHtmlUsesFileScheme(context, webViewConfig.enableCrossOriginIsolation)

private fun WebApp.buildEffectiveRuntimePermissions(): ApkRuntimePermissions {
    val synced = withRuntimePermissionsSyncedFromFeatures()
    return synced.apkExportConfig?.runtimePermissions ?: ApkRuntimePermissions()
}

private fun WebApp.buildMetaBlock(packageName: String, effectiveTargetUrl: String, htmlUsesFileScheme: Boolean, darkMode: String): MetaBlock {
    val godotNative = apkExportConfig?.engineType == com.webtoapp.core.shell.GodotAndroidRuntime.engineType
    val sdk = GeneratedSdkLevels.resolve(
        requiresProcessExec = appType.requiresProcessExec,
        minSdkOverride = if (godotNative) maxOf(apkExportConfig?.minSdk ?: 0, com.webtoapp.core.shell.GodotAndroidRuntime.minSdk)
            else apkExportConfig?.minSdk,
        targetSdkOverride = apkExportConfig?.targetSdk
    )
    return MetaBlock(
        appName = name,
        packageName = packageName,
        targetUrl = effectiveTargetUrl,
        versionCode = apkExportConfig?.customVersionCode ?: 1,
        versionName = apkExportConfig?.customVersionName?.takeIf { it.isNotBlank() } ?: "1.0.0",
        iconPath = iconPath,
        runtimePermissions = buildEffectiveRuntimePermissions(),
        networkTrustConfig = androidNetworkTrust(),
        appType = appType.name,
        themeType = themeType,
        darkMode = darkMode,
        language = com.webtoapp.core.i18n.Strings.currentLanguage.value.name,
        appDocuments = if (godotNative) null else apkExportConfig?.appDocuments?.effective(appType.name),
        androidTvMode = appType.usesWebView && apkExportConfig?.androidTvMode == true,
        engineType = if (godotNative) com.webtoapp.core.shell.GodotAndroidRuntime.engineType
        else com.webtoapp.core.engine.EngineType.fromString(
            apkExportConfig?.engineType ?: if (webViewConfig.dnsConfig.echEffective) "GECKOVIEW" else "SYSTEM_WEBVIEW"
        ).availableForDistribution().name,
        htmlUsesFileScheme = htmlUsesFileScheme,
        loggingEnabled = apkExportConfig?.loggingEnabled ?: false,
        targetSdkOverride = sdk.targetSdkRewrite,
        minSdkOverride = sdk.minSdkRewrite,
        nativeLaunchSceneJson = apkExportConfig?.nativeLaunchSceneJson
    )
}

private fun WebApp.buildActivationBlock(): ActivationBlock = ActivationBlock(
    enabled = activationEnabled,
    codes = getActivationCodeStrings(),
    requireEveryTime = activationRequireEveryTime,
    dialogTitle = activationDialogConfig?.title ?: "",
    dialogSubtitle = activationDialogConfig?.subtitle ?: "",
    dialogInputLabel = activationDialogConfig?.inputLabel ?: "",
    dialogButtonText = activationDialogConfig?.buttonText ?: "",
    remoteEnabled = activationRemoteConfig?.enabled ?: false,
    remoteVerifyUrl = activationRemoteConfig?.verifyUrl ?: "",
    remotePublicKey = activationRemoteConfig?.publicKeyBase64 ?: "",
    remoteOfflinePolicy = activationRemoteConfig?.offlinePolicy?.name ?: "ALLOW_CACHED",
    remoteDeliverUrl = activationRemoteConfig?.deliverUrl ?: false,
    remoteEncryptUrl = activationRemoteConfig?.encryptUrl ?: false,
    remoteAesKey = activationRemoteConfig?.aesKeyBase64 ?: "",
    remoteDeviceBound = activationRemoteConfig?.deviceBound ?: false,
    remoteTrustMode = activationRemoteConfig?.trustMode?.name ?: "SYSTEM",
    remotePinnedCertificate = activationRemoteConfig?.pinnedCertificate ?: "",
    remotePinnedCertHost = activationRemoteConfig?.pinnedCertHost ?: ""
)

private fun WebApp.buildAdBlockBlock(): AdBlockBlock = AdBlockBlock(
    enabled = adBlockEnabled,
    rules = adBlockRules,
    subscriptions = adBlockSubscriptions
)

private fun WebApp.buildAnnouncementBlock(): AnnouncementBlock = AnnouncementBlock(
    enabled = enabledAnnouncement != null,
    title = announcement?.title ?: "",
    content = announcement?.content ?: "",
    contentIsHtml = announcement?.contentIsHtml ?: false,
    link = announcement?.linkUrl ?: "",
    linkText = announcement?.linkText ?: "",
    template = announcement?.template?.name ?: AnnouncementTemplateType.MINIMAL.name,
    showOnce = announcement?.showOnce ?: true,
    requireConfirmation = announcement?.requireConfirmation ?: false,
    allowNeverShow = announcement?.allowNeverShow ?: false,
    triggerOnLaunch = announcement?.triggerOnLaunch ?: true,
    triggerOnNoNetwork = announcement?.triggerOnNoNetwork ?: false,
    triggerIntervalMinutes = announcement?.triggerIntervalMinutes ?: 0,
    version = announcement?.version ?: 1,
    triggerIntervalIncludeLaunch = announcement?.triggerIntervalIncludeLaunch ?: false,
    showIcon = announcement?.showIcon ?: true,
    hasCustomIcon = !announcement?.customIconPath.isNullOrBlank()
)

internal fun buildExportInjectScripts(
    config: com.webtoapp.data.model.WebViewConfig,
    context: Context?
): List<com.webtoapp.data.model.UserScript> = buildList {
    if (config.enableKernelDisguise &&
        config.kernelDisguiseLevel != com.webtoapp.data.model.KernelDisguiseLevel.BASIC
    ) {
        add(com.webtoapp.data.model.UserScript(
            name = "__kernel__",
            code = com.webtoapp.core.kernel.BrowserKernel.getBuildTimeKernelJs(),
            enabled = true,
            runAt = com.webtoapp.data.model.ScriptRunTime.DOCUMENT_START
        ))
    }
    if (config.performanceOptimization) {
        add(com.webtoapp.data.model.UserScript(
            name = "__perf_start__",
            code = com.webtoapp.core.perf.NativePerfEngine.getPerfJsStart(),
            enabled = true,
            runAt = com.webtoapp.data.model.ScriptRunTime.DOCUMENT_START
        ))
        add(com.webtoapp.data.model.UserScript(
            name = "__perf_end__",
            code = com.webtoapp.core.perf.NativePerfEngine.getPerfJsEnd(),
            enabled = true,
            runAt = com.webtoapp.data.model.ScriptRunTime.DOCUMENT_END
        ))
    }
    val userScripts = if (context != null && config.injectScripts.any {
            com.webtoapp.core.script.UserScriptStorage.isFileReference(it.code)
        }) {
        com.webtoapp.core.script.UserScriptStorage.internalizeScripts(context, config.injectScripts)
    } else {
        config.injectScripts
    }
    addAll(userScripts)
}

private fun com.webtoapp.data.model.WebViewConfig.toWebViewBlock(context: Context?): WebViewBlock {
    val resolvedInjectScripts = buildExportInjectScripts(this, context)

    return WebViewBlock(
        javaScriptEnabled = javaScriptEnabled,
        domStorageEnabled = domStorageEnabled,
        allowFileAccess = allowFileAccess,
        allowFileAccessFromFileURLs = allowFileAccessFromFileURLs,
        allowUniversalAccessFromFileURLs = allowUniversalAccessFromFileURLs,
        allowContentAccess = allowContentAccess,
        cacheEnabled = cacheEnabled,
        clearBrowsingDataOnLaunch = clearBrowsingDataOnLaunch,
        browserLaunch = browserLaunch,
        systemAutofillEnabled = systemAutofillEnabled,
        webViewLoginsEnabled = webViewLoginsEnabled,
        geckoLoginsEnabled = geckoLoginsEnabled,
        clientCertificateAuthEnabled = clientCertificateAuthEnabled,
        zoomEnabled = zoomEnabled,
        desktopMode = desktopMode,
        userAgent = userAgent,
        userAgentMode = userAgentMode.name,
        customUserAgent = customUserAgent,
        hideToolbar = hideToolbar,
        browserToolbarEnabled = browserToolbarEnabled,
        toolbarShowTitle = toolbarShowTitle,
        toolbarShowUrl = toolbarShowUrl,
        toolbarShowBack = toolbarShowBack,
        toolbarShowForward = toolbarShowForward,
        toolbarShowRefresh = toolbarShowRefresh,
        toolbarShowConsole = toolbarShowConsole,
        toolbarShowFind = toolbarShowFind,
        hidePluginFloatingButton = hidePluginFloatingButton,
        showStatusBarInFullscreen = showStatusBarInFullscreen,
        hideStatusBarInVideoFullscreen = hideStatusBarInVideoFullscreen,
        showNavigationBarInFullscreen = showNavigationBarInFullscreen,
        showToolbarInFullscreen = showToolbarInFullscreen,
        displayCutoutMode = displayCutoutMode.name,
        fullscreenContentPaddingDp = fullscreenContentPaddingDp,
        fullscreenContentPaddingTopDp = fullscreenContentPaddingTopDp,
        fullscreenContentPaddingBottomDp = fullscreenContentPaddingBottomDp,
        fullscreenContentPaddingStartDp = fullscreenContentPaddingStartDp,
        fullscreenContentPaddingEndDp = fullscreenContentPaddingEndDp,
        landscapeMode = landscapeMode,
        orientationMode = orientationMode.name,
        injectScripts = resolvedInjectScripts,
        longPressMenuEnabled = longPressMenuEnabled,
        longPressMenuStyle = longPressMenuStyle.name,
        longPressHapticOnActionOnly = longPressHapticOnActionOnly,

        popupBlockerEnabled = popupBlockerEnabled,
        openExternalLinks = openExternalLinks,
        openTappedLinksInBrowser = openTappedLinksInBrowser,
        showFloatingBackButton = showFloatingBackButton,
        backButtonBehavior = backButtonBehavior,
        controlAccent = controlAccent,
        virtualController = virtualController,
        forwardVolumeKeys = forwardVolumeKeys,
        consumeVolumeKeys = consumeVolumeKeys,
        mediaAlbumName = mediaAlbumName,
        swipeRefreshEnabled = swipeRefreshEnabled,
        swipeRefreshZone = swipeRefreshZone.name,
        overscrollEffectEnabled = overscrollEffectEnabled,
        fullscreenEnabled = fullscreenEnabled,
        performanceOptimization = performanceOptimization,
        pwaOfflineEnabled = pwaOfflineEnabled,
        pwaOfflineStrategy = pwaOfflineStrategy,
        staticAssetPackEnabled = staticAssetPackEnabled,
        staticAssetPackMaxAgeDays = staticAssetPackMaxAgeDays,
        staticAssetPackIncludeImages = staticAssetPackIncludeImages,
        staticAssetPackIncludeCdn = staticAssetPackIncludeCdn,
        staticAssetPackMaxTotalSizeMb = staticAssetPackMaxTotalSizeMb,
        keyboardAdjustMode = keyboardAdjustMode.name,
        downloadEnabled = downloadEnabled,
        openDownloadedApks = openDownloadedApks,
        downloadLocationMode = downloadLocationMode.name,
        customDownloadDirUri = customDownloadDirUri,
        antiCapture = antiCapture
    )
}

private fun WebApp.buildWebViewBlock(context: Context?): WebViewBlock {
    val block = webViewConfig.resolvedBrowserSettings().toWebViewBlock(context)
    val needsFileAccess = appType == com.webtoapp.data.model.AppType.HTML ||
        appType == com.webtoapp.data.model.AppType.FRONTEND ||
        computeHtmlUsesFileScheme(context)
    return if (needsFileAccess && !block.allowFileAccess) {
        block.copy(allowFileAccess = true)
    } else {
        block
    }
}

internal fun WebApp.withPreviewBrowserSettings(): WebApp {
    val project = unifyBrowserContent()
    val web = project.runtimeBrowserSettings()
    return project.copy(webViewConfig = web.copy(injectScripts = buildExportInjectScripts(web, null)))
}

private fun WebApp.runtimeBrowserSettings(): WebViewConfig {
    val web = webViewConfig.resolvedBrowserSettings()
    val notification = exportsWebNotificationPolyfill()
    val reading = web.readingPolicy(appType == AppType.WEB).mode
    return web.copy(
        enableScrollMemory = reading.onReturn,
        resumeLastPageOnLaunch = reading.onLaunch,
        enableNotificationPolyfill = notification,
        nativeBridgeCapabilities = web.notificationCapabilities(notification)
    )
}

private fun WebApp.exportsWebNotificationPolyfill(): Boolean =
    webViewConfig.legacyNotifications || apkExportConfig?.notificationEnabled == true

private fun WebApp.buildWebViewBehaviorBlock(): WebViewBehaviorBlock {
    val webViewConfig = runtimeBrowserSettings()
    val notices = webViewConfig.nativeBridgeCapabilities
    return WebViewBehaviorBlock(
    initialScale = webViewConfig.initialScale,
    pageZoomPercent = webViewConfig.pageZoomPercent,
    pageZoomBasisPoints = webViewConfig.pageZoomBasisPoints,
    textZoomPercent = webViewConfig.textZoomPercent,
    viewportMode = webViewConfig.viewportMode.name,
    customViewportWidth = webViewConfig.customViewportWidth,
    newWindowBehavior = webViewConfig.newWindowBehavior.name,
    enablePaymentSchemes = webViewConfig.enablePaymentSchemes,
    enableShareBridge = webViewConfig.enableShareBridge,
    enableZoomPolyfill = webViewConfig.enableZoomPolyfill,
    enableCrossOriginIsolation = webViewConfig.enableCrossOriginIsolation,
    hideUrlPreview = webViewConfig.hideUrlPreview,
    decodeBase64DeepLinks = webViewConfig.decodeBase64DeepLinks,
    decodeBase64Mode = webViewConfig.decodeBase64Mode.name,
    mediaAutoplayEnabled = webViewConfig.mediaAutoplayEnabled,
    mediaAutoplayScope = webViewConfig.mediaAutoplayScope.name,
    acceptThirdPartyCookies = webViewConfig.acceptThirdPartyCookies,
    thirdPartyCookieMode = webViewConfig.thirdPartyCookieMode.name,
    enableKernelDisguise = webViewConfig.enableKernelDisguise,
    kernelDisguiseLevel = webViewConfig.kernelDisguiseLevel.name,
    kernelFlavor = webViewConfig.kernelFlavor.name,
    enableImageRepair = webViewConfig.enableImageRepair,
    enableScrollMemory = webViewConfig.enableScrollMemory,
    enableBackStatePreservation = webViewConfig.enableBackStatePreservation,
    resumeLastPageOnLaunch = webViewConfig.resumeLastPageOnLaunch,
    followSystemDarkMode = webViewConfig.followSystemDarkMode,
    enableClipboardPolyfill = webViewConfig.enableClipboardPolyfill,
    enableNotificationPolyfill = webViewConfig.enableNotificationPolyfill,
    geolocationEnabled = webViewConfig.geolocationEnabled,
    geolocationAccuracy = webViewConfig.geolocationAccuracy.name,
    geolocationPolicy = webViewConfig.geolocationPolicy.name,
    enableOrientationPolyfill = webViewConfig.enableOrientationPolyfill,
    enableCompatPolyfills = webViewConfig.enableCompatPolyfills,
    enableNativeBridge = webViewConfig.enableNativeBridge,
    nativeBridgeClipboard = webViewConfig.nativeBridgeCapabilities.clipboard,
    nativeBridgeVibration = webViewConfig.nativeBridgeCapabilities.vibration,
    nativeBridgeGeolocation = webViewConfig.nativeBridgeCapabilities.geolocation,
    nativeBridgeBrightness = webViewConfig.nativeBridgeCapabilities.brightness,
    nativeBridgeNotification = notices.notification,
    nativeBridgeNotificationScheduled = notices.notificationScheduled,
    nativeBridgeNotificationPersistent = notices.notificationPersistent,
    nativeBridgeDownload = webViewConfig.nativeBridgeCapabilities.download,
    nativeBridgePrivateNetwork = webViewConfig.nativeBridgeCapabilities.privateNetwork,
    nativeBridgeScreenWake = webViewConfig.nativeBridgeCapabilities.screenWake,
    nativeBridgeOpenExternal = webViewConfig.nativeBridgeCapabilities.openExternal,
    nativeBridgeDeviceInfo = webViewConfig.nativeBridgeCapabilities.deviceInfo,
    nativeBridgeSecurityInfo = webViewConfig.nativeBridgeCapabilities.securityInfo,
    nativeBridgeNetworkInfo = webViewConfig.nativeBridgeCapabilities.networkInfo,
    nativeBridgeToast = webViewConfig.nativeBridgeCapabilities.toast,
    nativeBridgeLogging = webViewConfig.nativeBridgeCapabilities.logging,
    nativeBridgeFindInPage = webViewConfig.nativeBridgeCapabilities.findInPage,
    nativeBridgeOrientation = webViewConfig.nativeBridgeCapabilities.orientation,
    nativeBridgeFullscreen = webViewConfig.nativeBridgeCapabilities.fullscreen,
    nativeBridgePrint = webViewConfig.nativeBridgeCapabilities.print,
    nativeBridgeGoogleSignIn = webViewConfig.nativeBridgeCapabilities.googleSignIn,
    nativeBridgeGoogleSignInClientId = webViewConfig.nativeBridgeCapabilities.googleSignInClientId,
    nativeBridgeDirectory = webViewConfig.nativeBridgeCapabilities.directory,
    javaScriptCanOpenWindows = webViewConfig.javaScriptCanOpenWindows,
    jsOpenWindowsPolicy = webViewConfig.jsOpenWindowsPolicy.name,
    databaseEnabled = webViewConfig.databaseEnabled,
    enableCookiePersistence = webViewConfig.enableCookiePersistence,
    enablePrivateNetworkBridge = webViewConfig.enablePrivateNetworkBridge,
    privateNetworkScope = webViewConfig.privateNetworkScope.name,
    enableCorsBypass = webViewConfig.enableCorsBypass,
    allowMixedContent = webViewConfig.allowMixedContent,
    mixedContentMode = webViewConfig.mixedContentMode.name,
    enableBlobDownloadInterception = webViewConfig.enableBlobDownloadInterception,
    blobInterceptScope = webViewConfig.blobInterceptScope.name,
    blobInterceptThresholdMb = webViewConfig.blobInterceptThresholdMb,
    enablePrintBridge = webViewConfig.enablePrintBridge,
    enableMediaSession = webViewConfig.enableMediaSession,
    backgroundMediaPlayback = webViewConfig.backgroundMediaPlayback,
    enableCloudflareCompat = webViewConfig.enableCloudflareCompat,
    cloudflareCompatMode = webViewConfig.cloudflareCompatMode.name,
    primeUserActivation = webViewConfig.primeUserActivation,
    primeUserActivationMode = webViewConfig.primeUserActivationMode.name,
    primeUserActivationTiming = webViewConfig.primeUserActivationTiming.name,
    fullscreenVideoOrientation = webViewConfig.fullscreenVideoOrientation.name,
    failoverEnabled = webViewConfig.failoverEnabled,
    failoverUrls = webViewConfig.failoverUrls,
    failoverTriggerNetworkError = webViewConfig.failoverTriggers.networkError,
    failoverTriggerHttp5xx = webViewConfig.failoverTriggers.http5xx,
    failoverTriggerHttp4xx = webViewConfig.failoverTriggers.http4xx,
    failoverTriggerTimeout = webViewConfig.failoverTriggers.timeout,
    failoverTimeoutSeconds = webViewConfig.failoverTimeoutSeconds,

    autoRefreshEnabled = webViewConfig.autoRefreshEnabled,
    autoRefreshIntervalSec = webViewConfig.autoRefreshIntervalSec,
    autoRefreshShowCountdown = webViewConfig.autoRefreshShowCountdown
)
}

private fun WebApp.buildScreenAwakeBlock(): ScreenAwakeBlock = ScreenAwakeBlock(
    keepScreenOn = webViewConfig.awakeMode == ScreenAwakeMode.ALWAYS,
    mode = webViewConfig.awakeMode.name,
    timeoutMinutes = webViewConfig.screenAwakeTimeoutMinutes.coerceIn(1, 1440),
    brightness = webViewConfig.screenBrightness
)

private fun WebApp.buildStatusBarBlock(): StatusBarBlock = StatusBarBlock(
    colorMode = webViewConfig.statusBarColorMode.name,
    color = webViewConfig.statusBarColor,
    darkIcons = webViewConfig.statusBarDarkIcons,
    backgroundType = webViewConfig.statusBarBackgroundType.name,
    backgroundImage = webViewConfig.statusBarBackgroundImage,
    backgroundAlpha = webViewConfig.statusBarBackgroundAlpha,
    heightDp = webViewConfig.statusBarHeightDp,
    colorModeDark = webViewConfig.statusBarColorModeDark.name,
    colorDark = webViewConfig.statusBarColorDark,
    darkIconsDark = webViewConfig.statusBarDarkIconsDark,
    backgroundTypeDark = webViewConfig.statusBarBackgroundTypeDark.name,
    backgroundImageDark = webViewConfig.statusBarBackgroundImageDark,
    backgroundAlphaDark = webViewConfig.statusBarBackgroundAlphaDark
)

private fun WebApp.buildFloatingWindowBlock(): FloatingWindowBlock {
    val fw = webViewConfig.floatingWindowConfig
    return FloatingWindowBlock(
        enabled = fw.enabled,
        windowSizePercent = fw.windowSizePercent,
        widthPercent = fw.widthPercent,
        heightPercent = fw.heightPercent,
        lockAspectRatio = fw.lockAspectRatio,
        aspectRatioMode = fw.aspectRatioMode.name,
        customAspectRatioWidth = fw.customAspectRatioWidth,
        customAspectRatioHeight = fw.customAspectRatioHeight,
        opacity = fw.opacity,
        cornerRadius = fw.cornerRadius,
        borderStyle = fw.borderStyle.name,
        minimizedIconPath = fw.minimizedIconPath,
        minimizedIconSizePercent = fw.minimizedIconSizePercent,
        minimizedIconEdgeDocking = fw.minimizedIconEdgeDocking,
        showTitleBar = fw.showTitleBar,
        autoHideTitleBar = fw.autoHideTitleBar,
        startMinimized = fw.startMinimized,
        rememberPosition = fw.rememberPosition,
        edgeSnapping = fw.edgeSnapping,
        showResizeHandle = fw.showResizeHandle,
        lockPosition = fw.lockPosition
    )
}

private fun WebViewConfig.buildProxyBlock(): ProxyBlock = ProxyBlock(
    mode = this.proxyMode,
    host = this.proxyHost,
    port = this.proxyPort,
    type = this.proxyType,
    pacUrl = this.pacUrl,
    bypassRules = this.proxyBypassRules,
    username = this.proxyUsername,
    password = this.proxyPassword,
    hostsMappingEnabled = this.hostsMappingEnabled,
    hostsMappings = this.hostsMappings
)

private fun WebApp.buildDnsBlock(): DnsBlock = DnsBlock(
    mode = webViewConfig.dnsMode,
    config = DnsApkConfig(
        provider = webViewConfig.dnsConfig.provider,
        customDohUrl = webViewConfig.dnsConfig.customDohUrl,
        dohMode = webViewConfig.dnsConfig.dohMode,
        bypassSystemDns = webViewConfig.dnsConfig.bypassSystemDns,
        echEnabled = webViewConfig.dnsConfig.echEnabled
    )
)

private fun WebViewConfig.buildTlsFingerprintBlock(): TlsFingerprintBlock = TlsFingerprintBlock(
    enabled = this.tlsFingerprintEnabled,
    template = this.tlsFingerprintTemplate,
    customCipherSuites = this.tlsFingerprintCustomCiphers,
    forceHttp3 = this.forceHttp3
)

private fun WebApp.buildErrorPageBlock(preview: Boolean): ErrorPageBlock {
    val ep = webViewConfig.errorPageConfig
    return ErrorPageBlock(
        mode = ep.mode.name,
        builtInStyle = ep.builtInStyle.name,
        showMiniGame = ep.showMiniGame,
        miniGameType = ep.miniGameType.name,
        autoRetrySeconds = ep.autoRetrySeconds,
        customHtml = ep.customHtml ?: "",
        customMediaPath = if (preview) ep.customMediaPath.orEmpty() else resolveErrorPageMediaPath(ep.customMediaPath),
        retryButtonText = ep.retryButtonText,
        showHttp4xxErrorUi = ep.showHttp4xxErrorUi,
        showHttp5xxErrorUi = ep.showHttp5xxErrorUi,
        showNetworkErrorUi = ep.showNetworkErrorUi,
        showSslErrorUi = ep.showSslErrorUi,
        showRenderCrashErrorUi = ep.showRenderCrashErrorUi,
        ignoreSslErrors = ep.ignoreSslErrors
    )
}

private fun resolveErrorPageMediaPath(path: String?): String {
    if (path.isNullOrBlank()) return ""
    if (path.startsWith("data:") || path.startsWith("http://") ||
        path.startsWith("https://") || path.startsWith("file://")) return path
    return try {
        val file = java.io.File(path)
        if (!file.exists() || !file.canRead()) return ""
        val isVideo = path.endsWith(".mp4") || path.endsWith(".webm")
        if (!isVideo && file.length() <= 2L * 1024 * 1024) {
            val base64 = android.util.Base64.encodeToString(file.readBytes(), android.util.Base64.NO_WRAP)
            "data:image/png;base64,$base64"
        } else {
            val ext = if (isVideo) {
                if (path.endsWith(".webm")) "webm" else "mp4"
            } else {
                "png"
            }
            "file:///android_asset/error_page_media.$ext"
        }
    } catch (e: Exception) {
        AppLogger.w("ApkBuilder", "Failed to resolve error page media: ${e.message}")
        ""
    }
}

private fun WebApp.buildSplashBlock(): SplashBlock = SplashBlock(
    enabled = splashEnabled,
    type = splashConfig?.type?.name ?: "IMAGE",
    duration = splashConfig?.duration ?: 3,
    clickToSkip = splashConfig?.clickToSkip ?: true,
    videoStartMs = splashConfig?.videoStartMs ?: 0L,
    videoEndMs = splashConfig?.videoEndMs ?: 5000L,
    landscape = splashConfig?.orientation == com.webtoapp.data.model.SplashOrientation.LANDSCAPE,
    fillScreen = splashConfig?.fillScreen ?: true,
    enableAudio = splashConfig?.enableAudio ?: false,
    showCountdown = splashConfig?.showCountdown ?: true,
    lottie = splashConfig?.lottie ?: com.webtoapp.data.model.LottieSplashOptions()
)

private fun WebApp.buildMediaBlock(): MediaBlock = MediaBlock(
    enableAudio = mediaConfig?.enableAudio ?: true,
    loop = mediaConfig?.loop ?: true,
    autoPlay = mediaConfig?.autoPlay ?: true,
    fillScreen = mediaConfig?.fillScreen ?: true,
    landscape = mediaConfig?.orientation == com.webtoapp.data.model.SplashOrientation.LANDSCAPE,
    keepScreenOn = mediaConfig?.keepScreenOn ?: true,
    backgroundColor = mediaConfig?.backgroundColor ?: "#000000"
)

private fun com.webtoapp.data.model.HtmlConfig?.toHtmlBlock(): HtmlBlock = HtmlBlock(
    entryFile = this?.getValidEntryFile() ?: "index.html",
    enableJavaScript = this?.enableJavaScript ?: true,
    enableLocalStorage = this?.enableLocalStorage ?: true,
    backgroundColor = this?.backgroundColor ?: "#FFFFFF",
    loadMode = this?.loadMode?.name ?: HtmlLoadMode.AUTO.name,
    port = this?.port ?: 0,
    portConflictMode = this?.portConflictMode?.name ?: "AUTO_KILL"
)

private fun WebApp.buildHtmlBlock(): HtmlBlock = htmlConfig.toHtmlBlock()

private fun WebApp.buildGalleryBlock(): GalleryBlock {
    val config = galleryConfig
    val items = config?.takeUnless { it.useDeviceFolder }?.getSortedItems()?.mapIndexed { index, item ->
        val ext = if (item.type == com.webtoapp.data.model.GalleryItemType.VIDEO) "mp4" else "png"
        GalleryShellItemConfig(
            id = item.id,
            assetPath = "gallery/item_$index.$ext",
            type = item.type.name,
            name = item.name,
            duration = item.duration,
            thumbnailPath = if (item.thumbnailPath != null) "gallery/thumb_$index.jpg" else null,
            sortIndex = item.sortIndex,
            createdAt = item.createdAt,
            categoryId = item.categoryId
        )
    } ?: emptyList()
    return GalleryBlock(
        items = items,
        playMode = galleryConfig?.playMode?.name ?: "SEQUENTIAL",
        imageInterval = galleryConfig?.imageInterval ?: 3,
        loop = galleryConfig?.loop ?: true,
        autoPlay = galleryConfig?.autoPlay ?: false,
        backgroundColor = galleryConfig?.backgroundColor ?: "#000000",
        showThumbnailBar = galleryConfig?.showThumbnailBar ?: true,
        showMediaInfo = galleryConfig?.showMediaInfo ?: true,
        orientation = galleryConfig?.orientation?.name ?: "PORTRAIT",
        enableAudio = galleryConfig?.enableAudio ?: true,
        videoAutoNext = galleryConfig?.videoAutoNext ?: true,
        shuffleOnLoop = galleryConfig?.shuffleOnLoop ?: false,
        defaultView = galleryConfig?.defaultView?.name ?: "GRID",
        gridColumns = galleryConfig?.gridColumns ?: 3,
        sortOrder = galleryConfig?.sortOrder?.name ?: "CUSTOM",
        rememberPosition = galleryConfig?.rememberPosition ?: true,
        useDeviceFolder = config?.useDeviceFolder == true,
        categories = config?.categories.orEmpty()
    )
}

internal fun WebApp.orderedBgmTracks(): List<BgmItem> =
    bgmConfig?.playlist.orEmpty().sortedBy { it.sortOrder }

internal fun WebApp.previewBgmConfig(tracks: List<BgmItem>): ShellConfig {
    val block = buildBgmBlock(tracks)
    return ShellConfig(
        bgmEnabled = block.enabled,
        bgmPlaylist = block.playlist,
        bgmPlayMode = block.playMode,
        bgmVolume = block.volume,
        bgmAutoPlay = block.autoPlay,
        bgmShowLyrics = block.showLyrics,
        bgmLrcTheme = block.lrcTheme,
        bgmShowFloatingPlayer = block.showFloatingPlayer,
        bgmShowNotificationPlayer = block.showNotificationPlayer
    )
}

private fun WebApp.buildBgmBlock(tracks: List<BgmItem> = orderedBgmTracks()): BgmBlock {
    val playlist = tracks.mapIndexed { index, item ->
        val coverExt = item.coverPath?.let { path ->
            val raw = when {
                path.startsWith("asset:///") -> path.substringAfterLast('.', "jpg")
                else -> java.io.File(path).extension
            }.lowercase().ifBlank { "jpg" }
            when (raw) {
                "jpeg", "jpe", "jfif" -> "jpg"
                "png", "jpg", "webp", "gif", "bmp", "heic", "heif" -> raw
                else -> "jpg"
            }
        }
        BgmShellItem(
            id = item.id,
            name = item.name,
            assetPath = "bgm/bgm_$index.mp3",
            lrcAssetPath = if (!item.lrcData?.lines.isNullOrEmpty()) "bgm/bgm_$index.lrc" else null,
            coverAssetPath = coverExt?.let { "bgm/bgm_$index.$it" },
            sortOrder = item.sortOrder
        )
    }
    val theme = bgmConfig?.let { PresetLrcThemes.resolve(it.lrcTheme) }?.let {
        LrcShellTheme(
            id = it.id,
            name = it.name,
            fontFamily = it.fontFamily,
            fontSize = it.fontSize,
            textColor = it.textColor,
            highlightColor = it.highlightColor,
            backgroundColor = it.backgroundColor,
            strokeColor = it.strokeColor,
            strokeWidth = it.strokeWidth,
            shadowEnabled = it.shadowEnabled,
            animationType = it.animationType.name,
            position = it.position.name,
            showTranslation = it.showTranslation
        )
    }
    return BgmBlock(
        enabled = bgmEnabled,
        playlist = playlist,
        playMode = bgmConfig?.playMode?.name ?: "LOOP",
        volume = bgmConfig?.volume ?: 0.5f,
        autoPlay = bgmConfig?.autoPlay ?: true,
        showLyrics = bgmConfig?.showLyrics ?: true,
        lrcTheme = theme,
        showFloatingPlayer = bgmConfig?.showFloatingPlayer != false,
        showNotificationPlayer = bgmConfig?.showNotificationPlayer != false
    )
}

internal fun WebApp.buildTranslateBlock(): TranslateBlock = TranslateBlock(
    enabled = translateEnabled,
    targetLanguage = translateConfig?.targetLanguage?.code ?: "zh-CN",
    showButton = translateConfig?.showFloatingButton ?: true,
    autoOnLoad = translateConfig?.autoTranslateOnLoad ?: true,
    preferredEngine = translateConfig?.preferredEngine?.name ?: "AUTO"
)

private fun WebApp.buildPluginBlock(context: Context?): PluginBlock = PluginBlock(
    enabled = pluginsEnabled,
    pluginIds = pluginIds,
    embeddedPlugins = emptyList(),
    entryStyle = com.webtoapp.core.plugin.PluginEntryStyle.TOOLBAR.name,
    panelStyle = com.webtoapp.core.plugin.PluginPanelStyle.BOTTOM_SHEET.name
)

private fun WebApp.buildAutoStartBlock(): AutoStartBlock = AutoStartBlock(
    enabled = false,
    bootStartEnabled = autoStartConfig?.bootStartEnabled ?: false,
    scheduledStartEnabled = autoStartConfig?.scheduledStartEnabled ?: false,
    scheduledTime = autoStartConfig?.scheduledTime ?: "08:00",
    scheduledDays = autoStartConfig?.scheduledDays ?: listOf(1, 2, 3, 4, 5, 6, 7),
    scheduledRepeat = autoStartConfig?.scheduledRepeat ?: true,
    bootDelay = autoStartConfig?.bootDelay ?: 5000L
)

private fun WebApp.buildOptionalServicesBlock(): OptionalServicesBlock = OptionalServicesBlock(
    resourceOptimizationEnabled = apkExportConfig?.performanceOptimization == true,
    resourceOptimizationConfig = apkExportConfig?.performanceConfig,
    isolationEnabled = apkExportConfig?.isolationConfig?.enabled ?: false,
    isolationConfig = apkExportConfig?.isolationConfig,
    backgroundRunEnabled = apkExportConfig?.backgroundRunEnabled ?: false,
    backgroundRunConfig = apkExportConfig?.backgroundRunConfig?.let {
        BackgroundRunConfig(
            notificationTitle = it.notificationTitle,
            notificationContent = it.notificationContent,
            keepCpuAwake = it.keepCpuAwake
        )
    },
    notificationEnabled = exportsWebNotificationPolyfill(),
    notificationConfig = SmartNotificationExport(apkExportConfig).config?.let {
        NotificationConfig(
            type = SmartNotificationExport.TYPE,
            pollUrl = it.pollUrl,
            pollIntervalMinutes = it.pollIntervalMinutes,
            pollMethod = it.pollMethod,
            pollHeaders = it.pollHeaders,
            clickUrl = it.clickUrl,
            wsUrl = it.wsUrl,
            wsHeaders = it.wsHeaders,
            registerUrl = it.registerUrl,
            registerHeaders = it.registerHeaders,
            authToken = it.authToken,
            background = it.background,
            detectUnread = it.detectUnread,
            sound = it.sound,
            vibration = it.vibration,
            badge = it.badge,
            openLinks = it.openLinks
        )
    },
    hardeningEnabled = apkExportConfig?.encryptionConfig?.enabled ?: false,
    hardeningThreatResponse = (apkExportConfig?.encryptionConfig?.threatResponse
        ?: com.webtoapp.data.model.ApkEncryptionConfig.ThreatResponse.LOG_ONLY).name
)

private fun WebApp.buildDisguiseBlock(): DisguiseBlock = DisguiseBlock(
    browserDisguiseConfig = browserDisguiseConfig,
    deviceDisguiseConfig = deviceDisguiseConfig
)

private fun WebApp.buildDeepLinkBlock(packageName: String): DeepLinkBlock = DeepLinkBlock(
    enabled = apkExportConfig?.deepLinkEnabled ?: false,
    hosts = buildOAuthReturnHosts(
        url = url,
        customHosts = apkExportConfig?.customDeepLinkHosts ?: emptyList(),
        includeCustomHosts = apkExportConfig?.deepLinkEnabled == true
    ),
    schemes = buildOAuthReturnSchemes(
        packageName = packageName,
        appType = appType,
        enableAppReturn = webViewConfig.enableAppReturn,
        customSchemes = webViewConfig.customAppReturnSchemes
    )
)

private fun WebApp.buildShareReceiveBlock(): ShareReceiveBlock {
    val images = webViewConfig.receiveShareImages
    val text = webViewConfig.receiveShareText
    val mimeTypes = buildList {
        if (images) add(com.webtoapp.core.share.ShareReceiveContract.MIME_IMAGES)
        if (text) add(com.webtoapp.core.share.ShareReceiveContract.MIME_TEXT)
    }
    return ShareReceiveBlock(
        enabled = mimeTypes.isNotEmpty(),
        images = images,
        text = text,
        deliveryMode = webViewConfig.shareDeliveryMode.name,
        promptBeforeUse = webViewConfig.sharePromptBeforeUse,
        showReceivedToast = webViewConfig.shareShowReceivedToast,
        mimeTypes = mimeTypes
    )
}

private fun WebApp.buildOpenWithBlock(): OpenWithBlock =
    OpenWithBlock(enabled = webViewConfig.openWithEnabled)

private fun WebApp.buildWordpressBlock(): WordpressBlock = WordpressBlock(
    siteTitle = wordpressConfig?.siteTitle ?: "",
    adminUser = wordpressConfig?.adminUser ?: "admin",
    adminEmail = wordpressConfig?.adminEmail ?: "",
    adminPassword = wordpressConfig?.adminPassword ?: "admin",
    themeName = wordpressConfig?.themeName ?: "",
    plugins = wordpressConfig?.plugins ?: emptyList(),
    activePlugins = wordpressConfig?.activePlugins ?: emptyList(),
    permalinkStructure = wordpressConfig?.permalinkStructure ?: "/%postname%/",
    siteLanguage = wordpressConfig?.siteLanguage ?: "zh_CN",
    autoInstall = wordpressConfig?.autoInstall ?: true,
    phpPort = wordpressConfig?.phpPort ?: 0,
    portConflictMode = wordpressConfig?.portConflictMode?.name ?: "AUTO_KILL",
    customPhpExtensions = wordpressConfig?.customPhpExtensions ?: emptyList()
)

private fun WebApp.buildNodejsBlock(): NodejsBlock = NodejsBlock(
    mode = nodejsConfig?.buildMode?.name ?: "STATIC",
    port = nodejsConfig?.serverPort ?: 0,
    portConflictMode = nodejsConfig?.portConflictMode?.name ?: "AUTO_KILL",
    entryFile = nodejsConfig?.entryFile ?: "",
    envVars = nodejsConfig?.envVars ?: emptyMap(),
    customNodeExtensions = nodejsConfig?.customNodeExtensions ?: emptyList()
)

private fun WebApp.buildPhpAppBlock(): PhpAppBlock = PhpAppBlock(
    framework = phpAppConfig?.framework ?: "",
    documentRoot = phpAppConfig?.documentRoot ?: "",
    entryFile = phpAppConfig?.entryFile ?: "index.php",
    port = phpAppConfig?.phpPort ?: 0,
    portConflictMode = phpAppConfig?.portConflictMode?.name ?: "AUTO_KILL",
    envVars = phpAppConfig?.envVars ?: emptyMap(),
    phpExtensions = phpAppConfig?.phpExtensions ?: emptyMap(),
    customPhpExtensions = phpAppConfig?.customPhpExtensions ?: emptyList()
)

private fun WebApp.buildPythonAppBlock(): PythonAppBlock = PythonAppBlock(
    framework = pythonAppConfig?.framework ?: "",
    entryFile = pythonAppConfig?.entryFile ?: "app.py",
    entryModule = pythonAppConfig?.entryModule ?: "",
    serverType = pythonAppConfig?.serverType ?: "builtin",
    port = pythonAppConfig?.serverPort ?: 0,
    portConflictMode = pythonAppConfig?.portConflictMode?.name ?: "AUTO_KILL",
    envVars = pythonAppConfig?.envVars ?: emptyMap(),
    customPythonExtensions = pythonAppConfig?.customPythonExtensions ?: emptyList()
)

private fun WebApp.buildGoAppBlock(): GoAppBlock = GoAppBlock(
    framework = goAppConfig?.framework ?: "",
    binaryName = goAppConfig?.binaryName ?: "",
    targetArch = goAppConfig?.targetArch ?: "arm64-v8a",
    port = goAppConfig?.serverPort ?: 0,
    portConflictMode = goAppConfig?.portConflictMode?.name ?: "AUTO_KILL",
    staticDir = goAppConfig?.staticDir ?: "",
    envVars = goAppConfig?.envVars ?: emptyMap()
)

private fun extractHostsFromUrl(url: String, customHosts: List<String> = emptyList()): List<String> {

    val secondLevelTlds = setOf(
        "co.uk", "org.uk", "ac.uk", "gov.uk",
        "com.au", "net.au", "org.au", "edu.au",
        "co.jp", "or.jp", "ne.jp", "ac.jp",
        "com.cn", "net.cn", "org.cn", "edu.cn",
        "com.br", "org.br", "net.br",
        "co.kr", "or.kr", "ne.kr",
        "co.in", "net.in", "org.in",
        "com.tw", "org.tw", "net.tw",
        "co.nz", "org.nz", "net.nz",
        "com.hk", "org.hk", "net.hk",
        "com.sg", "org.sg", "net.sg",
        "co.za", "org.za", "net.za",
        "com.mx", "org.mx", "net.mx",
        "com.ar", "org.ar", "net.ar",
        "co.id", "or.id", "web.id",
        "com.my", "org.my", "net.my",
        "co.th", "or.th", "in.th"
    )

    fun getApexDomain(host: String): String {
        val parts = host.split(".")
        if (parts.size <= 2) return host
        val lastTwo = parts.takeLast(2).joinToString(".")
        return if (lastTwo in secondLevelTlds && parts.size > 2) {
            parts.takeLast(3).joinToString(".")
        } else {
            lastTwo
        }
    }

    val hosts = mutableSetOf<String>()
    try {
        val uri = android.net.Uri.parse(url)
        val host = uri.host?.lowercase()
        if (!host.isNullOrBlank() && host != "localhost" && !host.matches(Regex("^\\d+\\.\\d+\\.\\d+\\.\\d+$"))) {
            hosts.add(host)
            val apex = getApexDomain(host)

            if (host != apex) {
                hosts.add(apex)
            }

            val wwwApex = "www.$apex"
            if (host != wwwApex) {
                hosts.add(wwwApex)
            }
        }
    } catch (_: Exception) { }

    customHosts.forEach { custom ->
        val trimmed = custom.trim().lowercase()
        if (trimmed.isNotBlank() && trimmed.contains(".")) {
            hosts.add(trimmed)
        }
    }

    return hosts.toList()
}

private fun buildOAuthReturnHosts(
    url: String,
    customHosts: List<String> = emptyList(),
    includeCustomHosts: Boolean = false
): List<String> {
    return extractHostsFromUrl(
        url = url,
        customHosts = if (includeCustomHosts) customHosts else emptyList()
    )
}

private val APP_RETURN_SCHEMES = listOf(
    "mqqopensdkapi",
    "mqqopensdkapiV2",
    "mqqopensdkapiV3"
)

private fun buildOAuthReturnSchemes(
    packageName: String,
    appType: com.webtoapp.data.model.AppType,
    enableAppReturn: Boolean,
    customSchemes: List<String> = emptyList()
): List<String> {
    val schemes = mutableListOf<String>()

    if (appType == com.webtoapp.data.model.AppType.WEB) {
        val normalized = packageName.lowercase()
            .map { ch -> if (ch.isLetterOrDigit()) ch else '-' }
            .joinToString("")
            .trim('-')
        if (normalized.isNotBlank()) schemes += "wta-$normalized"
    }

    if (enableAppReturn) schemes += APP_RETURN_SCHEMES

    schemes += customSchemes
        .map { it.trim().lowercase().removeSuffix("://").removeSuffix(":").trim(':') }
        .filter { it.isNotBlank() }

    return schemes.distinct()
}

fun WebApp.getSplashMediaPath(): String? {
    return if (splashEnabled) splashConfig?.mediaPath else null
}
