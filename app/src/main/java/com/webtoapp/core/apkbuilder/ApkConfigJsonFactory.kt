package com.webtoapp.core.apkbuilder

import com.webtoapp.data.model.mediaReadKinds

internal object ApkConfigJsonFactory {
    const val SCHEMA_VERSION = 1
    const val FLOATING_WINDOW_MINIMIZED_ICON_ASSET = "floating_window_minimized_icon.png"

    private val configGson: com.google.gson.Gson by lazy {
        com.google.gson.GsonBuilder()
            .enableComplexMapKeySerialization()
            .serializeNulls()
            .create()
    }

    internal fun toShellConfigJson(config: ApkConfig): String = configGson.toJson(config.toShellPayload())

    internal fun multiWebPreview(config: ApkConfig): com.webtoapp.core.shell.ShellConfig {
        val web = configGson.fromJson(
            configGson.toJsonTree(config.webViewConfigPayload()),
            com.webtoapp.core.shell.WebViewShellConfig::class.java
        )
        val multi = configGson.fromJson(
            configGson.toJsonTree(config.multiWebConfigPayload() - "sites"),
            com.webtoapp.core.shell.MultiWebShellConfig::class.java
        )
        return com.webtoapp.core.shell.ShellConfig(
            appName = config.appName,
            appType = config.appType,
            engineType = config.engineType,
            androidTvMode = config.meta.androidTvMode,
            multiWebConfig = multi.copy(sites = config.multiWeb.sites),
            networkTrustConfig = config.networkTrustConfig,
            webViewConfig = web.copy(
                statusBarBackgroundImage = config.statusBar.backgroundImage,
                statusBarBackgroundImageDark = config.statusBar.backgroundImageDark,
                floatingWindowConfig = web.floatingWindowConfig.copy(
                    minimizedIconPath = config.floatingWindow.minimizedIconPath
                )
            )
        )
    }

    fun create(config: ApkConfig, gson: com.google.gson.Gson = configGson): String {
        ApkConfigValidator.requireValid(config)
        return gson.toJson(config.toShellPayload())
    }

    fun createEncryptedStub(config: ApkConfig, gson: com.google.gson.Gson = configGson): String =
        gson.toJson(config.toEncryptedStubPayload())

