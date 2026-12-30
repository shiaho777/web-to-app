package com.webtoapp.ui.screens

import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.ExportPermissionCatalog

internal fun editorSettingsCatalog(
    appType: AppType,
    hasAudioMixing: Boolean,
    launchMode: String = com.webtoapp.data.model.BrowserLaunchConfig.EMBEDDED
): List<EditorSetting> = buildList {
    val external = appType == AppType.WEB && launchMode != com.webtoapp.data.model.BrowserLaunchConfig.EMBEDDED
    val s = Strings
    fun card(id: EditorConfigCard, title: String, vararg aliases: String, content: SettingGroup.() -> Unit = {}) {
        if (!id.isVisible(appType, external)) return
        add(EditorSetting(id, listOf(title), aliases.toList()))
        SettingGroup(id, listOf(title), this).content()
    }

    card(EditorConfigCard.BASIC_INFO, s.labelAppName) {
        group(s.labelIcon, s.iconLibrary) {
            if (appType == AppType.WEB) {
                row(s.autoAppIcon, "favicon")
                row(s.fetchWebsiteIcon)
            }
            row(s.iconBackground)
            row(s.appIconStyle, s.adaptiveAppIcon, s.preserveAppIcon)
        }
        if (appType == AppType.WEB || appType == AppType.MULTI_WEB) row(s.labelUrl, "URL")
    }
    card(EditorConfigCard.PWA, s.pwaAnalyzeButton, "PWA") {
        rows(s.pwaName, s.pwaIcon, s.pwaDisplayMode, s.pwaOrientation, s.pwaStartUrl, s.pwaApplyAll)
    }
    card(EditorConfigCard.WEB_LAUNCH, s.webLaunchMode, "TWA", "Custom Tabs", s.webLaunchEmbedded, s.webLaunchTrusted, s.webLaunchTabs) {
        if (external) rows(s.webLaunchBrowser, s.webLaunchColor)
        if (launchMode == com.webtoapp.data.model.BrowserLaunchConfig.TWA) {
            rows(s.twaOrigins, s.twaImmersive, s.twaFallback)
            group(s.twaVerify, "assetlinks.json", "Digital Asset Links") { row(s.twaPlayKey, "SHA-256") }
        }
    }
    card(EditorConfigCard.BROWSER_TOOLBAR, s.browserToolbarLabel, "toolbar") {
        row(backPositionTitle(), s.toolbarShowBackLabel, s.showFloatingBackButtonLabel)
        rows(
            s.toolbarShowTitleLabel, s.toolbarShowUrlLabel,
            s.toolbarShowForwardLabel, s.toolbarShowRefreshLabel, s.toolbarShowConsoleLabel, s.toolbarShowFindLabel
        )
    }
    card(EditorConfigCard.FULLSCREEN, s.fullscreenMode, "fullscreen") {
        group(s.showStatusBar) {
            group(s.statusBarCustomizeLabel) { rows(s.statusBarLightModeLabel, s.statusBarDarkModeLabel) }
        }
        row(s.showNavigationBar)
        row(s.fullscreenContentPadding)
        group(s.fullscreenPaddingPerSide) {
            rows(s.paddingSideTop, s.paddingSideBottom, s.paddingSideLeft, s.paddingSideRight)
        }
    }
    card(EditorConfigCard.ORIENTATION, s.orientationModeLabel, "orientation", "landscape") {
        group(s.orientationBasicLabel) { rows(s.orientationLandscape, s.orientationAuto) }
        group(s.orientationAdvancedLabel) {
            group(s.orientationReversedLabel) { rows(s.orientationReversePortrait, s.orientationReverseLandscape) }
            group(s.orientationSensorLabel) { rows(s.orientationSensorPortrait, s.orientationSensorLandscape) }
        }
    }
    card(EditorConfigCard.KEEP_SCREEN_ON, s.keepScreenOnLabel, "awake", "screen on") {
        group(s.screenAwakeModeLabel, s.screenAwakeOff, s.screenAwakeAlways, s.screenAwakeTimed) {
            row(s.screenAwakeTimeoutLabel)
        }
        row(s.screenBrightnessLabel, s.screenBrightnessAuto, s.screenBrightnessManual)
    }
    card(EditorConfigCard.CONTROL_ACCENT, s.controlAccent, "WebView", "accent color", "选字手柄", "选择手柄", "selection handles", "date picker") {
        rows(s.statusBarLightModeLabel, s.accentFollowLight, s.statusBarDarkModeLabel)
        group(s.pageSelectionColor, "::selection", "高亮", "highlight") { row(s.selectionBackground) }
    }
    card(EditorConfigCard.CONTROLLER, s.virtualController, "gamepad", "joystick", "keyboard", "WASD", "mouse", "游戏手柄", "虚拟键盘", "摇杆", "按键映射") {
        row(s.controllerLayout, s.controllerPad, s.controllerStick, s.controllerMouse, s.controllerKeyboard)
    }
    card(EditorConfigCard.FLOATING_WINDOW, s.floatingWindowTitle, "floating") {
        group(s.fwSectionSize) {
            rows(s.fwWidthLabel, s.fwHeightLabel)
            group(s.fwAspectRatio, s.fwAspectScreen, s.fwAspectFree, s.fwAspectCustom) { rows(s.fwAspectWidth, s.fwAspectHeight) }
        }
        group(s.fwSectionAppearance) {
            rows(
                s.floatingWindowOpacity, s.fwCornerRadius, s.fwMinimizedIconSize, s.fwMinimizedIconEdgeDocking
            )
            row(s.fwBorderStyle, s.fwBorderNone, s.fwBorderSubtle, s.fwBorderGlow, s.fwBorderAccent)
            group(s.fwMinimizedIcon) { rows(s.fwSelectMinimizedIcon, s.fwClearMinimizedIcon) }
        }
        group(s.fwSectionBehavior) {
            group(s.floatingWindowShowTitleBar) { row(s.fwAutoHideTitleBar) }
            rows(s.fwEdgeSnapping, s.fwResizeHandle)
            group(s.showAdvanced) { rows(s.floatingWindowStartMinimized, s.floatingWindowRememberPosition, s.fwLockPosition) }
        }
    }
    card(EditorConfigCard.LONG_PRESS_MENU, s.longPressMenuSettings, "long press") {
        rows(
            s.longPressMenuStyleFull, s.longPressMenuStyleSimple, s.longPressMenuStyleIos,
            s.longPressMenuStyleFloating, s.longPressMenuStyleContext, s.longPressHapticOnActionOnly
        )
    }
    card(EditorConfigCard.SPLASH, s.splashScreen, "splash") {
        row(s.selectLottie, "Lottie", "JSON", s.lottieScale, s.lottiePlays, s.mediaPlaybackSpeed, s.backgroundColor)
        rows(
            s.selectImage, s.selectVideo, s.displayDuration, s.allowSkip, s.splashShowCountdownLabel,
            s.landscapeDisplay, s.fillScreen, s.enableAudio
        )
    }
    card(EditorConfigCard.MUSIC, s.bgmTitle, "BGM", "music") {
        row(s.bgmLibraryTitle, s.selectMusic)
        row(s.playMode, s.loopMode, s.sequentialMode, s.shuffleMode)
        rows(s.volume, s.autoPlay, s.bgmFloatingPlayer, s.bgmNotificationPlayer, s.showLyrics)
    }
    card(EditorConfigCard.ANNOUNCEMENT, s.popupAnnouncement, "announcement") {
        group(s.announcementShowIcon) { row(s.announcementCustomIcon) }
        rows(s.announcementTitle, s.announcementContent, s.announcementContentHtml, s.previewAnnouncementEffect)
        group(s.linkUrl) { row(s.linkButtonText) }
        group(s.announcementTriggerSettings) {
            rows(s.announcementTriggerOnLaunch, s.announcementTriggerOnNoNetwork)
            group(s.announcementTriggerInterval) { row(s.announcementTriggerIntervalIncludeLaunch) }
            rows(s.showOnce, s.everyLaunch)
        }
        group(s.announcementAdvancedOptions) {
            rows(s.announcementRequireConfirmLabel, s.announcementAllowNeverShowLabel)
        }
    }
    card(EditorConfigCard.TRANSLATION, s.autoTranslate, "translate") {
        rows(s.translateTargetLanguage, s.translateEngine, s.showTranslateButton, s.autoTranslateOnLoad)
    }
    card(EditorConfigCard.PLUGINS, s.pluginsTitle, "plugin") {
        row(s.hidePluginFloatingButton, s.hidePluginFloatingButtonHint)
        row(s.pluginAdd, s.pluginSelectTitle)
    }
    card(EditorConfigCard.AD_BLOCK, s.adBlocking, "adblock", "广告拦截") {
        row(s.adBlockSelectSubscriptions, s.adBlockAddMoreSources, s.adBlockEnabledSourcesLabel)
        row(s.customBlockRules)
    }
    card(EditorConfigCard.ACTIVATION, s.activationCodeVerify, "activation", "激活码") {
        group(s.activationModeLabel, s.activationModeLocal, s.activationModeRemote) {
            group(s.activationSectionCodes) {
                rows(s.addActivationCode, s.batchGenerate, s.batchImport, s.copyAllCodes, s.deleteAllCodes)
            }
            rows(s.remoteActivationUrlLabel, s.remoteActivationPublicKeyLabel)
            group(s.remoteActivationTrustTitle, s.remoteActivationTrustSystem, s.remoteActivationTrustPinned) {
                rows(s.remoteActivationPinnedCertLabel, s.remoteActivationFetchCert)
            }
            row(s.remoteActivationOfflineLabel, s.remoteActivationOfflineAllowCached, s.remoteActivationOfflineDeny, s.remoteActivationOfflineAllow)
            group(s.remoteActivationDeliverUrlTitle) {
                row(s.remoteActivationDeviceBoundTitle)
                group(s.remoteActivationEncryptUrlTitle) { row(s.remoteActivationAesKeyLabel) }
            }
            row(s.remoteActivationGuideButton)
        }
        row(s.requireEveryLaunch)
        group(s.customDialogText) { rows(s.dialogTitle, s.dialogSubtitle, s.dialogInputLabel, s.dialogButtonText) }
    }
    card(EditorConfigCard.DNS, s.dnsConfigTitle, "DNS", "DoH", "域名") {
        rows(s.dnsProviderLabel, s.dnsCustomDohUrl)
        group(s.advancedOptions) {
            row(s.dohModeLabel, s.dohModeAutomatic, s.dohModeStrict)
            row(s.dnsBypassSystemDns)
            row(s.dnsEchLabel, "ECH")
        }
    }
    card(EditorConfigCard.DEVICE_DISGUISE, s.deviceDisguiseTitle, "device spoof") {
        row(s.deviceQuickSelect, s.deviceTypePhone, s.deviceTypeTablet, s.deviceTypeDesktop, s.deviceTypeLaptop, s.deviceTypeWatch)
        row(s.devicePopularPresets)
        row(s.deviceDesktopViewport)
        group(s.deviceCustomDevice) {
            rows(s.deviceCustomName, s.deviceCustomModelId, s.deviceCustomWidth, s.deviceCustomHeight, s.deviceCustomDensity)
        }
    }
    card(EditorConfigCard.AUTO_START, s.autoStartSettings, "autostart", "boot") {
        group(s.bootAutoStart) { row(s.bootDelay) }
        group(s.scheduledAutoStart) { rows(s.launchTime, s.launchDate, s.scheduledRepeat) }
    }
    card(EditorConfigCard.BROWSER_ADVANCED, s.advancedSettings, "advanced") {
        group(s.sectionBrowserIdentity) {
            group(s.userAgentMode, "UA", "User-Agent") {
                rows(s.mobileVersion, s.desktopVersion)
                row(s.userAgentCustom, s.deviceCustomUA)
                rows(s.desktopModeLabel, s.currentUserAgent)
            }
            group(s.kernelDisguiseTitle) { row(s.kernelDisguiseLevelLabel) }
        }
        group(s.sectionWebEngine) {
            row("JavaScript", s.enableJavaScript, "JS")
            rows(s.domStorageSetting, s.crossOriginIsolationSetting)
            group(pageLayoutTitle(), s.viewportModeTitle, "viewport") {
                rows(s.viewportModeDefault, s.viewportModeFitScreen, s.viewportModeDesktop)
                row(s.viewportCustomWidth, s.viewportModeCustom, s.viewportCustomWidthPresets)
                row(s.pageZoomSettingLabel, s.pageZoomLabel)
            }
            row(manualZoomTitle(), s.zoomSetting)
            row(s.webTextSize, "font size", "text zoom", "字体")
        }
        group(s.sectionNavigation) {
            group(s.swipeRefreshSetting) { row(s.swipeRefreshZoneLabel, s.swipeRefreshZoneTopEdge, s.swipeRefreshZoneAnywhere) }
            group(s.autoRefreshSettingLabel) { rows(s.autoRefreshIntervalLabel, s.autoRefreshShowCountdownLabel) }
            row(s.overscrollEffectSetting)
            group(s.linkOpeningMode) {
                row(s.openLinksInApp)
                row(s.externalLinksOnlyInBrowser, s.externalLinksSetting, s.externalLinksSettingHint)
                row(s.openAllTappedLinks, s.openTappedLinksInBrowser, s.openTappedLinksInBrowserHint)
            }
            group(s.jsCanOpenWindowsTitle, "window.open", s.jsOpenPolicyLabel, s.jsOpenPolicyAllow, s.jsOpenPolicyBlock, s.jsOpenPolicyPrompt) {
                row(s.popupDestination, s.popupSameWindow, s.popupNewWindow, s.popupBrowser)
                row(s.popupBlockerSetting)
            }
            row(s.backButtonBehaviorLabel, s.backButtonGoBack, s.backButtonExitAtRoot, s.backButtonExitApp, s.backButtonRunJs)
            row(s.backStatePreservationTitle)
            row(s.volumeKeyRouting, s.forwardVolumeKeysLabel, s.consumeVolumeKeysLabel, s.volumeSystemOnly, s.volumeSystemPage, "wta:volume")
        }
        group(s.download) {
            group(s.allowWebsiteDownloads, "website downloads") {
                group(s.downloadLocationLabel, s.downloadLocationSystem, s.downloadLocationAppPrivate, s.downloadLocationCustom, s.downloadLocationAsk) {
                    rows(s.mediaAlbumNameLabel, s.downloadLocationCustomPick)
                }
                row(s.openDownloadedApks)
                group(s.blobDownloadTitle, s.blobInterceptScopeLabel, s.blobInterceptScopeAll, s.blobInterceptScopeOver) {
                    row(s.blobInterceptThresholdLabel)
                }
                row(s.downloadBridgeLabel, s.nativeBridgeCapsDownload, "NativeBridge")
            }
        }
        group(s.sectionOfflineCache) {
            rows(s.freshSessionModeTitle, s.cookiePersistenceTitle)
            if (appType == AppType.WEB) row(readingPositionTitle(), s.scrollMemoryTitle, s.resumeLastPageOnLaunchTitle)
            else row(readingPositionTitle(), s.scrollMemoryTitle)
            row(s.cache)
            group(s.offlineResources, "PWA", s.pwaOfflineTitle, s.staticAssetPackTitle, s.offlineVisited, s.offlineBundled, s.offlineBoth) {
                row(s.pwaOfflineStrategyLabel, s.pwaStrategyNetworkFirst, s.pwaStrategyCacheFirst, s.pwaStrategyStaleWhileRevalidate)
                rows(s.staticAssetPackMaxAgeLabel, s.offlineLimits)
                if (appType == AppType.WEB) rows(s.staticAssetPackIncludeImagesTitle, s.staticAssetPackIncludeCdnTitle)
            }
            group(s.errorPageTitle) { rows(s.errorPageStyleLabel, s.errorPageMiniGameLabel, s.errorPageAutoRetryLabel) }
        }
        group(s.sectionNetworkAccess) {
            group(s.proxyModeLabel, s.proxyModeNone, s.proxyModeStatic, s.proxyModePac, "proxy", "PAC") {
                group(s.proxyTypeLabel, "HTTP", "HTTPS", "SOCKS5") {
                    rows(s.proxyHostLabel, s.proxyPortLabel)
                    group(s.proxyAuthLabel) { rows(s.proxyUsernameLabel, s.proxyPasswordLabel) }
                }
                rows(s.proxyBypassLabel, s.pacUrlLabel)
            }
            group(s.hostsMappingTitle, "hosts") { row(s.hostsMappingDescription) }
            group(s.tlsFingerprintTitle, "TLS", "JA3", "JA4") {
                group(s.tlsFingerprintTemplateLabel) { row(s.tlsFingerprintCustomCiphersLabel) }
            }
            row(s.forceHttp3Title, "QUIC", "HTTP/3")
        }
        group(s.sectionDeveloper) {
            row(s.keyboardAdjustModeLabel, s.keyboardAdjustResize, s.keyboardAdjustNothing)
            group(s.userScripts, "userscript", "JS", "JavaScript", "脚本注入") { row(s.addScript, s.scriptName, s.scriptRunAt, s.scriptEnabled, s.scriptCode) }
        }
    }
    card(EditorConfigCard.SPECIAL, s.specialSettingsTitle, "special") {
        group(s.notificationConfigTitle, s.nativeBridgeCapsNotification) {
            row(s.nativeBridgeCapsNotificationScheduled, "NativeBridge", "定时通知", "scheduleNotification")
            row(s.nativeBridgeCapsNotificationPersistent, "NativeBridge", "持久通知", "常驻通知", "startBackgroundService")
            rows(s.smartBackground, s.smartUnread, s.smartSound, s.smartVibrate, s.smartBadge, s.smartLinks)
            group(s.advancedOptions) {
                rows(s.notificationClickUrl)
                group(s.notificationWsUrl) {
                    rows(s.notificationRegisterUrl, s.notificationWsHeaders, s.notificationRegisterHeaders, s.notificationAuthToken)
                }
                group(s.notificationPollUrl) {
                    rows(s.notificationPollHeaders, s.notificationPollInterval, s.notificationPollMethod)
                }
            }
        }
        group(s.specialBrowsingSectionTitle) {
            row(s.imageRepairTitle)
            row(s.followSystemDarkModeTitle, "dark", "night mode", "深色模式", "夜间模式", "暗黑模式")
            row(s.systemAutofillTitle, "Autofill", s.systemAutofillHint)
            row(s.webViewLogins, "WebView", s.webViewLoginsHint)
            if (com.webtoapp.core.engine.EngineType.GECKOVIEW.supported) {
                row(s.geckoLogins, "GeckoView", s.geckoLoginsHint)
            }
            row(s.manageGeckoLogins, s.savedLoginsTitle)
            row(s.databaseStorageTitle)
            row(s.thirdPartyCookiesTitle, s.thirdPartyCookieModeLabel, s.thirdPartyCookieModeNone, s.thirdPartyCookieModeSameSite, s.thirdPartyCookieModeAll)
            row(s.antiCaptureTitle)
        }
        group(s.specialMediaSectionTitle) {
            row(s.mediaAutoplayTitle)
            row(s.playbackMode, s.enableMediaSessionTitle, s.backgroundMediaPlaybackTitle, s.playbackControls, s.playbackBackground, s.playbackPage)
            if (hasAudioMixing) row(s.engineSelectTitle, s.audioMixingTitle, s.engineGeckoView, s.engineSystemWebView, "audio focus", "音频焦点")
            group(s.fullscreenVideoSetting, s.fullscreenVideoOrientationTitle, s.fullscreenVideoOrientationModeLabel,
                s.fullscreenVideoOrientationModeAuto, s.fullscreenVideoOrientationModeForce,
                s.videoKeepOrientation, s.videoAutoLandscape, s.videoFixedLandscape) {
                row(s.hideStatusBarInVideoFullscreenTitle)
            }
            group(s.primeUserActivationTitle) { rows(s.primeActivationModeLabel, s.primeActivationTimingLabel) }
        }
        group(s.specialSystemBridgeSectionTitle) {
            row(s.compatPolyfillsTitle)
            group(s.nativeBridgeTitle, "NativeBridge") {
                rows(
                    s.nativeBridgeCapsVibration,
                    s.nativeBridgeCapsBrightness, s.nativeBridgeCapsPrivateNetwork,
                    s.nativeBridgeCapsScreenWake, s.nativeBridgeCapsOpenExternal, s.nativeBridgeCapsDeviceInfo,
                    s.nativeBridgeCapsSecurityInfo, s.nativeBridgeCapsNetworkInfo, s.nativeBridgeCapsToast,
                    s.nativeBridgeCapsLogging, s.nativeBridgeCapsFindInPage,
                    s.nativeBridgeCapsFullscreen, s.nativeBridgeCapsDirectory
                )
                group(s.nativeBridgeCapsGoogleSignIn) { row(s.googleSignInClientIdLabel, "OAuth") }
                row(s.nativeBridgeCapsClipboard, s.clipboardPolyfillTitle, "navigator.clipboard", s.bridgeNativeOnly, s.bridgeAndWeb)
                row(s.nativeBridgeCapsOrientation, s.orientationPolyfillTitle, "screen.orientation", s.bridgeNativeOnly, s.bridgeAndWeb)
            }
            row(s.nativeBridgeCapsPrint, s.enablePrintBridgeTitle, "window.print", "NativeBridge.printDocument", s.bridgeWebOnly, s.bridgeAndWeb)
            rows(s.cameraAccessTitle, s.microphoneAccessTitle)
            group(s.geolocationTitle, s.geolocationPolicyLabel, s.geolocationPolicyDeny, s.geolocationPolicyAlwaysAsk, s.geolocationPolicyRemember) {
                row(s.geolocationAccuracyLabel, s.geolocationAccuracyCoarse, s.geolocationAccuracyFine)
                row(s.locationBridgeLabel, s.nativeBridgeCapsGeolocation, "NativeBridge")
            }
        }
        group(s.specialLinksSectionTitle) {
            group(s.appReturnTitle) { row(s.appReturnCustomSchemesLabel) }
            row(s.outboundShareTitle)
            row(s.receiveShare, s.receiveShareImages, s.receiveShareText, s.shareTextLinks, s.shareAllTypes)
            row(s.openWithTitle)
            group(s.receiveShareDeliveryMode, s.receiveShareModeEvent, s.receiveShareModeChooser, s.receiveShareModeBoth, "wta:share") {
                rows(s.receiveSharePromptBeforeUse, s.receiveShareShowToast)
            }
            group(s.decodeBase64DeepLinksTitle) { row(s.base64ModeLabel) }
        }
        group(s.specialSiteCompatSectionTitle) {
            group(s.cloudflareCompatTitle) { row(s.cloudflareCompatModeLabel) }
            row(s.mixedContentTitle, s.mixedContentModeLabel, s.mixedContentModeNever, s.mixedContentModeCompat, s.mixedContentModeAlways)
            group(s.privateNetworkBridgeTitle) { row(s.privateNetworkScopeLabel) }
            row(s.corsBypassTitle, "CORS")
            group(s.failoverTitle) {
                rows(
                    s.failoverUrlsLabel, s.failoverTriggersLabel, s.failoverTriggerNetworkError,
                    s.failoverTriggerHttp5xx, s.failoverTriggerHttp4xx, s.failoverTriggerTimeout, s.failoverTimeoutSecondsLabel
                )
            }
        }
        group(s.errorUiSectionTitle) {
            rows(
                s.showHttp4xxErrorUiTitle, s.showHttp5xxErrorUiTitle, s.showNetworkErrorUiTitle,
                s.showSslErrorUiTitle, s.ignoreSslErrorsTitle, s.showRenderCrashErrorUiTitle
            )
        }
    }
    card(EditorConfigCard.EXPORT, s.apkExportConfig, "export", "APK") {
        group(s.apkIdentityBuildSection) {
            rows(s.customPackageName, s.versionName, s.versionCode, s.autoVersionBump, s.apkArchitecture, s.minSdkOverrideTitle)
            if (!appType.requiresProcessExec) row(s.targetSdkOverrideTitle, "target SDK")
            if (!external) group(s.deepLinkSetting, "deep link") { row(s.deepLinkCustomHostsLabel) }
        }
        group(s.apkBuildOptionsSection) {
            row(s.saepPolicyTitle)
            if (appType == AppType.WEB || appType == AppType.MULTI_WEB) row(nativeLaunchSceneTitle())
        }
        if (!external) group(s.performanceOptimization, s.pageAcceleration, s.perfResourceOptimize) {
            group(s.perfCompressImages) { rows(s.optimizedImageQuality, s.perfConvertWebP) }
            rows(s.perfMinifyCode, s.perfMinifySvg, s.perfRemoveUnused)
        }
        group(s.documentsProvider, "DocumentsProvider", "SAF", "MT Manager") {
            row(s.documentsTitle)
            row(s.documentsMode, s.agentToolReadOnly, s.documentsWrite)
            row(s.permissionSharedFiles, "WTA_SHARED_DIR")
            row(s.documentsDownloads)
            if (com.webtoapp.data.model.AppDocumentsConfig.runtimeProject(appType.name) != null) {
                row(s.documentsData, "WTA_DATA_DIR")
            }
        }
        row(s.apkLoggingTitle, s.logs, s.documentsProvider, s.logsSaveOnly, s.logsExisting, s.logsSaveAndRead)
        if (!external) group(s.networkTrustTitle, "CA", "certificate") {
            row(s.trustSystemCa, "CA", "TLS")
            row(s.trustUserCa, s.antiCaptureTitle)
            row(s.importCustomCa, "CA", "X.509", "PEM", "DER")
            row(s.clientCertificateAuthTitle, "mTLS")
            group(s.cleartextPolicyTitle, s.cleartextTrafficAllowed, "HTTP", "cleartext") {
                rows(s.cleartextAuto, s.cleartextNone, s.cleartextCustom, s.cleartextAll)
                row(s.cleartextHostsLabel, "allowlist")
            }
            row(s.saveNetworkPreset)
        }
        group(s.signingSectionTitle) {
            rows(s.createKeystore, s.importKeystore, s.exportKeystore, s.viewFingerprints, s.removeCustomKeystore)
            group(s.signingSchemeV1Title, "V1", "JAR") { row(s.v1SignerNameLabel) }
            row(s.signingSchemeV2Title, "V2")
            row(s.signingSchemeV3Title, "V3")
            row(s.signingSchemeAutoFallbackTitle)
        }
        if (!external) group(s.capabilityPermissions, "permission") {
            permissionPresetTitles().forEach { row(it) }
            group(s.saveAsSchemeTitle) { row(s.schemeName) }
            ExportPermissionCatalog.entries.groupBy { it.group }.forEach { (permissionGroup, permissions) ->
                group(exportPermGroupTitle(permissionGroup)) {
                    permissions.forEach { row(exportPermissionTitle(it.key), it.key, it.manifest) }
                }
            }
        }
    }
}

private class SettingGroup(
    private val card: EditorConfigCard,
    private val path: List<String>,
    private val entries: MutableList<EditorSetting>
) {
    fun row(title: String, vararg aliases: String) {
        entries += EditorSetting(card, path + title, aliases.toList())
    }

    fun rows(vararg titles: String) {
        titles.forEach { row(it) }
    }

    fun group(title: String, vararg aliases: String, content: SettingGroup.() -> Unit) {
        row(title, *aliases)
        SettingGroup(card, path + title, entries).content()
    }
}
