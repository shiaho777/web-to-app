package com.webtoapp.core.engine

import com.webtoapp.core.webview.viewportDocumentScript
import com.webtoapp.core.webview.ClipboardCompat
import com.webtoapp.core.webview.usesClipboardCompat
import com.webtoapp.data.model.pageScale
import com.webtoapp.data.model.resolvedDisplaySettings
import com.webtoapp.data.model.ViewportMode
import com.webtoapp.data.model.activeViewport
import com.webtoapp.core.webview.LocalHttpToSocksBridge
import com.webtoapp.core.webview.LocalProxyHosts
import com.webtoapp.core.kernel.pageScript
import com.webtoapp.data.model.offlinePolicy
import com.webtoapp.data.model.readingPolicy
import com.webtoapp.core.webview.ScrollMemoryScript
import com.webtoapp.core.kernel.runtimeBrowserIdentity
import android.net.Uri
import com.webtoapp.data.model.geckoBrowserPolicy
import com.webtoapp.data.model.popupPolicy
import com.webtoapp.data.model.JsOpenWindowsPolicy
import com.webtoapp.data.model.NewWindowBehavior
import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.security.KeyChain
import android.webkit.WebViewClient
import androidx.core.content.ContextCompat
import com.webtoapp.core.errorpage.ErrorPageFile
import com.webtoapp.core.errorpage.ErrorPageManager
import com.webtoapp.core.errorpage.HttpErrorPolicy
import com.webtoapp.core.errorpage.TlsFailure
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.webview.ExternalAppNavigation
import com.webtoapp.core.webview.addHttpAuthPasswordField
import android.view.View
import com.webtoapp.data.model.WebViewConfig
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.StorageController
import org.mozilla.geckoview.WebRequestError
import org.mozilla.geckoview.WebResponse
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import org.mozilla.geckoview.MediaSession as GeckoMediaSession