    internal fun ApkConfig.toShellPayload(): Map<String, Any?> = linkedMapOf(
        "schemaVersion" to SCHEMA_VERSION,
        "appName" to meta.appName,
        "packageName" to meta.packageName,
        "targetUrl" to meta.targetUrl,
        "htmlUsesFileScheme" to meta.htmlUsesFileScheme,
        "loggingEnabled" to meta.loggingEnabled,
        "localMediaKinds" to runtimePermissions.mediaReadKinds(),
        "androidTvMode" to meta.androidTvMode,
        "appDocuments" to meta.appDocuments,
        "resourceOptimizationEnabled" to optionalServices.resourceOptimizationEnabled,
        "resourceOptimizationConfig" to optionalServices.resourceOptimizationConfig,
        "versionCode" to meta.versionCode,
        "versionName" to meta.versionName,
        "activationEnabled" to activation.enabled,
        "activationCodes" to activation.codes,
        "activationRequireEveryTime" to activation.requireEveryTime,
        "activationDialogTitle" to activation.dialogTitle,
        "activationDialogSubtitle" to activation.dialogSubtitle,
        "activationDialogInputLabel" to activation.dialogInputLabel,
        "activationDialogButtonText" to activation.dialogButtonText,
        "activationRemoteEnabled" to activation.remoteEnabled,
        "activationRemoteVerifyUrl" to activation.remoteVerifyUrl,
        "activationRemotePublicKey" to activation.remotePublicKey,
        "activationRemoteOfflinePolicy" to activation.remoteOfflinePolicy,
        "activationRemoteDeliverUrl" to activation.remoteDeliverUrl,
        "activationRemoteEncryptUrl" to activation.remoteEncryptUrl,
        "activationRemoteAesKey" to activation.remoteAesKey,
        "activationRemoteDeviceBound" to activation.remoteDeviceBound,
        "activationRemoteTrustMode" to activation.remoteTrustMode,
        "activationRemotePinnedCertificate" to activation.remotePinnedCertificate,
        "activationRemotePinnedCertHost" to activation.remotePinnedCertHost,
        "adBlockEnabled" to adBlock.enabled,
        "adBlockRules" to adBlock.rules,
        "adBlockSubscriptions" to adBlock.subscriptions,
        "announcementEnabled" to announcement.enabled,
        "announcementTitle" to announcement.title,
        "announcementContent" to announcement.content,
        "announcementContentIsHtml" to announcement.contentIsHtml,
        "announcementLink" to announcement.link,
        "announcementLinkText" to announcement.linkText,
        "announcementTemplate" to announcement.template,
        "announcementShowOnce" to announcement.showOnce,
        "announcementRequireConfirmation" to announcement.requireConfirmation,
        "announcementAllowNeverShow" to announcement.allowNeverShow,
        "announcementTriggerOnLaunch" to announcement.triggerOnLaunch,
        "announcementTriggerOnNoNetwork" to announcement.triggerOnNoNetwork,
        "announcementTriggerIntervalMinutes" to announcement.triggerIntervalMinutes,
        "announcementVersion" to announcement.version,
        "announcementTriggerIntervalIncludeLaunch" to announcement.triggerIntervalIncludeLaunch,
        "announcementShowIcon" to announcement.showIcon,
        "announcementHasCustomIcon" to announcement.hasCustomIcon,
        "splashEnabled" to splash.enabled,
        "splashType" to splash.type,
        "splashDuration" to splash.duration,
        "splashClickToSkip" to splash.clickToSkip,
        "splashShowCountdown" to splash.showCountdown,
        "splashLottie" to splash.lottie,
        "splashVideoStartMs" to splash.videoStartMs,
        "splashVideoEndMs" to splash.videoEndMs,
        "splashLandscape" to splash.landscape,
        "splashFillScreen" to splash.fillScreen,
        "splashEnableAudio" to splash.enableAudio,
        "splashMediaPath" to splash.mediaPath,
        "webViewConfig" to webViewConfigPayload(),
        "appType" to meta.appType,
        "nativeLaunchScenesEnabled" to (meta.nativeLaunchSceneJson != null),
        "siteAssetBase" to when (meta.appType) {
            "HTML" -> "html"
            "FRONTEND" -> "frontend_app"
            "NODEJS_APP" -> "nodejs_app"
            "PHP_APP" -> "php_app"
            "PYTHON_APP" -> "python_app"
            "GO_APP" -> "go_app"
            "WORDPRESS" -> "wordpress"
            else -> ""
        },
        "mediaConfig" to mediaConfigPayload(),
        "htmlConfig" to htmlConfigPayload(),
        "galleryConfig" to galleryConfigPayload(),
        "bgmEnabled" to bgm.enabled,
        "bgmPlaylist" to bgm.playlist,
        "bgmPlayMode" to bgm.playMode,
        "bgmVolume" to bgm.volume,
        "bgmAutoPlay" to bgm.autoPlay,
        "bgmShowLyrics" to bgm.showLyrics,
        "bgmLrcTheme" to bgm.lrcTheme,
        "bgmShowFloatingPlayer" to bgm.showFloatingPlayer,
        "bgmShowNotificationPlayer" to bgm.showNotificationPlayer,
        "themeType" to meta.themeType,
        "runtimeColors" to meta.runtimeColors,
        "darkMode" to meta.darkMode,
        "translateEnabled" to translate.enabled,
        "translateTargetLanguage" to translate.targetLanguage,
        "translateShowButton" to translate.showButton,
        "translateAutoOnLoad" to translate.autoOnLoad,
        "translatePreferredEngine" to translate.preferredEngine,
        "pluginsEnabled" to plugin.enabled,
        "pluginIds" to plugin.pluginIds,
        "embeddedPlugins" to plugin.embeddedPlugins.map { it.toPayload() },
        "tvCursor" to plugin.tvCursor?.toPayload(),
        "pluginEntryStyle" to plugin.entryStyle,
        "pluginPanelStyle" to plugin.panelStyle,
        "autoStartConfig" to autoStartConfigPayload(),
        "isolationEnabled" to optionalServices.isolationEnabled,
        "isolationConfig" to isolationConfigPayload(),
        "backgroundRunEnabled" to optionalServices.backgroundRunEnabled,
        "backgroundRunConfig" to backgroundRunConfigPayload(),
        "notificationEnabled" to optionalServices.notificationEnabled,
        "notificationConfig" to notificationConfigPayload(),
        "hardeningEnabled" to optionalServices.hardeningEnabled,
        "hardeningThreatResponse" to optionalServices.hardeningThreatResponse,
        "browserDisguiseConfig" to disguise.browserDisguiseConfig,
        "deviceDisguiseConfig" to disguise.deviceDisguiseConfig,
        "language" to meta.language,
        "engineType" to meta.engineType,
        "networkTrustConfig" to networkTrustConfigPayload(),
        "wordpressConfig" to wordpressConfigPayload(),
        "nodejsConfig" to nodejsConfigPayload(),
        "deepLinkEnabled" to deepLink.enabled,
        "deepLinkHosts" to deepLink.hosts,
        "deepLinkSchemes" to deepLink.schemes,
        "phpAppConfig" to phpAppConfigPayload(),
        "pythonAppConfig" to pythonAppConfigPayload(),
        "goAppConfig" to goAppConfigPayload(),
        "multiWebConfig" to multiWebConfigPayload()
    )

    internal fun ApkConfig.toEncryptedStubPayload(): Map<String, Any?> = linkedMapOf(
        "schemaVersion" to SCHEMA_VERSION,
        "appName" to meta.appName,
        "packageName" to meta.packageName,
        "targetUrl" to "",
        "appType" to "",
        "versionCode" to 0,
        "versionName" to "",
        "activationEnabled" to activation.enabled,
        "activationRequireEveryTime" to activation.requireEveryTime,
        "webViewConfig" to emptyMap<String, Any?>()
    )

