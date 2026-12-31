package com.webtoapp.core.apkbuilder

import com.webtoapp.core.shell.cleartextTargets
import com.webtoapp.data.model.resolveCleartext
import com.webtoapp.core.shell.BgmShellItem
import com.webtoapp.core.shell.LrcShellTheme

data class ApkConfig(
    val meta: MetaBlock,
    val activation: ActivationBlock = ActivationBlock(),
    val adBlock: AdBlockBlock = AdBlockBlock(),
    val announcement: AnnouncementBlock = AnnouncementBlock(),
    val webView: WebViewBlock = WebViewBlock(),
    val webViewBehavior: WebViewBehaviorBlock = WebViewBehaviorBlock(),
    val screenAwake: ScreenAwakeBlock = ScreenAwakeBlock(),
    val statusBar: StatusBarBlock = StatusBarBlock(),
    val floatingWindow: FloatingWindowBlock = FloatingWindowBlock(),
    val proxy: ProxyBlock = ProxyBlock(),
    val dns: DnsBlock = DnsBlock(),
    val tlsFingerprint: TlsFingerprintBlock = TlsFingerprintBlock(),
    val errorPage: ErrorPageBlock = ErrorPageBlock(),
    val splash: SplashBlock = SplashBlock(),
    val media: MediaBlock = MediaBlock(),
    val html: HtmlBlock = HtmlBlock(),
    val gallery: GalleryBlock = GalleryBlock(),
    val bgm: BgmBlock = BgmBlock(),
    val translate: TranslateBlock = TranslateBlock(),
    val plugin: PluginBlock = PluginBlock(),
    val autoStart: AutoStartBlock = AutoStartBlock(),
    val optionalServices: OptionalServicesBlock = OptionalServicesBlock(),
    val disguise: DisguiseBlock = DisguiseBlock(),
    val deepLink: DeepLinkBlock = DeepLinkBlock(),
    val shareReceive: ShareReceiveBlock = ShareReceiveBlock(),
    val openWith: OpenWithBlock = OpenWithBlock(),
    val wordpress: WordpressBlock = WordpressBlock(),
    val nodejs: NodejsBlock = NodejsBlock(),
    val phpApp: PhpAppBlock = PhpAppBlock(),
    val pythonApp: PythonAppBlock = PythonAppBlock(),
    val goApp: GoAppBlock = GoAppBlock(),
    val multiWeb: MultiWebBlock = MultiWebBlock()
) {

    val appName: String get() = meta.appName
    val packageName: String get() = meta.packageName
    val targetUrl: String get() = meta.targetUrl
    val htmlUsesFileScheme: Boolean get() = meta.htmlUsesFileScheme
    val versionCode: Int get() = meta.versionCode
    val versionName: String get() = meta.versionName
    val iconPath: String? get() = meta.iconPath
    val runtimePermissions: com.webtoapp.data.model.ApkRuntimePermissions get() = meta.runtimePermissions
    val networkTrustConfig: com.webtoapp.data.model.NetworkTrustConfig get() = meta.networkTrustConfig
    internal val cleartextPolicy get() = networkTrustConfig.resolveCleartext(
        cleartextTargets(appType, targetUrl, htmlUsesFileScheme, multiWebSites) + buildSet<String> {
            val item = notificationServer ?: return@buildSet
            val register = if (item.wsUrl.isNotBlank()) item.registerUrl else ""
            for (endpoint in listOf(item.pollUrl, item.wsUrl, register)) {
                if (endpoint.isNotBlank()) {
                    addAll(com.webtoapp.data.model.CleartextPolicy.targets("WEB",
                        endpoint.trim().replaceFirst(Regex("^ws:", RegexOption.IGNORE_CASE),"http:"),false))
                }
            }
        }
    )
    val appType: String get() = meta.appType
    val themeType: String get() = meta.themeType
    val darkMode: String get() = meta.darkMode
    val language: String get() = meta.language
    val engineType: String get() = meta.engineType
    val targetSdkOverride: Int? get() = meta.targetSdkOverride
    val minSdkOverride: Int? get() = meta.minSdkOverride

    val activationEnabled: Boolean get() = activation.enabled
    val activationCodes: List<String> get() = activation.codes
    val activationRequireEveryTime: Boolean get() = activation.requireEveryTime
    val activationDialogTitle: String get() = activation.dialogTitle
    val activationDialogSubtitle: String get() = activation.dialogSubtitle
    val activationDialogInputLabel: String get() = activation.dialogInputLabel
    val activationDialogButtonText: String get() = activation.dialogButtonText
    val activationRemoteEnabled: Boolean get() = activation.remoteEnabled
    val activationRemoteVerifyUrl: String get() = activation.remoteVerifyUrl
    val activationRemotePublicKey: String get() = activation.remotePublicKey
    val activationRemoteOfflinePolicy: String get() = activation.remoteOfflinePolicy
    val activationRemoteDeliverUrl: Boolean get() = activation.remoteDeliverUrl
    val activationRemoteEncryptUrl: Boolean get() = activation.remoteEncryptUrl
    val activationRemoteAesKey: String get() = activation.remoteAesKey
    val activationRemoteDeviceBound: Boolean get() = activation.remoteDeviceBound
    val activationRemoteTrustMode: String get() = activation.remoteTrustMode
    val activationRemotePinnedCertificate: String get() = activation.remotePinnedCertificate
    val activationRemotePinnedCertHost: String get() = activation.remotePinnedCertHost

    val adBlockEnabled: Boolean get() = adBlock.enabled
    val adBlockRules: List<String> get() = adBlock.rules
    val adBlockSubscriptions: List<String> get() = adBlock.subscriptions

    val announcementEnabled: Boolean get() = announcement.enabled
    val announcementTitle: String get() = announcement.title
    val announcementContent: String get() = announcement.content
    val announcementContentIsHtml: Boolean get() = announcement.contentIsHtml
    val announcementLink: String get() = announcement.link
    val announcementLinkText: String get() = announcement.linkText
    val announcementTemplate: String get() = announcement.template
    val announcementShowOnce: Boolean get() = announcement.showOnce
    val announcementRequireConfirmation: Boolean get() = announcement.requireConfirmation
    val announcementAllowNeverShow: Boolean get() = announcement.allowNeverShow
    val announcementTriggerOnLaunch: Boolean get() = announcement.triggerOnLaunch
    val announcementTriggerOnNoNetwork: Boolean get() = announcement.triggerOnNoNetwork
    val announcementTriggerIntervalMinutes: Int get() = announcement.triggerIntervalMinutes

    val javaScriptEnabled: Boolean get() = webView.javaScriptEnabled
    val domStorageEnabled: Boolean get() = webView.domStorageEnabled
    val allowFileAccess: Boolean get() = webView.allowFileAccess
    val allowContentAccess: Boolean get() = webView.allowContentAccess
    val cacheEnabled: Boolean get() = webView.cacheEnabled
    val systemAutofillEnabled: Boolean get() = webView.systemAutofillEnabled
    val webViewLoginsEnabled: Boolean get() = webView.webViewLoginsEnabled
    val geckoLoginsEnabled: Boolean get() = webView.geckoLoginsEnabled
    val clearBrowsingDataOnLaunch: Boolean get() = webView.clearBrowsingDataOnLaunch
    val zoomEnabled: Boolean get() = webView.zoomEnabled
    val desktopMode: Boolean get() = webView.desktopMode
    val userAgent: String? get() = webView.userAgent
    val userAgentMode: String get() = webView.userAgentMode
    val customUserAgent: String? get() = webView.customUserAgent
    val hideToolbar: Boolean get() = webView.hideToolbar
    val browserToolbarEnabled: Boolean get() = webView.browserToolbarEnabled
    val toolbarShowTitle: Boolean get() = webView.toolbarShowTitle
    val toolbarShowUrl: Boolean get() = webView.toolbarShowUrl
    val toolbarShowBack: Boolean get() = webView.toolbarShowBack
    val toolbarShowForward: Boolean get() = webView.toolbarShowForward
    val toolbarShowRefresh: Boolean get() = webView.toolbarShowRefresh
    val toolbarShowConsole: Boolean get() = webView.toolbarShowConsole
    val toolbarShowFind: Boolean get() = webView.toolbarShowFind
    val hidePluginFloatingButton: Boolean get() = webView.hidePluginFloatingButton
    val showStatusBarInFullscreen: Boolean get() = webView.showStatusBarInFullscreen
    val showNavigationBarInFullscreen: Boolean get() = webView.showNavigationBarInFullscreen
    val showToolbarInFullscreen: Boolean get() = webView.showToolbarInFullscreen
    val fullscreenContentPaddingDp: Int get() = webView.fullscreenContentPaddingDp
    val fullscreenContentPaddingTopDp: Int? get() = webView.fullscreenContentPaddingTopDp
    val fullscreenContentPaddingBottomDp: Int? get() = webView.fullscreenContentPaddingBottomDp
    val fullscreenContentPaddingStartDp: Int? get() = webView.fullscreenContentPaddingStartDp
    val fullscreenContentPaddingEndDp: Int? get() = webView.fullscreenContentPaddingEndDp
    val landscapeMode: Boolean get() = webView.landscapeMode
    val orientationMode: String get() = webView.orientationMode
    val injectScripts: List<com.webtoapp.data.model.UserScript> get() = webView.injectScripts
    val longPressMenuEnabled: Boolean get() = webView.longPressMenuEnabled
    val longPressMenuStyle: String get() = webView.longPressMenuStyle
    val longPressHapticOnActionOnly: Boolean get() = webView.longPressHapticOnActionOnly

    val popupBlockerEnabled: Boolean get() = webView.popupBlockerEnabled
    val openExternalLinks: Boolean get() = webView.openExternalLinks
    val showFloatingBackButton: Boolean get() = webView.showFloatingBackButton
    val swipeRefreshEnabled: Boolean get() = webView.swipeRefreshEnabled
    val overscrollEffectEnabled: Boolean get() = webView.overscrollEffectEnabled
    val swipeRefreshZone: String get() = webView.swipeRefreshZone
    val fullscreenEnabled: Boolean get() = webView.fullscreenEnabled
    val performanceOptimization: Boolean get() = webView.performanceOptimization
    val pwaOfflineEnabled: Boolean get() = webView.pwaOfflineEnabled
    val pwaOfflineStrategy: String get() = webView.pwaOfflineStrategy
    val keyboardAdjustMode: String get() = webView.keyboardAdjustMode

    val initialScale: Int get() = webViewBehavior.initialScale
    val pageZoomPercent: Int get() = webViewBehavior.pageZoomPercent
    val viewportMode: String get() = webViewBehavior.viewportMode
    val customViewportWidth: Int get() = webViewBehavior.customViewportWidth
    val newWindowBehavior: String get() = webViewBehavior.newWindowBehavior
    val enablePaymentSchemes: Boolean get() = webViewBehavior.enablePaymentSchemes
    val enableShareBridge: Boolean get() = webViewBehavior.enableShareBridge
    val enableZoomPolyfill: Boolean get() = webViewBehavior.enableZoomPolyfill
    val enableCrossOriginIsolation: Boolean get() = webViewBehavior.enableCrossOriginIsolation
    val hideUrlPreview: Boolean get() = webViewBehavior.hideUrlPreview
    val decodeBase64DeepLinks: Boolean get() = webViewBehavior.decodeBase64DeepLinks
    val mediaAutoplayEnabled: Boolean get() = webViewBehavior.mediaAutoplayEnabled
    val acceptThirdPartyCookies: Boolean get() = webViewBehavior.acceptThirdPartyCookies
    val enableKernelDisguise: Boolean get() = webViewBehavior.enableKernelDisguise
    val enableImageRepair: Boolean get() = webViewBehavior.enableImageRepair
    val enableScrollMemory: Boolean get() = webViewBehavior.enableScrollMemory
    val enableBackStatePreservation: Boolean get() = webViewBehavior.enableBackStatePreservation
    val followSystemDarkMode: Boolean get() = webViewBehavior.followSystemDarkMode
    val enableClipboardPolyfill: Boolean get() = webViewBehavior.enableClipboardPolyfill
    val enableNotificationPolyfill: Boolean get() = webViewBehavior.enableNotificationPolyfill
    val geolocationEnabled: Boolean get() = webViewBehavior.geolocationEnabled
    val enableOrientationPolyfill: Boolean get() = webViewBehavior.enableOrientationPolyfill
    val enableCompatPolyfills: Boolean get() = webViewBehavior.enableCompatPolyfills
    val enableNativeBridge: Boolean get() = webViewBehavior.enableNativeBridge
    val javaScriptCanOpenWindows: Boolean get() = webViewBehavior.javaScriptCanOpenWindows
    val databaseEnabled: Boolean get() = webViewBehavior.databaseEnabled
    val enableCookiePersistence: Boolean get() = webViewBehavior.enableCookiePersistence
    val enablePrivateNetworkBridge: Boolean get() = webViewBehavior.enablePrivateNetworkBridge
    val enableCorsBypass: Boolean get() = webViewBehavior.enableCorsBypass
    val allowMixedContent: Boolean get() = webViewBehavior.allowMixedContent
    val enableBlobDownloadInterception: Boolean get() = webViewBehavior.enableBlobDownloadInterception
    val enablePrintBridge: Boolean get() = webViewBehavior.enablePrintBridge
    val enableMediaSession: Boolean get() = webViewBehavior.enableMediaSession
    val backgroundMediaPlayback: Boolean get() = webViewBehavior.backgroundMediaPlayback
    val downloadEnabled: Boolean get() = webView.downloadEnabled
    val openDownloadedApks: Boolean get() = webView.openDownloadedApks
    val downloadLocationMode: String get() = webView.downloadLocationMode
    val customDownloadDirUri: String get() = webView.customDownloadDirUri
    val enableCloudflareCompat: Boolean get() = webViewBehavior.enableCloudflareCompat
    val primeUserActivation: Boolean get() = webViewBehavior.primeUserActivation

    val fullscreenVideoOrientation: String get() = webViewBehavior.fullscreenVideoOrientation

    val failoverEnabled: Boolean get() = webViewBehavior.failoverEnabled
    val failoverUrls: List<String> get() = webViewBehavior.failoverUrls
    val failoverTriggerNetworkError: Boolean get() = webViewBehavior.failoverTriggerNetworkError
    val failoverTriggerHttp5xx: Boolean get() = webViewBehavior.failoverTriggerHttp5xx
    val failoverTriggerHttp4xx: Boolean get() = webViewBehavior.failoverTriggerHttp4xx
    val failoverTriggerTimeout: Boolean get() = webViewBehavior.failoverTriggerTimeout
    val failoverTimeoutSeconds: Int get() = webViewBehavior.failoverTimeoutSeconds

    val autoRefreshEnabled: Boolean get() = webViewBehavior.autoRefreshEnabled
    val autoRefreshIntervalSec: Int get() = webViewBehavior.autoRefreshIntervalSec
    val autoRefreshShowCountdown: Boolean get() = webViewBehavior.autoRefreshShowCountdown

    val keepScreenOn: Boolean get() = screenAwake.keepScreenOn
    val screenAwakeMode: String get() = screenAwake.mode
    val screenAwakeTimeoutMinutes: Int get() = screenAwake.timeoutMinutes
    val screenBrightness: Int get() = screenAwake.brightness

    val statusBarColorMode: String get() = statusBar.colorMode
    val statusBarColor: String? get() = statusBar.color
    val statusBarDarkIcons: Boolean? get() = statusBar.darkIcons
    val statusBarBackgroundType: String get() = statusBar.backgroundType
    val statusBarBackgroundImage: String? get() = statusBar.backgroundImage
    val statusBarBackgroundAlpha: Float get() = statusBar.backgroundAlpha
    val statusBarHeightDp: Int get() = statusBar.heightDp
    val statusBarColorModeDark: String get() = statusBar.colorModeDark
    val statusBarColorDark: String? get() = statusBar.colorDark
    val statusBarDarkIconsDark: Boolean? get() = statusBar.darkIconsDark
    val statusBarBackgroundTypeDark: String get() = statusBar.backgroundTypeDark
    val statusBarBackgroundImageDark: String? get() = statusBar.backgroundImageDark
    val statusBarBackgroundAlphaDark: Float get() = statusBar.backgroundAlphaDark

    val floatingWindowEnabled: Boolean get() = floatingWindow.enabled
    val floatingWindowSizePercent: Int get() = floatingWindow.windowSizePercent
    val floatingWindowWidthPercent: Int get() = floatingWindow.widthPercent
    val floatingWindowHeightPercent: Int get() = floatingWindow.heightPercent
    val floatingWindowLockAspectRatio: Boolean get() = floatingWindow.lockAspectRatio
    val floatingWindowAspectRatioMode: String get() = floatingWindow.aspectRatioMode
    val floatingWindowCustomAspectRatioWidth: Int get() = floatingWindow.customAspectRatioWidth
    val floatingWindowCustomAspectRatioHeight: Int get() = floatingWindow.customAspectRatioHeight
    val floatingWindowOpacity: Int get() = floatingWindow.opacity
    val floatingWindowCornerRadius: Int get() = floatingWindow.cornerRadius
    val floatingWindowBorderStyle: String get() = floatingWindow.borderStyle
    val floatingWindowMinimizedIconPath: String? get() = floatingWindow.minimizedIconPath
    val floatingWindowShowTitleBar: Boolean get() = floatingWindow.showTitleBar
    val floatingWindowAutoHideTitleBar: Boolean get() = floatingWindow.autoHideTitleBar
    val floatingWindowStartMinimized: Boolean get() = floatingWindow.startMinimized
    val floatingWindowRememberPosition: Boolean get() = floatingWindow.rememberPosition
    val floatingWindowEdgeSnapping: Boolean get() = floatingWindow.edgeSnapping
    val floatingWindowShowResizeHandle: Boolean get() = floatingWindow.showResizeHandle
    val floatingWindowLockPosition: Boolean get() = floatingWindow.lockPosition

    val proxyMode: String get() = proxy.mode
    val proxyHost: String get() = proxy.host
    val proxyPort: Int get() = proxy.port
    val proxyType: String get() = proxy.type
    val pacUrl: String get() = proxy.pacUrl
    val proxyBypassRules: List<String> get() = proxy.bypassRules
    val proxyUsername: String get() = proxy.username
    val proxyPassword: String get() = proxy.password
    val hostsMappingEnabled: Boolean get() = proxy.hostsMappingEnabled
    val hostsMappings: List<com.webtoapp.data.model.HostMappingEntry> get() = proxy.hostsMappings

    val tlsFingerprintEnabled: Boolean get() = tlsFingerprint.enabled
    val tlsFingerprintTemplate: String get() = tlsFingerprint.template
    val tlsFingerprintCustomCiphers: List<String> get() = tlsFingerprint.customCipherSuites
    val tlsFingerprintForceHttp3: Boolean get() = tlsFingerprint.forceHttp3
    val antiCaptureEnabled: Boolean get() = webView.antiCapture

    val dnsMode: String get() = dns.mode
    val dnsConfig: DnsApkConfig get() = dns.config

    val errorPageMode: String get() = errorPage.mode
    val errorPageBuiltInStyle: String get() = errorPage.builtInStyle
    val errorPageShowMiniGame: Boolean get() = errorPage.showMiniGame
    val errorPageMiniGameType: String get() = errorPage.miniGameType
    val errorPageAutoRetrySeconds: Int get() = errorPage.autoRetrySeconds
    val errorPageCustomHtml: String get() = errorPage.customHtml
    val errorPageCustomMediaPath: String get() = errorPage.customMediaPath
    val errorPageRetryButtonText: String get() = errorPage.retryButtonText
    val errorPageShowHttp4xxErrorUi: Boolean get() = errorPage.showHttp4xxErrorUi
    val errorPageShowHttp5xxErrorUi: Boolean get() = errorPage.showHttp5xxErrorUi
    val errorPageShowNetworkErrorUi: Boolean get() = errorPage.showNetworkErrorUi
    val errorPageShowSslErrorUi: Boolean get() = errorPage.showSslErrorUi
    val errorPageShowRenderCrashErrorUi: Boolean get() = errorPage.showRenderCrashErrorUi

    val splashEnabled: Boolean get() = splash.enabled
    val splashType: String get() = splash.type
    val splashDuration: Int get() = splash.duration
    val splashClickToSkip: Boolean get() = splash.clickToSkip
    val splashVideoStartMs: Long get() = splash.videoStartMs
    val splashVideoEndMs: Long get() = splash.videoEndMs
    val splashLandscape: Boolean get() = splash.landscape
    val splashFillScreen: Boolean get() = splash.fillScreen
    val splashEnableAudio: Boolean get() = splash.enableAudio

    val mediaEnableAudio: Boolean get() = media.enableAudio
    val mediaLoop: Boolean get() = media.loop
    val mediaAutoPlay: Boolean get() = media.autoPlay
    val mediaFillScreen: Boolean get() = media.fillScreen
    val mediaLandscape: Boolean get() = media.landscape
    val mediaKeepScreenOn: Boolean get() = media.keepScreenOn

    val htmlEntryFile: String get() = html.entryFile
    val htmlEnableJavaScript: Boolean get() = html.enableJavaScript
    val htmlEnableLocalStorage: Boolean get() = html.enableLocalStorage

    val galleryItems: List<GalleryShellItemConfig> get() = gallery.items
    val galleryPlayMode: String get() = gallery.playMode
    val galleryImageInterval: Int get() = gallery.imageInterval
    val galleryLoop: Boolean get() = gallery.loop
    val galleryAutoPlay: Boolean get() = gallery.autoPlay
    val galleryBackgroundColor: String get() = gallery.backgroundColor
    val galleryShowThumbnailBar: Boolean get() = gallery.showThumbnailBar
    val galleryShowMediaInfo: Boolean get() = gallery.showMediaInfo
    val galleryOrientation: String get() = gallery.orientation
    val galleryEnableAudio: Boolean get() = gallery.enableAudio
    val galleryVideoAutoNext: Boolean get() = gallery.videoAutoNext
    val galleryShuffleOnLoop: Boolean get() = gallery.shuffleOnLoop
    val galleryDefaultView: String get() = gallery.defaultView
    val galleryGridColumns: Int get() = gallery.gridColumns
    val gallerySortOrder: String get() = gallery.sortOrder
    val galleryRememberPosition: Boolean get() = gallery.rememberPosition

    val bgmEnabled: Boolean get() = bgm.enabled
    val bgmPlaylist: List<BgmShellItem> get() = bgm.playlist
    val bgmPlayMode: String get() = bgm.playMode
    val bgmVolume: Float get() = bgm.volume
    val bgmAutoPlay: Boolean get() = bgm.autoPlay
    val bgmShowLyrics: Boolean get() = bgm.showLyrics
    val bgmLrcTheme: LrcShellTheme? get() = bgm.lrcTheme

    val translateEnabled: Boolean get() = translate.enabled
    val translateTargetLanguage: String get() = translate.targetLanguage
    val translateShowButton: Boolean get() = translate.showButton
    val translateAutoOnLoad: Boolean get() = translate.autoOnLoad
    val translatePreferredEngine: String get() = translate.preferredEngine

    val pluginsEnabled: Boolean get() = plugin.enabled
    val pluginIds: List<String> get() = plugin.pluginIds
    val embeddedPlugins: List<EmbeddedPlugin> get() = plugin.embeddedPlugins
    val pluginEntryStyle: String get() = plugin.entryStyle
    val pluginPanelStyle: String get() = plugin.panelStyle

    val autoStartEnabled: Boolean get() = autoStart.enabled
    val bootStartEnabled: Boolean get() = autoStart.bootStartEnabled
    val scheduledStartEnabled: Boolean get() = autoStart.scheduledStartEnabled
    val scheduledTime: String get() = autoStart.scheduledTime
    val scheduledDays: List<Int> get() = autoStart.scheduledDays

    val isolationEnabled: Boolean get() = optionalServices.isolationEnabled
    val isolationConfig: com.webtoapp.core.privacy.IsolationConfig? get() = optionalServices.isolationConfig
    val backgroundRunEnabled: Boolean get() = optionalServices.backgroundRunEnabled
    val backgroundRunConfig: BackgroundRunConfig? get() = optionalServices.backgroundRunConfig
    internal val needsBackgroundRunService: Boolean get() = backgroundRunEnabled ||
        notificationEnabled && javaScriptEnabled && enableNativeBridge && webViewBehavior.nativeBridgeNotificationPersistent
    internal val notificationJob: Boolean get() = notificationEnabled && notificationConfig?.background == true &&
        (notificationServer != null || appType == "WEB" && !clearBrowsingDataOnLaunch && targetUrl.startsWith("https://", true))
    internal val notificationServer: NotificationConfig? get() = notificationConfig?.takeIf {
        notificationEnabled && it.background && (it.wsUrl.isNotBlank() || it.pollUrl.isNotBlank())
    }
    val notificationEnabled: Boolean get() = optionalServices.notificationEnabled
    val notificationConfig: NotificationConfig? get() = optionalServices.notificationConfig

    val hardeningEnabled: Boolean get() = optionalServices.hardeningEnabled
    val hardeningThreatResponse: String get() = optionalServices.hardeningThreatResponse

    val browserDisguiseConfig: com.webtoapp.core.appearance.BrowserDisguiseConfig? get() = disguise.browserDisguiseConfig
    val deviceDisguiseConfig: com.webtoapp.core.appearance.DeviceDisguiseConfig? get() = disguise.deviceDisguiseConfig

    val deepLinkEnabled: Boolean get() = deepLink.enabled
    val deepLinkHosts: List<String> get() = deepLink.hosts
    val deepLinkSchemes: List<String> get() = deepLink.schemes

    val shareReceiveEnabled: Boolean get() = shareReceive.enabled
    val shareReceiveImages: Boolean get() = shareReceive.images
    val shareReceiveText: Boolean get() = shareReceive.text
    val shareDeliveryMode: String get() = shareReceive.deliveryMode
    val sharePromptBeforeUse: Boolean get() = shareReceive.promptBeforeUse
    val shareShowReceivedToast: Boolean get() = shareReceive.showReceivedToast
    val shareReceiveMimeTypes: List<String> get() = shareReceive.mimeTypes
    val openWithEnabled: Boolean get() = openWith.enabled

    val wordpressSiteTitle: String get() = wordpress.siteTitle
    val wordpressAdminUser: String get() = wordpress.adminUser
    val wordpressAdminEmail: String get() = wordpress.adminEmail
    val wordpressAdminPassword: String get() = wordpress.adminPassword
    val wordpressThemeName: String get() = wordpress.themeName
    val wordpressPlugins: List<String> get() = wordpress.plugins
    val wordpressActivePlugins: List<String> get() = wordpress.activePlugins
    val wordpressPermalinkStructure: String get() = wordpress.permalinkStructure
    val wordpressSiteLanguage: String get() = wordpress.siteLanguage
    val wordpressAutoInstall: Boolean get() = wordpress.autoInstall
    val wordpressPhpPort: Int get() = wordpress.phpPort

    val nodejsMode: String get() = nodejs.mode
    val nodejsPort: Int get() = nodejs.port
    val nodejsEntryFile: String get() = nodejs.entryFile
    val nodejsEnvVars: Map<String, String> get() = nodejs.envVars
    val nodejsCustomNodeExtensions: List<com.webtoapp.data.model.CustomNodeExtension> get() = nodejs.customNodeExtensions

    val phpAppFramework: String get() = phpApp.framework
    val phpAppDocumentRoot: String get() = phpApp.documentRoot
    val phpAppEntryFile: String get() = phpApp.entryFile
    val phpAppPort: Int get() = phpApp.port
    val phpAppEnvVars: Map<String, String> get() = phpApp.envVars

    val pythonAppFramework: String get() = pythonApp.framework
    val pythonAppEntryFile: String get() = pythonApp.entryFile
    val pythonAppEntryModule: String get() = pythonApp.entryModule
    val pythonAppServerType: String get() = pythonApp.serverType
    val pythonAppPort: Int get() = pythonApp.port
    val pythonAppEnvVars: Map<String, String> get() = pythonApp.envVars
    val pythonAppCustomPythonExtensions: List<com.webtoapp.data.model.CustomPythonExtension> get() = pythonApp.customPythonExtensions

    val goAppFramework: String get() = goApp.framework
    val goAppBinaryName: String get() = goApp.binaryName
    val goAppTargetArch: String get() = goApp.targetArch
    val goAppPort: Int get() = goApp.port
    val goAppStaticDir: String get() = goApp.staticDir
    val goAppEnvVars: Map<String, String> get() = goApp.envVars

    val multiWebSites: List<com.webtoapp.core.shell.MultiWebSiteShellConfig> get() = multiWeb.sites
    val multiWebDisplayMode: String get() = multiWeb.displayMode
    val multiWebRefreshInterval: Int get() = multiWeb.refreshInterval
    val multiWebShowSiteIcons: Boolean get() = multiWeb.showSiteIcons
    val multiWebProjectId: String get() = multiWeb.projectId

    companion object
}

