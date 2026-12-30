package com.webtoapp.core.apkbuilder

import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.backup.toRestoredWebApp
import com.webtoapp.core.shell.ShellConfig
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.data.model.WebApp
import com.webtoapp.util.GsonProvider
import java.lang.reflect.Field
import org.junit.Test

class WebViewConfigBooleanCoverageTest {

    @Test
    fun pluginButtonIsVisibleByDefaultAndSurvivesExportAndRestore() {
        val old = GsonProvider.gson.fromJson("""{"webViewConfig":{}}""", ShellConfig::class.java)
        assertThat(old.webViewConfig.hidePluginFloatingButton).isFalse()
        assertThat(WebViewConfig().hidePluginFloatingButton).isFalse()
        val app = WebApp(
            name = "Plugin test",
            url = "https://test.example",
            pluginsEnabled = true,
            webViewConfig = WebViewConfig(hidePluginFloatingButton = true)
        )
        val shell = roundTrip(app)
        assertThat(shell.pluginsEnabled).isTrue()
        assertThat(com.webtoapp.ui.shell.buildWebViewConfig(shell).hidePluginFloatingButton).isTrue()
        assertThat(shell.toRestoredWebApp().webViewConfig.hidePluginFloatingButton).isTrue()
    }

    @Test
    fun `flipAllBooleans covers every declared Boolean field in WebViewConfig`() {
        val allBooleanFields = WebViewConfig::class.java.declaredFields
            .filter { it.type == java.lang.Boolean.TYPE }
            .map { it.name }
            .toSet()

        val listedFields = setOf(
            "javaScriptEnabled", "domStorageEnabled", "allowFileAccess", "allowContentAccess",
            "cacheEnabled", "clearBrowsingDataOnLaunch", "systemAutofillEnabled", "webViewLoginsEnabled", "geckoLoginsEnabled", "clientCertificateAuthEnabled",
            "zoomEnabled", "desktopMode",
            "browserToolbarEnabled", "hideToolbar", "toolbarShowTitle", "toolbarShowUrl",
            "toolbarShowBack", "toolbarShowForward", "toolbarShowRefresh",
            "toolbarShowConsole", "toolbarShowFind",
            "hidePluginFloatingButton",
            "showStatusBarInFullscreen",
            "hideStatusBarInVideoFullscreen",
            "showNavigationBarInFullscreen", "showToolbarInFullscreen", "landscapeMode",
            "longPressMenuEnabled", "longPressHapticOnActionOnly",
            "popupBlockerEnabled",
            "openExternalLinks", "openTappedLinksInBrowser", "showFloatingBackButton", "forwardVolumeKeys",
            "consumeVolumeKeys", "swipeRefreshEnabled",
            "overscrollEffectEnabled",
            "fullscreenEnabled", "performanceOptimization", "pwaOfflineEnabled",
            "staticAssetPackEnabled", "staticAssetPackIncludeImages", "staticAssetPackIncludeCdn",
            "downloadEnabled", "openDownloadedApks", "antiCapture",
            "enableKernelDisguise", "enableImageRepair", "enableScrollMemory",
            "enableBackStatePreservation", "resumeLastPageOnLaunch", "followSystemDarkMode",
            "enableClipboardPolyfill", "enableNotificationPolyfill",
            "enableOrientationPolyfill", "enableCompatPolyfills",
            "enableCorsBypass", "allowMixedContent",
            "enableBlobDownloadInterception", "enablePrintBridge", "enableMediaSession",
            "backgroundMediaPlayback",
            "enableCloudflareCompat", "enableCookiePersistence",
            "enablePrivateNetworkBridge", "enableNativeBridge",
            "enablePaymentSchemes", "enableShareBridge", "enableZoomPolyfill",
            "receiveShareImages", "receiveShareText", "sharePromptBeforeUse",
            "shareShowReceivedToast",
            "openWithEnabled",
            "enableAppReturn",
            "enableCrossOriginIsolation", "hideUrlPreview", "decodeBase64DeepLinks",
            "javaScriptCanOpenWindows", "mediaAutoplayEnabled",
            "acceptThirdPartyCookies", "geolocationEnabled", "keepScreenOn",
            "databaseEnabled", "primeUserActivation", "failoverEnabled",
            "hostsMappingEnabled", "autoRefreshEnabled", "autoRefreshShowCountdown",
            "allowFileAccessFromFileURLs", "allowUniversalAccessFromFileURLs",
            "tlsFingerprintEnabled", "forceHttp3"
        )

        val missing = allBooleanFields - listedFields
        val stale = listedFields - allBooleanFields

        assertThat(missing).isEmpty()
        assertThat(stale).isEmpty()
    }

