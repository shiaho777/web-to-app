package com.webtoapp.core.desktopbuilder

import com.webtoapp.data.model.playbackMode
import com.webtoapp.data.model.unifyNotifications
import com.webtoapp.data.model.notificationCapabilities
import com.webtoapp.data.model.awakeMode
import com.webtoapp.data.model.withAwakeMode
import com.webtoapp.data.model.blobLimitBytes
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.data.model.resolvedBrowserSettings
import com.webtoapp.core.apkbuilder.SmartNotificationExport

import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.share.ShareReceiveContract
import com.webtoapp.data.dao.WebAppSummary
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.ControllerPresets
import com.webtoapp.data.model.GeolocationPolicy
import com.webtoapp.data.model.ScreenAwakeMode
import com.webtoapp.data.model.WebApp
import org.json.JSONArray
import org.json.JSONObject

internal val WebAppSummary.supportsDesktop: Boolean
    get() = when (appType) {
        AppType.WEB, AppType.MULTI_WEB, AppType.HTML, AppType.FRONTEND,
        AppType.IMAGE, AppType.VIDEO, AppType.GALLERY,
        AppType.WORDPRESS, AppType.PHP_APP, AppType.NODEJS_APP, AppType.GO_APP, AppType.PYTHON_APP -> true
    }

private val WebApp.usesMediaPlayer: Boolean
    get() = appType == AppType.VIDEO || appType == AppType.IMAGE

internal val WebApp.desktopAwakeMode: ScreenAwakeMode
    get() = when {
        webViewConfig.awakeMode != ScreenAwakeMode.OFF -> webViewConfig.awakeMode
        usesMediaPlayer && mediaConfig?.keepScreenOn == true -> ScreenAwakeMode.ALWAYS
        else -> ScreenAwakeMode.OFF
    }

internal fun WebApp.withDesktopAwakeMode(mode: ScreenAwakeMode): WebApp = copy(
    webViewConfig = webViewConfig.withAwakeMode(mode),
    mediaConfig = if (usesMediaPlayer) mediaConfig?.copy(keepScreenOn = mode == ScreenAwakeMode.ALWAYS) else mediaConfig
)