data class MetaBlock(
    val appName: String,
    val packageName: String,
    val targetUrl: String,
    val versionCode: Int = 1,
    val versionName: String = "1.0.0",
    val iconPath: String? = null,
    val runtimePermissions: com.webtoapp.data.model.ApkRuntimePermissions = com.webtoapp.data.model.ApkRuntimePermissions(),
    val networkTrustConfig: com.webtoapp.data.model.NetworkTrustConfig = com.webtoapp.data.model.NetworkTrustConfig(),
    val appType: String = "WEB",
    val themeType: String = "AURORA",
    val darkMode: String = "SYSTEM",
    val runtimeColors: com.webtoapp.ui.theme.RuntimeColors? = null,
    val language: String = "CHINESE",
    val engineType: String = "SYSTEM_WEBVIEW",
    val htmlUsesFileScheme: Boolean = false,
    val loggingEnabled: Boolean = false,
    val androidTvMode: Boolean = false,
    val appDocuments: com.webtoapp.data.model.AppDocumentsConfig? = null,
    val targetSdkOverride: Int? = null,
    val minSdkOverride: Int? = null,
    val nativeLaunchSceneJson: String? = null
)

data class ActivationBlock(
    val enabled: Boolean = false,
    val codes: List<String> = emptyList(),
    val requireEveryTime: Boolean = false,
    val dialogTitle: String = "",
    val dialogSubtitle: String = "",
    val dialogInputLabel: String = "",
    val dialogButtonText: String = "",
    val remoteEnabled: Boolean = false,
    val remoteVerifyUrl: String = "",
    val remotePublicKey: String = "",    val remoteOfflinePolicy: String = "ALLOW_CACHED",
    val remoteDeliverUrl: Boolean = false,
    val remoteEncryptUrl: Boolean = false,
    val remoteAesKey: String = "",
    val remoteDeviceBound: Boolean = false,
    val remoteTrustMode: String = "SYSTEM",
    val remotePinnedCertificate: String = "",
    val remotePinnedCertHost: String = ""
)