    @Test
    fun `every WebViewConfig Boolean field flips its WebViewShellConfig counterpart on export`() {
        val defaultApp = WebApp(name = "t", url = "https://t.example.com")
        val defaultShell = roundTrip(defaultApp)
        val defaultShellWv = shellWvOf(defaultShell)

        val flippedWv = flipAllBooleans(defaultApp.webViewConfig)
        val cases = listOf(
            flippedWv,
            WebViewConfig(
                browserToolbarEnabled = true,
                popupBlockerEnabled = true,
                openExternalLinks = true,
                openDownloadedApks = true,
                resumeLastPageOnLaunch = true,
                enableMediaSession = false,
                autoRefreshEnabled = true,
                autoRefreshShowCountdown = true,
                pwaOfflineEnabled = true
            )
        ).map { shellWvOf(roundTrip(defaultApp.copy(webViewConfig = it))) }

        val shellWvFields = defaultShellWv.javaClass.declaredFields.associateBy { it.name }

        val knownDerivedOrIntentional = setOf(
            "allowFileAccess", "cacheEnabled",
            "pwaOfflineEnabled", "staticAssetPackIncludeImages", "staticAssetPackIncludeCdn",
            "enableAppReturn"
        )

        val wvBooleanFields = WebViewConfig::class.java.declaredFields
            .filter { it.type == java.lang.Boolean.TYPE }

        val notFlipped = mutableListOf<String>()
        val notPresent = mutableListOf<String>()

        for (field in wvBooleanFields) {
            val name = field.name
            if (name in knownDerivedOrIntentional) continue
            val shellField = shellWvFields[name]
            if (shellField == null) {
                notPresent.add(name)
                continue
            }
            shellField.isAccessible = true
            val defaultValue = readBool(shellField, defaultShellWv)
            if (cases.none { readBool(shellField, it) != defaultValue }) {
                notFlipped.add(name)
            }
        }

        if (notPresent.isNotEmpty()) {
            throw AssertionError(
                "Boolean fields with no ShellWebViewConfig counterpart " +
                    "(add to knownDerivedOrIntentional if by design): $notPresent"
            )
        }
        if (notFlipped.isNotEmpty()) {
            throw AssertionError(
                "Boolean fields whose flip did NOT propagate to ShellWebViewConfig " +
                    "(missing in toWebViewBlock/toWebViewBehaviorBlock): $notFlipped"
            )
        }
    }

    @Test
    fun `WebViewConfig and ShellWebViewConfig have matching Boolean field names`() {
        val hostBooleanFields = WebViewConfig::class.java.declaredFields
            .filter { it.type == java.lang.Boolean.TYPE || it.type == java.lang.Boolean::class.java }
            .map { it.name }
            .toSet()

        val shellWvClass = shellWvOf(roundTrip(WebApp(name = "t", url = "https://t.example.com"))).javaClass
        val shellBooleanFields = shellWvClass.declaredFields
            .filter { it.type == java.lang.Boolean.TYPE || it.type == java.lang.Boolean::class.java }
            .map { it.name }
            .toSet()

        val knownDerivedOrIntentional = setOf(
            "allowFileAccess", "cacheEnabled",
            "pwaOfflineEnabled", "staticAssetPackIncludeImages", "staticAssetPackIncludeCdn",
            "enableAppReturn"
        )

        val shellOnlyIntentional = setOf(
            "nativeBridgeClipboard", "nativeBridgeVibration", "nativeBridgeGeolocation",
            "nativeBridgeBrightness", "nativeBridgeNotification", "nativeBridgeNotificationScheduled",
            "nativeBridgeNotificationPersistent", "nativeBridgeDownload", "nativeBridgePrivateNetwork",
            "nativeBridgeScreenWake", "nativeBridgeOpenExternal", "nativeBridgeDeviceInfo",
            "nativeBridgeSecurityInfo", "nativeBridgeNetworkInfo", "nativeBridgeToast",
            "nativeBridgeLogging", "nativeBridgeFindInPage", "nativeBridgeOrientation",
            "nativeBridgeFullscreen", "nativeBridgePrint", "nativeBridgeGoogleSignIn",
            "nativeBridgeDirectory",
            "failoverTriggerNetworkError", "failoverTriggerHttp5xx",
            "failoverTriggerHttp4xx", "failoverTriggerTimeout"
        )

        val exempt = knownDerivedOrIntentional + shellOnlyIntentional
        val hostOnly = (hostBooleanFields - shellBooleanFields) - exempt
        val shellOnly = (shellBooleanFields - hostBooleanFields) - exempt

        assertThat(hostOnly).isEmpty()
        assertThat(shellOnly).isEmpty()
    }

