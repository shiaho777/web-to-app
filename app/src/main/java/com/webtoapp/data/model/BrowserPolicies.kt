package com.webtoapp.data.model

val WebViewConfig.popupPolicy: JsOpenWindowsPolicy
    get() = if (!javaScriptCanOpenWindows || newWindowBehavior == NewWindowBehavior.BLOCK) {
        JsOpenWindowsPolicy.BLOCK
    } else jsOpenWindowsPolicy

fun WebViewConfig.withPopupPolicy(policy: JsOpenWindowsPolicy): WebViewConfig = copy(
    jsOpenWindowsPolicy = policy,
    javaScriptCanOpenWindows = policy != JsOpenWindowsPolicy.BLOCK,
    newWindowBehavior = if (policy != JsOpenWindowsPolicy.BLOCK && newWindowBehavior == NewWindowBehavior.BLOCK) {
        NewWindowBehavior.SAME_WINDOW
    } else newWindowBehavior
)

val WebViewConfig.cookieMode: ThirdPartyCookieMode
    get() = if (acceptThirdPartyCookies) thirdPartyCookieMode else ThirdPartyCookieMode.NONE

fun WebViewConfig.withCookieMode(mode: ThirdPartyCookieMode): WebViewConfig = copy(
    acceptThirdPartyCookies = mode != ThirdPartyCookieMode.NONE,
    thirdPartyCookieMode = mode
)

val WebViewConfig.contentMode: MixedContentMode
    get() = if (allowMixedContent) mixedContentMode else MixedContentMode.NEVER

fun WebViewConfig.withContentMode(mode: MixedContentMode): WebViewConfig = copy(
    allowMixedContent = mode != MixedContentMode.NEVER,
    mixedContentMode = mode
)

val WebViewConfig.hasToolbarControls: Boolean
    get() = hasAnyToolbarItem(
        toolbarShowTitle, toolbarShowUrl, toolbarShowBack, toolbarShowForward,
        toolbarShowRefresh, toolbarShowConsole, toolbarShowFind
    )

enum class BridgeAccess {
    OFF, NATIVE, WEB, BOTH
}

enum class BridgeFeature {
    CLIPBOARD, ORIENTATION, PRINT
}

fun WebViewConfig.bridgeAccess(feature: BridgeFeature): BridgeAccess {
    val caps = nativeBridgeCapabilities
    val native = enableNativeBridge && when (feature) {
        BridgeFeature.CLIPBOARD -> caps.clipboard
        BridgeFeature.ORIENTATION -> caps.orientation
        BridgeFeature.PRINT -> enablePrintBridge && caps.print
    }
    val web = when (feature) {
        BridgeFeature.CLIPBOARD -> native && enableClipboardPolyfill
        BridgeFeature.ORIENTATION -> native && enableOrientationPolyfill
        BridgeFeature.PRINT -> enablePrintBridge
    }
    return when {
        native && web -> BridgeAccess.BOTH
        native -> BridgeAccess.NATIVE
        web -> BridgeAccess.WEB
        else -> BridgeAccess.OFF
    }
}

fun WebViewConfig.withBridgeAccess(feature: BridgeFeature, access: BridgeAccess): WebViewConfig {
    val caps = nativeBridgeCapabilities
    val both = access == BridgeAccess.BOTH
    val native = both || access == BridgeAccess.NATIVE
    return when (feature) {
        BridgeFeature.CLIPBOARD -> copy(
            enableClipboardPolyfill = both, nativeBridgeCapabilities = caps.copy(clipboard = native)
        )
        BridgeFeature.ORIENTATION -> copy(
            enableOrientationPolyfill = both, nativeBridgeCapabilities = caps.copy(orientation = native)
        )
        BridgeFeature.PRINT -> copy(
            enablePrintBridge = both || access == BridgeAccess.WEB,
            nativeBridgeCapabilities = if (enableNativeBridge) caps.copy(print = both) else caps
        )
    }
}

enum class IncomingShare(val images: Boolean, val text: Boolean) {
    OFF(false, false), IMAGES(true, false), TEXT(false, true), BOTH(true, true)
}

val WebViewConfig.incomingShare: IncomingShare
    get() = IncomingShare.entries.first { it.images == receiveShareImages && it.text == receiveShareText }

fun WebViewConfig.withIncomingShare(mode: IncomingShare): WebViewConfig =
    copy(receiveShareImages = mode.images, receiveShareText = mode.text)

enum class VolumeKeyMode {
    SYSTEM, BOTH, PAGE
}

val WebViewConfig.volumeKeyMode: VolumeKeyMode
    get() = when {
        !forwardVolumeKeys -> VolumeKeyMode.SYSTEM
        consumeVolumeKeys -> VolumeKeyMode.PAGE
        else -> VolumeKeyMode.BOTH
    }

fun WebViewConfig.withVolumeKeyMode(mode: VolumeKeyMode): WebViewConfig = copy(
    forwardVolumeKeys = mode != VolumeKeyMode.SYSTEM,
    consumeVolumeKeys = mode == VolumeKeyMode.PAGE
)

enum class PlaybackMode {
    PAGE, CONTROLS, BACKGROUND
}

val WebViewConfig.playbackMode: PlaybackMode
    get() = when {
        backgroundMediaPlayback -> PlaybackMode.BACKGROUND
        enableMediaSession -> PlaybackMode.CONTROLS
        else -> PlaybackMode.PAGE
    }