data class AdBlockBlock(
    val enabled: Boolean = false,
    val rules: List<String> = emptyList(),
    val subscriptions: List<String> = emptyList()
)

data class AnnouncementBlock(
    val enabled: Boolean = false,
    val title: String = "",
    val content: String = "",
    val contentIsHtml: Boolean = false,
    val link: String = "",
    val linkText: String = "",
    val template: String = "MINIMAL",
    val showOnce: Boolean = true,
    val requireConfirmation: Boolean = false,
    val allowNeverShow: Boolean = false,
    val triggerOnLaunch: Boolean = true,
    val triggerOnNoNetwork: Boolean = false,
    val triggerIntervalMinutes: Int = 0,
    val version: Int = 1,
    val triggerIntervalIncludeLaunch: Boolean = false,
    val showIcon: Boolean = true,
    val hasCustomIcon: Boolean = false
)

data class WebViewBlock(
    val javaScriptEnabled: Boolean = true,
    val domStorageEnabled: Boolean = true,
    val allowFileAccess: Boolean = false,
    val allowFileAccessFromFileURLs: Boolean = false,
    val allowUniversalAccessFromFileURLs: Boolean = false,
    val allowContentAccess: Boolean = true,
    val cacheEnabled: Boolean = true,
    val clearBrowsingDataOnLaunch: Boolean = false,
    val browserLaunch: com.webtoapp.data.model.BrowserLaunchConfig = com.webtoapp.data.model.BrowserLaunchConfig(),
    val systemAutofillEnabled: Boolean = false,
    val webViewLoginsEnabled: Boolean = false,
    val geckoLoginsEnabled: Boolean = false,
    val clientCertificateAuthEnabled: Boolean = false,
    val zoomEnabled: Boolean = true,
    val desktopMode: Boolean = false,
    val userAgent: String? = null,
    val userAgentMode: String = "DEFAULT",
    val customUserAgent: String? = null,
    val hideToolbar: Boolean = false,
    val browserToolbarEnabled: Boolean = false,
    val toolbarShowTitle: Boolean = true,
    val toolbarShowUrl: Boolean = true,
    val toolbarShowBack: Boolean = true,
    val toolbarShowForward: Boolean = true,
    val toolbarShowRefresh: Boolean = true,
    val toolbarShowConsole: Boolean = true,
    val toolbarShowFind: Boolean = true,
    val hidePluginFloatingButton: Boolean = false,
    val showStatusBarInFullscreen: Boolean = false,
    val hideStatusBarInVideoFullscreen: Boolean = true,
    val showNavigationBarInFullscreen: Boolean = false,
    val showToolbarInFullscreen: Boolean = false,
    val displayCutoutMode: String = "SHORT_EDGES",
    val fullscreenContentPaddingDp: Int = 0,
    val fullscreenContentPaddingTopDp: Int? = null,
    val fullscreenContentPaddingBottomDp: Int? = null,
    val fullscreenContentPaddingStartDp: Int? = null,
    val fullscreenContentPaddingEndDp: Int? = null,
    val landscapeMode: Boolean = false,
    val orientationMode: String = "PORTRAIT",
    val injectScripts: List<com.webtoapp.data.model.UserScript> = emptyList(),
    val longPressMenuEnabled: Boolean = false,
    val longPressMenuStyle: String = "DISABLED",
    val longPressHapticOnActionOnly: Boolean = false,

    val popupBlockerEnabled: Boolean = false,
    val openExternalLinks: Boolean = false,
    val openTappedLinksInBrowser: Boolean = false,
    val showFloatingBackButton: Boolean = false,
    val backButtonBehavior: String = "GO_BACK",
    val controlAccent: com.webtoapp.data.model.ControlAccentConfig = com.webtoapp.data.model.ControlAccentConfig(),
    val virtualController: com.webtoapp.data.model.VirtualControllerConfig = com.webtoapp.data.model.VirtualControllerConfig(),
    val forwardVolumeKeys: Boolean = false,
    val consumeVolumeKeys: Boolean = false,
    val mediaAlbumName: String = "",
    val swipeRefreshEnabled: Boolean = true,
    val swipeRefreshZone: String = "TOP_EDGE",
    val overscrollEffectEnabled: Boolean = true,
    val fullscreenEnabled: Boolean = true,
    val performanceOptimization: Boolean = false,
    val pwaOfflineEnabled: Boolean = false,
    val pwaOfflineStrategy: String = "NETWORK_FIRST",
    val staticAssetPackEnabled: Boolean = false,
    val staticAssetPackMaxAgeDays: Int = 30,
    val staticAssetPackIncludeImages: Boolean = false,
    val staticAssetPackIncludeCdn: Boolean = true,
    val staticAssetPackMaxTotalSizeMb: Int = 50,
    val keyboardAdjustMode: String = "RESIZE",
    val downloadEnabled: Boolean = true,
    val openDownloadedApks: Boolean = false,
    val downloadLocationMode: String = "SYSTEM_DOWNLOAD",
    val customDownloadDirUri: String = "",
    val antiCapture: Boolean = false
)