    @Test
    fun `key non-Boolean WebViewConfig fields survive the export round-trip`() {
        val app = WebApp(
            name = "test",
            url = "https://t.example.com",
            webViewConfig = WebViewConfig(
                userAgentMode = com.webtoapp.data.model.UserAgentMode.CHROME_DESKTOP,
                controlAccent = com.webtoapp.data.model.ControlAccentConfig(true, "#AF0873", false, "#18D5B0", true, "#6044EE88"),
                virtualController = com.webtoapp.data.model.VirtualControllerConfig(true, 5).duplicate("Desk"),
                browserLaunch = com.webtoapp.data.model.BrowserLaunchConfig(mode = "TWA", immersive = true),
                customUserAgent = "CustomUA/2.0",
                downloadLocationMode = com.webtoapp.data.model.DownloadLocationMode.CUSTOM,
                newWindowBehavior = com.webtoapp.data.model.NewWindowBehavior.POPUP_WINDOW,
                orientationMode = com.webtoapp.data.model.OrientationMode.LANDSCAPE,
                cloudflareCompatMode = com.webtoapp.data.model.CloudflareCompatMode.ALWAYS_ON,
                mixedContentMode = com.webtoapp.data.model.MixedContentMode.COMPATIBILITY,
                swipeRefreshZone = com.webtoapp.data.model.SwipeRefreshZone.ANYWHERE,
                autoRefreshIntervalSec = 120,
                mediaAlbumName = "Novels",
                blobInterceptThresholdMb = 10,
                screenAwakeTimeoutMinutes = 15,
                pageZoomPercent = 125,
                pageZoomBasisPoints = 12504,
                textZoomPercent = 125,
                fullscreenContentPaddingDp = 16,
                fullscreenContentPaddingTopDp = 24,
                fullscreenContentPaddingBottomDp = 8,
                fullscreenContentPaddingStartDp = 4,
                fullscreenContentPaddingEndDp = 12,
                nativeBridgeCapabilities = com.webtoapp.data.model.NativeBridgeCapabilities(
                    googleSignIn = true,
                    googleSignInClientId = "test-client-id.apps.googleusercontent.com",
                    directory = true
                )
            )
        )
        val shell = roundTrip(app)
        val shellWv = shellWvOf(shell)
        val shellFields = shellWv.javaClass.declaredFields.associateBy { it.name }

        fun <T> readShell(path: String, expected: T) {
            val field = shellFields[path]
                ?: throw AssertionError("ShellWebViewConfig missing field '$path'")
            field.isAccessible = true
            val actual = field.get(shellWv)?.toString()
            assertThat(actual).isEqualTo(expected.toString())
        }

        assertThat(com.webtoapp.ui.shell.buildWebViewConfig(shell).controlAccent).isEqualTo(app.webViewConfig.controlAccent)
        assertThat(com.webtoapp.ui.shell.buildWebViewConfig(shell).virtualController).isEqualTo(app.webViewConfig.virtualController)
        assertThat(shell.webViewConfig.controlAccent).isEqualTo(app.webViewConfig.controlAccent)
        assertThat(shell.webViewConfig.virtualController).isEqualTo(app.webViewConfig.virtualController)
        assertThat(shell.webViewConfig.browserLaunch).isEqualTo(app.webViewConfig.browserLaunch)
        readShell("userAgentMode", "CHROME_DESKTOP")
        readShell("customUserAgent", "CustomUA/2.0")
        readShell("downloadLocationMode", "CUSTOM")
        readShell("newWindowBehavior", "POPUP_WINDOW")
        readShell("orientationMode", "LANDSCAPE")
        readShell("cloudflareCompatMode", "ALWAYS_ON")
        readShell("swipeRefreshZone", "ANYWHERE")
        readShell("autoRefreshIntervalSec", 120)
        readShell("mediaAlbumName", "Novels")
        readShell("blobInterceptThresholdMb", 10)
        readShell("screenAwakeTimeoutMinutes", 15)
        readShell("pageZoomPercent", 125)
        readShell("pageZoomBasisPoints", 12504)
        readShell("textZoomPercent", 125)
        readShell("fullscreenContentPaddingDp", 16)
        readShell("fullscreenContentPaddingTopDp", 24)
        readShell("fullscreenContentPaddingBottomDp", 8)
        readShell("fullscreenContentPaddingStartDp", 4)
        readShell("fullscreenContentPaddingEndDp", 12)
        readShell("nativeBridgeGoogleSignIn", true)
        readShell("nativeBridgeGoogleSignInClientId", "test-client-id.apps.googleusercontent.com")
        readShell("nativeBridgeDirectory", true)
    }