internal fun desktopOptions(
    app: WebApp,
    web: WebViewConfig = app.webViewConfig.resolvedBrowserSettings(),
    scripts: Boolean = web.javaScriptEnabled
): JSONObject {
    val notices = SmartNotificationExport(app.unifyNotifications().apkExportConfig)
    val accent = web.controlAccent
    val controller = web.virtualController
    val awake = when (app.desktopAwakeMode) {
        ScreenAwakeMode.TIMED -> web.screenAwakeTimeoutMinutes
        ScreenAwakeMode.ALWAYS -> 0
        ScreenAwakeMode.OFF -> null
    }
    val capabilities = web.notificationCapabilities(notices.webApi, scripts)
    val bridge = if (!web.enableNativeBridge) null else JSONObject()
        .put("fullscreen", capabilities.fullscreen)
        .put("orientation", capabilities.orientation)
        .put("geolocation", capabilities.geolocation)
        .put("securityInfo", capabilities.securityInfo)
        .put("logging", capabilities.logging)
        .put("brightness", capabilities.brightness)
        .put("print", capabilities.print)
        .put("clipboard", capabilities.clipboard)
        .put("notificationScheduled", capabilities.notificationScheduled)
        .put("notificationPersistent", capabilities.notificationPersistent)
        .put("directory", capabilities.directory)
        .put("networkScope", web.privateNetworkScope.name.takeIf { capabilities.privateNetwork })
        .put("toast", capabilities.toast)
        .put("vibration", capabilities.vibration)
        .put("download", capabilities.download && web.downloadEnabled)
        .put("deviceInfo", capabilities.deviceInfo)
        .put("networkInfo", capabilities.networkInfo)
        .put("screenWake", capabilities.screenWake)
        .put("find", capabilities.findInPage)
        .put("openExternal", capabilities.openExternal)
    return JSONObject()
        .put("bridge", bridge)
        .put("polyfills", web.enableCompatPolyfills)
        .put("zoomFallback", web.enableZoomPolyfill)
        .put("orientationFallback", web.enableOrientationPolyfill)
        .put("videoFullscreen", web.fullscreenEnabled)
        .put("videoOrientation", web.fullscreenVideoOrientation.name)
        .put("preserveBack", web.enableBackStatePreservation)
        .put("hidePreview", web.hideUrlPreview)
        .put("blobThreshold", web.blobLimitBytes)
        .put("brightness", web.screenBrightness.takeIf { it >= 0 }?.coerceIn(0, 100))
        .put("database", web.databaseEnabled)
        .put("awake", awake)
        .put("askGeo", web.geolocationPolicy == GeolocationPolicy.ALWAYS_ASK)
        .put("volume", web.forwardVolumeKeys)
        .put("consumeVolume", web.consumeVolumeKeys)
        .put("playback", web.playbackMode.name)
        .put("popupFilters", if (web.popupBlockerEnabled) JSONArray(com.webtoapp.core.webview.PopupFilter.patterns) else null)
        .put("loginHosts", JSONArray(com.webtoapp.core.webview.OAuthProviderHosts.HOST_SUFFIXES))
        .put("popup", web.newWindowBehavior.name)
        .put("popupPolicy", web.jsOpenWindowsPolicy.name)
        .put("openTapped", web.openTappedLinksInBrowser)
        .put("openExternal", web.openExternalLinks)
        .put("clipboard", web.enableClipboardPolyfill)
        .put("smart", notices.behavior())
        .put("share", web.enableShareBridge)
        .put("inbox", if (web.hasIncomingContent) JSONObject()
            .put("images", web.receiveShareImages).put("text", web.receiveShareText)
            .put("extensions", JSONArray(if (web.openWithEnabled) ShareReceiveContract.OPEN_WITH_EXTENSIONS else emptyList()))
            .put("types", JSONArray(if (web.openWithEnabled) ShareReceiveContract.OPEN_WITH_MIME_TYPES else emptyList()))
            .put("mode", web.shareDeliveryMode.name).put("prompt", web.sharePromptBeforeUse)
            .put("notice", Strings.shareReceivedToast.takeIf { web.prefillsFileChooser && web.shareShowReceivedToast })
            .put("ask", Strings.shareReceivedPickMessage)
            .put("openAsk", Strings.shareOpenConfirm)
            .put("limit", ShareReceiveContract.MAX_ITEMS).put("total", ShareReceiveContract.MAX_TOTAL_BYTES)
            .put("ttl", ShareReceiveContract.TTL_MS).put("maxFile", ShareReceiveContract.MAX_FILE_BYTES)
            .put("inline", ShareReceiveContract.INLINE_MAX_BYTES).put("maxText", ShareReceiveContract.MAX_TEXT_CHARS)
            else null)
        .put("print", web.enablePrintBridge)
        .put("imageRepair", web.enableImageRepair)
        .put("optimization", web.performanceOptimization)
        .put("geo", web.geolocationEnabled)
        .put("accuracy", web.geolocationAccuracy.name)
        .put("menu", web.longPressMenuStyle.name.takeIf { web.longPressMenuEnabled })
        .put("back", web.backButtonBehavior)
        .put("dark", web.followSystemDarkMode)
        .put("accent", if (accent.enabled) JSONArray(listOf(accent.accent(false), accent.accent(true))) else null)
        .put("selection", accent.selection().takeIf { accent.selectionEnabled })
        .put("controller", if (controller.enabled) JSONObject()
            .put("opacity", controller.opacity.coerceIn(1, 100))
            .put("haptics", controller.haptics)
            .put("controls", JSONArray(controller.active().controls.filter { it.valid() }.map {
                JSONObject().put("kind", it.kind).put("label", it.label.ifBlank { ControllerPresets.symbols[it.binding] ?: it.binding })
                    .put("binding", it.binding).put("size", it.size).put("color", it.color)
                    .put("x", it.x.toDouble()).put("y", it.y.toDouble())
                    .put("wideX", it.wideX.toDouble()).put("wideY", it.wideY.toDouble())
                    .put("opacity", it.opacity).put("square", it.square).put("behavior", it.behavior)
            })) else null)
        .put("labels", JSONObject()
            .put("camera", Strings.cameraAccessTitle).put("microphone", Strings.microphoneAccessTitle)
            .put("notice", Strings.notificationConfigTitle).put("search", Strings.multiWebSearchSites).put("location", Strings.geolocationTitle)
            .put("pressAgain", Strings.pressAgainToExit)
            .put("back", Strings.back).put("copy", Strings.copy).put("copied", Strings.copied)
            .put("open", Strings.openInBrowser).put("close", Strings.close).put("share", Strings.share)
            .put("download", Strings.download).put("print", Strings.printDocument).put("retry", Strings.retry)
            .put("confirm", Strings.confirm).put("cancel", Strings.cancel).put("failed", Strings.loadFailed)
            .put("play", Strings.play).put("pause", Strings.pause).put("all", Strings.all)
            .put("next", Strings.nextStep).put("previous", Strings.previousStep).put("skip", Strings.skip)
            .put("choose", Strings.selectFiles).put("fullscreen", Strings.fullscreenMode)
            .put("refresh", Strings.refresh).put("select", Strings.selectAll))
}