data class WebViewBehaviorBlock(
    val initialScale: Int = 0,
    val pageZoomPercent: Int = 100,
    val pageZoomBasisPoints: Int? = null,
    val textZoomPercent: Int? = null,
    val viewportMode: String = "DEFAULT",
    val customViewportWidth: Int = 0,
    val newWindowBehavior: String = "SAME_WINDOW",
    val enablePaymentSchemes: Boolean = true,
    val enableShareBridge: Boolean = true,
    val enableZoomPolyfill: Boolean = true,
    val enableCrossOriginIsolation: Boolean = false,
    val hideUrlPreview: Boolean = false,

    val decodeBase64DeepLinks: Boolean = false,
    val decodeBase64Mode: String = "GESTURE_ONLY",
    val javaScriptCanOpenWindows: Boolean = false,
    val jsOpenWindowsPolicy: String = "ALLOW",
    val mediaAutoplayEnabled: Boolean = false,
    val mediaAutoplayScope: String = "VIDEO_ONLY",
    val acceptThirdPartyCookies: Boolean = false,
    val thirdPartyCookieMode: String = "SAME_SITE_LAX",
    val enableKernelDisguise: Boolean = false,
    val kernelDisguiseLevel: String = "STANDARD",
    val kernelFlavor: String = "SYSTEM_DEFAULT",
    val enableImageRepair: Boolean = false,
    val enableScrollMemory: Boolean = false,
    val enableBackStatePreservation: Boolean = false,
    val resumeLastPageOnLaunch: Boolean = false,
    val followSystemDarkMode: Boolean = false,
    val enableClipboardPolyfill: Boolean = false,
    val enableNotificationPolyfill: Boolean = false,
    val geolocationEnabled: Boolean = false,
    val geolocationAccuracy: String = "COARSE",
    val geolocationPolicy: String = "ALWAYS_ASK",
    val enableOrientationPolyfill: Boolean = false,
    val enableCompatPolyfills: Boolean = false,
    val enableNativeBridge: Boolean = false,
    val nativeBridgeClipboard: Boolean = true,
    val nativeBridgeVibration: Boolean = true,
    val nativeBridgeGeolocation: Boolean = true,
    val nativeBridgeBrightness: Boolean = true,
    val nativeBridgeNotification: Boolean = true,
    val nativeBridgeNotificationScheduled: Boolean = true,
    val nativeBridgeNotificationPersistent: Boolean = true,
    val nativeBridgeDownload: Boolean = true,
    val nativeBridgePrivateNetwork: Boolean = true,
    val nativeBridgeScreenWake: Boolean = true,
    val nativeBridgeOpenExternal: Boolean = true,
    val nativeBridgeDeviceInfo: Boolean = true,
    val nativeBridgeSecurityInfo: Boolean = true,
    val nativeBridgeNetworkInfo: Boolean = true,
    val nativeBridgeToast: Boolean = true,
    val nativeBridgeLogging: Boolean = true,
    val nativeBridgeFindInPage: Boolean = true,
    val nativeBridgeOrientation: Boolean = true,
    val nativeBridgeFullscreen: Boolean = true,
    val nativeBridgePrint: Boolean = true,
    val nativeBridgeGoogleSignIn: Boolean = false,
    val nativeBridgeGoogleSignInClientId: String = "",
    val nativeBridgeDirectory: Boolean = false,
    val databaseEnabled: Boolean = true,
    val enableCookiePersistence: Boolean = true,
    val enablePrivateNetworkBridge: Boolean = false,
    val privateNetworkScope: String = "LOCAL_ONLY",
    val enableCorsBypass: Boolean = true,
    val allowMixedContent: Boolean = false,
    val mixedContentMode: String = "COMPATIBILITY",
    val enableBlobDownloadInterception: Boolean = true,
    val blobInterceptScope: String = "ALL",
    val blobInterceptThresholdMb: Int = 5,
    val enablePrintBridge: Boolean = true,
    val enableMediaSession: Boolean = false,
    val backgroundMediaPlayback: Boolean = false,
    val enableCloudflareCompat: Boolean = true,
    val cloudflareCompatMode: String = "AUTO_DETECT",
    val primeUserActivation: Boolean = false,
    val primeUserActivationMode: String = "SYNTHETIC_TAP",
    val primeUserActivationTiming: String = "ON_PAGE_FINISHED",

    val fullscreenVideoOrientation: String = "AUTO_SENSOR_LANDSCAPE",

    val failoverEnabled: Boolean = false,
    val failoverUrls: List<String> = emptyList(),
    val failoverTriggerNetworkError: Boolean = true,
    val failoverTriggerHttp5xx: Boolean = true,
    val failoverTriggerHttp4xx: Boolean = false,
    val failoverTriggerTimeout: Boolean = false,
    val failoverTimeoutSeconds: Int = 15,

    val autoRefreshEnabled: Boolean = false,
    val autoRefreshIntervalSec: Int = 60,
    val autoRefreshShowCountdown: Boolean = true
)

