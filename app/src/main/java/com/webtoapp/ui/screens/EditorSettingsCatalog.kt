package com.webtoapp.ui.screens

import com.webtoapp.data.model.desktopViewportWidth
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
        group(s.labelIcon) {
            row(s.iconLibrary, s.selectIcon, s.changeAppIcon, s.uploadToLibrary, "上传图标", "upload icon")
            if (appType == AppType.WEB) {
                row(s.autoAppIcon, "favicon")
                row(s.fetchWebsiteIcon)
            }
            row(s.iconBackground)
            row(s.appIconStyle, s.adaptiveAppIcon, s.preserveAppIcon)
        }
        if (appType == AppType.WEB || appType == AppType.MULTI_WEB) row(s.labelUrl, "URL")
    }
    card(EditorConfigCard.WEB_LAUNCH, s.webLaunchMode, "TWA", "Custom Tabs", s.webLaunchEmbedded, s.webLaunchTrusted, s.webLaunchTabs) {
        if (external) rows(s.webLaunchBrowser, s.webLaunchColor)
        if (launchMode == com.webtoapp.data.model.BrowserLaunchConfig.TWA) {
            rows(s.twaOrigins, s.twaImmersive, s.twaFallback)
            group(s.twaVerify, "assetlinks.json", "Digital Asset Links") { row(s.twaPlayKey, "SHA-256") }
        }
    }
    card(EditorConfigCard.PWA, s.pwaAnalyzeButton, "PWA") {
        rows(s.pwaName, s.pwaIcon, s.pwaDisplayMode, s.pwaOrientation, s.pwaStartUrl, s.pwaApplyAll)
    }
    card(EditorConfigCard.SPLASH, s.splashScreen, "splash") {
        row(s.splashPreview, s.previewExamplePanel)
        row(s.selectLottie, "Lottie", "JSON", s.lottieScale, s.lottiePlays, s.mediaPlaybackSpeed, s.backgroundColor)
        rows(
            s.selectImage, s.selectVideo, s.displayDuration, s.allowSkip, s.splashShowCountdownLabel,
            s.landscapeDisplay, s.fillScreen, s.enableAudio
        )
    }
    card(EditorConfigCard.MUSIC, s.bgmTitle, "BGM", "music") {
        row(s.preview)
        row(s.bgmLibraryTitle, s.selectMusic)
        row(s.playMode, s.loopMode, s.sequentialMode, s.shuffleMode)
        rows(s.volume, s.autoPlay, s.bgmFloatingPlayer, s.bgmNotificationPlayer)
        group(s.showLyrics) { row(s.selectLyricsTheme) }
    }
    card(EditorConfigCard.ANNOUNCEMENT, s.popupAnnouncement, "announcement") {
        rows(s.announcementTitle, s.announcementContent)
        row(s.announcementContentHtml, s.announcementPlainText, "HTML")
        group(s.fwSectionAppearance, s.selectAnnouncementStyle, s.announcementStyleClean, s.announcementStyleDark, *announcementStyles().map { it.second }.toTypedArray()) {
            group(s.announcementShowIcon) { row(s.announcementCustomIcon) }
        }
        group(s.linkUrl) { row(s.linkButtonText) }
        row(s.previewAnnouncementEffect, s.preview)
        group(s.announcementTriggerSettings) {
            rows(s.announcementTriggerOnLaunch, s.announcementTriggerOnNoNetwork)
            group(s.announcementTriggerInterval) { row(s.announcementTriggerIntervalIncludeLaunch) }
        }
        row(s.displayFrequency, s.showOnce, s.everyLaunch, s.announcementRepeat)
        group(s.announcementClose, s.announcementAdvancedOptions) {
            row(s.announcementConfirm, s.announcementRequireConfirmLabel)
            row(s.announcementOptOut, s.announcementAllowNeverShowLabel)
        }
    }
    card(EditorConfigCard.BROWSER_TOOLBAR, s.browserToolbarLabel, "toolbar") {
        row(backPositionTitle(), s.toolbarShowBackLabel, s.showFloatingBackButtonLabel)
        row(s.toolbarShowTitleLabel, s.editorPageTitle, s.toolbarShowTitleHint)
        row(s.toolbarShowUrlLabel, s.editorPageUrl, s.toolbarShowUrlHint)
        row(s.toolbarShowForwardLabel, s.goForward)
        row(s.toolbarShowRefreshLabel, s.refresh)
        row(s.toolbarShowConsoleLabel, s.console)
        row(s.toolbarShowFindLabel, s.editorFindText)
        row(s.previewExamplePanel, s.preview)
    }
    card(EditorConfigCard.FULLSCREEN, s.fullscreenMode, "fullscreen") {
        group(s.showStatusBar, s.editorStatusBar, s.editorScreenBars) {
            group(s.statusBarCustomizeLabel) { rows(s.statusBarLightModeLabel, s.statusBarDarkModeLabel) }
        }
        row(s.showNavigationBar, s.editorNavBar)
        row(s.displayCutoutModeLabel, s.displayCutoutModeShortEdges, s.displayCutoutModeDefault, s.displayCutoutModeNever,
            s.editorCutoutCover, s.editorCutoutAvoid)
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
        row(s.controllerLayout, s.editorLayoutEdit, s.controllerPad, s.controllerStick, s.controllerMouse, s.controllerKeyboard)
    }
    card(EditorConfigCard.FLOATING_WINDOW, s.floatingWindowTitle, "floating") {
        row(s.preview)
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
            rows(s.floatingWindowStartMinimized, s.floatingWindowRememberPosition, s.fwLockPosition)
        }
    }
    card(EditorConfigCard.LONG_PRESS_MENU, s.longPressMenuSettings, "long press") {
        row(s.preview)
        rows(
            s.longPressMenuStyleFull, s.longPressMenuStyleSimple, s.longPressMenuStyleIos,
            s.longPressMenuStyleFloating, s.longPressMenuStyleContext, s.longPressHapticOnActionOnly
        )
    }
    card(EditorConfigCard.TRANSLATION, s.autoTranslate, "translate") {
        rows(s.translateTargetLanguage, s.translateEngine)
        row(s.showTranslateButton, s.translateFloatOption)
        row(s.autoTranslateOnLoad, s.translateLoadOption)
        row(s.previewExamplePanel, s.preview)
    }
    card(EditorConfigCard.PLUGINS, s.pluginsTitle, "plugin") {
        row(s.hidePluginFloatingButton, s.hidePluginFloatingButtonHint)
        row(s.pluginAdd, s.pluginSelectTitle)
    }
    card(EditorConfigCard.AD_BLOCK, s.adBlocking, "adblock", "广告拦截") {
        row(s.adBlockSelectSubscriptions, s.adBlockSubscriptions, s.adBlockAddMoreSources, s.adBlockEnabledSourcesLabel)
        group(s.customBlockRules) { row(s.ruleListInput) }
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
        group(s.customDialogText) { rows(s.preview, s.dialogTitle, s.dialogSubtitle, s.dialogInputLabel, s.dialogButtonText) }
    }
    card(EditorConfigCard.AUTO_START, s.autoStartSettings, "autostart", "boot") {
        group(s.bootAutoStart) { row(s.bootDelay) }
        group(s.scheduledAutoStart) {
            row(s.launchTime)
            row(s.launchDate, s.editorAllDays, s.editorWorkdays, s.editorWeekend)
            row(s.scheduledRepeat)
        }
    }
    card(EditorConfigCard.NOTIFICATIONS, s.notificationConfigTitle, s.nativeBridgeCapsNotification) {
        group(s.notificationAlerts) {
            row(s.smartSound, s.noticeSound)
            row(s.smartVibrate, s.noticeVibrate)
            row(s.smartBadge, s.noticeBadge)
        }
        group(s.notificationDelivery) {
            row(s.smartBackground, s.noticeReceive)
            row(s.smartUnread, s.noticeUnread)
            row(s.smartLinks, s.noticeOpen)
        }
        group(s.notificationWebAccess) {
            row(s.nativeBridgeCapsNotificationScheduled, s.noticeSchedule, "NativeBridge", "定时通知", "scheduleNotification")
            row(s.nativeBridgeCapsNotificationPersistent, s.noticePersist, "NativeBridge", "持久通知", "常驻通知", "startBackgroundService")
        }
        group(s.noticeEndpoints, s.advancedOptions) {
            row(s.notificationClickUrl, s.noticeTarget)
            group(s.notificationWsUrl, s.noticeLive, "SSE", "WebSocket") {
                row(s.notificationRegisterUrl, s.noticeRegister)
                row(s.notificationAuthToken, s.noticeAuth)
                rows(s.notificationWsHeaders, s.notificationRegisterHeaders)
            }
            group(s.notificationPollUrl, s.noticePolling) {
                rows(s.notificationPollHeaders, s.notificationPollInterval, s.notificationPollMethod)
            }
        }
    }
    card(EditorConfigCard.DNS, s.dnsConfigTitle, "DNS", "DoH", "域名") {
        row(s.dnsProviderLabel, *com.webtoapp.data.model.DnsProvider.entries.map { it.displayName }.toTypedArray())
        row(s.dnsCustomDohUrl)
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
            rows(s.deviceCustomName, s.deviceCustomModelId, s.deviceCustomWidth, s.deviceCustomHeight, s.deviceCustomDensity, s.deviceCustomApply)
        }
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
            if (hasAudioMixing) row(s.engineSelectTitle, s.menuBrowserKernel, s.browserKernelTitle, s.audioMixingTitle, s.engineGeckoView, s.engineSystemWebView, "audio focus", "音频焦点")
            row("JavaScript", s.enableJavaScript, "JS")
            rows(s.domStorageSetting, s.crossOriginIsolationSetting)
            group(pageLayoutTitle(), s.viewportModeTitle, "viewport") {
                row(s.viewportModeDefault)
                row(s.viewportModeFitScreen, s.viewportFitHint, "Unity", "Canvas")
                row(s.viewportModeDesktop, "$desktopViewportWidth px")
                row(s.viewportCustomWidth, s.viewportModeCustom, s.viewportCustomWidthPresets)
                row(s.pageZoomSettingLabel, s.pageZoomLabel)
            }
            row(manualZoomTitle(), s.zoomSetting)
            row(s.webTextSize, "font size", "text zoom", "字体")
        }
        group(s.sectionNavigation) {
            group(s.swipeRefreshSetting) { row(s.swipeRefreshZoneLabel, s.swipeRefreshZoneTopEdge, s.swipeRefreshZoneAnywhere, s.editorTopEdge, s.editorTopAnywhere) }
            group(s.autoRefreshSettingLabel) { rows(s.autoRefreshIntervalLabel, s.autoRefreshShowCountdownLabel) }
            row(s.overscrollEffectSetting)
            group(s.linkOpeningMode) {
                row(s.openLinksInApp, s.editorLinkLocal)
                row(s.externalLinksOnlyInBrowser, s.externalLinksSetting, s.externalLinksSettingHint, s.editorLinkOutside)
                row(s.openAllTappedLinks, s.openTappedLinksInBrowser, s.openTappedLinksInBrowserHint, s.editorLinkBrowser)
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
                group(s.downloadLocationLabel, s.editorDownloadFiles, s.downloadLocationSystem, s.downloadLocationAppPrivate, s.downloadLocationCustom, s.downloadLocationAsk) {
                    rows(s.mediaAlbumNameLabel, s.downloadLocationCustomPick)
                }
                row(s.openDownloadedApks)
                group(s.blobDownloadTitle, s.editorDownloadWeb, s.blobInterceptScopeLabel, s.blobInterceptScopeAll, s.blobInterceptScopeOver) {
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
                row(s.pwaOfflineStrategyLabel, s.pwaStrategyNetworkFirst, s.pwaStrategyCacheFirst,
                    s.pwaStrategyStaleWhileRevalidate, s.offlineVisitedHint, s.offlineCacheFirstHint, s.offlineRefreshHint)
                row(s.staticAssetPackMaxAgeLabel, s.editorAgeDays)
                row(s.offlineLimits, s.editorMegabytes)
                if (appType == AppType.WEB) rows(s.staticAssetPackIncludeImagesTitle, s.staticAssetPackIncludeCdnTitle)
            }
            group(s.errorPageTitle, s.editorOfflinePage, s.errorPageModeBuiltIn, s.errorPageModeCustomHtml,
                s.errorPageModeCustomMedia, s.errorPageModeSuppressed, s.editorQuietPage) {
                row(s.errorPageStyleLabel, s.errorPageStyleMaterial, s.errorPageStyleSatellite, s.errorPageStyleOcean,
                    s.errorPageStyleForest, s.errorPageStyleMinimal, s.errorPageStyleNeon)
                row(s.preview)
                row(s.errorPageMiniGameLabel, s.errorPageGameRandom, s.errorPageGameBreakout, s.errorPageGameMaze,
                    s.errorPageGameStarCatch, s.errorPageGameInkZen)
                row(s.errorPageAutoRetryLabel)
            }
        }
        group(s.sectionNetworkAccess) {
            group(s.proxyModeLabel, s.editorProxy, s.proxyModeNone, s.proxyModeStatic, s.proxyModePac, "proxy", "PAC") {
                group(s.proxyTypeLabel, "HTTP", "HTTPS", "SOCKS5") {
                    rows(s.proxyHostLabel, s.proxyPortLabel)
                    group(s.proxyAuthLabel) { rows(s.proxyUsernameLabel, s.proxyPasswordLabel) }
                }
                rows(s.proxyBypassLabel, s.pacUrlLabel)
            }
            group(s.hostsMappingTitle, "hosts") { row(s.hostsMappingDescription) }
            group(s.tlsFingerprintTitle, s.editorTransport, "TLS", "JA3", "JA4") {
                group(s.tlsFingerprintTemplateLabel) { row(s.tlsFingerprintCustomCiphersLabel) }
            }
            row(s.forceHttp3Title, "QUIC", "HTTP/3")
        }
        group(s.sectionDeveloper) {
            row(s.keyboardAdjustModeLabel, s.keyboardAdjustResize, s.keyboardAdjustNothing)
            group(s.userScripts, s.agentKindUserScript, "userscript", "JS", "JavaScript", "脚本注入") { row(s.addScript, s.scriptName, s.scriptRunAt, s.editorScriptTime, s.scriptEnabled, s.scriptCode) }
        }
    }
    card(EditorConfigCard.SPECIAL, s.specialSettingsTitle, "special") {
        group(s.specialBrowsingSectionTitle) {
            row(s.imageRepairTitle, s.editorLook)
            row(s.followSystemDarkModeTitle, "dark", "night mode", "深色模式", "夜间模式", "暗黑模式")
            row(s.systemAutofillTitle, s.editorAccounts, "Autofill", s.systemAutofillHint)
            row(s.webViewLogins, "WebView", s.webViewLoginsHint)
            if (com.webtoapp.core.engine.EngineType.GECKOVIEW.supported) {
                row(s.geckoLogins, "GeckoView", s.geckoLoginsHint)
            }
            row(s.manageGeckoLogins, s.savedLoginsTitle)
            row(s.databaseStorageTitle, s.editorBrowserData)
            row(s.thirdPartyCookiesTitle, s.thirdPartyCookieModeLabel, s.thirdPartyCookieModeNone, s.thirdPartyCookieModeSameSite, s.thirdPartyCookieModeAll)
            row(s.antiCaptureTitle)
        }
        group(s.specialMediaSectionTitle) {
            row(s.mediaAutoplayTitle)
            row(s.playbackMode, s.enableMediaSessionTitle, s.backgroundMediaPlaybackTitle, s.playbackControls, s.playbackBackground, s.playbackPage)
            group(s.fullscreenVideoSetting, s.fullscreenVideoOrientationTitle, s.fullscreenVideoOrientationModeLabel,
                s.fullscreenVideoOrientationModeAuto, s.fullscreenVideoOrientationModeForce,
                s.videoKeepOrientation, s.videoAutoLandscape, s.videoFixedLandscape) {
                row(s.hideStatusBarInVideoFullscreenTitle)
            }
            group(s.primeUserActivationTitle) { rows(s.primeActivationModeLabel, s.primeActivationTimingLabel) }
        }
        group(s.specialSystemBridgeSectionTitle) {
            row(s.compatPolyfillsTitle, s.editorBridgeWeb)
            group(s.nativeBridgeTitle, "NativeBridge", s.editorBridgeDevice) {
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
            group(s.geolocationTitle, s.editorBridgeAccess, s.geolocationPolicyLabel, s.geolocationPolicyDeny, s.geolocationPolicyAlwaysAsk, s.geolocationPolicyRemember) {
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
            group(s.cloudflareCompatTitle, s.editorSiteLoading) { row(s.cloudflareCompatModeLabel) }
            row(s.mixedContentTitle, s.mixedContentModeLabel, s.mixedContentModeNever, s.mixedContentModeCompat, s.mixedContentModeAlways)
            group(s.privateNetworkBridgeTitle, s.editorWebAccess) { row(s.privateNetworkScopeLabel) }
            row(s.corsBypassTitle, "CORS")
            group(s.failoverTitle, s.editorBackupSites) {
                rows(
                    s.failoverUrlsLabel, s.failoverTriggersLabel, s.failoverTriggerNetworkError,
                    s.failoverTriggerHttp5xx, s.failoverTriggerHttp4xx, s.failoverTriggerTimeout, s.failoverTimeoutSecondsLabel
                )
            }
        }
        group(s.errorUiSectionTitle) {
            row(s.showHttp4xxErrorUiTitle, s.showHttp4xxErrorUiDesc, "HTTP 4xx")
            row(s.showHttp5xxErrorUiTitle, s.showHttp5xxErrorUiDesc, "HTTP 5xx")
            row(s.showNetworkErrorUiTitle, s.errorNetworkOption, s.showNetworkErrorUiDesc)
            row(s.showSslErrorUiTitle, s.errorSslOption)
            row(s.showRenderCrashErrorUiTitle, s.errorCrashOption, s.showRenderCrashErrorUiDesc)
            row(s.ignoreSslErrorsTitle)
        }
    }
    card(EditorConfigCard.APP_BUILD, s.editorAppBuild, s.apkExportConfig, "export", "APK") {
        group(s.apkIdentityBuildSection) {
            row(s.customPackageName, s.editorPackage)
            rows(s.versionName, s.versionCode, s.autoVersionBump)
            row(s.apkArchitecture, s.editorCompatibility)
            row(s.minSdkOverrideTitle)
            if (!appType.requiresProcessExec) row(s.targetSdkOverrideTitle, "target SDK")
            if (!external) group(s.deepLinkSetting, s.editorDeepLinks, "deep link") { row(s.deepLinkCustomHostsLabel) }
        }
        group(s.apkBuildOptionsSection) {
            row(s.saepPolicyTitle)
            if (appType == AppType.WEB || appType == AppType.MULTI_WEB) row(nativeLaunchSceneTitle())
        }
        group(s.signingSectionTitle) {
            row(s.createKeystore, s.editorKeys)
            rows(s.importKeystore, s.exportKeystore, s.viewFingerprints, s.removeCustomKeystore)
            group(s.signingSchemeV1Title, s.editorSignMethods, "V1", "JAR") { row(s.v1SignerNameLabel) }
            row(s.signingSchemeV2Title, "V2")
            row(s.signingSchemeV3Title, "V3")
            row(s.signingSchemeAutoFallbackTitle)
        }
    }
    card(EditorConfigCard.RUNTIME_PERMISSIONS, s.editorRuntimePermissions, s.apkExportConfig, "APK") {
        group(s.editorFilesLogs) {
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
        }
        if (!external) group(s.networkTrustTitle, "CA", "certificate") {
            row(s.trustSystemCa, s.editorTrustRoots, "CA", "TLS")
            row(s.trustUserCa, s.antiCaptureTitle)
            row(s.importCustomCa, "CA", "X.509", "PEM", "DER")
            row(s.clientCertificateAuthTitle, s.editorTrustClient, "mTLS")
            group(s.cleartextPolicyTitle, s.cleartextTrafficAllowed, "HTTP", "cleartext") {
                rows(s.cleartextAuto, s.cleartextNone, s.cleartextCustom, s.cleartextAll)
                row(s.cleartextHostsLabel, "allowlist")
            }
            row(s.saveNetworkPreset)
        }
        if (!external) group(s.performanceOptimization, s.pageAcceleration, s.perfResourceOptimize) {
            group(s.perfCompressImages) { rows(s.optimizedImageQuality, s.perfConvertWebP) }
            rows(s.perfMinifyCode, s.perfMinifySvg, s.perfRemoveUnused)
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
