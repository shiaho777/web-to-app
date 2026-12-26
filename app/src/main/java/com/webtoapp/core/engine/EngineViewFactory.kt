package com.webtoapp.core.engine

import android.content.Context
import android.view.ViewGroup
import android.webkit.WebView
import com.webtoapp.core.adblock.AdBlocker
import com.webtoapp.core.engine.download.EngineFileManager
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.webview.WebViewCallbacks
import com.webtoapp.core.webview.WebViewManager
import com.webtoapp.data.model.WebViewConfig

object EngineViewFactory {
    private const val TAG = "EngineViewFactory"

    fun resolveEngineType(
        requested: String?,
        config: WebViewConfig,
        context: Context
    ): EngineType {
        if (!EngineType.GECKOVIEW.supported) return EngineType.SYSTEM_WEBVIEW
        val raw = requested?.takeIf { it.isNotBlank() } ?: "SYSTEM_WEBVIEW"
        var type = EngineType.fromString(raw)
        if (config.dnsConfig.echEffective) {
            type = EngineType.GECKOVIEW
        }
        if (type == EngineType.GECKOVIEW) {
            val available = EngineFileManager(context).isEngineDownloaded(
                EngineType.GECKOVIEW,
                com.webtoapp.core.engine.download.GeckoEngineDownloader.DEFAULT_VERSION
            ) ||
                isBundledGeckoAvailable(context)
            if (!available) {
                AppLogger.w(TAG, "GeckoView requested but runtime not available; falling back to System WebView")
                return EngineType.SYSTEM_WEBVIEW
            }
        }
        return type
    }

    private fun isBundledGeckoAvailable(context: Context): Boolean {
        return try {
            context.assets.open("omni.ja").close()
            true
        } catch (_: Exception) {
            false
        }
    }

    internal fun create(
        context: Context,
        engineTypeName: String?,
        config: WebViewConfig,
        webViewManager: WebViewManager,
        callbacks: WebViewCallbacks,
        adBlocker: () -> AdBlocker,
        pluginPayloads: List<com.webtoapp.core.plugin.PluginSession.Resolved> = emptyList(),
        pluginsEnabled: Boolean = true,
        pluginEntryStyle: com.webtoapp.core.plugin.PluginEntryStyle =
            com.webtoapp.core.plugin.PluginEntryStyle.TOOLBAR,
        pluginPanelStyle: com.webtoapp.core.plugin.PluginPanelStyle =
            com.webtoapp.core.plugin.PluginPanelStyle.BOTTOM_SHEET,
        expectLatePluginPayloads: Boolean = false,
        browserDisguiseConfig: com.webtoapp.core.appearance.BrowserDisguiseConfig? = null,
        deviceDisguiseConfig: com.webtoapp.core.appearance.DeviceDisguiseConfig? = null,
        appOriginUrl: String = "",
        webProfileName: String? = null,
        loginScope: LoginScope? = null
    ): BrowserSurface {
        val engineType = resolveEngineType(engineTypeName, config, context)
        AppLogger.i(
            TAG,
            "create: requested=$engineTypeName resolved=$engineType ech=${config.dnsConfig.echEffective} dnsMode=${config.dnsMode}"
        )

        if (engineType == EngineType.GECKOVIEW) {
            if (webProfileName != null) {
                AppLogger.w(TAG, "GeckoView has no per-site profile support; independent sessions share cookies on this engine")
            }
            prepareGeckoNetwork(config)
            val engine = EngineManager.getInstance(context).createEngine(EngineType.GECKOVIEW, adBlocker())
            val geckoEngine = engine as GeckoViewEngine
            geckoEngine.appOriginUrl = appOriginUrl
            geckoEngine.loginScope = loginScope.takeIf { config.geckoLoginsEnabled }
            geckoEngine.setPluginPayloads(
                payloads = pluginPayloads,
                enabled = pluginsEnabled,
                allowEmpty = pluginPayloads.isEmpty()
            )
            val view = geckoEngine.createView(
                context = context,
                config = config,
                callback = callbacks.toBrowserEngineCallback()
            )
            view.layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            return BrowserSurface.fromEngine(geckoEngine, view)
        }

        val webView = com.webtoapp.core.webview.WtaWebView(
            com.webtoapp.core.webview.ControlAccentTheme.wrap(context, config.controlAccent)
        ).apply {
            com.webtoapp.core.webview.SiteWebProfiles.applyTo(this, webProfileName)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            webViewManager.configureWebView(
                this,
                config,
                callbacks,
                pluginPayloads,
                pluginsEnabled = pluginsEnabled,
                pluginEntryStyle = pluginEntryStyle,
                pluginPanelStyle = pluginPanelStyle,
                expectLatePluginPayloads = expectLatePluginPayloads,
                browserDisguiseConfig = browserDisguiseConfig,
                deviceDisguiseConfig = deviceDisguiseConfig
            )
        }
        if (loginScope != null && config.webViewLoginsEnabled && !config.errorPageConfig.ignoreSslErrors) {
            webView.logins = WebViewLogins.install(webView, loginScope)
        }
        return BrowserSurface.fromWebView(webView)
    }