class GeckoViewEngine(
    private val context: Context
) : BrowserEngine {

    companion object {
        private const val TAG = "GeckoViewEngine"

        private const val UPLOAD_CACHE_DIR = "gecko_uploads"

        private const val HTTP_STATUS_READY_TIMEOUT_MS = 8_000L

        @Volatile
        private var sharedRuntime: GeckoRuntime? = null

        private val liveSessions =
            java.util.Collections.synchronizedSet(mutableSetOf<GeckoSession>())

        @Volatile
        private var runtimeConfigFingerprint: String = ""

        @Volatile
        private var nativeBridgeExtension: WebExtension? = null

        @Volatile
        private var nativeBridgeInstallStarted = false

        @Volatile
        private var nativeBridgeInstallFailed = false

        private val bridgesBySession =
            java.util.concurrent.ConcurrentHashMap<GeckoSession, com.webtoapp.core.webview.NativeBridge>()

        private val noticeSessions = java.util.concurrent.ConcurrentHashMap.newKeySet<GeckoSession>()
        private val httpSessions = java.util.concurrent.ConcurrentHashMap.newKeySet<GeckoSession>()

        private val readyListeners =
            java.util.concurrent.ConcurrentHashMap<GeckoSession, Runnable>()

        private const val NATIVE_BRIDGE_ID = "wta-native-bridge@webtoapp"
        private const val NATIVE_BRIDGE_LOCATION =
            "resource://android/assets/web_extensions/wta_native_bridge/"
        private const val NATIVE_BRIDGE_APP = "wta_native_bridge"

        private val nativeBridgeMessageDelegate = object : WebExtension.MessageDelegate {
            override fun onConnect(port: WebExtension.Port) {
                val sender = port.sender
                val bridge = sender.session?.let { bridgesBySession[it] }
                val callerUrl = sender.url
                if (port.name != NATIVE_BRIDGE_APP || sender.session?.let { it in httpSessions } != true || bridge == null || callerUrl.isNullOrBlank()) {
                    port.disconnect()
                    return
                }
                GeckoXhrUploadPort.attach(port, bridge, callerUrl, nativeBridgeHttpScope)
            }

            override fun onMessage(
                nativeApp: String,
                message: Any,
                sender: WebExtension.MessageSender
            ): GeckoResult<Any>? {
                val bridge = sender.session?.let { bridgesBySession[it] }
                if (bridge == null) {
                    return GeckoResult.fromValue(errorJson("REQUEST_FAILED", "Native bridge not ready"))
                }
                val requestJson = when (message) {
                    is String -> message
                    else -> message.toString()
                }
                val request = runCatching { org.json.JSONObject(requestJson) }.getOrNull()
                val op = request?.optString("op")
                if (op == "clipboardOptions" || op == "clipboardWrite") {
                    if (!sender.isTopLevel() || !bridge.allowsClipboardPage(sender.url.orEmpty())) {
                        return GeckoResult.fromValue("{}")
                    }
                    if (op == "clipboardOptions") {
                        return GeckoResult.fromValue(org.json.JSONObject().put("script", ClipboardCompat.install).toString())
                    }
                    val text = request.opt("text") as? String ?: return GeckoResult.fromValue("{}")
                    return GeckoResult.fromValue(org.json.JSONObject().put("ok", bridge.copyToClipboard(text)).toString())
                }
                if (op in setOf("notificationOptions", "notify", "notificationSource", "notificationPermission", "requestNotificationPermission")) {
                    if (sender.session?.let { it in noticeSessions } != true || !bridge.allowsNotificationPage(sender.url.orEmpty())) {
                        return GeckoResult.fromValue("{}")
                    }
                    if (op == "notificationPermission" || op == "requestNotificationPermission") {
                        val state = if (op == "requestNotificationPermission") bridge.requestNotificationPermission()
                            else bridge.getNotificationPermissionState()
                        return GeckoResult.fromValue(org.json.JSONObject().put("permission", state).toString())
                    }
                    if (op == "notificationSource") {
                        bridge.smartNotificationSource(org.json.JSONObject(requestJson).optString("source"))
                        return GeckoResult.fromValue("{}")
                    }
                    if (op == "notificationOptions") {
                        val options = org.json.JSONObject(bridge.smartNotificationOptions())
                            .put("permission",bridge.getNotificationPermissionState())
                            .put("script",com.webtoapp.core.webview.SmartPageNotifications.script)
                            .put("network",sender.session?.let { it in httpSessions } == true)
                        return GeckoResult.fromValue(options.toString())
                    }
                    return dispatchGeckoNativeHttp(nativeBridgeHttpScope) {
                        val item = org.json.JSONObject(requestJson).optJSONObject("item")
                        org.json.JSONObject().put("ok",item != null && bridge.showSmartNotification(item.toString())).toString()
                    }
                }
                if (sender.session?.let { it in httpSessions } != true) return GeckoResult.fromValue("{}")
                if (op == "scope") {
                    return GeckoResult.fromValue(
                        org.json.JSONObject().apply {
                            put("ok", true)
                            put("op", "scope")
                            put("scope", bridge.networkBridgeScope())
                        }.toString()
                    )
                }
                return dispatchGeckoNativeHttp(nativeBridgeHttpScope) {
                    bridge.httpRequest(requestJson)
                }
            }
        }

        private val nativeBridgeHttpScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        internal fun dispatchGeckoNativeHttp(
            scope: CoroutineScope,
            perform: () -> String
        ): GeckoResult<Any> {
            val result = GeckoResult<Any>()
            scope.launch(Dispatchers.IO) {
                val response = try {
                    perform()
                } catch (e: Exception) {
                    errorJson("REQUEST_FAILED", e.message ?: e::class.java.simpleName)
                }
                try {
                    result.complete(response)
                } catch (e: Exception) {
                    AppLogger.w(TAG, "Native bridge response dropped: ${e.message}")
                }
            }
            return result
        }

        private fun bindNativeBridge(session: GeckoSession, bridge: com.webtoapp.core.webview.NativeBridge) {
            bridgesBySession[session] = bridge
        }

        private fun unbindNativeBridge(session: GeckoSession) {
            noticeSessions.remove(session)
            httpSessions.remove(session)
            bridgesBySession.remove(session)
            readyListeners.remove(session)
            val extension = nativeBridgeExtension ?: return
            try {
                session.webExtensionController.setMessageDelegate(extension, null, NATIVE_BRIDGE_APP)
            } catch (e: Exception) {
                AppLogger.w(TAG, "Clearing native bridge delegate failed: ${e.message}")
            }
        }

        fun ensureNativeBridgeExtension(runtime: GeckoRuntime) {
            if (nativeBridgeExtension != null || nativeBridgeInstallStarted) return
            synchronized(this) {
                if (nativeBridgeExtension != null || nativeBridgeInstallStarted) return
                nativeBridgeInstallStarted = true
                installNativeBridge(runtime.webExtensionController)
            }
        }

        private fun installNativeBridge(controller: WebExtensionController) {
            controller.list().accept(
                { installed ->
                    removeForeignBridges(controller, installed ?: emptyList()) {
                        installBuiltInBridge(controller)
                    }
                },
                { error ->
                    AppLogger.w(TAG, "WebExtension list failed, installing bridge anyway: ${error?.message}")
                    installBuiltInBridge(controller)
                }
            )
        }

        private fun installBuiltInBridge(controller: WebExtensionController) {
            controller.installBuiltIn(NATIVE_BRIDGE_LOCATION).accept(
                { extension ->
                    if (extension == null) {
                        onNativeBridgeInstallFailed(IllegalStateException("installBuiltIn returned null"))
                        return@accept
                    }
                    controller.list().accept(
                        { installed ->
                            removeForeignBridges(controller, installed ?: emptyList()) {
                                onNativeBridgeInstalled(extension)
                            }
                        },
                        { error ->
                            AppLogger.w(TAG, "WebExtension list after install failed: ${error?.message}")
                            onNativeBridgeInstalled(extension)
                        }
                    )
                },
                { error ->
                    onNativeBridgeInstallFailed(
                        error ?: IllegalStateException("native bridge install failed")
                    )
                }
            )
        }

        private fun isForeignNativeBridge(extension: WebExtension): Boolean {
            if (extension.id == NATIVE_BRIDGE_ID) return false
            val meta = extension.metaData
            val downloadUrl = meta?.downloadUrl.orEmpty()
            return meta?.name == "WTA Native Bridge" ||
                downloadUrl.contains("wta_native_bridge") ||
                extension.location.contains("wta_native_bridge")
        }

        private fun removeForeignBridges(
            controller: WebExtensionController,
            installed: List<WebExtension>,
            then: () -> Unit
        ) {
            val stale = installed.filter { isForeignNativeBridge(it) }
            if (stale.isEmpty()) {
                then()
                return
            }
            val remaining = java.util.concurrent.atomic.AtomicInteger(stale.size)
            fun finished() {
                if (remaining.decrementAndGet() == 0) then()
            }
            stale.forEach { extension ->
                AppLogger.i(TAG, "Removing stale native bridge ${extension.id}")
                controller.uninstall(extension).accept(
                    { _ -> finished() },
                    { error ->
                        AppLogger.w(TAG, "Uninstall stale native bridge ${extension.id} failed: ${error?.message}")
                        controller.disable(extension, WebExtensionController.EnableSource.APP).accept(
                            { _ -> finished() },
                            { disableError ->
                                AppLogger.w(
                                    TAG,
                                    "Disable stale native bridge ${extension.id} failed: ${disableError?.message}"
                                )
                                finished()
                            }
                        )
                    }
                )
            }
        }

        private fun onNativeBridgeInstalled(extension: WebExtension) {
            onMain {
                nativeBridgeExtension = extension
                AppLogger.d(TAG, "Native bridge WebExtension installed id=${extension.id}")
                bridgesBySession.keys.toList().forEach { session ->
                    attachNativeBridgeDelegate(session, extension)
                }
                val listeners = readyListeners.toMap()
                readyListeners.clear()
                listeners.values.forEach { it.run() }
            }
        }

        private fun onNativeBridgeInstallFailed(error: Throwable) {
            AppLogger.e(TAG, "Native bridge WebExtension install failed", error)
            onMain {
                nativeBridgeInstallFailed = true
                val listeners = readyListeners.toMap()
                readyListeners.clear()
                listeners.values.forEach { it.run() }
            }
        }

        private fun whenNativeBridgeReady(session: GeckoSession, onReady: () -> Unit) {
            onMain {
                val extension = nativeBridgeExtension
                if (extension != null) {
                    attachNativeBridgeDelegate(session, extension)
                    onReady()
                } else if (nativeBridgeInstallFailed) {
                    onReady()
                } else {
                    readyListeners[session] = Runnable { onReady() }
                }
            }
        }

        private fun attachNativeBridgeDelegate(session: GeckoSession, extension: WebExtension) {
            try {
                session.webExtensionController.setMessageDelegate(
                    extension,
                    nativeBridgeMessageDelegate,
                    NATIVE_BRIDGE_APP
                )
            } catch (e: Exception) {
                AppLogger.w(TAG, "Attaching native bridge delegate failed: ${e.message}")
            }
        }

        private fun onMain(block: () -> Unit) {
            val main = android.os.Looper.getMainLooper()
            if (android.os.Looper.myLooper() == main) {
                block()
            } else {
                android.os.Handler(main).post(block)
            }
        }

        private fun errorJson(code: String, message: String): String {
            return org.json.JSONObject().apply {
                put("ok", false)
                put("error", code)
                put("message", message)
            }.toString()
        }

        @Volatile
        private var browserPolicy = WebViewConfig().geckoBrowserPolicy

        private fun currentConfigFingerprint(): String {
            val ech = currentDnsConfig?.echEffective == true
            val proxy = currentProxyConfig?.let { buildProxyPrefs(it) } ?: emptyMap()
            val proxyKey = proxy.entries.joinToString(",") { "${it.key}=${it.value}" }
            return "ech=$ech|proxy=$proxyKey|tlsMitm=$tlsMitmActive|enterpriseRoots=$enterpriseRootsEnabled|antiCapture=$antiCaptureActive|autoplay=$autoplayAllowed|overscroll=$overscrollEffectEnabled|browser=$browserPolicy"
        }

        fun hasLiveRuntime(): Boolean = sharedRuntime != null

        fun clearStoredDataHoldingNavigation() {
            val runtime = sharedRuntime ?: return
            val ticket = com.webtoapp.core.webview.WebViewManager.openFreshSessionGate()
            try {
                runtime.storageController.clearData(StorageController.ClearFlags.ALL)
                    .finally_ {
                        val closeGate = Runnable {
                            com.webtoapp.core.webview.WebViewManager.closeFreshSessionGate(ticket)
                        }
                        val main = android.os.Looper.getMainLooper()
                        if (android.os.Looper.myLooper() == main) {
                            closeGate.run()
                        } else {
                            android.os.Handler(main).post(closeGate)
                        }
                    }
                AppLogger.i(TAG, "Cleared browsing data on launch (clearBrowsingDataOnLaunch)")
            } catch (e: Exception) {
                AppLogger.w(TAG, "clearBrowsingDataOnLaunch failed: ${e.message}")
                com.webtoapp.core.webview.WebViewManager.closeFreshSessionGate(ticket)
            }
        }

        fun getRuntime(context: Context): GeckoRuntime {
            return sharedRuntime ?: synchronized(this) {
                sharedRuntime ?: createRuntime(context.applicationContext).also {
                    sharedRuntime = it
                    runtimeConfigFingerprint = currentConfigFingerprint()
                }
            }
        }

        fun ensureRuntimeForConfig(context: Context) {
            val want = currentConfigFingerprint()
            synchronized(this) {
                val existing = sharedRuntime
                if (existing == null) {
                    AppLogger.d(TAG, "ensureRuntimeForConfig: no existing runtime, creating new (want=$want)")
                    getRuntime(context)
                    return
                }
                if (want != runtimeConfigFingerprint) {
                    if (liveSessions.isNotEmpty()) {
                        AppLogger.w(
                            TAG,
                            "GeckoRuntime config change (want=$want, current=$runtimeConfigFingerprint) " +
                                "skipped: ${liveSessions.size} live session(s) would be killed"
                        )
                        return
                    }
                    AppLogger.i(
                        TAG,
                        "Recreating GeckoRuntime to apply config change (want=$want, current=$runtimeConfigFingerprint)"
                    )
                    try {
                        existing.shutdown()
                    } catch (e: Exception) {
                        AppLogger.w(TAG, "GeckoRuntime shutdown failed during config recreate: ${e.message}")
                    }
                    sharedRuntime = null
                    getRuntime(context)
                } else {
                    AppLogger.d(TAG, "ensureRuntimeForConfig: config unchanged (want=$want), reusing existing runtime")
                }
            }
        }

        @Volatile
        private var currentDnsConfig: com.webtoapp.data.model.DnsConfig? = null

        @Volatile
        private var currentProxyConfig: ProxyConfig? = null

        @Volatile
        private var tlsMitmActive: Boolean = false

        @Volatile
        private var antiCaptureActive: Boolean = false

        @Volatile
        private var enterpriseRootsEnabled: Boolean = false

        fun setTlsMitmActive(active: Boolean) {
            tlsMitmActive = active
            com.webtoapp.core.webview.TlsMitmBridge.setHostAllowlistEnforcement(!active)
        }

        fun applyAntiCapture(active: Boolean) {
            antiCaptureActive = active
            AppLogger.d(TAG, "applyAntiCapture: active=$active")
        }

        @Volatile
        private var autoplayAllowed: Boolean = false

        fun applyAutoplayPolicy(allowed: Boolean) {
            autoplayAllowed = allowed
            AppLogger.d(TAG, "applyAutoplayPolicy: allowed=$allowed")
        }

        @Volatile
        private var overscrollEffectEnabled: Boolean = true

        fun applyOverscrollEffect(enabled: Boolean) {
            overscrollEffectEnabled = enabled
            AppLogger.d(TAG, "applyOverscrollEffect: enabled=$enabled")
        }

        fun applyEnterpriseRootsEnabled(enabled: Boolean) {
            enterpriseRootsEnabled = enabled
            AppLogger.d(TAG, "Android user CA trust for GeckoView: enabled=$enabled")
        }

        fun applyDnsConfig(config: com.webtoapp.data.model.DnsConfig) {
            currentDnsConfig = config
            AppLogger.d(TAG, "applyDnsConfig: provider=${config.provider}, echEnabled=${config.echEnabled}, echEffective=${config.echEffective}, dohMode=${config.dohMode}, dohUrl=${config.effectiveDohUrl}")
            val runtime = sharedRuntime ?: return
            applyDohToRuntime(runtime, config)
        }

        fun applyProxyConfig(config: ProxyConfig) {
            currentProxyConfig = config

            val runtime = sharedRuntime
            if (runtime != null && config.mode != "NONE") {
                AppLogger.w(TAG, "GeckoView proxy set after runtime creation — proxy will take effect on next runtime creation")
            }
            AppLogger.d(TAG, "Proxy config stored: mode=${config.mode}, type=${config.type}, host=${config.host}:${config.port}")
        }

        private fun buildProxyPrefs(config: ProxyConfig): Map<String, Any> {
            if (config.mode == "NONE") return emptyMap()
            val prefs = LinkedHashMap<String, Any>()
            if (config.bypassRules.isNotEmpty()) {
                prefs["network.proxy.no_proxies_on"] =
                    (listOf("localhost", "127.0.0.1", "::1", "10.0.2.2") + config.bypassRules)
                        .distinct().joinToString(",")
            }
            when (config.mode) {
                "STATIC" -> {
                    if (config.host.isBlank() || config.port <= 0) return emptyMap()

                    prefs["network.proxy.type"] = 1
                    prefs["network.proxy.failover_direct"] = false

                    when (config.type.uppercase()) {
                        "SOCKS5", "SOCKS" -> {
                            prefs["network.proxy.socks"] = config.host
                            prefs["network.proxy.socks_port"] = config.port
                            prefs["network.proxy.socks_version"] = 5

                            prefs["network.proxy.socks_remote_dns"] = true
                        }
                        else -> {

                            prefs["network.proxy.http"] = config.host
                            prefs["network.proxy.http_port"] = config.port
                            prefs["network.proxy.ssl"] = config.host
                            prefs["network.proxy.ssl_port"] = config.port
                            prefs["network.proxy.share_proxy_settings"] = true
                        }
                    }
                }
                "PAC" -> {
                    if (config.pacUrl.isBlank()) return emptyMap()

                    prefs["network.proxy.type"] = 2
                    prefs["network.proxy.autoconfig_url"] = config.pacUrl
                }
            }
            return prefs
        }

        private fun applyDohToRuntime(runtime: GeckoRuntime, config: com.webtoapp.data.model.DnsConfig) {
            val dohUrl = config.effectiveDohUrl
            if (dohUrl.isBlank()) {

                runtime.settings.setTrustedRecursiveResolverMode(GeckoRuntimeSettings.TRR_MODE_OFF)
                AppLogger.d(TAG, "DoH disabled, using system DNS")
                return
            }

            val trrMode = if (config.dohMode == "strict" || config.bypassSystemDns) {
                GeckoRuntimeSettings.TRR_MODE_ONLY
            } else {
                GeckoRuntimeSettings.TRR_MODE_FIRST
            }

            runtime.settings.setTrustedRecursiveResolverMode(trrMode)
            runtime.settings.setTrustedRecursiveResolverUri(dohUrl)

            AppLogger.d(TAG, "DoH applied to GeckoView: provider=${config.provider}, mode=$trrMode, url=$dohUrl")

            if (config.echEffective) {
                AppLogger.d(
                    TAG,
                    "ECH requested but only takes effect from runtime creation (via configFilePath prefs); " +
                        "it will apply on next GeckoRuntime creation"
                )
            }
        }

        private const val GECKO_CONFIG_FILE = "geckoview-config.yaml"

        private fun writeGeckoConfigFile(context: Context, config: com.webtoapp.data.model.DnsConfig?): String {
            val configFile = java.io.File(context.filesDir, GECKO_CONFIG_FILE)
            val prefs = LinkedHashMap<String, Any>()
            if (config?.echEffective == true) {
                prefs["network.dns.echconfig.enabled"] = true
                prefs["network.dns.http3_echconfig.enabled"] = true
                prefs["network.dns.upgrade_with_https_rr"] = true
                prefs["network.dns.use_https_rr_as_altsvc"] = true
                prefs["network.dns.echconfig.fallback_to_origin_when_all_failed"] = true
                prefs["network.dns.force_use_https_rr"] = true
            }

            val appProxy = currentProxyConfig
            val hasAppProxy = appProxy != null && appProxy.mode != "NONE"
            if (antiCaptureActive && !hasAppProxy) {
                prefs["network.proxy.type"] = 0
            } else {
                appProxy?.let { prefs.putAll(buildProxyPrefs(it)) }
            }

            val policy = browserPolicy
            prefs["network.cookie.cookieBehavior"] = policy.cookieBehavior
            prefs["network.cookie.cookieBehavior.pbmode"] = policy.cookieBehavior
            if (policy.laxByDefault) prefs["network.cookie.sameSite.laxByDefault"] = true
            prefs["security.mixed_content.block_active_content"] = policy.blockActiveContent
            prefs["security.mixed_content.block_display_content"] = policy.blockDisplayContent
            prefs["media.autoplay.default"] = if (autoplayAllowed) 0 else 5
            prefs["apz.overscroll.enabled"] = overscrollEffectEnabled

            if (antiCaptureActive) {
                prefs["security.enterprise_roots.enabled"] = false
            } else if (tlsMitmActive || enterpriseRootsEnabled) {
                prefs["security.enterprise_roots.enabled"] = true
            }

            val yaml = buildString {
                append("prefs:\n")
                if (prefs.isEmpty()) {
                    append("  {}\n")
                } else {
                    prefs.forEach { (key, value) ->
                        append("  ").append(key).append(": ").append(yamlValue(value)).append("\n")
                    }
                }
            }

            return try {
                configFile.writeText(yaml)
                AppLogger.d(TAG, "Gecko config written (prefs=${prefs.size}): ${configFile.absolutePath}")
                AppLogger.d(TAG, "Gecko config content:\n$yaml")
                configFile.absolutePath
            } catch (e: Exception) {
                AppLogger.e(TAG, "Failed to write Gecko config file", e)
                ""
            }
        }

        private fun yamlValue(value: Any): String = when (value) {
            is Boolean, is Int, is Long -> value.toString()
            else -> "\"" + value.toString().replace("\\", "\\\\").replace("\"", "\\\"") + "\""
        }

        internal fun ensureGeckoHandlerSeeded() {
            try {
                if (org.mozilla.gecko.util.ThreadUtils.sGeckoHandler == null) {
                    org.mozilla.gecko.util.ThreadUtils.sGeckoHandler =
                        android.os.Handler(android.os.Looper.getMainLooper())
                    AppLogger.i(TAG, "Seeded ThreadUtils.sGeckoHandler with main handler (lifecycle race workaround)")
                }
            } catch (t: Throwable) {
                AppLogger.w(TAG, "sGeckoHandler seed failed: ${t.message}")
            }
        }

        private fun createRuntime(context: Context): GeckoRuntime {
            ensureGeckoHandlerSeeded()
            val settingsBuilder = GeckoRuntimeSettings.Builder()
                .javaScriptEnabled(true)
                .loginAutofillEnabled(false)
                .consoleOutput(true)
                .contentBlocking(

                    ContentBlocking.Settings.Builder()
                        .antiTracking(ContentBlocking.AntiTracking.NONE)
                        .safeBrowsing(ContentBlocking.SafeBrowsing.NONE)
                        .cookieBehavior(browserPolicy.cookieBehavior)
                        .build()
                )

            currentDnsConfig?.let { config ->
                val dohUrl = config.effectiveDohUrl
                if (dohUrl.isNotBlank()) {
                    val trrMode = if (config.dohMode == "strict" || config.bypassSystemDns || config.echEffective) {
                        GeckoRuntimeSettings.TRR_MODE_ONLY
                    } else {
                        GeckoRuntimeSettings.TRR_MODE_FIRST
                    }
                    settingsBuilder.trustedRecursiveResolverMode(trrMode)
                    settingsBuilder.trustedRecursiveResolverUri(dohUrl)
                }
            }

            val configFilePath = writeGeckoConfigFile(context, currentDnsConfig)
            if (configFilePath.isNotBlank()) {
                settingsBuilder.configFilePath(configFilePath)
                AppLogger.d(TAG, "GeckoView configFilePath set: $configFilePath (ech=${currentDnsConfig?.echEffective == true}, proxy=${currentProxyConfig?.mode ?: "NONE"})")
            }

            return GeckoRuntime.create(
                GeckoRuntimeProvisioner.prepareRuntime(context),
                settingsBuilder.build()
            ).apply { autocompleteStorageDelegate = GeckoLoginStorage }
        }

    }

    override val engineType = EngineType.GECKOVIEW

    var appOriginUrl: String = ""
    internal var projectIdentity: com.webtoapp.core.kernel.ProjectBrowserIdentity? = null
    internal var identityDevice: com.webtoapp.core.appearance.DeviceDisguiseConfig? = null
    internal var offlineOwner: String = "default"
    internal var loginScope: LoginScope? = null
    private var logins: GeckoLogins? = null

    private var geckoView: GeckoView? = null
    private var proxyClient: LocalProxyHosts.Client? = null
    private var session: GeckoSession? = null
    private var callback: BrowserEngineCallback? = null
    private var nativeBridge: com.webtoapp.core.webview.NativeBridge? = null

    private var nativeBridgeReady = false
    private var tappedLinksReady = true
    private var textZoomReady = true
    private var httpStatusReady = true
    private val navigationReady get() = nativeBridgeReady && tappedLinksReady && textZoomReady && httpStatusReady
    private var pendingLoadUrl: String? = null
    private var pluginsEnabled = false
    private var pluginPayloads: List<com.webtoapp.core.plugin.PluginSession.Resolved> = emptyList()
    private var pluginSession: com.webtoapp.core.plugin.PluginSession? = null
    private var pluginInjectedUrl: String? = null
    private val pluginConfig by lazy { com.webtoapp.core.plugin.PluginConfigStore(context) }

    private var mediaSessionDelegate: GeckoMediaSession.Delegate? = null

    @Volatile
    private var identityScript = ""
    private val offlineScript by lazy {
        context.assets.open("desktop/offline.js").bufferedReader().use { it.readText() }
    }
    private var currentUrl: String? = null
    private var currentTitle: String? = null
    private var canGoBackFlag = false
    private var canGoForwardFlag = false

    private var lastConfig: WebViewConfig? = null
    private var lastGeckoUaMode: Int = GeckoSessionSettings.USER_AGENT_MODE_MOBILE
    private var lastGeckoViewportMode: Int = GeckoSessionSettings.VIEWPORT_MODE_MOBILE
    private var lastAllowJavascript: Boolean = true
    private var lastUserAgentOverride: String? = null
    private var layoutInjectedUrl: String? = null
    private var backgroundMediaInjectedUrl: String? = null

    private var displayDetached = false

    private var bridgeScope: kotlinx.coroutines.CoroutineScope? = null

    private var filePromptScope: kotlinx.coroutines.CoroutineScope? = null

    override fun createView(
        context: Context,
        config: WebViewConfig,
        callback: BrowserEngineCallback
    ): View {
        session?.let { old ->
            logins?.close()
            unbindNativeBridge(old)
            GeckoShareExtension.detach(old)
            try { old.close() } catch (_: Exception) {}
            liveSessions.remove(old)
            session = null
        }
        geckoView?.releaseSession()
        geckoView = null

        proxyClient?.close()
        proxyClient = if (LocalHttpToSocksBridge.isRunning()) LocalHttpToSocksBridge.requestedHosts.attach() else null
        this.callback = callback
        this.lastConfig = config.resolvedDisplaySettings()
        layoutInjectedUrl = null

        val echInfo = if (config.dnsMode != "SYSTEM") {
            applyDnsConfig(config.dnsConfig)
            val ech = config.dnsConfig.echEffective
            if (ech) "ECH_ENABLED" else "ECH_DISABLED"
        } else {
            "SYSTEM_DNS"
        }
        AppLogger.i(TAG, "createView: engine=GeckoView, engineType=${engineType}, dnsMode=${config.dnsMode}, ech=$echInfo")
        browserPolicy = config.geckoBrowserPolicy
        ensureRuntimeForConfig(context)

        val runtime = getRuntime(context)

        if (config.clearBrowsingDataOnLaunch) {
            clearStoredDataHoldingNavigation()
        }

        if (config.enableCorsBypass || config.enablePrivateNetworkBridge || config.enableNotificationPolyfill || config.usesClipboardCompat) {
            if (bridgeScope == null) bridgeScope = kotlinx.coroutines.MainScope()
            val bridge = com.webtoapp.core.webview.NativeBridge(
                context = context.applicationContext,
                scope = bridgeScope!!,
                webViewProvider = { null },
                capabilities = config.nativeBridgeCapabilities.copy(
                    notification = config.enableNotificationPolyfill,
                    clipboard = config.usesClipboardCompat
                ),
                corsBypass = config.enableCorsBypass,
                networkScope = config.privateNetworkScope.name,
                downloadLocationMode = config.downloadLocationMode,
                customDownloadDirUri = config.customDownloadDirUri,
                appOriginUrl = appOriginUrl,
                callerPageUrlProvider = { currentUrl }
            )
            nativeBridge = bridge
            ensureNativeBridgeExtension(runtime)
        } else {
            nativeBridge = null
        }

        val browser = projectIdentity ?: config.runtimeBrowserIdentity()
        identityScript = if (config.javaScriptEnabled) browser.pageScript(config, identityDevice) else ""
        val geckoUaMode = if (browser.desktop) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
            else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        this.lastGeckoUaMode = geckoUaMode

        val geckoViewportMode = when (config.activeViewport) {
            ViewportMode.DESKTOP -> GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
            ViewportMode.CUSTOM, ViewportMode.FIT_SCREEN -> GeckoSessionSettings.VIEWPORT_MODE_MOBILE
            ViewportMode.DEFAULT -> if (browser.desktop && config.pageScale == 10000) {
                GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
            } else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
        }
        this.lastGeckoViewportMode = geckoViewportMode
        this.lastAllowJavascript = config.javaScriptEnabled

        val sessionSettings = GeckoSessionSettings.Builder()
            .usePrivateMode(false)
            .useTrackingProtection(false)
            .userAgentMode(geckoUaMode)
            .viewportMode(geckoViewportMode)
            .allowJavascript(config.javaScriptEnabled)
            .build()

        val newSession = GeckoSession(sessionSettings)
        lastUserAgentOverride = browser.identity.userAgent
        lastUserAgentOverride?.let { newSession.settings.userAgentOverride = it }
        setupDelegates(newSession, callback, context, config)

        newSession.open(runtime)
        liveSessions.add(newSession)
        session = newSession
        if (config.enableShareBridge) {
            GeckoShareExtension.ensure(runtime, context)
            GeckoShareExtension.attach(newSession)
        }
        prepareSessionNavigation(runtime, newSession)

        val view = GeckoView(context)
        view.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        view.setSession(newSession)
        displayDetached = false
        geckoView = view

        return view
    }

    fun setMediaSessionDelegate(delegate: GeckoMediaSession.Delegate?) {
        mediaSessionDelegate = delegate
        session?.mediaSessionDelegate = delegate
    }

    private fun setupDelegates(
        session: GeckoSession,
        callback: BrowserEngineCallback,
        viewContext: Context,
        config: WebViewConfig
    ) {
        val activity = viewContext.findActivity() as? androidx.activity.ComponentActivity
        val scope = loginScope
        logins = if (config.geckoLoginsEnabled && scope != null && activity != null) {
            GeckoLogins(activity, scope, session) {
                this.session === session && !displayDetached && geckoView?.isShown == true
            }
        } else null
        setupContentDelegate(session, callback)
        setupNavigationDelegate(session, callback)
        setupProgressDelegate(session, callback)
        setupPermissionDelegate(session)
        setupPromptDelegate(session, callback, viewContext, config)
        mediaSessionDelegate?.let { session.mediaSessionDelegate = it }
    }

    private fun setupContentDelegate(session: GeckoSession, callback: BrowserEngineCallback) {
        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                currentTitle = title
                callback.onTitleChanged(title)
            }

            override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
                if (fullScreen && lastConfig?.fullscreenEnabled == false) {
                    session.exitFullScreen()
                    return
                }
                if (fullScreen) {
                    callback.onShowCustomView(geckoView, null)
                } else {
                    callback.onHideCustomView()
                }
            }

            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                if (lastConfig?.downloadEnabled == false) {
                    response.body?.close()
                    return
                }
                val metadata = com.webtoapp.core.engine.download.GeckoDownloadResponse.metadata(response.headers)
                val ua = lastUserAgentOverride.orEmpty()
                val body = response.body
                if (body != null && com.webtoapp.core.engine.download.GeckoDownloadResponse.isStreamed(response.uri)) {
                    callback.onExternalDownloadResponse(
                        response.uri,
                        ua,
                        metadata.contentDisposition,
                        metadata.mimeType,
                        metadata.contentLength,
                        body
                    )
                    return
                }
                callback.onDownloadStart(
                    response.uri,
                    ua,
                    metadata.contentDisposition,
                    metadata.mimeType,
                    metadata.contentLength
                )
            }

            override fun onCrash(session: GeckoSession) {
                AppLogger.e(TAG, "GeckoView session crashed, attempting recovery...")
                callback.onError(-1, "Engine crash — recovering...")
                attemptCrashRecovery()
            }
        }
    }

    private fun setupPromptDelegate(
        session: GeckoSession,
        callback: BrowserEngineCallback,
        viewContext: Context,
        config: WebViewConfig
    ) {
        val loginPrompts = logins
        session.promptDelegate = object : GeckoSession.PromptDelegate {
            override fun onLoginSave(
                session: GeckoSession,
                request: GeckoSession.PromptDelegate.AutocompleteRequest<org.mozilla.geckoview.Autocomplete.LoginSaveOption>
            ) = loginPrompts?.save(request)

            override fun onLoginSelect(
                session: GeckoSession,
                request: GeckoSession.PromptDelegate.AutocompleteRequest<org.mozilla.geckoview.Autocomplete.LoginSelectOption>
            ) = loginPrompts?.select(request)

            override fun onSharePrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.SharePrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
                if (!config.enableShareBridge) {
                    return GeckoResult.fromValue(prompt.dismiss())
                }
                com.webtoapp.core.webview.ShareBridge(viewContext.applicationContext)
                    .shareText(null, prompt.text, prompt.uri)
                return GeckoResult.fromValue(
                    prompt.confirm(GeckoSession.PromptDelegate.SharePrompt.Result.SUCCESS)
                )
            }

            override fun onAlertPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.AlertPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
                val activity = viewContext.findActivity()
                if (activity == null || activity.isFinishing || activity.isDestroyed) {
                    return GeckoResult.fromValue(prompt.dismiss())
                }
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                activity.runOnUiThread {
                    try {
                        android.app.AlertDialog.Builder(activity)
                            .setTitle(prompt.title)
                            .setMessage(prompt.message)
                            .setPositiveButton(com.webtoapp.core.i18n.Strings.confirm) { dialog, _ ->
                                dialog.dismiss()
                                result.complete(prompt.dismiss())
                            }
                            .setOnCancelListener { result.complete(prompt.dismiss()) }
                            .show()
                    } catch (e: Exception) {
                        AppLogger.w(TAG, "onAlertPrompt dialog failed: ${e.message}")
                        result.complete(prompt.dismiss())
                    }
                }
                return result
            }

            override fun onButtonPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.ButtonPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
                val activity = viewContext.findActivity()
                if (activity == null || activity.isFinishing || activity.isDestroyed) {
                    return GeckoResult.fromValue(
                        prompt.confirm(GeckoSession.PromptDelegate.ButtonPrompt.Type.NEGATIVE)
                    )
                }
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                activity.runOnUiThread {
                    try {
                        android.app.AlertDialog.Builder(activity)
                            .setTitle(prompt.title)
                            .setMessage(prompt.message)
                            .setPositiveButton(com.webtoapp.core.i18n.Strings.confirm) { dialog, _ ->
                                dialog.dismiss()
                                result.complete(prompt.confirm(GeckoSession.PromptDelegate.ButtonPrompt.Type.POSITIVE))
                            }
                            .setNegativeButton(com.webtoapp.core.i18n.Strings.btnCancel) { dialog, _ ->
                                dialog.dismiss()
                                result.complete(prompt.confirm(GeckoSession.PromptDelegate.ButtonPrompt.Type.NEGATIVE))
                            }
                            .setOnCancelListener {
                                result.complete(prompt.confirm(GeckoSession.PromptDelegate.ButtonPrompt.Type.NEGATIVE))
                            }
                            .show()
                    } catch (e: Exception) {
                        AppLogger.w(TAG, "onButtonPrompt dialog failed: ${e.message}")
                        result.complete(prompt.confirm(GeckoSession.PromptDelegate.ButtonPrompt.Type.NEGATIVE))
                    }
                }
                return result
            }

            override fun onTextPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.TextPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
                if (com.webtoapp.core.webview.PageKeyEvents.claimGeckoPrompt(
                        prompt.message,
                        prompt.defaultValue
                    )
                ) {
                    return GeckoResult.fromValue(prompt.dismiss())
                }
                if (com.webtoapp.core.plugin.GeckoPluginHost.handlePrompt(
                        prompt.message,
                        prompt.defaultValue,
                        pluginConfig,
                        pluginSession
                    )
                ) {
                    return GeckoResult.fromValue(prompt.confirm(""))
                }
                val activity = viewContext.findActivity()
                if (activity == null || activity.isFinishing || activity.isDestroyed) {
                    return GeckoResult.fromValue(prompt.dismiss())
                }
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                activity.runOnUiThread {
                    try {
                        val input = android.widget.EditText(activity).apply {
                            setText(prompt.defaultValue ?: "")
                            setSelection(text.length)
                            isSingleLine = true
                        }
                        val container = android.widget.FrameLayout(activity).apply {
                            setPadding(64, 24, 64, 0)
                            addView(input)
                        }
                        android.app.AlertDialog.Builder(activity)
                            .setTitle(prompt.title)
                            .setMessage(prompt.message)
                            .setView(container)
                            .setPositiveButton(com.webtoapp.core.i18n.Strings.confirm) { dialog, _ ->
                                dialog.dismiss()
                                result.complete(prompt.confirm(input.text.toString()))
                            }
                            .setNegativeButton(com.webtoapp.core.i18n.Strings.btnCancel) { dialog, _ ->
                                dialog.dismiss()
                                result.complete(prompt.dismiss())
                            }
                            .setOnCancelListener { result.complete(prompt.dismiss()) }
                            .show()
                    } catch (e: Exception) {
                        AppLogger.w(TAG, "onTextPrompt dialog failed: ${e.message}")
                        result.complete(prompt.dismiss())
                    }
                }
                return result
            }

            override fun onAuthPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.AuthPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
                val activity = viewContext.findActivity()
                if (activity == null || activity.isFinishing || activity.isDestroyed) {
                    return GeckoResult.fromValue(prompt.dismiss())
                }
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                val options = prompt.authOptions
                val onlyPassword = (options.flags and
                    GeckoSession.PromptDelegate.AuthPrompt.AuthOptions.Flags.ONLY_PASSWORD) != 0
                activity.runOnUiThread {
                    try {
                        val dialogView = android.widget.LinearLayout(activity).apply {
                            orientation = android.widget.LinearLayout.VERTICAL
                            setPadding(64, 32, 64, 0)

                            if (!onlyPassword) {
                                addView(android.widget.EditText(activity).apply {
                                    tag = "auth_username"
                                    hint = com.webtoapp.core.i18n.Strings.httpAuthUsername
                                    inputType = android.text.InputType.TYPE_CLASS_TEXT
                                    isSingleLine = true
                                    setText(options.username ?: "")
                                })
                                addView(android.view.View(activity).apply {
                                    layoutParams = android.widget.LinearLayout.LayoutParams(
                                        android.widget.LinearLayout.LayoutParams.MATCH_PARENT, 24
                                    )
                                })
                            }

                            addHttpAuthPasswordField(options.password.orEmpty())
                        }

                        val hostDisplay = runCatching {
                            android.net.Uri.parse(options.uri ?: "").host
                        }.getOrNull() ?: options.uri ?: "server"

                        android.app.AlertDialog.Builder(activity)
                            .setTitle(com.webtoapp.core.i18n.Strings.httpAuthTitle)
                            .setMessage(com.webtoapp.core.i18n.Strings.httpAuthMessage.format(hostDisplay))
                            .setView(dialogView)
                            .setPositiveButton(com.webtoapp.core.i18n.Strings.httpAuthLogin) { dialog, _ ->
                                val username = dialogView.findViewWithTag<android.widget.EditText>("auth_username")
                                    ?.text?.toString() ?: ""
                                val password = dialogView.findViewWithTag<android.widget.EditText>("auth_password")
                                    ?.text?.toString() ?: ""
                                dialog.dismiss()
                                result.complete(
                                    if (onlyPassword) prompt.confirm(password)
                                    else prompt.confirm(username, password)
                                )
                            }
                            .setNegativeButton(com.webtoapp.core.i18n.Strings.btnCancel) { dialog, _ ->
                                dialog.dismiss()
                                result.complete(prompt.dismiss())
                            }
                            .setOnCancelListener { result.complete(prompt.dismiss()) }
                            .show()
                    } catch (e: Exception) {
                        AppLogger.w(TAG, "onAuthPrompt dialog failed: ${e.message}")
                        result.complete(prompt.dismiss())
                    }
                }
                return result
            }

            override fun onRequestCertificate(
                session: GeckoSession,
                request: GeckoSession.PromptDelegate.CertificateRequest
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
                if (!config.clientCertificateAuthEnabled) {
                    return GeckoResult.fromValue(request.confirm(null))
                }

                val activity = viewContext.findActivity()
                if (activity == null || activity.isFinishing || activity.isDestroyed) {
                    AppLogger.w(TAG, "Client certificate request ignored: no active Activity")
                    return GeckoResult.fromValue(request.confirm(null))
                }

                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                activity.runOnUiThread {
                    KeyChain.choosePrivateKeyAlias(
                        activity,
                        { alias ->
                            result.complete(request.confirm(alias))
                            if (alias == null) {
                                AppLogger.i(TAG, "Client certificate selection cancelled for ${request.host}")
                            } else {
                                AppLogger.i(TAG, "Client certificate selected for ${request.host}")
                            }
                        },
                        null,
                        request.issuers,
                        request.host,
                        -1,
                        null
                    )
                }
                return result
            }

            override fun onFilePrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.FilePrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                var completed = false
                fun finish(response: GeckoSession.PromptDelegate.PromptResponse) {
                    if (!completed) {
                        completed = true
                        result.complete(response)
                    }
                }

                val valueCallback = android.webkit.ValueCallback<Array<android.net.Uri>> { uris ->
                    when {
                        uris.isNullOrEmpty() -> finish(prompt.dismiss())
                        else -> deliverPickedFiles(prompt, uris) { finish(it) }
                    }
                }

                val params = GeckoFileChooserParams(
                    acceptTypes = prompt.mimeTypes,
                    multiple = prompt.type == GeckoSession.PromptDelegate.FilePrompt.Type.MULTIPLE,
                    captureEnabled = prompt.capture != GeckoSession.PromptDelegate.FilePrompt.Capture.NONE
                )

                val handled = callback.onShowFileChooser(valueCallback, params)
                if (!handled) {
                    finish(prompt.dismiss())
                }
                return result
            }

            override fun onChoicePrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.ChoicePrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
                val activity = viewContext.findActivity()
                if (activity == null || activity.isFinishing || activity.isDestroyed) {
                    return GeckoResult.fromValue(prompt.dismiss())
                }
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                activity.runOnUiThread {
                    try {
                        val rows = GeckoPromptSupport.flattenChoices(
                            prompt.choices.map { it.toPromptChoice() }
                        )
                        if (prompt.type == GeckoSession.PromptDelegate.ChoicePrompt.Type.MULTIPLE) {
                            showMultiChoiceDialog(activity, prompt, rows, result)
                        } else {
                            showSingleChoiceDialog(activity, prompt, rows, result)
                        }
                    } catch (e: Exception) {
                        AppLogger.w(TAG, "onChoicePrompt dialog failed: ${e.message}")
                        result.complete(prompt.dismiss())
                    }
                }
                return result
            }

            override fun onColorPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.ColorPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
                val activity = viewContext.findActivity()
                if (activity == null || activity.isFinishing || activity.isDestroyed) {
                    return GeckoResult.fromValue(prompt.dismiss())
                }
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                activity.runOnUiThread {
                    try {
                        showColorPromptDialog(activity, prompt, result)
                    } catch (e: Exception) {
                        AppLogger.w(TAG, "onColorPrompt dialog failed: ${e.message}")
                        result.complete(prompt.dismiss())
                    }
                }
                return result
            }

            override fun onDateTimePrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.DateTimePrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
                val activity = viewContext.findActivity()
                if (activity == null || activity.isFinishing || activity.isDestroyed) {
                    return GeckoResult.fromValue(prompt.dismiss())
                }
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                activity.runOnUiThread {
                    try {
                        showDateTimePromptDialog(activity, prompt, result)
                    } catch (e: Exception) {
                        AppLogger.w(TAG, "onDateTimePrompt dialog failed: ${e.message}")
                        result.complete(prompt.dismiss())
                    }
                }
                return result
            }

            override fun onBeforeUnloadPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.BeforeUnloadPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
                val activity = viewContext.findActivity()
                if (activity == null || activity.isFinishing || activity.isDestroyed) {
                    return GeckoResult.fromValue(prompt.dismiss())
                }
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                activity.runOnUiThread {
                    try {
                        android.app.AlertDialog.Builder(activity)
                            .setTitle(com.webtoapp.core.i18n.Strings.geckoPromptLeaveTitle)
                            .setMessage(
                                prompt.title?.takeIf { it.isNotBlank() }
                                    ?: com.webtoapp.core.i18n.Strings.geckoPromptLeaveMessage
                            )
                            .setPositiveButton(com.webtoapp.core.i18n.Strings.geckoPromptBtnLeave) { dialog, _ ->
                                dialog.dismiss()
                                result.complete(prompt.confirm(AllowOrDeny.ALLOW))
                            }
                            .setNegativeButton(com.webtoapp.core.i18n.Strings.btnCancel) { dialog, _ ->
                                dialog.dismiss()
                                result.complete(prompt.confirm(AllowOrDeny.DENY))
                            }
                            .setOnCancelListener {
                                result.complete(prompt.confirm(AllowOrDeny.DENY))
                            }
                            .show()
                    } catch (e: Exception) {
                        AppLogger.w(TAG, "onBeforeUnloadPrompt dialog failed: ${e.message}")
                        result.complete(prompt.dismiss())
                    }
                }
                return result
            }

            override fun onRepostConfirmPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.RepostConfirmPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
                val activity = viewContext.findActivity()
                if (activity == null || activity.isFinishing || activity.isDestroyed) {
                    return GeckoResult.fromValue(prompt.dismiss())
                }
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                activity.runOnUiThread {
                    try {
                        android.app.AlertDialog.Builder(activity)
                            .setTitle(com.webtoapp.core.i18n.Strings.geckoPromptRepostTitle)
                            .setMessage(com.webtoapp.core.i18n.Strings.geckoPromptRepostMessage)
                            .setPositiveButton(com.webtoapp.core.i18n.Strings.confirm) { dialog, _ ->
                                dialog.dismiss()
                                result.complete(prompt.confirm(AllowOrDeny.ALLOW))
                            }
                            .setNegativeButton(com.webtoapp.core.i18n.Strings.btnCancel) { dialog, _ ->
                                dialog.dismiss()
                                result.complete(prompt.confirm(AllowOrDeny.DENY))
                            }
                            .setOnCancelListener {
                                result.complete(prompt.confirm(AllowOrDeny.DENY))
                            }
                            .show()
                    } catch (e: Exception) {
                        AppLogger.w(TAG, "onRepostConfirmPrompt dialog failed: ${e.message}")
                        result.complete(prompt.dismiss())
                    }
                }
                return result
            }
        }
    }

    private fun showSingleChoiceDialog(
        activity: Activity,
        prompt: GeckoSession.PromptDelegate.ChoicePrompt,
        rows: List<GeckoPromptSupport.ChoiceRow>,
        result: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>
    ) {
        var settled = false
        fun finish(response: GeckoSession.PromptDelegate.PromptResponse) {
            if (!settled) {
                settled = true
                result.complete(response)
            }
        }
        android.app.AlertDialog.Builder(activity)
            .setTitle(choiceDialogTitle(prompt))
            .setAdapter(GeckoChoiceAdapter(activity, rows, multi = false)) { dialog, which ->
                dialog.dismiss()
                val row = rows.getOrNull(which)
                val source = row?.choice?.source
                if (row != null && row.enabled && source is GeckoSession.PromptDelegate.ChoicePrompt.Choice) {
                    finish(prompt.confirm(source))
                } else {
                    finish(prompt.dismiss())
                }
            }
            .setOnCancelListener { finish(prompt.dismiss()) }
            .show()
    }

    private fun showMultiChoiceDialog(
        activity: Activity,
        prompt: GeckoSession.PromptDelegate.ChoicePrompt,
        rows: List<GeckoPromptSupport.ChoiceRow>,
        result: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>
    ) {
        var settled = false
        fun finish(response: GeckoSession.PromptDelegate.PromptResponse) {
            if (!settled) {
                settled = true
                result.complete(response)
            }
        }
        val listView = android.widget.ListView(activity).apply {
            choiceMode = android.widget.ListView.CHOICE_MODE_MULTIPLE
            adapter = GeckoChoiceAdapter(activity, rows, multi = true)
        }
        rows.forEachIndexed { i, row ->
            if (row.checked && row.enabled) listView.setItemChecked(i, true)
        }
        android.app.AlertDialog.Builder(activity)
            .setTitle(choiceDialogTitle(prompt))
            .setView(listView)
            .setPositiveButton(com.webtoapp.core.i18n.Strings.confirm) { dialog, _ ->
                val picked = rows.mapIndexedNotNull { i, row ->
                    val source = row.choice?.source
                    if (row.enabled && listView.isItemChecked(i) &&
                        source is GeckoSession.PromptDelegate.ChoicePrompt.Choice
                    ) source else null
                }
                dialog.dismiss()
                finish(prompt.confirm(picked.toTypedArray()))
            }
            .setNegativeButton(com.webtoapp.core.i18n.Strings.btnCancel) { dialog, _ ->
                dialog.dismiss()
                finish(prompt.dismiss())
            }
            .setOnCancelListener { finish(prompt.dismiss()) }
            .show()
    }

    private fun choiceDialogTitle(prompt: GeckoSession.PromptDelegate.ChoicePrompt): CharSequence? =
        prompt.title?.takeIf { it.isNotBlank() }
            ?: prompt.message?.takeIf { it.isNotBlank() }

    private fun showColorPromptDialog(
        activity: Activity,
        prompt: GeckoSession.PromptDelegate.ColorPrompt,
        result: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>
    ) {
        var settled = false
        fun finish(response: GeckoSession.PromptDelegate.PromptResponse) {
            if (!settled) {
                settled = true
                result.complete(response)
            }
        }
        val density = activity.resources.displayMetrics.density
        val input = android.widget.EditText(activity).apply {
            hint = "#RRGGBB"
            isSingleLine = true
            setText(GeckoPromptSupport.normalizeHexColor(prompt.defaultValue) ?: "#000000")
            setSelection(text.length)
        }
        val container = android.widget.LinearLayout(activity).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding((24 * density).toInt(), (16 * density).toInt(), (24 * density).toInt(), 0)
        }
        val swatches = (prompt.predefinedValues ?: emptyArray())
            .mapNotNull { GeckoPromptSupport.normalizeHexColor(it) }
            .distinct()
        if (swatches.isNotEmpty()) {
            val row = android.widget.LinearLayout(activity).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL
            }
            val size = (36 * density).toInt()
            val margin = (6 * density).toInt()
            swatches.take(8).forEach { hex ->
                row.addView(android.view.View(activity).apply {
                    layoutParams = android.widget.LinearLayout.LayoutParams(size, size).apply {
                        setMargins(margin, 0, margin, (12 * density).toInt())
                    }
                    setBackgroundColor(android.graphics.Color.parseColor(hex))
                    setOnClickListener { input.setText(hex) }
                })
            }
            container.addView(row)
        }
        container.addView(input)
        val dialog = android.app.AlertDialog.Builder(activity)
            .setTitle(
                prompt.title?.takeIf { it.isNotBlank() }
                    ?: com.webtoapp.core.i18n.Strings.geckoPromptPickColor
            )
            .setView(container)
            .setPositiveButton(com.webtoapp.core.i18n.Strings.confirm, null)
            .setNegativeButton(com.webtoapp.core.i18n.Strings.btnCancel) { d, _ ->
                d.dismiss()
                finish(prompt.dismiss())
            }
            .setOnCancelListener { finish(prompt.dismiss()) }
            .show()
        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val hex = GeckoPromptSupport.normalizeHexColor(input.text.toString())
            if (hex == null) {
                input.error = com.webtoapp.core.i18n.Strings.geckoPromptInvalidColor
            } else {
                dialog.dismiss()
                finish(prompt.confirm(hex))
            }
        }
    }

    private fun showDateTimePromptDialog(
        activity: Activity,
        prompt: GeckoSession.PromptDelegate.DateTimePrompt,
        result: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>
    ) {
        var settled = false
        fun finish(response: GeckoSession.PromptDelegate.PromptResponse) {
            if (!settled) {
                settled = true
                result.complete(response)
            }
        }
        val now = java.util.Calendar.getInstance()
        val nowY = now.get(java.util.Calendar.YEAR)
        val nowM = now.get(java.util.Calendar.MONTH) + 1
        val nowD = now.get(java.util.Calendar.DAY_OF_MONTH)

        fun newDatePicker(
            initial: GeckoPromptSupport.DateTimeParts,
            onPicked: (y: Int, m: Int, d: Int) -> Unit
        ): android.app.DatePickerDialog {
            val dialog = android.app.DatePickerDialog(
                activity,
                { _, y, m, d -> onPicked(y, m + 1, d) },
                initial.y, initial.mo - 1, initial.d
            )
            GeckoPromptSupport.parseDateValue(prompt.minValue)?.let { (y, m, d) ->
                dialog.datePicker.minDate = java.util.Calendar.getInstance().apply {
                    set(y, m - 1, d, 0, 0, 0)
                    set(java.util.Calendar.MILLISECOND, 0)
                }.timeInMillis
            }
            GeckoPromptSupport.parseDateValue(prompt.maxValue)?.let { (y, m, d) ->
                dialog.datePicker.maxDate = java.util.Calendar.getInstance().apply {
                    set(y, m - 1, d, 23, 59, 59)
                    set(java.util.Calendar.MILLISECOND, 999)
                }.timeInMillis
            }
            return dialog
        }

        when (prompt.type) {
            GeckoSession.PromptDelegate.DateTimePrompt.Type.DATE -> {
                val def = GeckoPromptSupport.parseDateValue(prompt.defaultValue)
                    ?: Triple(nowY, nowM, nowD)
                val clamped = GeckoPromptSupport.clampDate(
                    def.first, def.second, def.third, prompt.minValue, prompt.maxValue
                )
                newDatePicker(
                    GeckoPromptSupport.DateTimeParts(clamped.first, clamped.second, clamped.third, 0, 0)
                ) { y, m, d ->
                    val c = GeckoPromptSupport.clampDate(y, m, d, prompt.minValue, prompt.maxValue)
                    finish(prompt.confirm(GeckoPromptSupport.formatDate(c.first, c.second, c.third)))
                }.apply {
                    setOnCancelListener { finish(prompt.dismiss()) }
                }.show()
            }
            GeckoSession.PromptDelegate.DateTimePrompt.Type.TIME -> {
                val def = GeckoPromptSupport.parseTimeValue(prompt.defaultValue)
                    ?: Pair(now.get(java.util.Calendar.HOUR_OF_DAY), now.get(java.util.Calendar.MINUTE))
                val clamped = GeckoPromptSupport.clampTime(
                    def.first, def.second, prompt.minValue, prompt.maxValue
                )
                android.app.TimePickerDialog(activity, { _, h, m ->
                    val c = GeckoPromptSupport.clampTime(h, m, prompt.minValue, prompt.maxValue)
                    finish(prompt.confirm(GeckoPromptSupport.formatTime(c.first, c.second)))
                }, clamped.first, clamped.second, true).apply {
                    setOnCancelListener { finish(prompt.dismiss()) }
                }.show()
            }
            GeckoSession.PromptDelegate.DateTimePrompt.Type.DATETIME_LOCAL -> {
                val def = GeckoPromptSupport.parseDateTimeLocal(prompt.defaultValue)
                    ?: GeckoPromptSupport.DateTimeParts(
                        nowY, nowM, nowD,
                        now.get(java.util.Calendar.HOUR_OF_DAY), now.get(java.util.Calendar.MINUTE)
                    )
                newDatePicker(def) { y, m, d ->
                    android.app.TimePickerDialog(activity, { _, h, mi ->
                        finish(prompt.confirm(
                            GeckoPromptSupport.formatDateTimeLocal(y, m, d, h, mi)
                        ))
                    }, def.h, def.mi, true).apply {
                        setOnCancelListener { finish(prompt.dismiss()) }
                    }.show()
                }.apply {
                    setOnCancelListener { finish(prompt.dismiss()) }
                }.show()
            }
            GeckoSession.PromptDelegate.DateTimePrompt.Type.MONTH -> {
                val def = GeckoPromptSupport.parseMonthValue(prompt.defaultValue) ?: Pair(nowY, nowM)
                val yearPicker = android.widget.NumberPicker(activity).apply {
                    minValue = 1900
                    maxValue = 2100
                    value = def.first.coerceIn(1900, 2100)
                    wrapSelectorWheel = false
                }
                val monthPicker = android.widget.NumberPicker(activity).apply {
                    minValue = 1
                    maxValue = 12
                    displayedValues = java.text.DateFormatSymbols
                        .getInstance(com.webtoapp.core.i18n.Strings.lang.locale)
                        .months.take(12).toTypedArray()
                    value = def.second.coerceIn(1, 12)
                }
                val layout = android.widget.LinearLayout(activity).apply {
                    orientation = android.widget.LinearLayout.HORIZONTAL
                    addView(yearPicker, android.widget.LinearLayout.LayoutParams(
                        0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    addView(monthPicker, android.widget.LinearLayout.LayoutParams(
                        0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                }
                android.app.AlertDialog.Builder(activity)
                    .setTitle(
                        prompt.title?.takeIf { it.isNotBlank() }
                            ?: com.webtoapp.core.i18n.Strings.geckoPromptPickValue
                    )
                    .setView(layout)
                    .setPositiveButton(com.webtoapp.core.i18n.Strings.confirm) { dialog, _ ->
                        dialog.dismiss()
                        finish(prompt.confirm(
                            GeckoPromptSupport.formatMonth(yearPicker.value, monthPicker.value)
                        ))
                    }
                    .setNegativeButton(com.webtoapp.core.i18n.Strings.btnCancel) { dialog, _ ->
                        dialog.dismiss()
                        finish(prompt.dismiss())
                    }
                    .setOnCancelListener { finish(prompt.dismiss()) }
                    .show()
            }
            GeckoSession.PromptDelegate.DateTimePrompt.Type.WEEK -> {
                val def = GeckoPromptSupport.parseWeekValue(prompt.defaultValue) ?: Pair(
                    nowY, now.get(java.util.Calendar.WEEK_OF_YEAR)
                )
                val yearPicker = android.widget.NumberPicker(activity).apply {
                    minValue = 1900
                    maxValue = 2100
                    value = def.first.coerceIn(1900, 2100)
                    wrapSelectorWheel = false
                }
                val weekPicker = android.widget.NumberPicker(activity).apply {
                    minValue = 1
                    maxValue = 53
                    displayedValues = Array(53) { "W%02d".format(it + 1) }
                    value = def.second.coerceIn(1, 53)
                }
                val layout = android.widget.LinearLayout(activity).apply {
                    orientation = android.widget.LinearLayout.HORIZONTAL
                    addView(yearPicker, android.widget.LinearLayout.LayoutParams(
                        0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    addView(weekPicker, android.widget.LinearLayout.LayoutParams(
                        0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                }
                android.app.AlertDialog.Builder(activity)
                    .setTitle(
                        prompt.title?.takeIf { it.isNotBlank() }
                            ?: com.webtoapp.core.i18n.Strings.geckoPromptPickValue
                    )
                    .setView(layout)
                    .setPositiveButton(com.webtoapp.core.i18n.Strings.confirm) { dialog, _ ->
                        dialog.dismiss()
                        finish(prompt.confirm(
                            GeckoPromptSupport.formatWeek(yearPicker.value, weekPicker.value)
                        ))
                    }
                    .setNegativeButton(com.webtoapp.core.i18n.Strings.btnCancel) { dialog, _ ->
                        dialog.dismiss()
                        finish(prompt.dismiss())
                    }
                    .setOnCancelListener { finish(prompt.dismiss()) }
                    .show()
            }
            else -> finish(prompt.dismiss())
        }
    }

    private fun deliverPickedFiles(
        prompt: GeckoSession.PromptDelegate.FilePrompt,
        uris: Array<android.net.Uri>,
        finish: (GeckoSession.PromptDelegate.PromptResponse) -> Unit
    ) {
        val scope = filePromptScope ?: kotlinx.coroutines.MainScope().also { filePromptScope = it }
        scope.launch {
            val prepared = runCatching {
                withContext(Dispatchers.IO) {
                    GeckoUploadMaterializer.prepare(
                        uris,
                        java.io.File(context.cacheDir, UPLOAD_CACHE_DIR),
                        context.contentResolver
                    )
                }
            }.onFailure { AppLogger.w(TAG, "File upload materialization failed: ${it.message}") }
                .getOrDefault(uris)
            try {
                if (prompt.type == GeckoSession.PromptDelegate.FilePrompt.Type.MULTIPLE) {
                    finish(prompt.confirm(context, prepared))
                } else {
                    finish(prompt.confirm(context, prepared[0]))
                }
            } catch (e: Exception) {
                AppLogger.w(TAG, "FilePrompt confirm failed: ${e.message}")
                try {
                    finish(prompt.dismiss())
                } catch (_: Exception) { }
            }
        }
    }

    private fun Context.findActivity(): Activity? {
        var current: Context = this
        while (current is ContextWrapper) {
            if (current is Activity) return current
            val base = current.baseContext
            if (base === current) break
            current = base
        }
        return current as? Activity
    }

    private fun handleMainFrameHttpStatus(session: GeckoSession, report: GeckoHttpStatusReport) {
        onMain { applyMainFrameHttpErrorPage(session, report) }
    }

    private fun applyMainFrameHttpErrorPage(session: GeckoSession, report: GeckoHttpStatusReport) {
        if (this.session !== session) return
        if (HttpErrorPolicy.shouldPreserveDocument(report.statusCode, report.method, report.url, report.headers)) return
        val reason = HttpErrorPolicy.reasonPhrase(report.statusLine)
        AppLogger.w(
            TAG,
            "Main-frame HTTP error: url=${report.url} code=${report.statusCode} reason=${reason ?: "HTTP Error"}"
        )
        val errorPageConfig = lastConfig?.errorPageConfig
        if (errorPageConfig != null && !HttpErrorPolicy.errorUiEnabled(errorPageConfig, report.statusCode)) {
            AppLogger.d(TAG, "HTTP error UI suppressed by config: code=${report.statusCode}")
            return
        }
        if (HttpErrorPolicy.keepsServerResponse(report.statusCode, report.url, reason, report.headers)) {
            AppLogger.d(TAG, "Keeping Cloudflare HTTP response visible for: ${report.url}")
            return
        }

        val description = HttpErrorPolicy.describe(report.statusCode, reason)
        val errorHtml = errorPageConfig?.let { config ->
            ErrorPageManager(
                config.copy(language = com.webtoapp.core.i18n.Strings.currentLanguage.value.name)
            ).generateHttpErrorPage(report.statusCode, description, report.url, report.method)
        }
        val errorPageUri = errorHtml
            ?.takeIf { it.isNotBlank() }
            ?.let { ErrorPageFile.write(context.cacheDir, it) }
        if (errorPageUri == null) {
            callback?.onError(report.statusCode, description)
            return
        }

        AppLogger.d(TAG, "Custom HTTP error page loaded for: ${report.url}")
        session.loadUri(errorPageUri)
        callback?.onError(report.statusCode, description)
    }

    private fun setupNavigationDelegate(session: GeckoSession, callback: BrowserEngineCallback) {
        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                currentUrl = url
                if (this@GeckoViewEngine.session === session) logins?.navigate(url)
                if (com.webtoapp.core.webview.TlsMitmBridge.isRunning()) {
                    com.webtoapp.core.webview.TlsMitmBridge.allowHost(
                        runCatching { android.net.Uri.parse(url ?: "").host }.getOrNull()
                    )
                }
            }

            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                canGoBackFlag = canGoBack
                callback.onNavigationStateChanged(canGoBackFlag, canGoForwardFlag)
            }

            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                canGoForwardFlag = canGoForward
                callback.onNavigationStateChanged(canGoBackFlag, canGoForwardFlag)
            }

            override fun onLoadError(
                session: GeckoSession,
                uri: String?,
                error: WebRequestError
            ): GeckoResult<String>? {
                val description = describeWebRequestError(error)
                AppLogger.w(TAG, "Main-frame load error: uri=$uri category=${error.category} code=${error.code}")
                if (ErrorPageFile.isOwnPage(uri, context.cacheDir)) {
                    AppLogger.w(TAG, "Error page itself failed to load, aborting: $uri")
                    return GeckoResult.fromValue(null)
                }
                if (error.category == WebRequestError.ERROR_CATEGORY_SECURITY) {
                    if (lastConfig?.errorPageConfig?.showSslErrorUi != false) {
                        val failure = if (error.code == WebRequestError.ERROR_SECURITY_SSL) {
                            TlsFailure.HANDSHAKE
                        } else {
                            TlsFailure.INVALID_CERTIFICATE
                        }
                        callback.onSslError(failure.message())
                    }
                    return GeckoResult.fromValue(null)
                }

                val errorCode = webViewErrorCode(error)
                val errorPageConfig = lastConfig?.errorPageConfig
                if (errorPageConfig != null && !errorPageConfig.showNetworkErrorUi) {
                    AppLogger.d(TAG, "Network error UI suppressed by config: code=${error.code}")
                    return GeckoResult.fromValue(null)
                }

                val errorHtml = errorPageConfig?.let { config ->
                    ErrorPageManager(
                        config.copy(language = com.webtoapp.core.i18n.Strings.currentLanguage.value.name)
                    ).generateErrorPage(errorCode, description, description, uri)
                }
                val errorPageUri = errorHtml
                    ?.takeIf { it.isNotBlank() }
                    ?.let { ErrorPageFile.write(context.cacheDir, it) }
                if (errorPageUri == null) {
                    callback.onError(errorCode, description)
                    return GeckoResult.fromValue(null)
                }

                AppLogger.d(TAG, "Custom error page loaded for: $uri")
                callback.onError(errorCode, description)
                return GeckoResult.fromValue(errorPageUri)
            }

            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest
            ): GeckoResult<AllowOrDeny>? {
                val uri = request.uri
                recordProxyHost(uri)

                if (interceptNavigation(session, uri, callback)) return GeckoResult.fromValue(AllowOrDeny.DENY)
                if (uri.startsWith("tel:") || uri.startsWith("mailto:")) {
                    callback.onExternalLink(uri)
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }

                val cfg = lastConfig
                if (request.target == GeckoSession.NavigationDelegate.TARGET_WINDOW_NEW) {
                    return GeckoResult.fromValue(if (cfg?.popupPolicy == JsOpenWindowsPolicy.BLOCK) AllowOrDeny.DENY else AllowOrDeny.ALLOW)
                }

                if (cfg != null && !cfg.openTappedLinksInBrowser && cfg.openExternalLinks) {
                    val scheme = runCatching { android.net.Uri.parse(uri).scheme?.lowercase() }.getOrNull()
                    if (scheme == "http" || scheme == "https") {
                        val targetHost = runCatching { android.net.Uri.parse(uri).host?.lowercase() }.getOrNull()
                        val currentHost = runCatching { currentUrl?.let { android.net.Uri.parse(it).host?.lowercase() } }.getOrNull()
                        val bothLoopback = targetHost != null && currentHost != null &&
                            isLoopbackHost(targetHost) && isLoopbackHost(currentHost)
                        if (!bothLoopback &&
                            targetHost != null && currentHost != null &&
                            targetHost != currentHost &&
                            !targetHost.endsWith(".$currentHost") &&
                            !currentHost.endsWith(".$targetHost")) {
                            callback.onExternalLink(uri)
                            return GeckoResult.fromValue(AllowOrDeny.DENY)
                        }
                    }
                }

                return GeckoResult.fromValue(AllowOrDeny.ALLOW)
            }

            override fun onNewSession(
                session: GeckoSession,
                uri: String
            ): GeckoResult<GeckoSession>? {
                if (interceptNavigation(session, uri, callback)) return null
                return requestScriptPopup(session, uri, callback)
            }
        }
    }

    private fun interceptNavigation(
        session: GeckoSession,
        uri: String,
        callback: BrowserEngineCallback
    ): Boolean = !callback.permitsNavigation(uri) ||
        ExternalAppNavigation.isPaymentOrIntentLink(uri) && ExternalAppNavigation.dispatch(
            context = context,
            url = uri,
            paymentSchemesEnabled = lastConfig?.enablePaymentSchemes ?: true,
            onLaunch = { callback.onExternalAppLaunch(uri, currentUrl) },
            onFallback = { if (callback.permitsNavigation(it)) session.loadUri(it) }
        )

    private fun requestScriptPopup(
        parent: GeckoSession,
        uri: String,
        callback: BrowserEngineCallback
    ): GeckoResult<GeckoSession>? {
        val cfg = lastConfig ?: return null
        val isWebUrl = uri.startsWith("https://") || uri.startsWith("http://")
        if (cfg.popupBlockerEnabled && isWebUrl &&
            Uri.parse(uri).host != currentUrl?.let { Uri.parse(it).host } &&
            com.webtoapp.core.webview.PopupFilter.matches(uri)
        ) return null
        fun open(): GeckoResult<GeckoSession>? {
            if (isWebUrl && !com.webtoapp.core.webview.OAuthProviderHosts.isOAuthHost(uri)) {
                when (cfg.newWindowBehavior) {
                    NewWindowBehavior.EXTERNAL_BROWSER -> {
                        callback.onExternalLink(uri)
                        return null
                    }
                    NewWindowBehavior.SAME_WINDOW -> {
                        if (callback.permitsNavigation(uri)) parent.loadUri(uri)
                        return null
                    }
                    NewWindowBehavior.BLOCK -> return null
                    NewWindowBehavior.POPUP_WINDOW -> Unit
                }
            }
            return openScriptPopup(uri, callback)
        }
        return when (cfg.popupPolicy) {
            JsOpenWindowsPolicy.BLOCK -> null
            JsOpenWindowsPolicy.ALLOW -> open()
            JsOpenWindowsPolicy.PROMPT -> {
                val pending = GeckoResult<GeckoSession>()
                val origin = currentUrl
                val shown = PopupPermission.request(geckoView?.context?.findActivity(), origin) { allowed ->
                    val result = if (allowed && parent.isOpen && currentUrl == origin) open() else null
                    if (result == null) pending.complete(null)
                    else result.accept({ pending.complete(it) }, { error ->
                        if (error != null) pending.completeExceptionally(error) else pending.complete(null)
                    })
                }
                if (shown) pending else null
            }
        }
    }

    private fun openScriptPopup(uri: String, callback: BrowserEngineCallback): GeckoResult<GeckoSession>? {
        val popupContext = geckoView?.context
        if (popupContext == null || !ScriptPopupHost.canShow(popupContext)) {
            if (uri.isNotBlank() && uri != "about:blank") loadUrl(uri)
            return null
        }
        val settings = GeckoSessionSettings.Builder()
            .usePrivateMode(false)
            .useTrackingProtection(false)
            .userAgentMode(lastGeckoUaMode)
            .viewportMode(lastGeckoViewportMode)
            .allowJavascript(lastAllowJavascript)
            .build()
        val popupSession = GeckoSession(settings)
        if (lastConfig?.enableShareBridge == true) {
            GeckoShareExtension.attach(popupSession)
        }
        lastUserAgentOverride?.let { popupSession.settings.userAgentOverride = it }
        val popupView = GeckoView(popupContext)
        var canGoBack = false
        var closed = false
        var attached = false
        fun closePopup() {
            if (closed) return
            closed = true
            ScriptPopupHost.dismiss(popupView)
            liveSessions.remove(popupSession)
            runCatching { popupView.releaseSession() }
            runCatching { popupSession.close() }
        }
        fun attach() {
            if (attached) return
            try {
                popupView.setSession(popupSession)
                attached = true
                ScriptPopupHost.show(
                    context = popupContext,
                    content = popupView,
                    onBack = {
                        if (!canGoBack) return@show false
                        popupSession.goBack()
                        true
                    },
                    onDismiss = { closePopup() }
                )
            } catch (e: Exception) {
                AppLogger.w(TAG, "Script popup not attached yet: ${e.message}")
            }
        }
        popupSession.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onCloseRequest(session: GeckoSession) {
                closePopup()
            }

            override fun onFirstComposite(session: GeckoSession) {
                attach()
            }
        }
        popupSession.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onCanGoBack(session: GeckoSession, value: Boolean) {
                canGoBack = value
            }

            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest
            ): GeckoResult<AllowOrDeny>? {
                if (interceptNavigation(session, request.uri, callback)) return GeckoResult.fromValue(AllowOrDeny.DENY)
                return null
            }

            override fun onNewSession(
                session: GeckoSession,
                nextUri: String
            ): GeckoResult<GeckoSession>? {
                if (interceptNavigation(session, nextUri, callback)) return null
                return requestScriptPopup(session, nextUri, callback)
            }
        }
        popupSession.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                attach()
            }
        }
        liveSessions.add(popupSession)
        AppLogger.d(TAG, "Script popup session created for $uri")
        val percent = com.webtoapp.core.webview.supportedTextZoom(lastConfig?.textZoomPercent)
            ?: return GeckoResult.fromValue(popupSession)
        val prepared = GeckoResult<GeckoSession>()
        GeckoTextZoomExtension.prepare(getRuntime(context), popupSession, percent) { !closed }
            .accept(
                { applied ->
                    if (applied != true) AppLogger.w(TAG, "Unable to prepare popup text zoom")
                    prepared.complete(popupSession)
                },
                { error ->
                    AppLogger.w(TAG, "Unable to initialize popup text zoom: ${error?.message}")
                    prepared.complete(popupSession)
                }
            )
        return prepared
    }

    private fun isLoopbackHost(host: String): Boolean {
        val h = host.lowercase()
        return h == "127.0.0.1" || h == "localhost" || h == "[::1]" || h == "::1"
    }

    private fun describeWebRequestError(error: WebRequestError): String = when (error.code) {
        WebRequestError.ERROR_UNKNOWN_HOST -> "net::ERR_NAME_NOT_RESOLVED"
        WebRequestError.ERROR_CONNECTION_REFUSED -> "net::ERR_CONNECTION_REFUSED"
        WebRequestError.ERROR_NET_TIMEOUT -> "net::ERR_TIMED_OUT"
        WebRequestError.ERROR_NET_INTERRUPT -> "net::ERR_CONNECTION_ABORTED"
        WebRequestError.ERROR_NET_RESET -> "net::ERR_CONNECTION_RESET"
        WebRequestError.ERROR_OFFLINE -> "net::ERR_INTERNET_DISCONNECTED"
        WebRequestError.ERROR_PORT_BLOCKED -> "net::ERR_UNSAFE_PORT"
        WebRequestError.ERROR_REDIRECT_LOOP -> "net::ERR_TOO_MANY_REDIRECTS"
        WebRequestError.ERROR_UNKNOWN_PROTOCOL -> "net::ERR_UNKNOWN_URL_SCHEME"
        WebRequestError.ERROR_MALFORMED_URI -> "net::ERR_INVALID_URL"
        WebRequestError.ERROR_FILE_NOT_FOUND -> "net::ERR_FILE_NOT_FOUND"
        WebRequestError.ERROR_FILE_ACCESS_DENIED -> "net::ERR_ACCESS_DENIED"
        WebRequestError.ERROR_SECURITY_SSL -> "net::ERR_SSL_PROTOCOL_ERROR"
        WebRequestError.ERROR_SECURITY_BAD_CERT -> "net::ERR_CERT_AUTHORITY_INVALID"
        WebRequestError.ERROR_BAD_HSTS_CERT -> "net::ERR_CERT_AUTHORITY_INVALID"
        WebRequestError.ERROR_PROXY_CONNECTION_REFUSED -> "net::ERR_PROXY_CONNECTION_FAILED"
        WebRequestError.ERROR_UNKNOWN_PROXY_HOST -> "net::ERR_PROXY_NAME_NOT_RESOLVED"
        else -> error.message ?: "net::ERR_FAILED"
    }

    private fun webViewErrorCode(error: WebRequestError): Int = when (error.code) {
        WebRequestError.ERROR_UNKNOWN_HOST,
        WebRequestError.ERROR_OFFLINE -> WebViewClient.ERROR_HOST_LOOKUP
        WebRequestError.ERROR_CONNECTION_REFUSED,
        WebRequestError.ERROR_NET_INTERRUPT,
        WebRequestError.ERROR_NET_RESET -> WebViewClient.ERROR_CONNECT
        WebRequestError.ERROR_NET_TIMEOUT -> WebViewClient.ERROR_TIMEOUT
        WebRequestError.ERROR_REDIRECT_LOOP -> WebViewClient.ERROR_REDIRECT_LOOP
        WebRequestError.ERROR_UNKNOWN_PROTOCOL -> WebViewClient.ERROR_UNSUPPORTED_SCHEME
        WebRequestError.ERROR_FILE_NOT_FOUND -> WebViewClient.ERROR_FILE_NOT_FOUND
        WebRequestError.ERROR_MALFORMED_URI -> WebViewClient.ERROR_BAD_URL
        else -> WebViewClient.ERROR_UNKNOWN
    }

    private fun injectBackgroundMediaScript(url: String?) {
        val cfg = lastConfig ?: return
        if (!cfg.backgroundMediaPlayback || !cfg.javaScriptEnabled) return
        if (url.isNullOrBlank() || url.startsWith("javascript:") || url.startsWith("about:")) return
        if (backgroundMediaInjectedUrl == url) return
        backgroundMediaInjectedUrl = url
        evaluateJavascript(com.webtoapp.core.webview.BackgroundMediaScript.INSTALL, null)
    }

    private fun injectLayoutIfNeeded(url: String?) {
        val cfg = lastConfig ?: return
        if (!cfg.javaScriptEnabled) return
        val script = listOfNotNull(
            com.webtoapp.core.webview.pageZoomDocumentScript(cfg.pageZoomPercent, cfg.pageZoomBasisPoints),
            viewportDocumentScript(cfg)
        ).joinToString("\n")
        if (script.isBlank()) return
        if (url.isNullOrBlank() || url.startsWith("javascript:") || url.startsWith("about:")) return
        if (layoutInjectedUrl == url) return
        layoutInjectedUrl = url
        evaluateJavascript(script, null)
    }

    private fun setupProgressDelegate(session: GeckoSession, callback: BrowserEngineCallback) {
        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                if (!url.startsWith("javascript:")) {
                    if (this@GeckoViewEngine.session === session) logins?.loading(url)
                    layoutInjectedUrl = null
                    backgroundMediaInjectedUrl = null
                    pluginInjectedUrl = null
                }
                callback.onPageStarted(url)
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                if (!success && this@GeckoViewEngine.session === session) logins?.close()
                callback.onPageFinished(currentUrl)
                if (success) {
                    lastConfig?.takeIf { it.javaScriptEnabled }?.controlAccent?.selectionScript()?.let {
                        evaluateJavascript(it, null)
                    }
                    if (this@GeckoViewEngine.session === session) {
                        if (identityScript.isNotBlank()) evaluateJavascript(identityScript, null)
                        if (lastConfig?.readingPolicy(website = false)?.mode?.onReturn == true) {
                            evaluateJavascript(ScrollMemoryScript.INSTALL + "window.__wtaScrollMemory.scheduleRestore();", null)
                        }
                        lastConfig?.offlinePolicy()?.takeIf { it.mode.runtime }?.let { policy ->
                            val settings = org.json.JSONObject()
                                .put("id", offlineOwner)
                                .put("version", com.webtoapp.BuildConfig.VERSION_CODE)
                                .put("days", policy.maxDays)
                                .put("megabytes", policy.megabytes)
                                .put("strategy", policy.strategy.name)
                            evaluateJavascript("($offlineScript)($settings)", null)
                        }
                    }
                    injectBackgroundMediaScript(currentUrl)
                    injectLayoutIfNeeded(currentUrl)
                    injectPagePluginsIfNeeded(currentUrl)
                }
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                callback.onProgressChanged(progress)
            }

            override fun onSecurityChange(
                session: GeckoSession,
                securityInfo: GeckoSession.ProgressDelegate.SecurityInformation
            ) {
                if (this@GeckoViewEngine.session === session) logins?.security(securityInfo)
            }
        }
    }

    private fun setupPermissionDelegate(session: GeckoSession) {
        session.permissionDelegate = object : GeckoSession.PermissionDelegate {
            override fun onContentPermissionRequest(
                session: GeckoSession,
                perm: GeckoSession.PermissionDelegate.ContentPermission
            ): GeckoResult<Int>? {
                val cfg = lastConfig
                if (perm.permission == GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION) {
                    if (cfg == null || !cfg.geolocationEnabled) {
                        return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                    }
                    val policy = cfg.geolocationPolicy.name
                    when (policy) {
                        "DENY_ALL" -> {
                            return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                        }
                        "REMEMBER_PER_HOST" -> {
                            val allowed = com.webtoapp.ui.shell.GeolocationPermissionsSingleton.getAllowedOrigins()
                            if (perm.uri != null && allowed.contains(perm.uri)) {
                                return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
                            }
                        }
                    }
                    return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
                }
                return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
            }

            override fun onMediaPermissionRequest(
                session: GeckoSession,
                uri: String,
                video: Array<GeckoSession.PermissionDelegate.MediaSource>?,
                audio: Array<GeckoSession.PermissionDelegate.MediaSource>?,
                callback: GeckoSession.PermissionDelegate.MediaCallback
            ) {
                val needed = ArrayList<String>(2)
                if (!video.isNullOrEmpty()) needed.add(Manifest.permission.CAMERA)
                if (!audio.isNullOrEmpty()) needed.add(Manifest.permission.RECORD_AUDIO)
                val missing = needed.filter {
                    ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
                }
                fun finish(granted: Boolean) {
                    try {
                        if (granted) callback.grant(video?.firstOrNull(), audio?.firstOrNull())
                        else callback.reject()
                    } catch (e: Exception) {
                        AppLogger.e(TAG, "media permission callback failed", e)
                        if (granted) {
                            try {
                                callback.reject()
                            } catch (rejectError: Exception) {
                                AppLogger.w(TAG, "media reject failed: ${rejectError.message}")
                            }
                        }
                    }
                }
                if (missing.isEmpty()) {
                    finish(true)
                    return
                }
                val host = this@GeckoViewEngine.callback
                if (host == null) {
                    finish(false)
                    return
                }
                host.onAndroidPermissionsRequest(missing.toTypedArray()) { granted ->
                    finish(granted)
                }
            }

            override fun onAndroidPermissionsRequest(
                session: GeckoSession,
                permissions: Array<out String>?,
                callback: GeckoSession.PermissionDelegate.Callback
            ) {
                val perms = permissions?.filter { it.isNotBlank() }?.toTypedArray() ?: emptyArray()
                val host = this@GeckoViewEngine.callback
                if (perms.isEmpty() || host == null) {
                    callback.grant()
                    return
                }
                host.onAndroidPermissionsRequest(perms) { granted ->
                    if (granted) callback.grant() else callback.reject()
                }
            }
        }
    }

    private fun attemptCrashRecovery() {
        val view = geckoView ?: return
        val cb = callback ?: return
        val urlToRestore = currentUrl

        try {

            session?.let { old ->
                logins?.close()
                unbindNativeBridge(old)
                try { old.close() } catch (_: Exception) { }
                liveSessions.remove(old)
            }
            session = null

            val runtime = getRuntime(context)

            val sessionSettings = GeckoSessionSettings.Builder()
                .usePrivateMode(false)
                .useTrackingProtection(false)
                .userAgentMode(lastGeckoUaMode)
                .viewportMode(lastGeckoViewportMode)
                .allowJavascript(lastAllowJavascript)
                .build()

            val newSession = GeckoSession(sessionSettings)
            setupDelegates(
                session = newSession,
                callback = cb,
                viewContext = view.context,
                config = lastConfig ?: WebViewConfig()
            )
            newSession.open(runtime)
            liveSessions.add(newSession)
            session = newSession
            prepareSessionNavigation(runtime, newSession)

            lastUserAgentOverride?.let {
                newSession.settings.userAgentOverride = it
            }

            if (!displayDetached) {
                view.setSession(newSession)
            }

            if (!urlToRestore.isNullOrBlank() && urlToRestore != "about:blank") {
                loadUrl(urlToRestore)
                AppLogger.i(TAG, "Crash recovery successful, restoring URL: $urlToRestore")
            } else {
                AppLogger.i(TAG, "Crash recovery successful (no URL to restore)")
            }
        } catch (e: Exception) {
            AppLogger.e(TAG, "Crash recovery failed", e)
            cb.onError(-2, "Engine crash recovery failed: ${e.message}")
        }
    }

    private fun recordProxyHost(url: String) {
        val client = proxyClient ?: return
        val uri = android.net.Uri.parse(url)
        if (uri.scheme == "https" || uri.scheme == "http") uri.host?.let(client::record)
    }

    override fun loadUrl(url: String) {
        recordProxyHost(url)
        if (!navigationReady) {
            pendingLoadUrl = url
            return
        }
        if (callback?.permitsNavigation(url) != false) session?.loadUri(url)
    }

    private fun prepareSessionNavigation(runtime: GeckoRuntime, target: GeckoSession) {
        pendingLoadUrl = null
        nativeBridgeReady = nativeBridge == null
        val config = lastConfig
        tappedLinksReady = config?.openTappedLinksInBrowser != true
        val textZoom = com.webtoapp.core.webview.supportedTextZoom(config?.textZoomPercent)
        textZoomReady = textZoom == null
        httpStatusReady = false
        run {
            fun ready() {
                if (session !== target) return
                httpStatusReady = true
                loadPendingUrl(target)
            }
            GeckoHttpStatusExtension.prepare(
                runtime,
                target,
                { session === target },
                { report -> handleMainFrameHttpStatus(target, report) }
            ).accept(
                { applied ->
                    if (applied != true) AppLogger.w(TAG, "Unable to prepare main-frame HTTP status reporting")
                    ready()
                },
                { error ->
                    AppLogger.w(TAG, "Unable to initialize main-frame HTTP status reporting: ${error?.message}")
                    ready()
                }
            )
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                if (session === target && !httpStatusReady) {
                    AppLogger.w(TAG, "Main-frame HTTP status reporting not ready in time")
                    ready()
                }
            }, HTTP_STATUS_READY_TIMEOUT_MS)
        }
        nativeBridge?.let {
            if (lastConfig?.enableNotificationPolyfill == true) noticeSessions.add(target) else noticeSessions.remove(target)
            if (lastConfig?.enableCorsBypass == true || lastConfig?.enablePrivateNetworkBridge == true) {
                httpSessions.add(target)
            } else httpSessions.remove(target)
            bindNativeBridge(target, it)
            whenNativeBridgeReady(target) {
                if (session !== target) return@whenNativeBridgeReady
                nativeBridgeReady = true
                loadPendingUrl(target)
            }
        }
        if (config?.openTappedLinksInBrowser == true) {
            val allowNewWindow = config.popupPolicy == JsOpenWindowsPolicy.ALLOW
            fun ready() {
                if (session !== target) return
                tappedLinksReady = true
                loadPendingUrl(target)
            }
            val allowScriptTabs = allowNewWindow && config.javaScriptEnabled && !config.popupBlockerEnabled
            GeckoTappedLinkExtension.prepare(runtime, target, context, allowNewWindow, allowScriptTabs) { session === target }
                .accept(
                    { ready() },
                    { error ->
                        AppLogger.w(TAG, "Unable to initialize tapped link handoff: ${error?.message}")
                        ready()
                    }
                )
        }
        if (textZoom != null) {
            fun ready() {
                if (session !== target) return
                textZoomReady = true
                loadPendingUrl(target)
            }
            GeckoTextZoomExtension.prepare(runtime, target, textZoom) { session === target }
                .accept(
                    { applied ->
                        if (applied != true) AppLogger.w(TAG, "Unable to prepare session text zoom")
                        ready()
                    },
                    { error ->
                        AppLogger.w(TAG, "Unable to initialize session text zoom: ${error?.message}")
                        ready()
                    }
                )
        }
    }

    private fun loadPendingUrl(target: GeckoSession) {
        if (!navigationReady) return
        val url = pendingLoadUrl
        pendingLoadUrl = null
        if (!url.isNullOrEmpty() && callback?.permitsNavigation(url) != false) target.loadUri(url)
    }

    override fun evaluateJavascript(script: String, resultCallback: ((String?) -> Unit)?) {
        val s = session
        if (s == null) {
            resultCallback?.invoke(null)
            return
        }

        try {
            val encoded = android.util.Base64.encodeToString(
                script.toByteArray(Charsets.UTF_8),
                android.util.Base64.NO_WRAP
            )
            val wrappedScript = "javascript:void(eval(atob('$encoded')))"
            s.loadUri(wrappedScript)
        } catch (e: Exception) {
            AppLogger.e(TAG, "evaluateJavascript encoding failed", e)

            try {
                val escaped = script
                    .replace("\\", "\\\\")
                    .replace("'", "\\'")
                    .replace("\n", "\\n")
                    .replace("\r", "\\r")
                s.loadUri("javascript:void(eval('$escaped'))")
            } catch (ex: Exception) {
                AppLogger.e(TAG, "evaluateJavascript fallback also failed", ex)
            }
        }

        resultCallback?.invoke(null)
    }

    override fun canGoBack(): Boolean = canGoBackFlag
    override fun goBack() { session?.goBack() }
    override fun canGoForward(): Boolean = canGoForwardFlag
    override fun goForward() { session?.goForward() }
    override fun reload() { session?.reload() }
    override fun stopLoading() { session?.stop() }
    override fun getCurrentUrl(): String? = currentUrl
    override fun getTitle(): String? = currentTitle
    override fun getView(): View? = geckoView

    fun setDisplayVisible(visible: Boolean, collapseSurface: Boolean = false) {
        val view = geckoView ?: return
        if (visible) {
            if (view.visibility != View.VISIBLE) {
                view.visibility = View.VISIBLE
            }
            val s = session
            if (s != null && displayDetached) {
                try {
                    view.setSession(s)
                    s.setActive(true)
                    displayDetached = false
                } catch (e: Exception) {
                    AppLogger.w(TAG, "setDisplayVisible(true) failed: ${e.message}")
                }
            }
        } else {
            if (!collapseSurface && logins?.verifying == true) return
            logins?.cancelPrompt()
            try {
                view.releaseSession()
                session?.setActive(false)
            } catch (e: Exception) {
                AppLogger.w(TAG, "setDisplayVisible(false) failed: ${e.message}")
            }
            displayDetached = true
            if (collapseSurface && view.visibility != View.GONE) {
                view.visibility = View.GONE
            }
        }
    }

    fun setPluginPayloads(
        payloads: List<com.webtoapp.core.plugin.PluginSession.Resolved>,
        enabled: Boolean,
        allowEmpty: Boolean = false
    ) {
        pluginsEnabled = enabled
        val runnable = if (enabled) {
            com.webtoapp.core.plugin.GeckoPluginHost.runnable(payloads)
        } else {
            emptyList()
        }
        if (!enabled || (runnable.isEmpty() && !allowEmpty)) {
            pluginPayloads = emptyList()
            pluginInjectedUrl = null
            pluginSession?.destroy()
            pluginSession = null
            return
        }
        if (runnable.isEmpty()) return
        pluginPayloads = runnable
        val active = pluginSession ?: com.webtoapp.core.plugin.PluginSession(
            configStore = pluginConfig,
            appLang = { com.webtoapp.core.i18n.Strings.lang.code },
            pageEvaluator = { js -> evaluateJavascript(js, null) }
        ).also {
            it.attach()
            pluginSession = it
        }
        active.setPlugins(runnable)
        val url = currentUrl
        if (!url.isNullOrBlank() && !url.startsWith("javascript:") && !url.startsWith("about:")) {
            pluginInjectedUrl = null
            injectPagePluginsIfNeeded(url)
        }
    }

    private fun injectPagePluginsIfNeeded(url: String?) {
        if (!pluginsEnabled || pluginPayloads.isEmpty()) return
        if (url.isNullOrBlank() || url.startsWith("javascript:") || url.startsWith("about:")) return
        if (pluginInjectedUrl == url) return
        val script = com.webtoapp.core.plugin.GeckoPluginHost.pageScript(
            plugins = pluginPayloads,
            url = url,
            appLang = com.webtoapp.core.i18n.Strings.lang.code,
            configSeedJson = com.webtoapp.core.plugin.GeckoPluginHost.configSeed(pluginConfig, pluginPayloads)
        )
        if (script.isBlank()) return
        pluginInjectedUrl = url
        pluginSession?.onUrlChanged(url)
        evaluateJavascript(script, null)
    }

    override fun destroy() {
        proxyClient?.close()
        proxyClient = null
        logins?.close()
        logins = null
        pluginSession?.destroy()
        pluginSession = null
        pluginPayloads = emptyList()
        pluginInjectedUrl = null
        session?.let { s ->
            unbindNativeBridge(s)
            try {
                s.close()
            } catch (e: Exception) {
                AppLogger.e(TAG, "Error closing session", e)
            }
            liveSessions.remove(s)
        }
        nativeBridge = null
        nativeBridgeReady = false
        pendingLoadUrl = null
        session = null
        geckoView = null
        callback = null
        lastConfig = null
        filePromptScope?.cancel()
        filePromptScope = null
        runCatching { GeckoUploadMaterializer.purgeAll(java.io.File(context.cacheDir, UPLOAD_CACHE_DIR)) }
            .onFailure { AppLogger.w(TAG, "Upload cache purge failed: ${it.message}") }
    }

    override fun clearCache(includeDiskFiles: Boolean) {
        try {
            val runtime = sharedRuntime ?: return
            runtime.storageController.clearData(StorageController.ClearFlags.ALL)
        } catch (e: Exception) {
            AppLogger.e(TAG, "Error clearing cache", e)
        }
    }

    override fun clearHistory() {
        try {
            session?.purgeHistory()
        } catch (e: Exception) {
            AppLogger.e(TAG, "Error clearing history", e)
        }
    }

    fun findInPage(
        text: String,
        forward: Boolean?,
        onResult: (activeMatch: Int, totalMatches: Int) -> Unit
    ) {
        val s = session
        if (s == null || text.isEmpty()) {
            onResult(-1, 0)
            return
        }
        try {
            val finder = s.finder
            finder.displayFlags = GeckoSession.FINDER_DISPLAY_HIGHLIGHT_ALL
            val flags = if (forward == false) GeckoSession.FINDER_FIND_BACKWARDS else 0
            if (forward == null) finder.clear()
            finder.find(text, flags).accept({ result ->
                val total = result?.total ?: 0
                onResult(if (total > 0) result?.current ?: 0 else -1, total)
            }, { e ->
                AppLogger.w(TAG, "findInPage failed: ${e?.message}")
                onResult(-1, 0)
            })
        } catch (e: Exception) {
            AppLogger.w(TAG, "findInPage failed: ${e.message}")
            onResult(-1, 0)
        }
    }

    fun clearFindMatches() {
        try {
            session?.finder?.clear()
        } catch (_: Exception) {
        }
    }

}