    private fun ApkConfig.webViewConfigPayload(): Map<String, Any?> = linkedMapOf(
        "javaScriptEnabled" to webView.javaScriptEnabled,
        "domStorageEnabled" to webView.domStorageEnabled,
        "allowFileAccess" to webView.allowFileAccess,
        "allowFileAccessFromFileURLs" to webView.allowFileAccessFromFileURLs,
        "allowUniversalAccessFromFileURLs" to webView.allowUniversalAccessFromFileURLs,
        "allowContentAccess" to webView.allowContentAccess,
        "cacheEnabled" to webView.cacheEnabled,
        "clearBrowsingDataOnLaunch" to webView.clearBrowsingDataOnLaunch,
        "browserLaunch" to webView.browserLaunch,
        "systemAutofillEnabled" to webView.systemAutofillEnabled,
        "webViewLoginsEnabled" to webView.webViewLoginsEnabled,
        "geckoLoginsEnabled" to webView.geckoLoginsEnabled,
        "clientCertificateAuthEnabled" to webView.clientCertificateAuthEnabled,
        "zoomEnabled" to webView.zoomEnabled,
        "desktopMode" to webView.desktopMode,
        "userAgent" to webView.userAgent,
        "userAgentMode" to webView.userAgentMode,
        "customUserAgent" to webView.customUserAgent,
        "orientationMode" to webView.orientationMode,
        "keyboardAdjustMode" to webView.keyboardAdjustMode,
        "swipeRefreshEnabled" to webView.swipeRefreshEnabled,
        "swipeRefreshZone" to webView.swipeRefreshZone,
        "overscrollEffectEnabled" to webView.overscrollEffectEnabled,
        "fullscreenEnabled" to webView.fullscreenEnabled,
        "hideToolbar" to webView.hideToolbar,
        "browserToolbarEnabled" to webView.browserToolbarEnabled,
        "toolbarShowTitle" to webView.toolbarShowTitle,
        "toolbarShowUrl" to webView.toolbarShowUrl,
        "toolbarShowBack" to webView.toolbarShowBack,
        "toolbarShowForward" to webView.toolbarShowForward,
        "toolbarShowRefresh" to webView.toolbarShowRefresh,
        "toolbarShowConsole" to webView.toolbarShowConsole,
        "toolbarShowFind" to webView.toolbarShowFind,
        "hidePluginFloatingButton" to webView.hidePluginFloatingButton,
        "showStatusBarInFullscreen" to webView.showStatusBarInFullscreen,
        "hideStatusBarInVideoFullscreen" to webView.hideStatusBarInVideoFullscreen,
        "showNavigationBarInFullscreen" to webView.showNavigationBarInFullscreen,
        "showToolbarInFullscreen" to webView.showToolbarInFullscreen,
        "displayCutoutMode" to webView.displayCutoutMode,
        "fullscreenContentPaddingDp" to webView.fullscreenContentPaddingDp,
        "fullscreenContentPaddingTopDp" to webView.fullscreenContentPaddingTopDp,
        "fullscreenContentPaddingBottomDp" to webView.fullscreenContentPaddingBottomDp,
        "fullscreenContentPaddingStartDp" to webView.fullscreenContentPaddingStartDp,
        "fullscreenContentPaddingEndDp" to webView.fullscreenContentPaddingEndDp,
        "landscapeMode" to webView.landscapeMode,
        "injectScripts" to webView.injectScripts.map { script ->
            linkedMapOf(
                "name" to script.name,
                "code" to script.code,
                "enabled" to script.enabled,
                "runAt" to script.runAt.name
            )
        },
        "statusBarColorMode" to statusBar.colorMode,
        "statusBarColor" to statusBar.color,
        "statusBarDarkIcons" to statusBar.darkIcons,
        "statusBarBackgroundType" to statusBar.backgroundType,
        "statusBarBackgroundImage" to if (statusBar.backgroundType == "IMAGE" && !statusBar.backgroundImage.isNullOrEmpty()) {
            "statusbar_background.png"
        } else null,
        "statusBarBackgroundAlpha" to statusBar.backgroundAlpha,
        "statusBarHeightDp" to statusBar.heightDp,
        "statusBarColorModeDark" to statusBar.colorModeDark,
        "statusBarColorDark" to statusBar.colorDark,
        "statusBarDarkIconsDark" to statusBar.darkIconsDark,
        "statusBarBackgroundTypeDark" to statusBar.backgroundTypeDark,
        "statusBarBackgroundImageDark" to if (statusBar.backgroundTypeDark == "IMAGE" && !statusBar.backgroundImageDark.isNullOrEmpty()) {
            "statusbar_background_dark.png"
        } else null,
        "statusBarBackgroundAlphaDark" to statusBar.backgroundAlphaDark,
        "longPressMenuEnabled" to webView.longPressMenuEnabled,
        "longPressMenuStyle" to webView.longPressMenuStyle,
        "longPressHapticOnActionOnly" to webView.longPressHapticOnActionOnly,

        "popupBlockerEnabled" to webView.popupBlockerEnabled,
        "openExternalLinks" to webView.openExternalLinks,
        "openTappedLinksInBrowser" to webView.openTappedLinksInBrowser,
        "initialScale" to webViewBehavior.initialScale,
        "pageZoomPercent" to webViewBehavior.pageZoomPercent,
        "pageZoomBasisPoints" to webViewBehavior.pageZoomBasisPoints,
        "textZoomPercent" to webViewBehavior.textZoomPercent,
        "viewportMode" to webViewBehavior.viewportMode,
        "customViewportWidth" to webViewBehavior.customViewportWidth,
        "newWindowBehavior" to webViewBehavior.newWindowBehavior,
        "enablePaymentSchemes" to webViewBehavior.enablePaymentSchemes,
        "enableShareBridge" to webViewBehavior.enableShareBridge,
        "receiveShareImages" to shareReceive.images,
        "receiveShareText" to shareReceive.text,
        "shareDeliveryMode" to shareReceive.deliveryMode,
        "sharePromptBeforeUse" to shareReceive.promptBeforeUse,
        "shareShowReceivedToast" to shareReceive.showReceivedToast,
        "openWithEnabled" to openWith.enabled,
        "enableZoomPolyfill" to webViewBehavior.enableZoomPolyfill,
        "enableCrossOriginIsolation" to webViewBehavior.enableCrossOriginIsolation,
        "hideUrlPreview" to webViewBehavior.hideUrlPreview,
        "decodeBase64DeepLinks" to webViewBehavior.decodeBase64DeepLinks,
        "decodeBase64Mode" to webViewBehavior.decodeBase64Mode,
        "mediaAutoplayEnabled" to webViewBehavior.mediaAutoplayEnabled,
        "mediaAutoplayScope" to webViewBehavior.mediaAutoplayScope,
        "acceptThirdPartyCookies" to webViewBehavior.acceptThirdPartyCookies,
        "thirdPartyCookieMode" to webViewBehavior.thirdPartyCookieMode,
        "enableKernelDisguise" to webViewBehavior.enableKernelDisguise,
        "kernelDisguiseLevel" to webViewBehavior.kernelDisguiseLevel,
        "kernelFlavor" to webViewBehavior.kernelFlavor,
        "enableImageRepair" to webViewBehavior.enableImageRepair,
        "enableScrollMemory" to webViewBehavior.enableScrollMemory,
        "enableBackStatePreservation" to webViewBehavior.enableBackStatePreservation,
        "resumeLastPageOnLaunch" to webViewBehavior.resumeLastPageOnLaunch,
        "followSystemDarkMode" to webViewBehavior.followSystemDarkMode,
        "enableClipboardPolyfill" to webViewBehavior.enableClipboardPolyfill,
        "enableNotificationPolyfill" to webViewBehavior.enableNotificationPolyfill,
        "geolocationEnabled" to webViewBehavior.geolocationEnabled,
        "geolocationAccuracy" to webViewBehavior.geolocationAccuracy,
        "geolocationPolicy" to webViewBehavior.geolocationPolicy,
        "enableOrientationPolyfill" to webViewBehavior.enableOrientationPolyfill,
        "enableCompatPolyfills" to webViewBehavior.enableCompatPolyfills,
        "enableNativeBridge" to webViewBehavior.enableNativeBridge,
        "nativeBridgeClipboard" to webViewBehavior.nativeBridgeClipboard,
        "nativeBridgeVibration" to webViewBehavior.nativeBridgeVibration,
        "nativeBridgeGeolocation" to webViewBehavior.nativeBridgeGeolocation,
        "nativeBridgeBrightness" to webViewBehavior.nativeBridgeBrightness,
        "nativeBridgeNotification" to webViewBehavior.nativeBridgeNotification,
        "nativeBridgeNotificationScheduled" to webViewBehavior.nativeBridgeNotificationScheduled,
        "nativeBridgeNotificationPersistent" to webViewBehavior.nativeBridgeNotificationPersistent,
        "nativeBridgeDownload" to webViewBehavior.nativeBridgeDownload,
        "nativeBridgePrivateNetwork" to webViewBehavior.nativeBridgePrivateNetwork,
        "nativeBridgeScreenWake" to webViewBehavior.nativeBridgeScreenWake,
        "nativeBridgeOpenExternal" to webViewBehavior.nativeBridgeOpenExternal,
        "nativeBridgeDeviceInfo" to webViewBehavior.nativeBridgeDeviceInfo,
        "nativeBridgeSecurityInfo" to webViewBehavior.nativeBridgeSecurityInfo,
        "nativeBridgeNetworkInfo" to webViewBehavior.nativeBridgeNetworkInfo,
        "nativeBridgeToast" to webViewBehavior.nativeBridgeToast,
        "nativeBridgeLogging" to webViewBehavior.nativeBridgeLogging,
        "nativeBridgeFindInPage" to webViewBehavior.nativeBridgeFindInPage,
        "nativeBridgeOrientation" to webViewBehavior.nativeBridgeOrientation,
        "nativeBridgeFullscreen" to webViewBehavior.nativeBridgeFullscreen,
        "nativeBridgePrint" to webViewBehavior.nativeBridgePrint,
        "nativeBridgeGoogleSignIn" to webViewBehavior.nativeBridgeGoogleSignIn,
        "nativeBridgeGoogleSignInClientId" to webViewBehavior.nativeBridgeGoogleSignInClientId,
        "nativeBridgeDirectory" to webViewBehavior.nativeBridgeDirectory,
        "javaScriptCanOpenWindows" to webViewBehavior.javaScriptCanOpenWindows,
        "jsOpenWindowsPolicy" to webViewBehavior.jsOpenWindowsPolicy,
        "databaseEnabled" to webViewBehavior.databaseEnabled,
        "enableCookiePersistence" to webViewBehavior.enableCookiePersistence,
        "enablePrivateNetworkBridge" to webViewBehavior.enablePrivateNetworkBridge,
        "privateNetworkScope" to webViewBehavior.privateNetworkScope,
        "enableCorsBypass" to webViewBehavior.enableCorsBypass,
        "allowMixedContent" to webViewBehavior.allowMixedContent,
        "mixedContentMode" to webViewBehavior.mixedContentMode,
        "enableBlobDownloadInterception" to webViewBehavior.enableBlobDownloadInterception,
        "blobInterceptScope" to webViewBehavior.blobInterceptScope,
        "blobInterceptThresholdMb" to webViewBehavior.blobInterceptThresholdMb,
        "enablePrintBridge" to webViewBehavior.enablePrintBridge,
        "enableMediaSession" to webViewBehavior.enableMediaSession,
        "backgroundMediaPlayback" to webViewBehavior.backgroundMediaPlayback,
        "enableCloudflareCompat" to webViewBehavior.enableCloudflareCompat,
        "cloudflareCompatMode" to webViewBehavior.cloudflareCompatMode,
        "primeUserActivation" to webViewBehavior.primeUserActivation,
        "primeUserActivationMode" to webViewBehavior.primeUserActivationMode,
        "primeUserActivationTiming" to webViewBehavior.primeUserActivationTiming,
        "fullscreenVideoOrientation" to webViewBehavior.fullscreenVideoOrientation,
        "failoverEnabled" to webViewBehavior.failoverEnabled,
        "failoverUrls" to webViewBehavior.failoverUrls,
        "failoverTriggerNetworkError" to webViewBehavior.failoverTriggerNetworkError,
        "failoverTriggerHttp5xx" to webViewBehavior.failoverTriggerHttp5xx,
        "failoverTriggerHttp4xx" to webViewBehavior.failoverTriggerHttp4xx,
        "failoverTriggerTimeout" to webViewBehavior.failoverTriggerTimeout,
        "failoverTimeoutSeconds" to webViewBehavior.failoverTimeoutSeconds,
        "autoRefreshEnabled" to webViewBehavior.autoRefreshEnabled,
        "autoRefreshIntervalSec" to webViewBehavior.autoRefreshIntervalSec,
        "autoRefreshShowCountdown" to webViewBehavior.autoRefreshShowCountdown,
        "keepScreenOn" to screenAwake.keepScreenOn,
        "screenAwakeMode" to screenAwake.mode,
        "screenAwakeTimeoutMinutes" to screenAwake.timeoutMinutes,
        "screenBrightness" to screenAwake.brightness,
        "performanceOptimization" to webView.performanceOptimization,
        "pwaOfflineEnabled" to webView.pwaOfflineEnabled,
        "pwaOfflineStrategy" to webView.pwaOfflineStrategy,
        "staticAssetPackEnabled" to webView.staticAssetPackEnabled,
        "staticAssetPackMaxAgeDays" to webView.staticAssetPackMaxAgeDays,
        "staticAssetPackMaxTotalSizeMb" to webView.staticAssetPackMaxTotalSizeMb,
        "staticAssetPackIncludeImages" to webView.staticAssetPackIncludeImages,
        "staticAssetPackIncludeCdn" to webView.staticAssetPackIncludeCdn,
        "proxyMode" to proxy.mode,
        "proxyHost" to proxy.host,
        "proxyPort" to proxy.port,
        "proxyType" to proxy.type,
        "pacUrl" to proxy.pacUrl,
        "proxyBypassRules" to proxy.bypassRules,
        "proxyUsername" to proxy.username,
        "proxyPassword" to proxy.password,
        "hostsMappingEnabled" to proxy.hostsMappingEnabled,
        "hostsMappings" to proxy.hostsMappings.map { entry ->
            linkedMapOf(
                "host" to entry.host,
                "ip" to entry.ip
            )
        },
        "dnsMode" to dns.mode,
        "dnsConfig" to dns.config,
        "tlsFingerprintEnabled" to tlsFingerprint.enabled,
        "tlsFingerprintTemplate" to tlsFingerprint.template,
        "tlsFingerprintCustomCiphers" to tlsFingerprint.customCipherSuites,
        "forceHttp3" to tlsFingerprint.forceHttp3,
        "antiCapture" to webView.antiCapture,
        "showFloatingBackButton" to webView.showFloatingBackButton,
        "backButtonBehavior" to webView.backButtonBehavior,
        "controlAccent" to webView.controlAccent,
        "virtualController" to webView.virtualController,
        "forwardVolumeKeys" to webView.forwardVolumeKeys,
        "consumeVolumeKeys" to webView.consumeVolumeKeys,
        "mediaAlbumName" to webView.mediaAlbumName,
        "downloadEnabled" to webView.downloadEnabled,
        "openDownloadedApks" to webView.openDownloadedApks,
        "downloadLocationMode" to webView.downloadLocationMode,
        "customDownloadDirUri" to webView.customDownloadDirUri,
        "floatingWindowConfig" to floatingWindowConfigPayload(),
        "errorPageConfig" to errorPageConfigPayload()
    )