    private fun prepareGeckoNetwork(config: WebViewConfig) {
        if (config.dnsMode != "SYSTEM") {
            GeckoViewEngine.applyDnsConfig(config.dnsConfig)
        } else {
            GeckoViewEngine.applyDnsConfig(
                com.webtoapp.data.model.DnsConfig(provider = "custom", customDohUrl = "")
            )
        }
        GeckoViewEngine.applyAntiCapture(config.antiCapture)
        GeckoViewEngine.applyAutoplayPolicy(config.mediaAutoplayEnabled)
        GeckoViewEngine.applyOverscrollEffect(config.overscrollEffectEnabled)

        val tlsFingerprintEnabled = config.tlsFingerprintEnabled &&
            config.tlsFingerprintTemplate.isNotBlank()
        val echActive = config.dnsConfig.echEffective
        if (tlsFingerprintEnabled && echActive) {
            AppLogger.w(
                TAG,
                "TLS fingerprint MITM skipped while ECH is effective (MITM would terminate TLS and strip ECH)"
            )
            GeckoViewEngine.setTlsMitmActive(false)
        } else if (tlsFingerprintEnabled) {
            AppLogger.w(
                TAG,
                "TLS fingerprint MITM is configured for System WebView path; Gecko path uses native TLS without MITM"
            )
            GeckoViewEngine.setTlsMitmActive(false)
        } else {
            GeckoViewEngine.setTlsMitmActive(false)
        }

        when (config.proxyMode) {
            "STATIC" -> {
                if (config.proxyHost.isNotBlank() && config.proxyPort > 0) {
                    GeckoViewEngine.applyProxyConfig(
                        ProxyConfig(
                            mode = "STATIC",
                            host = config.proxyHost,
                            port = config.proxyPort,
                            type = config.proxyType.ifBlank { "HTTP" },
                            username = config.proxyUsername,
                            password = config.proxyPassword
                        )
                    )
                } else {
                    GeckoViewEngine.applyProxyConfig(ProxyConfig(mode = "NONE"))
                }
            }
            "PAC" -> {
                if (config.pacUrl.isNotBlank()) {
                    GeckoViewEngine.applyProxyConfig(
                        ProxyConfig(
                            mode = "PAC",
                            pacUrl = config.pacUrl
                        )
                    )
                } else {
                    GeckoViewEngine.applyProxyConfig(ProxyConfig(mode = "NONE"))
                }
            }
            else -> GeckoViewEngine.applyProxyConfig(ProxyConfig(mode = "NONE"))
        }
    }
}

fun WebViewCallbacks.toBrowserEngineCallback(): BrowserEngineCallback {
    val source = this
    return object : BrowserEngineCallback {
        override fun permitsNavigation(url: String): Boolean {
            if (source.cleartextPolicy?.permits(url) != false) return true
            source.onError(android.webkit.WebViewClient.ERROR_UNSUPPORTED_SCHEME, com.webtoapp.core.i18n.Strings.cleartextBlocked)
            return false
        }

        override fun onPageStarted(url: String?) = source.onPageStarted(url)
        override fun onPageFinished(url: String?) = source.onPageFinished(url)
        override fun onProgressChanged(progress: Int) = source.onProgressChanged(progress)
        override fun onTitleChanged(title: String?) = source.onTitleChanged(title)
        override fun onIconReceived(icon: android.graphics.Bitmap?) = source.onIconReceived(icon)
        override fun onError(errorCode: Int, description: String) = source.onError(errorCode, description)
        override fun onSslError(error: String) = source.onSslError(error)
        override fun onExternalLink(url: String) = source.onExternalLink(url)
        override fun onExternalAppLaunch(url: String, sourceUrl: String?) =
            source.onExternalAppLaunch(url, sourceUrl)

        override fun onShowCustomView(view: android.view.View?, callback: Any?) {
            @Suppress("UNCHECKED_CAST")
            val chromeCb = callback as? android.webkit.WebChromeClient.CustomViewCallback
            source.onShowCustomView(view, chromeCb)
        }
        override fun onHideCustomView() = source.onHideCustomView()
        override fun onDownloadStart(
            url: String,
            userAgent: String,
            contentDisposition: String,
            mimeType: String,
            contentLength: Long,
            referrer: String?
        ) = source.onDownloadStart(url, userAgent, contentDisposition, mimeType, contentLength, referrer)

        override fun onExternalDownloadResponse(
            url: String,
            userAgent: String,
            contentDisposition: String,
            mimeType: String,
            contentLength: Long,
            body: java.io.InputStream
        ) = source.onExternalDownloadResponse(url, userAgent, contentDisposition, mimeType, contentLength, body)

        override fun onShowFileChooser(
            filePathCallback: android.webkit.ValueCallback<Array<android.net.Uri>>?,
            fileChooserParams: android.webkit.WebChromeClient.FileChooserParams?
        ): Boolean = source.onShowFileChooser(filePathCallback, fileChooserParams)

        override fun onConsoleMessage(level: Int, message: String, sourceId: String, lineNumber: Int) {
            source.onConsoleMessage(level, message, sourceId, lineNumber)
        }

        override fun onNavigationStateChanged(canGoBack: Boolean, canGoForward: Boolean) {
            source.onNavigationStateChanged(canGoBack, canGoForward)
        }

        override fun onNewWindow(resultMsg: android.os.Message?): Boolean {
            return source.onNewWindow(resultMsg)
        }

        override fun onAndroidPermissionsRequest(permissions: Array<String>, onResult: (Boolean) -> Unit) {
            source.onAndroidPermissionsRequest(permissions, onResult)
        }
    }
}