private class GeckoFileChooserParams(
    private val acceptTypes: Array<String>?,
    private val multiple: Boolean,
    private val captureEnabled: Boolean
) : android.webkit.WebChromeClient.FileChooserParams() {

    override fun getMode(): Int =
        if (multiple) MODE_OPEN_MULTIPLE else MODE_OPEN

    override fun getAcceptTypes(): Array<String> =
        acceptTypes?.takeIf { it.isNotEmpty() } ?: arrayOf("*/*")

    override fun isCaptureEnabled(): Boolean = captureEnabled

    override fun getTitle(): CharSequence = ""

    override fun getFilenameHint(): String? = null

    override fun createIntent(): android.content.Intent =
        android.content.Intent(android.content.Intent.ACTION_GET_CONTENT).apply {
            addCategory(android.content.Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
}

private fun GeckoSession.PromptDelegate.ChoicePrompt.Choice.toPromptChoice():
    GeckoPromptSupport.PromptChoice =
    GeckoPromptSupport.PromptChoice(
        label = label ?: "",
        selected = selected,
        disabled = disabled,
        separator = separator,
        children = items?.map { it.toPromptChoice() },
        source = this
    )

private class GeckoChoiceAdapter(
    context: Context,
    private val rows: List<GeckoPromptSupport.ChoiceRow>,
    private val multi: Boolean
) : android.widget.BaseAdapter() {

    private val inflater = android.view.LayoutInflater.from(context)
    private val density = context.resources.displayMetrics.density

    override fun getCount(): Int = rows.size
    override fun getItem(position: Int): Any = rows[position]
    override fun getItemId(position: Int): Long = position.toLong()
    override fun areAllItemsEnabled(): Boolean = false
    override fun isEnabled(position: Int): Boolean = rows[position].enabled

    override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup): View {
        val row = rows[position]
        val layout = if (multi) android.R.layout.simple_list_item_multiple_choice
            else android.R.layout.simple_list_item_1
        val tv = (convertView as? android.widget.TextView)
            ?: inflater.inflate(layout, parent, false) as android.widget.TextView
        val header = row.choice?.children?.isNotEmpty() == true
        tv.text = if (row.choice?.separator == true && row.label.isBlank()) {
            "────────────"
        } else {
            row.label
        }
        tv.setTypeface(null, if (header) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
        tv.alpha = if (row.enabled) 1f else 0.45f
        val indent = (16 * density).toInt() + (row.depth * 20 * density).toInt()
        tv.setPadding(indent, (12 * density).toInt(), (16 * density).toInt(), (12 * density).toInt())
        return tv
    }
}