    @Test
    fun `nullable statusBarDarkIconsDark round-trips through export`() {
        fun shellDarkIconsOf(config: WebViewConfig): Any? {
            val shellWv = shellWvOf(roundTrip(WebApp(name = "t", url = "https://t.example.com", webViewConfig = config)))
            val field = shellWv.javaClass.declaredFields.associateBy { it.name }["statusBarDarkIconsDark"]
                ?: throw AssertionError("ShellWebViewConfig missing field 'statusBarDarkIconsDark'")
            field.isAccessible = true
            return field.get(shellWv)
        }

        assertThat(shellDarkIconsOf(WebViewConfig(statusBarDarkIconsDark = true))).isEqualTo(true)
        assertThat(shellDarkIconsOf(WebViewConfig(statusBarDarkIconsDark = false))).isEqualTo(false)
        assertThat(shellDarkIconsOf(WebViewConfig())).isNull()
    }

    @Test
    fun `unset per-side padding stays null so it follows the uniform base`() {
        fun shellSideOf(config: WebViewConfig, field: String): Any? {
            val shellWv = shellWvOf(roundTrip(WebApp(name = "t", url = "https://t.example.com", webViewConfig = config)))
            val f = shellWv.javaClass.declaredFields.associateBy { it.name }[field]
                ?: throw AssertionError("ShellWebViewConfig missing field '$field'")
            f.isAccessible = true
            return f.get(shellWv)
        }

        for (side in listOf(
            "fullscreenContentPaddingTopDp", "fullscreenContentPaddingBottomDp",
            "fullscreenContentPaddingStartDp", "fullscreenContentPaddingEndDp"
        )) {
            assertThat(shellSideOf(WebViewConfig(fullscreenContentPaddingDp = 16), side)).isNull()
        }
    }

    private fun roundTrip(app: WebApp): ShellConfig {
        val apk = app.toApkConfig("com.example.test")
        val json = ApkConfigJsonFactory.toShellConfigJson(apk)
        return GsonProvider.gson.fromJson(json, ShellConfig::class.java)!!
    }

    private fun shellWvOf(shell: ShellConfig): Any {
        val field = ShellConfig::class.java.getDeclaredField("webViewConfig")
        field.isAccessible = true
        return field.get(shell)!!
    }

    private fun readBool(field: Field, target: Any): Boolean {
        field.isAccessible = true
        return if (field.type == java.lang.Boolean.TYPE) {
            field.getBoolean(target)
        } else {
            field.get(target) as? Boolean ?: false
        }
    }