    private fun ApkConfig.floatingWindowConfigPayload(): Map<String, Any?> = linkedMapOf(
        "enabled" to floatingWindow.enabled,
        "windowSizePercent" to floatingWindow.windowSizePercent,
        "widthPercent" to floatingWindow.widthPercent,
        "heightPercent" to floatingWindow.heightPercent,
        "lockAspectRatio" to floatingWindow.lockAspectRatio,
        "aspectRatioMode" to floatingWindow.aspectRatioMode,
        "customAspectRatioWidth" to floatingWindow.customAspectRatioWidth,
        "customAspectRatioHeight" to floatingWindow.customAspectRatioHeight,
        "opacity" to floatingWindow.opacity,
        "cornerRadius" to floatingWindow.cornerRadius,
        "borderStyle" to floatingWindow.borderStyle,
        "minimizedIconPath" to if (!floatingWindow.minimizedIconPath.isNullOrEmpty()) {
            FLOATING_WINDOW_MINIMIZED_ICON_ASSET
        } else null,
        "minimizedIconSizePercent" to floatingWindow.minimizedIconSizePercent,
        "minimizedIconEdgeDocking" to floatingWindow.minimizedIconEdgeDocking,
        "showTitleBar" to floatingWindow.showTitleBar,
        "autoHideTitleBar" to floatingWindow.autoHideTitleBar,
        "startMinimized" to floatingWindow.startMinimized,
        "rememberPosition" to floatingWindow.rememberPosition,
        "edgeSnapping" to floatingWindow.edgeSnapping,
        "showResizeHandle" to floatingWindow.showResizeHandle,
        "lockPosition" to floatingWindow.lockPosition
    )