data class ScreenAwakeBlock(
    val keepScreenOn: Boolean = false,
    val mode: String = "OFF",
    val timeoutMinutes: Int = 30,
    val brightness: Int = -1
)

data class StatusBarBlock(
    val colorMode: String = "TRANSPARENT",
    val color: String? = null,
    val darkIcons: Boolean? = null,
    val backgroundType: String = "COLOR",
    val backgroundImage: String? = null,
    val backgroundAlpha: Float = 1.0f,
    val heightDp: Int = -1,
    val colorModeDark: String = "TRANSPARENT",
    val colorDark: String? = null,
    val darkIconsDark: Boolean? = null,
    val backgroundTypeDark: String = "COLOR",
    val backgroundImageDark: String? = null,
    val backgroundAlphaDark: Float = 1.0f
)

data class FloatingWindowBlock(
    val enabled: Boolean = false,
    val windowSizePercent: Int = 80,
    val widthPercent: Int = 80,
    val heightPercent: Int = 80,
    val lockAspectRatio: Boolean = true,
    val aspectRatioMode: String = "SCREEN",
    val customAspectRatioWidth: Int = 16,
    val customAspectRatioHeight: Int = 9,
    val opacity: Int = 100,
    val cornerRadius: Int = 16,
    val borderStyle: String = "SUBTLE",
    val minimizedIconPath: String? = null,
    val minimizedIconSizePercent: Int = 100,
    val minimizedIconEdgeDocking: Boolean = false,
    val showTitleBar: Boolean = true,
    val autoHideTitleBar: Boolean = false,
    val startMinimized: Boolean = false,
    val rememberPosition: Boolean = true,
    val edgeSnapping: Boolean = true,
    val showResizeHandle: Boolean = true,
    val lockPosition: Boolean = false
)

