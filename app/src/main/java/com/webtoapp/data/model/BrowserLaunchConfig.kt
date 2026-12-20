package com.webtoapp.data.model

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

data class BrowserLaunchConfig(
    val mode: String = EMBEDDED,
    val browserPackage: String = "",
    val toolbarColor: String = "",
    val additionalOrigins: String = "",
    val immersive: Boolean = false,
    val fallback: String = CUSTOM_TABS,
    val playFingerprint: String = ""
) {
    val external: Boolean get() = mode != EMBEDDED

    fun target(raw: String): HttpUrl? {
        if (mode != TWA && mode != CUSTOM_TABS) return null
        val url = webUrl(raw) ?: return null
        return url.takeIf { mode != TWA || it.isHttps }
    }

    fun origins(raw: String): List<String>? {
        val main = target(raw)?.takeIf { it.isHttps } ?: return null
        val origins = linkedSetOf(origin(main))
        for (line in additionalOrigins.lineSequence().map(String::trim).filter(String::isNotEmpty)) {
            if (!line.matches(Regex("https://[^/?#]+/?", RegexOption.IGNORE_CASE))) return null
            val url = webUrl(line) ?: return null
            origins.add(origin(url))
        }
        return origins.toList()
    }

    fun valid(raw: String): Boolean {
        if (!external) return true
        if (target(raw) == null) return false
        if (toolbarColor.isNotEmpty() && !toolbarColor.matches(Regex("#[a-fA-F0-9]{6}"))) return false
        return mode != TWA || (fallback in listOf(CUSTOM_TABS, BROWSER, ERROR) && origins(raw) != null)
    }

    companion object {
        const val EMBEDDED = "EMBEDDED"
        const val CUSTOM_TABS = "CUSTOM_TABS"
        const val TWA = "TWA"
        const val BROWSER = "BROWSER"
        const val ERROR = "ERROR"

        private fun webUrl(raw: String): HttpUrl? {
            if (raw.any { it <= ' ' || it == '\\' } || !raw.startsWith("https://", true) && !raw.startsWith("http://", true)) return null
            val authority = raw.substringAfter("://").takeWhile { it !in "/?#" }
            if (authority.isEmpty() || authority.endsWith(':') || '@' in authority) return null
            return raw.toHttpUrlOrNull()
        }

        fun origin(url: HttpUrl): String = url.newBuilder().encodedPath("/").query(null).fragment(null)
            .build().toString().removeSuffix("/")
    }
}

fun WebApp.forBrowserLaunch(): WebApp {
    val launch = webViewConfig.browserLaunch
    if (appType != AppType.WEB || !launch.external) return this
    val export = apkExportConfig ?: ApkExportConfig()
    return copy(
        webViewConfig = WebViewConfig(
            browserLaunch = launch,
            orientationMode = webViewConfig.orientationMode,
            landscapeMode = webViewConfig.landscapeMode,
            enableNativeBridge = false,
            enableMediaSession = false,
            enableNotificationPolyfill = false,
            enablePrivateNetworkBridge = false
        ),
        apkExportConfig = export.copy(
            engineType = "SYSTEM_WEBVIEW",
            runtimePermissions = ApkRuntimePermissions(),
            networkTrustConfig = NetworkTrustConfig(),
            isolationConfig = com.webtoapp.core.privacy.IsolationConfig(),
            backgroundRunEnabled = false,
            notificationEnabled = false,
            deepLinkEnabled = false,
            customDeepLinkHosts = emptyList(),
            performanceOptimization = false
        ),
        adBlockEnabled = false,
        adBlockRules = emptyList(),
        adBlockSubscriptions = emptyList(),
        pluginsEnabled = false,
        pluginIds = emptyList(),
        translateEnabled = false,
        translateConfig = null,
        bgmEnabled = false,
        bgmConfig = null,
        browserDisguiseConfig = null,
        deviceDisguiseConfig = null,
        autoStartConfig = null
    )
}