fun WebViewConfig.withPlaybackMode(mode: PlaybackMode): WebViewConfig = copy(
    enableMediaSession = mode != PlaybackMode.PAGE,
    backgroundMediaPlayback = mode == PlaybackMode.BACKGROUND
)

val WebViewConfig.locationPolicy: GeolocationPolicy
    get() = if (geolocationEnabled) geolocationPolicy else GeolocationPolicy.DENY_ALL

fun WebViewConfig.withLocationPolicy(policy: GeolocationPolicy): WebViewConfig = copy(
    geolocationEnabled = policy != GeolocationPolicy.DENY_ALL,
    geolocationPolicy = policy
)

val WebViewConfig.awakeMode: ScreenAwakeMode
    get() = if (keepScreenOn && screenAwakeMode == ScreenAwakeMode.OFF) ScreenAwakeMode.ALWAYS else screenAwakeMode

fun WebViewConfig.withAwakeMode(mode: ScreenAwakeMode): WebViewConfig = copy(
    keepScreenOn = mode == ScreenAwakeMode.ALWAYS,
    screenAwakeMode = mode
)

val WebViewConfig.needsLegacyDownloadPermission: Boolean
    get() = downloadEnabled && downloadLocationMode == DownloadLocationMode.CUSTOM && customDownloadDirUri.startsWith("/")

fun WebViewConfig.resolvedBrowserSettings(): WebViewConfig {
    val policy = popupPolicy
    val cookies = cookieMode
    val mixed = contentMode
    val offline = offlinePolicy()
    val location = locationPolicy != GeolocationPolicy.DENY_ALL
    return resolvedNetworkSettings().resolvedDisplaySettings().withAwakeMode(awakeMode).copy(
        browserToolbarEnabled = browserToolbarEnabled && hasToolbarControls,
        showFloatingBackButton = backButtonPosition == BackButtonPosition.FLOATING,
        backButtonBehavior = effectiveBackBehavior,
        enableBackStatePreservation = preserveBackState,
        autoRefreshIntervalSec = refreshIntervalSeconds,
        autoRefreshShowCountdown = autoRefreshEnabled && autoRefreshShowCountdown,
        consumeVolumeKeys = volumeKeyMode == VolumeKeyMode.PAGE,
        enableClipboardPolyfill = bridgeAccess(BridgeFeature.CLIPBOARD) == BridgeAccess.BOTH,
        enableOrientationPolyfill = bridgeAccess(BridgeFeature.ORIENTATION) == BridgeAccess.BOTH,
        enableMediaSession = playbackMode != PlaybackMode.PAGE,
        screenAwakeTimeoutMinutes = screenAwakeTimeoutMinutes.coerceIn(1, 1440),
        openExternalLinks = openExternalLinks && !openTappedLinksInBrowser,
        geolocationEnabled = location,
        geolocationPolicy = locationPolicy,
        customDownloadDirUri = customDownloadDirUri.takeIf { downloadEnabled && downloadLocationMode == DownloadLocationMode.CUSTOM }.orEmpty(),
        javaScriptCanOpenWindows = policy != JsOpenWindowsPolicy.BLOCK,
        jsOpenWindowsPolicy = policy,
        popupBlockerEnabled = popupBlockerEnabled && policy != JsOpenWindowsPolicy.BLOCK,
        acceptThirdPartyCookies = cookies != ThirdPartyCookieMode.NONE,
        thirdPartyCookieMode = cookies,
        allowMixedContent = mixed != MixedContentMode.NEVER,
        mixedContentMode = mixed,
        cacheEnabled = cacheEnabled && !clearBrowsingDataOnLaunch,
        pwaOfflineEnabled = offline.mode.runtime,
        pwaOfflineStrategy = offline.strategy.name,
        staticAssetPackMaxAgeDays = offline.maxDays,
        staticAssetPackMaxTotalSizeMb = offline.megabytes,
        enableCookiePersistence = enableCookiePersistence && !clearBrowsingDataOnLaunch,
        resumeLastPageOnLaunch = resumeLastPageOnLaunch && !clearBrowsingDataOnLaunch,
        nativeBridgeCapabilities = nativeBridgeCapabilities.copy(
            print = bridgeAccess(BridgeFeature.PRINT) == BridgeAccess.BOTH,
            download = downloadEnabled && nativeBridgeCapabilities.download,
            geolocation = location && nativeBridgeCapabilities.geolocation
        ),
        openDownloadedApks = downloadEnabled && openDownloadedApks,
        enableBlobDownloadInterception = blobHandling != BlobHandling.NATIVE,
        blobInterceptThresholdMb = blobInterceptThresholdMb.coerceIn(1, 1024),
        showToolbarInFullscreen = browserToolbarEnabled && hasToolbarControls
    )
}

internal data class GeckoBrowserPolicy(
    val cookies: ThirdPartyCookieMode,
    val mixed: MixedContentMode
) {
    val cookieBehavior get() = if (cookies == ThirdPartyCookieMode.NONE) 1 else 0
    val blockActiveContent get() = mixed != MixedContentMode.ALWAYS
    val blockDisplayContent get() = mixed == MixedContentMode.NEVER
    val laxByDefault get() = cookies == ThirdPartyCookieMode.SAME_SITE_LAX
}

internal val WebViewConfig.geckoBrowserPolicy: GeckoBrowserPolicy
    get() = GeckoBrowserPolicy(cookieMode, contentMode)
