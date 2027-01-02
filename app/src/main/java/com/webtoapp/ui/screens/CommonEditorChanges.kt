package com.webtoapp.ui.screens

import com.webtoapp.data.model.projectProxyMode
import com.webtoapp.data.model.ProjectProxyMode
import com.webtoapp.data.model.playbackMode
import com.webtoapp.data.model.awakeMode
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.ScreenAwakeMode
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.ui.viewmodel.EditState
import com.webtoapp.ui.viewmodel.withRuntimePermissionsSyncedFromFeatures

internal class CommonChange(
    val card: EditorConfigCard,
    val title: String,
    val detail: String?,
    val restore: EditState.(EditState) -> EditState
)

internal fun commonChanges(saved: EditState, draft: EditState): List<CommonChange> = buildList {
    fun group(
        card: EditorConfigCard,
        title: String,
        detail: String? = null,
        restore: EditState.(EditState) -> EditState
    ) {
        val restored = draft.restore(saved)
        if (restored != draft && restored.withRuntimePermissionsSyncedFromFeatures() != draft) {
            add(CommonChange(card, title, detail, restore))
        }
    }

    fun toggle(before: Boolean, after: Boolean): String? = when {
        before == after -> null
        after -> Strings.enabled
        else -> Strings.hostsSourceDisabled
    }

    group(EditorConfigCard.BASIC_INFO, Strings.labelAppName, draft.name.ifBlank { Strings.editorEmptyValue }) {
        copy(name = it.name)
    }
    group(EditorConfigCard.BASIC_INFO, Strings.labelUrl) { copy(url = it.url) }
    group(EditorConfigCard.BASIC_INFO, Strings.labelIcon) {
        copy(
            iconUri = it.iconUri, iconBitmap = it.iconBitmap, savedIconPath = it.savedIconPath,
            apkExportConfig = apkExportConfig.copy(
                iconBackgroundColor = it.apkExportConfig.iconBackgroundColor,
                preserveIconShape = it.apkExportConfig.preserveIconShape
            )
        )
    }

    val projections = mutableListOf<WebViewConfig.(WebViewConfig) -> WebViewConfig>()
    fun browser(
        card: EditorConfigCard,
        title: String,
        detail: String? = null,
        project: WebViewConfig.(WebViewConfig) -> WebViewConfig
    ) {
        projections.add(project)
        group(card, title, detail) { copy(webViewConfig = webViewConfig.project(it.webViewConfig)) }
    }

    val before = saved.webViewConfig
    val after = draft.webViewConfig
    browser(EditorConfigCard.BROWSER_TOOLBAR, Strings.browserToolbarLabel,
        toggle(before.browserToolbarEnabled, after.browserToolbarEnabled)) {
        copy(
            showFloatingBackButton = it.showFloatingBackButton,
            browserToolbarEnabled = it.browserToolbarEnabled, toolbarShowTitle = it.toolbarShowTitle,
            toolbarShowUrl = it.toolbarShowUrl, toolbarShowBack = it.toolbarShowBack,
            toolbarShowForward = it.toolbarShowForward, toolbarShowRefresh = it.toolbarShowRefresh,
            toolbarShowConsole = it.toolbarShowConsole, toolbarShowFind = it.toolbarShowFind
        )
    }
    browser(EditorConfigCard.FULLSCREEN, Strings.fullscreenMode, toggle(before.hideToolbar, after.hideToolbar)) {
        copy(
            hideToolbar = it.hideToolbar, showStatusBarInFullscreen = it.showStatusBarInFullscreen,
            showNavigationBarInFullscreen = it.showNavigationBarInFullscreen,
            displayCutoutMode = it.displayCutoutMode, statusBarHeightDp = it.statusBarHeightDp,
            statusBarColorMode = it.statusBarColorMode, statusBarColor = it.statusBarColor,
            statusBarDarkIcons = it.statusBarDarkIcons, statusBarBackgroundType = it.statusBarBackgroundType,
            statusBarBackgroundImage = it.statusBarBackgroundImage, statusBarBackgroundAlpha = it.statusBarBackgroundAlpha,
            statusBarColorModeDark = it.statusBarColorModeDark, statusBarColorDark = it.statusBarColorDark,
            statusBarDarkIconsDark = it.statusBarDarkIconsDark, statusBarBackgroundTypeDark = it.statusBarBackgroundTypeDark,
            statusBarBackgroundImageDark = it.statusBarBackgroundImageDark,
            statusBarBackgroundAlphaDark = it.statusBarBackgroundAlphaDark,
            fullscreenContentPaddingDp = it.fullscreenContentPaddingDp,
            fullscreenContentPaddingTopDp = it.fullscreenContentPaddingTopDp,
            fullscreenContentPaddingBottomDp = it.fullscreenContentPaddingBottomDp,
            fullscreenContentPaddingStartDp = it.fullscreenContentPaddingStartDp,
            fullscreenContentPaddingEndDp = it.fullscreenContentPaddingEndDp
        )
    }
    browser(EditorConfigCard.BROWSER_ADVANCED, pageLayoutTitle(), after.layoutLabel) {
        copy(
            initialScale = it.initialScale, pageZoomPercent = it.pageZoomPercent,
            pageZoomBasisPoints = it.pageZoomBasisPoints, viewportMode = it.viewportMode,
            customViewportWidth = it.customViewportWidth
        )
    }
    browser(EditorConfigCard.BROWSER_ADVANCED, manualZoomTitle(), toggle(before.zoomEnabled, after.zoomEnabled)) {
        copy(zoomEnabled = it.zoomEnabled)
    }
    browser(EditorConfigCard.BROWSER_ADVANCED, Strings.webTextSize) { copy(textZoomPercent = it.textZoomPercent) }
    browser(EditorConfigCard.BROWSER_ADVANCED, "JavaScript") {
        copy(javaScriptEnabled = it.javaScriptEnabled)
    }
    browser(EditorConfigCard.BROWSER_ADVANCED, Strings.domStorageSetting) {
        copy(domStorageEnabled = it.domStorageEnabled)
    }
    browser(EditorConfigCard.BROWSER_ADVANCED, Strings.backButtonBehaviorLabel) {
        copy(backButtonBehavior = it.backButtonBehavior, enableBackStatePreservation = it.enableBackStatePreservation)
    }
    browser(EditorConfigCard.BROWSER_ADVANCED, Strings.swipeRefreshSetting) {
        copy(swipeRefreshEnabled = it.swipeRefreshEnabled, swipeRefreshZone = it.swipeRefreshZone)
    }
    browser(EditorConfigCard.BROWSER_ADVANCED, Strings.autoRefreshSettingLabel) {
        copy(
            autoRefreshEnabled = it.autoRefreshEnabled, autoRefreshIntervalSec = it.autoRefreshIntervalSec,
            autoRefreshShowCountdown = it.autoRefreshShowCountdown
        )
    }
    browser(EditorConfigCard.BROWSER_ADVANCED, Strings.volumeKeyRouting) {
        copy(forwardVolumeKeys = it.forwardVolumeKeys, consumeVolumeKeys = it.consumeVolumeKeys)
    }
    browser(EditorConfigCard.SPECIAL, Strings.outboundShareTitle) {
        copy(enableShareBridge = it.enableShareBridge)
    }
    browser(EditorConfigCard.SPECIAL, Strings.receiveShare) {
        copy(
            receiveShareImages = it.receiveShareImages, receiveShareText = it.receiveShareText,
            shareDeliveryMode = it.shareDeliveryMode, sharePromptBeforeUse = it.sharePromptBeforeUse,
            shareShowReceivedToast = it.shareShowReceivedToast, openWithEnabled = it.openWithEnabled
        )
    }
    browser(EditorConfigCard.SPECIAL, Strings.fullscreenVideoSetting) {
        copy(fullscreenEnabled = it.fullscreenEnabled, fullscreenVideoOrientation = it.fullscreenVideoOrientation,
            hideStatusBarInVideoFullscreen = it.hideStatusBarInVideoFullscreen)
    }
    browser(EditorConfigCard.SPECIAL, Strings.nativeBridgeTitle) {
        copy(enableNativeBridge = it.enableNativeBridge)
    }
    browser(EditorConfigCard.SPECIAL, Strings.nativeBridgeCapsClipboard) {
        copy(enableClipboardPolyfill = it.enableClipboardPolyfill,
            nativeBridgeCapabilities = nativeBridgeCapabilities.copy(clipboard = it.nativeBridgeCapabilities.clipboard))
    }
    browser(EditorConfigCard.SPECIAL, Strings.nativeBridgeCapsOrientation) {
        copy(enableOrientationPolyfill = it.enableOrientationPolyfill,
            nativeBridgeCapabilities = nativeBridgeCapabilities.copy(orientation = it.nativeBridgeCapabilities.orientation))
    }
    browser(EditorConfigCard.SPECIAL, Strings.nativeBridgeCapsPrint) {
        copy(enablePrintBridge = it.enablePrintBridge,
            nativeBridgeCapabilities = nativeBridgeCapabilities.copy(print = it.nativeBridgeCapabilities.print))
    }
    browser(EditorConfigCard.BROWSER_ADVANCED, Strings.jsCanOpenWindowsTitle) {
        copy(
            javaScriptCanOpenWindows = it.javaScriptCanOpenWindows,
            jsOpenWindowsPolicy = it.jsOpenWindowsPolicy,
            newWindowBehavior = it.newWindowBehavior,
            popupBlockerEnabled = it.popupBlockerEnabled
        )
    }
    browser(EditorConfigCard.BROWSER_ADVANCED, Strings.allowWebsiteDownloads,
        if (after.downloadEnabled) after.downloadLocationMode.locationLabel else Strings.hostsSourceDisabled) {
        copy(
            downloadEnabled = it.downloadEnabled, downloadLocationMode = it.downloadLocationMode,
            customDownloadDirUri = it.customDownloadDirUri, mediaAlbumName = it.mediaAlbumName,
            openDownloadedApks = it.openDownloadedApks, enableBlobDownloadInterception = it.enableBlobDownloadInterception,
            blobInterceptScope = it.blobInterceptScope, blobInterceptThresholdMb = it.blobInterceptThresholdMb,
            nativeBridgeCapabilities = nativeBridgeCapabilities.copy(download = it.nativeBridgeCapabilities.download)
        )
    }
    browser(EditorConfigCard.BROWSER_ADVANCED, readingPositionTitle()) {
        copy(enableScrollMemory = it.enableScrollMemory, resumeLastPageOnLaunch = it.resumeLastPageOnLaunch)
    }
    browser(EditorConfigCard.BROWSER_ADVANCED, Strings.sectionOfflineCache) {
        copy(
            clearBrowsingDataOnLaunch = it.clearBrowsingDataOnLaunch, enableCookiePersistence = it.enableCookiePersistence,
            cacheEnabled = it.cacheEnabled,
            pwaOfflineEnabled = it.pwaOfflineEnabled, pwaOfflineStrategy = it.pwaOfflineStrategy,
            staticAssetPackEnabled = it.staticAssetPackEnabled, staticAssetPackMaxAgeDays = it.staticAssetPackMaxAgeDays,
            staticAssetPackMaxTotalSizeMb = it.staticAssetPackMaxTotalSizeMb,
            staticAssetPackIncludeCdn = it.staticAssetPackIncludeCdn, staticAssetPackIncludeImages = it.staticAssetPackIncludeImages
        )
    }
    browser(EditorConfigCard.SPECIAL, Strings.thirdPartyCookiesTitle) {
        copy(acceptThirdPartyCookies = it.acceptThirdPartyCookies, thirdPartyCookieMode = it.thirdPartyCookieMode)
    }
    browser(EditorConfigCard.SPECIAL, Strings.mixedContentTitle) {
        copy(allowMixedContent = it.allowMixedContent, mixedContentMode = it.mixedContentMode)
    }
    browser(EditorConfigCard.ORIENTATION, Strings.orientationModeLabel) {
        copy(landscapeMode = it.landscapeMode, orientationMode = it.orientationMode)
    }
    browser(EditorConfigCard.BROWSER_ADVANCED, Strings.linkOpeningMode, after.linkOpeningMode.title) {
        copy(openExternalLinks = it.openExternalLinks, openTappedLinksInBrowser = it.openTappedLinksInBrowser)
    }
    browser(EditorConfigCard.SPECIAL, Strings.geolocationTitle) {
        copy(
            geolocationEnabled = it.geolocationEnabled, geolocationPolicy = it.geolocationPolicy,
            geolocationAccuracy = it.geolocationAccuracy,
            nativeBridgeCapabilities = nativeBridgeCapabilities.copy(geolocation = it.nativeBridgeCapabilities.geolocation)
        )
    }
    val awake = when (after.awakeMode) {
        ScreenAwakeMode.OFF -> Strings.screenAwakeOff
        ScreenAwakeMode.ALWAYS -> Strings.screenAwakeAlways
        ScreenAwakeMode.TIMED -> Strings.screenAwakeTimed
    }
    browser(EditorConfigCard.KEEP_SCREEN_ON, Strings.keepScreenOnLabel, awake) {
        copy(keepScreenOn = it.keepScreenOn, screenBrightness = it.screenBrightness,
            screenAwakeMode = it.screenAwakeMode, screenAwakeTimeoutMinutes = it.screenAwakeTimeoutMinutes)
    }
    browser(EditorConfigCard.CONTROL_ACCENT, Strings.controlAccent,
        toggle(before.controlAccent.enabled || before.controlAccent.selectionEnabled,
            after.controlAccent.enabled || after.controlAccent.selectionEnabled)) {
        copy(controlAccent = it.controlAccent)
    }
    browser(EditorConfigCard.CONTROLLER, Strings.virtualController,
        toggle(before.virtualController.enabled, after.virtualController.enabled)) {
        copy(virtualController = it.virtualController)
    }
    browser(EditorConfigCard.FLOATING_WINDOW, Strings.floatingWindowTitle,
        toggle(before.floatingWindowConfig.enabled, after.floatingWindowConfig.enabled)) {
        copy(floatingWindowConfig = it.floatingWindowConfig)
    }
    browser(EditorConfigCard.LONG_PRESS_MENU, Strings.longPressMenuSettings) {
        copy(longPressMenuStyle = it.longPressMenuStyle, longPressMenuEnabled = it.longPressMenuEnabled,
            longPressHapticOnActionOnly = it.longPressHapticOnActionOnly)
    }
    group(EditorConfigCard.SPLASH, Strings.splashScreen, toggle(saved.splashEnabled, draft.splashEnabled)) {
        copy(splashEnabled = it.splashEnabled, splashConfig = it.splashConfig,
            splashMediaUri = it.splashMediaUri, savedSplashPath = it.savedSplashPath)
    }
    group(EditorConfigCard.MUSIC, Strings.bgmTitle, toggle(saved.bgmEnabled, draft.bgmEnabled)) {
        copy(bgmEnabled = it.bgmEnabled, bgmConfig = it.bgmConfig)
    }
    group(EditorConfigCard.ANNOUNCEMENT, Strings.popupAnnouncement, toggle(saved.announcementEnabled, draft.announcementEnabled)) {
        copy(announcementEnabled = it.announcementEnabled, announcement = it.announcement)
    }
    group(EditorConfigCard.TRANSLATION, Strings.autoTranslate, toggle(saved.translateEnabled, draft.translateEnabled)) {
        copy(translateEnabled = it.translateEnabled, translateConfig = it.translateConfig)
    }
    val pluginDisplay: WebViewConfig.(WebViewConfig) -> WebViewConfig = {
        copy(hidePluginFloatingButton = it.hidePluginFloatingButton)
    }
    projections.add(pluginDisplay)
    group(EditorConfigCard.PLUGINS, Strings.pluginsTitle, toggle(saved.pluginsEnabled, draft.pluginsEnabled)) {
        copy(
            pluginsEnabled = it.pluginsEnabled,
            pluginIds = it.pluginIds,
            webViewConfig = webViewConfig.pluginDisplay(it.webViewConfig)
        )
    }
    group(EditorConfigCard.AD_BLOCK, Strings.adBlocking, toggle(saved.adBlockEnabled, draft.adBlockEnabled)) {
        copy(adBlockEnabled = it.adBlockEnabled, adBlockRules = it.adBlockRules, adBlockSubscriptions = it.adBlockSubscriptions)
    }
    group(EditorConfigCard.ACTIVATION, Strings.activationCodeVerify, toggle(saved.activationEnabled, draft.activationEnabled)) {
        copy(activationEnabled = it.activationEnabled, activationCodeList = it.activationCodeList,
            activationRequireEveryTime = it.activationRequireEveryTime, activationDialogConfig = it.activationDialogConfig,
            activationRemoteConfig = it.activationRemoteConfig)
    }
    browser(EditorConfigCard.SPECIAL, Strings.antiCaptureTitle) { copy(antiCapture = it.antiCapture) }
    browser(EditorConfigCard.RUNTIME_PERMISSIONS, Strings.clientCertificateAuthTitle) {
        copy(clientCertificateAuthEnabled = it.clientCertificateAuthEnabled)
    }
    val trust = draft.apkExportConfig.networkTrustConfig
    group(EditorConfigCard.RUNTIME_PERMISSIONS, Strings.networkTrustTitle) { savedState ->
        val original = savedState.apkExportConfig.networkTrustConfig
        copy(apkExportConfig = apkExportConfig.copy(networkTrustConfig = apkExportConfig.networkTrustConfig.copy(
            trustSystemCa = original.trustSystemCa, trustUserCa = original.trustUserCa,
            customCaCertificates = original.customCaCertificates
        )))
    }
    group(EditorConfigCard.RUNTIME_PERMISSIONS, Strings.cleartextPolicyTitle, trust.trafficMode.title) { savedState ->
        val original = savedState.apkExportConfig.networkTrustConfig
        copy(apkExportConfig = apkExportConfig.copy(networkTrustConfig = apkExportConfig.networkTrustConfig.copy(
            cleartextTrafficPermitted = original.cleartextTrafficPermitted,
            cleartextMode = original.cleartextMode, cleartextHosts = original.cleartextHosts
        )))
    }
    val route = when (after.projectProxyMode) {
        ProjectProxyMode.NONE -> Strings.proxyModeNone
        ProjectProxyMode.STATIC -> Strings.proxyModeStatic
        ProjectProxyMode.PAC -> Strings.proxyModePac
    }
    browser(EditorConfigCard.BROWSER_ADVANCED, Strings.proxyModeLabel, route) {
        copy(
            proxyMode = it.proxyMode, proxyType = it.proxyType, proxyHost = it.proxyHost, proxyPort = it.proxyPort,
            proxyUsername = it.proxyUsername, proxyPassword = it.proxyPassword, pacUrl = it.pacUrl,
            proxyBypassRules = it.proxyBypassRules
        )
    }
    browser(EditorConfigCard.BROWSER_ADVANCED, Strings.hostsMappingTitle) {
        copy(hostsMappingEnabled = it.hostsMappingEnabled, hostsMappings = it.hostsMappings)
    }
    browser(EditorConfigCard.BROWSER_ADVANCED, Strings.tlsFingerprintTitle) {
        copy(tlsFingerprintEnabled = it.tlsFingerprintEnabled, tlsFingerprintTemplate = it.tlsFingerprintTemplate,
            tlsFingerprintCustomCiphers = it.tlsFingerprintCustomCiphers)
    }
    browser(EditorConfigCard.BROWSER_ADVANCED, Strings.forceHttp3Title) { copy(forceHttp3 = it.forceHttp3) }
    browser(EditorConfigCard.DNS, Strings.dnsConfigTitle) { copy(dnsMode = it.dnsMode, dnsConfig = it.dnsConfig) }
    fun WebViewConfig.restoreIdentity(saved: WebViewConfig) = copy(
        userAgent = saved.userAgent, userAgentMode = saved.userAgentMode, customUserAgent = saved.customUserAgent,
        desktopMode = saved.desktopMode, kernelFlavor = saved.kernelFlavor,
        enableKernelDisguise = saved.enableKernelDisguise, kernelDisguiseLevel = saved.kernelDisguiseLevel
    )
    projections.add { restoreIdentity(it) }
    group(EditorConfigCard.BROWSER_ADVANCED, Strings.sectionBrowserIdentity) {
        copy(deviceDisguiseConfig = it.deviceDisguiseConfig, webViewConfig = webViewConfig.restoreIdentity(it.webViewConfig))
    }
    browser(EditorConfigCard.SPECIAL, Strings.playbackMode, after.playbackMode.label) {
        copy(enableMediaSession = it.enableMediaSession, backgroundMediaPlayback = it.backgroundMediaPlayback)
    }
    fun WebViewConfig.restoreNotices(source: WebViewConfig) = copy(
        enableNotificationPolyfill = source.enableNotificationPolyfill,
        nativeBridgeCapabilities = nativeBridgeCapabilities.copy(
            notification = source.nativeBridgeCapabilities.notification,
            notificationScheduled = source.nativeBridgeCapabilities.notificationScheduled,
            notificationPersistent = source.nativeBridgeCapabilities.notificationPersistent
        )
    )
    projections.add { restoreNotices(it) }
    group(EditorConfigCard.BROWSER_ADVANCED, Strings.engineSelectTitle) {
        copy(apkExportConfig = apkExportConfig.copy(engineType = it.apkExportConfig.engineType))
    }
    group(EditorConfigCard.NOTIFICATIONS, Strings.notificationConfigTitle) {
        copy(
            webViewConfig = webViewConfig.restoreNotices(it.webViewConfig),
            apkExportConfig = apkExportConfig.copy(
                notificationEnabled = it.apkExportConfig.notificationEnabled,
                notificationConfig = it.apkExportConfig.notificationConfig
            )
        )
    }
    projections.add { copy(performanceOptimization = it.performanceOptimization) }
    group(EditorConfigCard.RUNTIME_PERMISSIONS, Strings.performanceOptimization) {
        copy(
            webViewConfig = webViewConfig.copy(performanceOptimization = it.webViewConfig.performanceOptimization),
            apkExportConfig = apkExportConfig.copy(
                performanceOptimization = it.apkExportConfig.performanceOptimization,
                performanceConfig = it.apkExportConfig.performanceConfig
            )
        )
    }
    group(EditorConfigCard.AUTO_START, Strings.autoStartSettings) { copy(autoStartConfig = it.autoStartConfig) }
    group(EditorConfigCard.BROWSER_ADVANCED, Strings.editorOtherBrowser) { baseline ->
        copy(webViewConfig = projections.fold(baseline.webViewConfig) { config, project -> config.project(webViewConfig) })
    }
    group(EditorConfigCard.RUNTIME_PERMISSIONS, Strings.documentsProvider + " · " + Strings.apkLoggingTitle) {
        copy(apkExportConfig = apkExportConfig.copy(
            appDocuments = it.apkExportConfig.appDocuments, loggingEnabled = it.apkExportConfig.loggingEnabled
        ))
    }
    group(EditorConfigCard.RUNTIME_PERMISSIONS, Strings.capabilityPermissions) {
        copy(apkExportConfig = apkExportConfig.copy(
            runtimePermissions = it.apkExportConfig.runtimePermissions,
            autoEnabledPermissions = it.apkExportConfig.autoEnabledPermissions
        ))
    }
    group(EditorConfigCard.APP_BUILD, Strings.editorAppBuild) {
        copy(apkExportConfig = it.apkExportConfig.copy(
            runtimePermissions = apkExportConfig.runtimePermissions,
            autoEnabledPermissions = apkExportConfig.autoEnabledPermissions,
            networkTrustConfig = apkExportConfig.networkTrustConfig,
            appDocuments = apkExportConfig.appDocuments, loggingEnabled = apkExportConfig.loggingEnabled,
            engineType = apkExportConfig.engineType,
            notificationEnabled = apkExportConfig.notificationEnabled, notificationConfig = apkExportConfig.notificationConfig,
            performanceOptimization = apkExportConfig.performanceOptimization, performanceConfig = apkExportConfig.performanceConfig,
            iconBackgroundColor = apkExportConfig.iconBackgroundColor, preserveIconShape = apkExportConfig.preserveIconShape
        ))
    }
}