    private fun ApkConfig.errorPageConfigPayload(): Map<String, Any?> = linkedMapOf(
        "mode" to errorPage.mode,
        "builtInStyle" to errorPage.builtInStyle,
        "showMiniGame" to errorPage.showMiniGame,
        "miniGameType" to errorPage.miniGameType,
        "autoRetrySeconds" to errorPage.autoRetrySeconds,
        "customHtml" to errorPage.customHtml,
        "customMediaPath" to errorPage.customMediaPath,
        "retryButtonText" to errorPage.retryButtonText,
        "showHttp4xxErrorUi" to errorPage.showHttp4xxErrorUi,
        "showHttp5xxErrorUi" to errorPage.showHttp5xxErrorUi,
        "showNetworkErrorUi" to errorPage.showNetworkErrorUi,
        "showSslErrorUi" to errorPage.showSslErrorUi,
        "ignoreSslErrors" to errorPage.ignoreSslErrors,
        "showRenderCrashErrorUi" to errorPage.showRenderCrashErrorUi
    )

    private fun ApkConfig.mediaConfigPayload(): Map<String, Any?> = linkedMapOf(
        "enableAudio" to media.enableAudio,
        "loop" to media.loop,
        "autoPlay" to media.autoPlay,
        "fillScreen" to media.fillScreen,
        "landscape" to media.landscape,
        "keepScreenOn" to media.keepScreenOn,
        "backgroundColor" to media.backgroundColor
    )