data class ProxyBlock(
    val mode: String = "NONE",
    val host: String = "",
    val port: Int = 0,
    val type: String = "HTTP",
    val pacUrl: String = "",
    val bypassRules: List<String> = emptyList(),
    val username: String = "",
    val password: String = "",
    val hostsMappingEnabled: Boolean = false,
    val hostsMappings: List<com.webtoapp.data.model.HostMappingEntry> = emptyList()
)

data class DnsBlock(
    val mode: String = "SYSTEM",
    val config: DnsApkConfig = DnsApkConfig()
)

data class TlsFingerprintBlock(
    val enabled: Boolean = false,
    val template: String = "CHROME_131",
    val customCipherSuites: List<String> = emptyList(),
    val forceHttp3: Boolean = false
)

data class ErrorPageBlock(
    val mode: String = "BUILTIN_STYLE",
    val builtInStyle: String = "MATERIAL",
    val showMiniGame: Boolean = false,
    val miniGameType: String = "RANDOM",
    val autoRetrySeconds: Int = 15,
    val customHtml: String = "",
    val customMediaPath: String = "",
    val retryButtonText: String = "",
    val showHttp4xxErrorUi: Boolean = true,
    val showHttp5xxErrorUi: Boolean = true,
    val showNetworkErrorUi: Boolean = true,
    val showSslErrorUi: Boolean = true,
    val showRenderCrashErrorUi: Boolean = true,
    val ignoreSslErrors: Boolean = false
)