    private fun flipAllBooleans(source: WebViewConfig): WebViewConfig {
        val fields = WebViewConfig::class.java.declaredFields
            .filter { it.type == java.lang.Boolean.TYPE }
            .associateBy { it.name }
        fun bool(name: String): Boolean {
            val f = fields[name]!!
            f.isAccessible = true
            return !f.getBoolean(source)
        }
        return WebViewConfig(
            javaScriptEnabled = bool("javaScriptEnabled"),
            domStorageEnabled = bool("domStorageEnabled"),
            allowFileAccess = bool("allowFileAccess"),
            allowContentAccess = bool("allowContentAccess"),
            cacheEnabled = bool("cacheEnabled"),
            clearBrowsingDataOnLaunch = bool("clearBrowsingDataOnLaunch"),
            systemAutofillEnabled = bool("systemAutofillEnabled"),
            webViewLoginsEnabled = bool("webViewLoginsEnabled"),
            geckoLoginsEnabled = bool("geckoLoginsEnabled"),
            clientCertificateAuthEnabled = bool("clientCertificateAuthEnabled"),
            zoomEnabled = bool("zoomEnabled"),
            desktopMode = bool("desktopMode"),
            hideToolbar = bool("hideToolbar"),
            browserToolbarEnabled = bool("browserToolbarEnabled"),
            toolbarShowTitle = bool("toolbarShowTitle"),
            toolbarShowUrl = bool("toolbarShowUrl"),
            toolbarShowBack = bool("toolbarShowBack"),
            toolbarShowForward = bool("toolbarShowForward"),
            toolbarShowRefresh = bool("toolbarShowRefresh"),
            toolbarShowConsole = bool("toolbarShowConsole"),
            toolbarShowFind = bool("toolbarShowFind"),
            hidePluginFloatingButton = bool("hidePluginFloatingButton"),
            showStatusBarInFullscreen = bool("showStatusBarInFullscreen"),
            hideStatusBarInVideoFullscreen = bool("hideStatusBarInVideoFullscreen"),
            showNavigationBarInFullscreen = bool("showNavigationBarInFullscreen"),
            showToolbarInFullscreen = bool("showToolbarInFullscreen"),
            landscapeMode = bool("landscapeMode"),
            longPressMenuEnabled = bool("longPressMenuEnabled"),
            longPressHapticOnActionOnly = bool("longPressHapticOnActionOnly"),
            popupBlockerEnabled = bool("popupBlockerEnabled"),
            openExternalLinks = bool("openExternalLinks"),
            openTappedLinksInBrowser = bool("openTappedLinksInBrowser"),
            showFloatingBackButton = bool("showFloatingBackButton"),
            forwardVolumeKeys = bool("forwardVolumeKeys"),
            consumeVolumeKeys = bool("consumeVolumeKeys"),
            swipeRefreshEnabled = bool("swipeRefreshEnabled"),
            overscrollEffectEnabled = bool("overscrollEffectEnabled"),
            fullscreenEnabled = bool("fullscreenEnabled"),
            performanceOptimization = bool("performanceOptimization"),
            pwaOfflineEnabled = bool("pwaOfflineEnabled"),
            staticAssetPackEnabled = bool("staticAssetPackEnabled"),
            downloadEnabled = bool("downloadEnabled"),
            openDownloadedApks = bool("openDownloadedApks"),
            antiCapture = bool("antiCapture"),
            enableKernelDisguise = bool("enableKernelDisguise"),
            enableImageRepair = bool("enableImageRepair"),
            enableScrollMemory = bool("enableScrollMemory"),
            enableBackStatePreservation = bool("enableBackStatePreservation"),
            resumeLastPageOnLaunch = bool("resumeLastPageOnLaunch"),
            followSystemDarkMode = bool("followSystemDarkMode"),
            enableClipboardPolyfill = bool("enableClipboardPolyfill"),
            enableNotificationPolyfill = bool("enableNotificationPolyfill"),
            enableOrientationPolyfill = bool("enableOrientationPolyfill"),
            enableCompatPolyfills = bool("enableCompatPolyfills"),
            enableCorsBypass = bool("enableCorsBypass"),
            allowMixedContent = bool("allowMixedContent"),
            enableBlobDownloadInterception = bool("enableBlobDownloadInterception"),
            enablePrintBridge = bool("enablePrintBridge"),
            enableMediaSession = bool("enableMediaSession"),
            backgroundMediaPlayback = bool("backgroundMediaPlayback"),
            enableCloudflareCompat = bool("enableCloudflareCompat"),
            enableCookiePersistence = bool("enableCookiePersistence"),
            enablePrivateNetworkBridge = bool("enablePrivateNetworkBridge"),
            enableNativeBridge = bool("enableNativeBridge"),
            enablePaymentSchemes = bool("enablePaymentSchemes"),
            enableAppReturn = bool("enableAppReturn"),
            enableShareBridge = bool("enableShareBridge"),
            receiveShareImages = bool("receiveShareImages"),
            receiveShareText = bool("receiveShareText"),
            sharePromptBeforeUse = bool("sharePromptBeforeUse"),
            shareShowReceivedToast = bool("shareShowReceivedToast"),
            openWithEnabled = bool("openWithEnabled"),
            enableZoomPolyfill = bool("enableZoomPolyfill"),
            enableCrossOriginIsolation = bool("enableCrossOriginIsolation"),
            hideUrlPreview = bool("hideUrlPreview"),
            decodeBase64DeepLinks = bool("decodeBase64DeepLinks"),
            javaScriptCanOpenWindows = bool("javaScriptCanOpenWindows"),
            mediaAutoplayEnabled = bool("mediaAutoplayEnabled"),
            acceptThirdPartyCookies = bool("acceptThirdPartyCookies"),
            geolocationEnabled = bool("geolocationEnabled"),
            keepScreenOn = bool("keepScreenOn"),
            databaseEnabled = bool("databaseEnabled"),
            primeUserActivation = bool("primeUserActivation"),
            failoverEnabled = bool("failoverEnabled"),
            hostsMappingEnabled = bool("hostsMappingEnabled"),
            autoRefreshEnabled = bool("autoRefreshEnabled"),
            autoRefreshShowCountdown = bool("autoRefreshShowCountdown"),
            allowFileAccessFromFileURLs = bool("allowFileAccessFromFileURLs"),
            allowUniversalAccessFromFileURLs = bool("allowUniversalAccessFromFileURLs"),
            tlsFingerprintEnabled = bool("tlsFingerprintEnabled"),
            forceHttp3 = bool("forceHttp3")
        )
    }
}