    private fun ApkConfig.htmlConfigPayload(): Map<String, Any?> = linkedMapOf(
        "entryFile" to html.entryFile,
        "enableJavaScript" to html.enableJavaScript,
        "enableLocalStorage" to html.enableLocalStorage,
        "backgroundColor" to html.backgroundColor,
        "loadMode" to html.loadMode,
        "port" to html.port,
        "portConflictMode" to html.portConflictMode
    )

    private fun ApkConfig.galleryConfigPayload(): Map<String, Any?> = linkedMapOf(
        "items" to if (gallery.useLaunchCatalog) emptyList<GalleryShellItemConfig>() else gallery.items,
        "launchCatalogSize" to if (gallery.useLaunchCatalog) gallery.items.size else 0,
        "playMode" to gallery.playMode,
        "imageInterval" to gallery.imageInterval,
        "loop" to gallery.loop,
        "autoPlay" to gallery.autoPlay,
        "backgroundColor" to gallery.backgroundColor,
        "showThumbnailBar" to gallery.showThumbnailBar,
        "showMediaInfo" to gallery.showMediaInfo,
        "orientation" to gallery.orientation,
        "enableAudio" to gallery.enableAudio,
        "videoAutoNext" to gallery.videoAutoNext,
        "shuffleOnLoop" to gallery.shuffleOnLoop,
        "defaultView" to gallery.defaultView,
        "gridColumns" to gallery.gridColumns,
        "sortOrder" to gallery.sortOrder,
        "rememberPosition" to gallery.rememberPosition,
        "useDeviceFolder" to gallery.useDeviceFolder,
        "categories" to gallery.categories
    )