data class SplashBlock(
    val enabled: Boolean = false,
    val type: String = "IMAGE",
    val duration: Int = 3,
    val clickToSkip: Boolean = true,
    val videoStartMs: Long = 0,
    val videoEndMs: Long = 5000,
    val landscape: Boolean = false,
    val fillScreen: Boolean = true,
    val enableAudio: Boolean = false,
    val mediaPath: String? = null,
    val showCountdown: Boolean = true,
    val lottie: com.webtoapp.data.model.LottieSplashOptions = com.webtoapp.data.model.LottieSplashOptions()
)

data class MediaBlock(
    val enableAudio: Boolean = true,
    val loop: Boolean = true,
    val autoPlay: Boolean = true,
    val fillScreen: Boolean = true,
    val landscape: Boolean = false,
    val keepScreenOn: Boolean = true,
    val backgroundColor: String = "#000000"
)

data class HtmlBlock(
    val entryFile: String = "index.html",
    val enableJavaScript: Boolean = true,
    val enableLocalStorage: Boolean = true,
    val backgroundColor: String = "#FFFFFF",
    val loadMode: String = "AUTO",
    val port: Int = 0,
    val portConflictMode: String = "AUTO_KILL"
)

data class GalleryBlock(
    val items: List<GalleryShellItemConfig> = emptyList(),
    val playMode: String = "SEQUENTIAL",
    val imageInterval: Int = 3,
    val loop: Boolean = true,
    val autoPlay: Boolean = false,
    val backgroundColor: String = "#000000",
    val showThumbnailBar: Boolean = true,
    val showMediaInfo: Boolean = true,
    val orientation: String = "PORTRAIT",
    val enableAudio: Boolean = true,
    val videoAutoNext: Boolean = true,
    val shuffleOnLoop: Boolean = false,
    val defaultView: String = "GRID",
    val gridColumns: Int = 3,
    val sortOrder: String = "CUSTOM",
    val rememberPosition: Boolean = true,
    val useDeviceFolder: Boolean = false,
    val categories: List<com.webtoapp.data.model.GalleryCategory> = emptyList()
) {
    val useLaunchCatalog: Boolean
        get() = items.size >= com.webtoapp.core.shell.GalleryLaunchCatalog.MINIMUM_ITEMS &&
            !useDeviceFolder && categories.isEmpty() && sortOrder == "CUSTOM" &&
            playMode == "SEQUENTIAL" && !rememberPosition && !shuffleOnLoop
}

data class BgmBlock(
    val enabled: Boolean = false,
    val playlist: List<BgmShellItem> = emptyList(),
    val playMode: String = "LOOP",
    val volume: Float = 0.5f,
    val autoPlay: Boolean = true,
    val showLyrics: Boolean = true,
    val lrcTheme: LrcShellTheme? = null,
    val showFloatingPlayer: Boolean = true,
    val showNotificationPlayer: Boolean = true
)

data class TranslateBlock(
    val enabled: Boolean = false,
    val targetLanguage: String = "zh-CN",
    val showButton: Boolean = true,
    val autoOnLoad: Boolean = true,
    val preferredEngine: String = "AUTO"
)

data class PluginBlock(
    val tvCursor: EmbeddedPlugin? = null,
    val enabled: Boolean = false,
    val pluginIds: List<String> = emptyList(),
    val embeddedPlugins: List<EmbeddedPlugin> = emptyList(),
    val entryStyle: String = "TOOLBAR",
    val panelStyle: String = "BOTTOM_SHEET"
)

data class AutoStartBlock(
    val enabled: Boolean = false,
    val bootStartEnabled: Boolean = false,
    val scheduledStartEnabled: Boolean = false,
    val scheduledTime: String = "08:00",
    val scheduledDays: List<Int> = listOf(1, 2, 3, 4, 5, 6, 7),
    val scheduledRepeat: Boolean = true,
    val bootDelay: Long = 5000L
)

data class OptionalServicesBlock(
    val resourceOptimizationEnabled: Boolean = false,
    val resourceOptimizationConfig: com.webtoapp.data.model.PerformanceOptimizationConfig? = null,
    val isolationEnabled: Boolean = false,
    val isolationConfig: com.webtoapp.core.privacy.IsolationConfig? = null,
    val backgroundRunEnabled: Boolean = false,
    val backgroundRunConfig: BackgroundRunConfig? = null,
    val notificationEnabled: Boolean = false,
    val notificationConfig: NotificationConfig? = null,
    val hardeningEnabled: Boolean = false,
    val hardeningThreatResponse: String = "LOG_ONLY"
)

data class DisguiseBlock(
    val browserDisguiseConfig: com.webtoapp.core.appearance.BrowserDisguiseConfig? = null,
    val deviceDisguiseConfig: com.webtoapp.core.appearance.DeviceDisguiseConfig? = null
)

data class DeepLinkBlock(
    val enabled: Boolean = false,
    val hosts: List<String> = emptyList(),
    val schemes: List<String> = emptyList()
)

data class ShareReceiveBlock(
    val enabled: Boolean = false,
    val images: Boolean = false,
    val text: Boolean = false,
    val deliveryMode: String = "BOTH",
    val promptBeforeUse: Boolean = true,
    val showReceivedToast: Boolean = true,
    val mimeTypes: List<String> = emptyList()
)

data class OpenWithBlock(
    val enabled: Boolean = false
)

data class WordpressBlock(
    val siteTitle: String = "",
    val adminUser: String = "admin",
    val adminEmail: String = "",
    val adminPassword: String = "admin",
    val themeName: String = "",
    val plugins: List<String> = emptyList(),
    val activePlugins: List<String> = emptyList(),
    val permalinkStructure: String = "/%postname%/",
    val siteLanguage: String = "zh_CN",
    val autoInstall: Boolean = true,
    val phpPort: Int = 0,
    val portConflictMode: String = "AUTO_KILL",
    val customPhpExtensions: List<com.webtoapp.data.model.CustomPhpExtension> = emptyList()
)

data class NodejsBlock(
    val mode: String = "STATIC",
    val port: Int = 0,
    val portConflictMode: String = "AUTO_KILL",
    val entryFile: String = "",
    val envVars: Map<String, String> = emptyMap(),
    val customNodeExtensions: List<com.webtoapp.data.model.CustomNodeExtension> = emptyList()
)

data class PhpAppBlock(
    val framework: String = "",
    val documentRoot: String = "",
    val entryFile: String = "index.php",
    val port: Int = 0,
    val portConflictMode: String = "AUTO_KILL",
    val envVars: Map<String, String> = emptyMap(),
    val phpExtensions: Map<String, Boolean> = emptyMap(),
    val customPhpExtensions: List<com.webtoapp.data.model.CustomPhpExtension> = emptyList()
)

data class PythonAppBlock(
    val framework: String = "",
    val entryFile: String = "app.py",
    val entryModule: String = "",
    val serverType: String = "builtin",
    val port: Int = 0,
    val portConflictMode: String = "AUTO_KILL",
    val envVars: Map<String, String> = emptyMap(),
    val customPythonExtensions: List<com.webtoapp.data.model.CustomPythonExtension> = emptyList()
)

data class GoAppBlock(
    val framework: String = "",
    val binaryName: String = "",
    val targetArch: String = "arm64-v8a",
    val port: Int = 0,
    val portConflictMode: String = "AUTO_KILL",
    val staticDir: String = "",
    val envVars: Map<String, String> = emptyMap()
)

data class MultiWebBlock(
    val sites: List<com.webtoapp.core.shell.MultiWebSiteShellConfig> = emptyList(),
    val displayMode: String = "TABS",
    val refreshInterval: Int = 30,
    val showSiteIcons: Boolean = true,
    val cardColumns: Int = 2,
    val drawerColumns: Int = 1,
    val drawerEntry: String = "FLOATING",
    val drawerFabAnchor: String = "TOP_END",
    val cardAspectRatio: Float = 1.2f,
    val sitesUseOwnConfig: Boolean = false,
    val projectId: String = "",
    val startTab: String = "LAST",
    val startSiteId: String = "",
    val independentSessions: Boolean = false,
    val appearance: com.webtoapp.data.model.MultiWebAppearance? = null
) {
    fun pictures() = (listOfNotNull(appearance?.background) +
        sites.flatMap { listOfNotNull(it.artwork?.icon, it.artwork?.cover) }).distinctBy { it.asset }
}

data class BackgroundRunConfig(
    val notificationTitle: String = "",
    val notificationContent: String = "",
    val keepCpuAwake: Boolean = true
)

data class NotificationConfig(
    val type: String = "none",
    val pollUrl: String = "",
    val pollIntervalMinutes: Int = 15,
    val pollMethod: String = "GET",
    val pollHeaders: String = "",
    val clickUrl: String = "",
    val wsUrl: String = "",
    val wsHeaders: String = "",
    val registerUrl: String = "",
    val registerHeaders: String = "",
    val authToken: String = "",
    val background: Boolean = true,
    val detectUnread: Boolean = true,
    val sound: Boolean = true,
    val vibration: Boolean = true,
    val badge: Boolean = true,
    val openLinks: Boolean = true
)

data class GalleryShellItemConfig(
    val id: String,
    val assetPath: String,
    val type: String,
    val name: String,
    val duration: Long = 0,
    val thumbnailPath: String? = null,
    val sortIndex: Int = 0,
    val createdAt: Long = 0,
    val categoryId: String? = null
)

data class EmbeddedPlugin(
    val id: String,
    val name: String,
    val kind: String = "HCJ",
    val description: String = "",
    val icon: String = "",
    val versionName: String = "1.0.0",
    val authorName: String = "",
    val matches: List<EmbeddedMatchPattern> = emptyList(),
    val runAt: String = "DOCUMENT_END",
    val permissions: List<String> = emptyList(),
    val toolbar: Boolean = true,
    val hasPanel: Boolean = false,
    val entryStyle: String = "",
    val panelStyle: String = "",
    val mainJs: String = "",
    val css: String = "",
    val panelHtml: String = "",
    val gmGrants: List<String> = emptyList(),
    val requireUrls: List<String> = emptyList(),
    val requireContents: Map<String, String> = emptyMap(),
    val resources: Map<String, String> = emptyMap(),
    val chromeExtId: String = "",
    val manifestJson: String = "",
    val backgroundScript: String = "",
    val popupPath: String = "",
    val optionsPagePath: String = "",
    val legacyCompat: Boolean = false
)

data class EmbeddedMatchPattern(
    val pattern: String,
    val regex: Boolean = false,
    val exclude: Boolean = false
)

data class DnsApkConfig(
    val provider: String = "cloudflare",
    val customDohUrl: String = "",
    val dohMode: String = "automatic",
    val bypassSystemDns: Boolean = false,
    val echEnabled: Boolean = false
) {
    val echEffective: Boolean
        get() = echEnabled && effectiveDohUrl.isNotBlank()

    val effectiveDohUrl: String
        get() = if (provider == "custom") {
            customDohUrl
        } else {
            com.webtoapp.data.model.DnsProvider.entries.find { it.key == provider }?.dohUrl ?: ""
        }
}