    private fun ApkConfig.autoStartConfigPayload(): Map<String, Any?>? =
        if (autoStart.bootStartEnabled || autoStart.scheduledStartEnabled) {
            linkedMapOf(
                "bootStartEnabled" to autoStart.bootStartEnabled,
                "scheduledStartEnabled" to autoStart.scheduledStartEnabled,
                "scheduledTime" to autoStart.scheduledTime,
                "scheduledDays" to autoStart.scheduledDays,
                "scheduledRepeat" to autoStart.scheduledRepeat,
                "bootDelay" to autoStart.bootDelay
            )
        } else null

    private fun ApkConfig.isolationConfigPayload(): Map<String, Any?>? {
        val ic = optionalServices.isolationConfig ?: return null
        if (!optionalServices.isolationEnabled) return null
        return linkedMapOf(
            "enabled" to ic.enabled,
            "fingerprintConfig" to linkedMapOf(
                "randomize" to ic.fingerprintConfig.randomize,
                "regenerateOnLaunch" to ic.fingerprintConfig.regenerateOnLaunch,
                "customUserAgent" to ic.fingerprintConfig.customUserAgent,
                "randomUserAgent" to ic.fingerprintConfig.randomUserAgent,
                "fingerprintId" to ic.fingerprintConfig.fingerprintId
            ),
            "blockWebRTC" to ic.blockWebRTC,
            "protectCanvas" to ic.protectCanvas,
            "protectAudio" to ic.protectAudio,
            "protectWebGL" to ic.protectWebGL,
            "protectFonts" to ic.protectFonts,
            "spoofTimezone" to ic.spoofTimezone,
            "customTimezone" to ic.customTimezone,
            "spoofLanguage" to ic.spoofLanguage,
            "customLanguage" to ic.customLanguage,
            "spoofScreen" to ic.spoofScreen,
            "customScreenWidth" to ic.customScreenWidth,
            "customScreenHeight" to ic.customScreenHeight,
            "customDevicePixelRatio" to ic.customDevicePixelRatio
        )
    }

    private fun ApkConfig.backgroundRunConfigPayload(): BackgroundRunConfig? =
        optionalServices.backgroundRunConfig.takeIf { optionalServices.backgroundRunEnabled }

    private fun ApkConfig.notificationConfigPayload(): NotificationConfig? =
        optionalServices.notificationConfig.takeIf { optionalServices.notificationEnabled }

    private fun ApkConfig.networkTrustConfigPayload(): Map<String, Any?> = linkedMapOf(
        "trustSystemCa" to meta.networkTrustConfig.trustSystemCa,
        "trustUserCa" to meta.networkTrustConfig.trustUserCa,
        "customCaCertificates" to meta.networkTrustConfig.customCaCertificates.map {
            linkedMapOf(
                "id" to it.id,
                "displayName" to it.displayName,
                "sha256" to it.sha256
            )
        },
        "cleartextTrafficPermitted" to cleartextPolicy.allowAll,
        "cleartextMode" to networkTrustConfig.trafficMode.name,
        "cleartextHosts" to networkTrustConfig.trafficHosts
    )

    private fun ApkConfig.wordpressConfigPayload(): Map<String, Any?> = linkedMapOf(
        "siteTitle" to wordpress.siteTitle,
        "adminUser" to wordpress.adminUser,
        "adminEmail" to wordpress.adminEmail,
        "adminPassword" to wordpress.adminPassword,
        "themeName" to wordpress.themeName,
        "plugins" to wordpress.plugins,
        "activePlugins" to wordpress.activePlugins,
        "permalinkStructure" to wordpress.permalinkStructure,
        "siteLanguage" to wordpress.siteLanguage,
        "autoInstall" to wordpress.autoInstall,
        "phpPort" to wordpress.phpPort,
        "portConflictMode" to wordpress.portConflictMode,
        "customPhpExtensions" to wordpress.customPhpExtensions
    )

    private fun ApkConfig.nodejsConfigPayload(): Map<String, Any?> = linkedMapOf(
        "mode" to nodejs.mode,
        "port" to nodejs.port,
        "portConflictMode" to nodejs.portConflictMode,
        "entryFile" to nodejs.entryFile,
        "envVars" to nodejs.envVars,
        "customNodeExtensions" to nodejs.customNodeExtensions
    )

    private fun ApkConfig.phpAppConfigPayload(): Map<String, Any?> = linkedMapOf(
        "framework" to phpApp.framework,
        "documentRoot" to phpApp.documentRoot,
        "entryFile" to phpApp.entryFile,
        "port" to phpApp.port,
        "portConflictMode" to phpApp.portConflictMode,
        "envVars" to phpApp.envVars,
        "phpExtensions" to phpApp.phpExtensions,
        "customPhpExtensions" to phpApp.customPhpExtensions
    )

    private fun ApkConfig.pythonAppConfigPayload(): Map<String, Any?> = linkedMapOf(
        "framework" to pythonApp.framework,
        "entryFile" to pythonApp.entryFile,
        "entryModule" to pythonApp.entryModule,
        "serverType" to pythonApp.serverType,
        "port" to pythonApp.port,
        "portConflictMode" to pythonApp.portConflictMode,
        "envVars" to pythonApp.envVars,
        "customPythonExtensions" to pythonApp.customPythonExtensions
    )

    private fun ApkConfig.goAppConfigPayload(): Map<String, Any?> = linkedMapOf(
        "framework" to goApp.framework,
        "binaryName" to goApp.binaryName,
        "targetArch" to goApp.targetArch,
        "port" to goApp.port,
        "portConflictMode" to goApp.portConflictMode,
        "staticDir" to goApp.staticDir,
        "envVars" to goApp.envVars
    )

    private fun ApkConfig.multiWebConfigPayload(): Map<String, Any?> = linkedMapOf(
        "sites" to multiWeb.sites,
        "appearance" to multiWeb.appearance,
        "displayMode" to multiWeb.displayMode,
        "refreshInterval" to multiWeb.refreshInterval,
        "showSiteIcons" to multiWeb.showSiteIcons,
        "cardColumns" to multiWeb.cardColumns,
        "drawerColumns" to multiWeb.drawerColumns,
        "drawerEntry" to multiWeb.drawerEntry,
        "drawerFabAnchor" to multiWeb.drawerFabAnchor,
        "cardAspectRatio" to multiWeb.cardAspectRatio,
        "sitesUseOwnConfig" to multiWeb.sitesUseOwnConfig,
        "projectId" to multiWeb.projectId,
        "startTab" to multiWeb.startTab,
        "startSiteId" to multiWeb.startSiteId,
        "independentSessions" to multiWeb.independentSessions
    )

    private fun EmbeddedPlugin.toPayload(): Map<String, Any?> = linkedMapOf(
        "id" to id,
        "name" to name,
        "kind" to kind,
        "description" to description,
        "icon" to icon,
        "versionName" to versionName,
        "authorName" to authorName,
        "matches" to matches,
        "runAt" to runAt,
        "permissions" to permissions,
        "toolbar" to toolbar,
        "hasPanel" to hasPanel,
        "entryStyle" to entryStyle,
        "panelStyle" to panelStyle,
        "mainJs" to mainJs,
        "css" to css,
        "panelHtml" to panelHtml,
        "gmGrants" to gmGrants,
        "requireUrls" to requireUrls,
        "requireContents" to requireContents,
        "resources" to resources,
        "chromeExtId" to chromeExtId,
        "manifestJson" to manifestJson,
        "backgroundScript" to backgroundScript,
        "popupPath" to popupPath,
        "optionsPagePath" to optionsPagePath,
        "legacyCompat" to legacyCompat
    )
}

internal object ApkConfigValidator {
    private val serverBackedAppTypes = setOf(
        "IMAGE",
        "VIDEO",
        "GALLERY",
        "WORDPRESS",
        "NODEJS_APP",
        "PHP_APP",
        "PYTHON_APP",
        "GO_APP",
        "MULTI_WEB"
    )

    fun requireValid(config: ApkConfig) {
        val appType = config.meta.appType.trim().uppercase()
        val error = when {
            appType == "HTML" || appType == "FRONTEND" -> validateHtmlEntry(config.html.entryFile)
            appType in serverBackedAppTypes -> null
            config.meta.targetUrl.isBlank() -> "targetUrl must not be blank for appType=$appType"
            else -> null
        }

        require(error == null) {
            "Invalid APK shell config for ${config.meta.packageName}: $error"
        }

        if (config.activation.remoteEnabled &&
            config.activation.remoteTrustMode.equals("PINNED", ignoreCase = true)
        ) {
            val pinError = com.webtoapp.core.activation.ActivationCertPin.validatePinnedConfig(
                verifyUrl = config.activation.remoteVerifyUrl,
                pinnedCertificate = config.activation.remotePinnedCertificate,
                pinnedCertHost = config.activation.remotePinnedCertHost
            )
            require(pinError == null) {
                "Invalid pinned activation certificate for ${config.meta.packageName}: $pinError"
            }
        }
    }

    private fun validateHtmlEntry(entryFile: String): String? {
        val normalized = entryFile.trim()
        return when {
            normalized.isBlank() -> "htmlConfig.entryFile must not be blank"
            normalized.substringBeforeLast(".").isBlank() -> {
                "htmlConfig.entryFile must include a filename before the extension"
            }
            else -> null
        }
    }
}
