package com.webtoapp.core.floatingwindow

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.webkit.WebView
import com.webtoapp.core.i18n.Strings
import com.webtoapp.util.SafeNotificationChannels
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.shell.ShellServerLauncher
import com.webtoapp.core.shell.ShellServerKind
import com.webtoapp.core.webview.DownloadBridge
import com.webtoapp.core.webview.TranslateBridge
import com.webtoapp.data.model.FloatingWindowConfig
import com.webtoapp.data.model.withNotificationPolyfill
import com.webtoapp.ui.shell.injectPageTranslation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.launch

class FloatingWindowService : Service() {

    companion object {
        private const val TAG = "FloatingWindowService"
        private const val NOTIFICATION_CHANNEL_ID = "floating_window_channel"
        private const val NOTIFICATION_ID = 2024

        const val EXTRA_CONFIG = "extra_floating_window_config"
        const val EXTRA_URL = "extra_url"
        internal const val EXTRA_NOTIFICATION_URL = "extra_notification_url"
        const val EXTRA_APP_NAME = "extra_app_name"
        const val EXTRA_ACTION = "extra_action"
        const val EXTRA_TRANSLATE_ENABLED = "extra_translate_enabled"
        const val EXTRA_TRANSLATE_TARGET_LANGUAGE = "extra_translate_target_language"
        const val EXTRA_TRANSLATE_SHOW_BUTTON = "extra_translate_show_button"
        const val EXTRA_TRANSLATE_AUTO_ON_LOAD = "extra_translate_auto_on_load"
        const val EXTRA_TRANSLATE_ENGINE = "extra_translate_engine"
        const val EXTRA_APP_TYPE = "extra_app_type"

        const val ACTION_SHOW = "action_show"
        const val ACTION_DISMISS = "action_dismiss"
        const val ACTION_MINIMIZE = "action_minimize"
        const val ACTION_RESTORE = "action_restore"

        @Volatile
        private var instance: FloatingWindowService? = null

        fun getInstance(): FloatingWindowService? = instance

        fun canDrawOverlays(context: android.content.Context): Boolean {
            return Settings.canDrawOverlays(context)
        }

        fun requestOverlayPermission(context: android.content.Context) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                android.net.Uri.parse("package:${context.packageName}")
            )
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    private lateinit var floatingWindowManager: FloatingWindowManager
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    @Volatile
    private var serverStopper: ShellServerLauncher.RuntimeStopper? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        floatingWindowManager = FloatingWindowManager(this)
        createNotificationChannel()
        AppLogger.i(TAG, "FloatingWindowService 已创建")
    }

    private fun openNotification(url: String) {
        floatingWindowManager.restore()
        val view = floatingWindowManager.getWebView() ?: return
        com.webtoapp.core.webview.WebViewManager.runWhenFreshSessionReady {
            if (view === floatingWindowManager.getWebView()) view.loadUrl(url)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.getStringExtra(EXTRA_ACTION) ?: ACTION_SHOW

        when (action) {
            ACTION_SHOW -> {
                val notificationUrl = intent?.getStringExtra(EXTRA_NOTIFICATION_URL)
                if (floatingWindowManager.isShowing()) {
                    if (notificationUrl != null) openNotification(notificationUrl)
                    return START_NOT_STICKY
                }
                val configJson = intent?.getStringExtra(EXTRA_CONFIG)
                val url = intent?.getStringExtra(EXTRA_URL) ?: ""
                val appName = intent?.getStringExtra(EXTRA_APP_NAME) ?: ""
                val translateEnabled = intent?.getBooleanExtra(EXTRA_TRANSLATE_ENABLED, false) == true

                val config = if (configJson != null) {
                    try {
                        com.webtoapp.util.GsonProvider.gson.fromJson(
                            configJson, FloatingWindowConfig::class.java
                        )
                    } catch (e: Exception) {
                        AppLogger.e(TAG, "解析悬浮窗配置失败", e)
                        FloatingWindowConfig(enabled = true)
                    }
                } else {
                    FloatingWindowConfig(enabled = true)
                }

                val notification = createNotification(appName)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }

                val shellConfig = try {
                    com.webtoapp.WebToAppApplication.shellMode.getConfig()
                } catch (e: Exception) {
                    AppLogger.w(TAG, "Shell config unavailable, falling back to raw URL", e)
                    null
                }

                val downloadLocationMode = try {
                    com.webtoapp.data.model.DownloadLocationMode.valueOf(
                        shellConfig?.webViewConfig?.downloadLocationMode ?: "SYSTEM_DOWNLOAD"
                    )
                } catch (e: Exception) {
                    com.webtoapp.data.model.DownloadLocationMode.SYSTEM_DOWNLOAD
                }
                val customDownloadDirUri = shellConfig?.webViewConfig?.customDownloadDirUri ?: ""
                val mediaAlbumName = shellConfig?.webViewConfig?.mediaAlbumName ?: ""
                val downloadBridgeFactory: (WebView) -> Unit = { webView ->
                    if (shellConfig?.webViewConfig?.downloadEnabled != false) {
                        val downloadBridge = DownloadBridge(
                            this, serviceScope, downloadLocationMode, customDownloadDirUri, mediaAlbumName,
                            openDownloadedApks = shellConfig?.webViewConfig?.openDownloadedApks == true,
                            currentPageUrl = { webView.url }
                        )
                        webView.addJavascriptInterface(downloadBridge, DownloadBridge.JS_INTERFACE_NAME)
                    }
                }

                val webViewConfigurator = shellConfig?.let { buildWebViewManagerConfigurator(it) }
                floatingWindowManager.onDismiss = {
                    stopWindowRuntime()
                    stopSelf()
                }
                floatingWindowManager.onWebViewConfigure = webViewConfigurator
                floatingWindowManager.onWebViewCreated = { webView ->
                    if (shellConfig?.translateEnabled ?: translateEnabled) {
                        webView.addJavascriptInterface(TranslateBridge(webView, serviceScope), TranslateBridge.JS_INTERFACE_NAME)
                    }
                    downloadBridgeFactory(webView)
                }
                if (webViewConfigurator != null) {
                    floatingWindowManager.onWebViewPageFinished = null
                } else {
                    val translation = com.webtoapp.core.shell.ShellConfig(
                        appType = intent?.getStringExtra(EXTRA_APP_TYPE) ?: "WEB",
                        translateEnabled = translateEnabled,
                        translateTargetLanguage = intent?.getStringExtra(EXTRA_TRANSLATE_TARGET_LANGUAGE) ?: "zh-CN",
                        translateShowButton = intent?.getBooleanExtra(EXTRA_TRANSLATE_SHOW_BUTTON, true) != false,
                        translateAutoOnLoad = intent?.getBooleanExtra(EXTRA_TRANSLATE_AUTO_ON_LOAD, true) != false,
                        translatePreferredEngine = intent?.getStringExtra(EXTRA_TRANSLATE_ENGINE) ?: "AUTO"
                    )
                    floatingWindowManager.onWebViewPageFinished = { webView, pageUrl ->
                        translation.injectPageTranslation(webView, pageUrl)
                        webView.evaluateJavascript(DownloadBridge.getInjectionScript(), null)
                    }
                }

                val serverKind = shellConfig?.let { ShellServerKind.resolve(it.appType, it.nodejsConfig.mode) }
                val initialUrl = when {
                    serverKind != null -> "about:blank"
                    notificationUrl != null -> ""
                    else -> url
                }
                floatingWindowManager.show(config, appName, initialUrl)
                if (!floatingWindowManager.isShowing()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (notificationUrl != null) openNotification(notificationUrl)
                if (serverKind != null && shellConfig != null) {
                    AppLogger.i(TAG, "悬浮窗启动服务端运行时: appType=${shellConfig.appType}, sentinelUrl=$url")
                    serviceScope.launch {
                        val result = ShellServerLauncher.resolveServerBackedTargetUrl(
                            this@FloatingWindowService,
                            shellConfig,
                            serverKind
                        )
                        serverStopper = result.stopper
                        if (result.error != null) {
                            AppLogger.e(TAG, "服务端运行时启动失败: ${result.error}")
                            android.widget.Toast.makeText(this@FloatingWindowService, result.error, android.widget.Toast.LENGTH_LONG).show()
                            floatingWindowManager.dismiss()
                            return@launch
                        }
                        floatingWindowManager.getWebView()?.loadUrl(result.resolvedUrl)
                        AppLogger.i(TAG, "悬浮窗加载真实 URL: ${result.resolvedUrl}")
                    }
                }

                AppLogger.i(TAG, "悬浮窗已启动: url=$url, size=${config.windowSizePercent}%, opacity=${config.opacity}%")
            }

            ACTION_DISMISS -> {
                floatingWindowManager.dismiss()
                stopSelf()
            }

            ACTION_MINIMIZE -> {
                floatingWindowManager.minimize()
            }

            ACTION_RESTORE -> {
                floatingWindowManager.restore()
            }
        }

        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun stopWindowRuntime() {
        serviceScope.coroutineContext.cancelChildren()
        val stopper = serverStopper
        serverStopper = null
        runCatching { stopper?.stop() }
            .onFailure { AppLogger.w(TAG, "服务端运行时停止失败", it) }
    }

    override fun onDestroy() {
        floatingWindowManager.dismiss()
        stopWindowRuntime()
        serviceScope.cancel()
        instance = null
        AppLogger.i(TAG, "FloatingWindowService 已销毁")
        super.onDestroy()
    }

    private fun buildWebViewManagerConfigurator(
        shellConfig: com.webtoapp.core.shell.ShellConfig
    ): (WebView) -> Unit {
        val webViewConfig = com.webtoapp.ui.shell.buildWebViewConfig(shellConfig)
        val downloadLocationMode = try {
            com.webtoapp.data.model.DownloadLocationMode.valueOf(
                shellConfig.webViewConfig.downloadLocationMode
            )
        } catch (e: Exception) {
            com.webtoapp.data.model.DownloadLocationMode.SYSTEM_DOWNLOAD
        }
        val customDownloadDirUri = shellConfig.webViewConfig.customDownloadDirUri
        val mediaAlbumName = shellConfig.webViewConfig.mediaAlbumName
        val adBlocker = try {
            com.webtoapp.WebToAppApplication.adBlock
        } catch (e: Exception) {
            AppLogger.w(TAG, "AdBlocker unavailable, falling back to default", e)
            com.webtoapp.core.adblock.AdBlocker()
        }
        val webViewManager = com.webtoapp.core.webview.WebViewManager(this, adBlocker)

        val callbacks = object : com.webtoapp.core.webview.WebViewCallbacks {
            override fun onPageStarted(url: String?) {

                floatingWindowManager.getWebView()?.let { webView ->
                    if (shellConfig.webViewConfig.enableNativeBridge || shellConfig.webViewConfig.enableNotificationPolyfill) {
                        val capabilities = if (!shellConfig.webViewConfig.enableNativeBridge) {
                            com.webtoapp.data.model.notificationPolyfillOnlyCapabilities()
                        } else com.webtoapp.data.model.NativeBridgeCapabilities(
                            clipboard = shellConfig.webViewConfig.nativeBridgeClipboard,
                            vibration = shellConfig.webViewConfig.nativeBridgeVibration,
                            geolocation = shellConfig.webViewConfig.nativeBridgeGeolocation,
                            brightness = shellConfig.webViewConfig.nativeBridgeBrightness,
                            notification = shellConfig.webViewConfig.nativeBridgeNotification,
                            notificationScheduled = shellConfig.webViewConfig.nativeBridgeNotificationScheduled,
                            notificationPersistent = shellConfig.webViewConfig.nativeBridgeNotificationPersistent,
                            download = shellConfig.webViewConfig.nativeBridgeDownload,
                            privateNetwork = shellConfig.webViewConfig.nativeBridgePrivateNetwork,
                            screenWake = shellConfig.webViewConfig.nativeBridgeScreenWake,
                            openExternal = shellConfig.webViewConfig.nativeBridgeOpenExternal,
                            deviceInfo = shellConfig.webViewConfig.nativeBridgeDeviceInfo,
                            securityInfo = shellConfig.webViewConfig.nativeBridgeSecurityInfo,
                            networkInfo = shellConfig.webViewConfig.nativeBridgeNetworkInfo,
                            toast = shellConfig.webViewConfig.nativeBridgeToast,
                            logging = shellConfig.webViewConfig.nativeBridgeLogging,
                            findInPage = shellConfig.webViewConfig.nativeBridgeFindInPage,
                            orientation = shellConfig.webViewConfig.nativeBridgeOrientation,
                            fullscreen = shellConfig.webViewConfig.nativeBridgeFullscreen,
                            googleSignIn = shellConfig.webViewConfig.nativeBridgeGoogleSignIn,
                            googleSignInClientId = shellConfig.webViewConfig.nativeBridgeGoogleSignInClientId,
                            directory = shellConfig.webViewConfig.nativeBridgeDirectory,
                        ).withNotificationPolyfill(shellConfig.webViewConfig.enableNotificationPolyfill)
                        val nativeBridge = com.webtoapp.core.webview.NativeBridge(
                            context = this@FloatingWindowService,
                            scope = serviceScope,
                            webViewProvider = { webView },
                            capabilities = capabilities,
                            corsBypass = shellConfig.webViewConfig.enableCorsBypass,
                            downloadLocationMode = downloadLocationMode,
                            customDownloadDirUri = customDownloadDirUri,
                            mediaAlbumName = shellConfig.webViewConfig.mediaAlbumName,
                            appOriginUrl = shellConfig.targetUrl,
                            localMediaKinds = if (shellConfig.webViewConfig.enableNativeBridge) shellConfig.localMediaKinds.orEmpty() else emptyList(),
                            directoryGrantKey = shellConfig.packageName
                        )
                        webView.addJavascriptInterface(
                            nativeBridge,
                            com.webtoapp.core.webview.NativeBridge.JS_INTERFACE_NAME
                        )
                        nativeBridge.installDirectoryHelper(webView)
                    } else if (shellConfig.webViewConfig.enablePrivateNetworkBridge || shellConfig.webViewConfig.enableCorsBypass) {
                        val privateNetworkBridge = com.webtoapp.core.webview.PrivateNetworkNativeBridgeAdapter(
                            context = this@FloatingWindowService,
                            scope = serviceScope,
                            webViewProvider = { webView },
                            corsBypass = shellConfig.webViewConfig.enableCorsBypass,
                            appOriginUrl = shellConfig.targetUrl
                        )
                        webView.addJavascriptInterface(
                            privateNetworkBridge,
                            com.webtoapp.core.webview.NativeBridge.JS_INTERFACE_NAME
                        )
                    } else {
                        webView.removeJavascriptInterface(
                            com.webtoapp.core.webview.NativeBridge.JS_INTERFACE_NAME
                        )
                    }
                }
            }

            override fun onPageFinished(url: String?) {
                val webView = floatingWindowManager.getWebView() ?: return
                shellConfig.injectPageTranslation(webView, url)
                webView.evaluateJavascript(DownloadBridge.getInjectionScript(), null)

                floatingWindowManager.reinjectImeFocusTracker()
                floatingWindowManager.notifyNavigationStateChanged()
            }

            override fun onProgressChanged(progress: Int) {  }
            override fun onTitleChanged(title: String?) {  }
            override fun onIconReceived(icon: android.graphics.Bitmap?) {  }

            override fun onError(errorCode: Int, description: String) {
                AppLogger.w(TAG, "悬浮窗页面加载错误: code=$errorCode, desc=$description")
            }

            override fun onSslError(error: String) {
                AppLogger.w(TAG, "悬浮窗 SSL 错误: $error")
            }

            override fun onExternalLink(url: String) {

                floatingWindowManager.getWebView()?.loadUrl(url)
            }

            override fun onShowCustomView(
                view: android.view.View?,
                callback: android.webkit.WebChromeClient.CustomViewCallback?
            ) {

                callback?.onCustomViewHidden()
            }

            override fun onHideCustomView() {}

            override fun onGeolocationPermission(
                origin: String?,
                callback: android.webkit.GeolocationPermissions.Callback?
            ) {

                callback?.invoke(origin, false, false)
            }

            override fun onPermissionRequest(request: android.webkit.PermissionRequest?) {

                request?.deny()
            }

            override fun onShowFileChooser(
                filePathCallback: android.webkit.ValueCallback<Array<android.net.Uri>>?,
                fileChooserParams: android.webkit.WebChromeClient.FileChooserParams?
            ): Boolean {

                filePathCallback?.onReceiveValue(null)
                return false
            }

            override fun onDownloadStart(
                url: String,
                userAgent: String,
                contentDisposition: String,
                mimeType: String,
                contentLength: Long,
                referrer: String?
            ) {
                AppLogger.d(TAG, "悬浮窗下载请求: url=$url, mime=$mimeType")
                com.webtoapp.util.DownloadHelper.handleDownload(
                    context = this@FloatingWindowService,
                    url = url,
                    userAgent = userAgent,
                    contentDisposition = contentDisposition,
                    mimeType = mimeType,
                    referrer = referrer,
                    onBlobDownload = { blobUrl, filename ->
                        floatingWindowManager.getWebView()?.evaluateJavascript(
                            buildBlobDownloadJs(blobUrl, filename), null
                        )
                    },
                    downloadLocationMode = downloadLocationMode,
                    customDownloadDirUri = customDownloadDirUri,
                    albumName = mediaAlbumName,
                    openDownloadedApks = shellConfig.webViewConfig.openDownloadedApks
                )
            }

            override fun onUrlChanged(webView: WebView?, url: String?) {
                floatingWindowManager.notifyNavigationStateChanged()
            }
        }

        return { webView ->
            webViewManager.configureWebView(
                webView = webView,
                config = webViewConfig,
                callbacks = callbacks,
                pluginPayloads = shellConfig.embeddedPlugins
                    .map { it.toResolved() },
                pluginsEnabled = shellConfig.pluginsEnabled,
                pluginEntryStyle = com.webtoapp.core.plugin.PluginEntryStyle.parse(shellConfig.pluginEntryStyle),
                pluginPanelStyle = com.webtoapp.core.plugin.PluginPanelStyle.parse(shellConfig.pluginPanelStyle),
                browserDisguiseConfig = shellConfig.browserDisguiseConfig,
                deviceDisguiseConfig = shellConfig.deviceDisguiseConfig
            )
        }
    }

    fun getManager(): FloatingWindowManager = floatingWindowManager

    fun getWebView(): WebView? = floatingWindowManager.getWebView()

    private fun createNotificationChannel() {
        SafeNotificationChannels.ensure(
            context = this,
            id = NOTIFICATION_CHANNEL_ID,
            name = Strings.floatingWindowNotificationChannel.ifBlank { "Floating Window" },
            importance = NotificationManager.IMPORTANCE_LOW,
            description = Strings.floatingWindowNotificationChannelDesc
        ) {
            setShowBadge(false)
        }
    }

    private fun createNotification(appName: String = ""): Notification {
        val title = Strings.floatingWindowNotificationTitle
        val content = if (appName.isNotBlank()) {
            String.format(Strings.floatingWindowNotificationContent, appName)
        } else {
            Strings.floatingWindowNotificationContentDefault
        }

        val dismissIntent = Intent(this, FloatingWindowService::class.java).apply {
            putExtra(EXTRA_ACTION, ACTION_DISMISS)
        }
        val dismissPendingIntent = PendingIntent.getService(
            this, 0, dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, NOTIFICATION_CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        return builder
            .setContentTitle(title)
            .setContentText(content)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                Strings.floatingWindowClose,
                dismissPendingIntent
            )
            .build()
    }

    private fun buildBlobDownloadJs(blobUrl: String, filename: String): String {
        val safeBlobUrl = org.json.JSONObject.quote(blobUrl)
        val safeFilename = org.json.JSONObject.quote(filename)
        return """
            (function() {
                try {
                    const blobUrl = $safeBlobUrl;
                    let filename = $safeFilename;
                    const LARGE_FILE_THRESHOLD = 10 * 1024 * 1024;
                    const CHUNK_SIZE = 512 * 1024;

                    if (window.__wtaBlobNameMap) {
                        var cachedName = window.__wtaBlobNameMap.get(blobUrl);
                        if (cachedName) filename = cachedName;
                    }

                    function uint8ToBase64(u8) {
                        const S = 8192; const p = [];
                        for (let i = 0; i < u8.length; i += S) p.push(String.fromCharCode.apply(null, u8.subarray(i, i + S)));
                        return btoa(p.join(''));
                    }

                    function processChunked(blob, fname) {
                        const mimeType = blob.type || 'application/octet-stream';
                        if (!window.AndroidDownload || !window.AndroidDownload.startChunkedDownload) {
                            processSmall(blob, fname); return;
                        }
                        const did = window.AndroidDownload.startChunkedDownload(fname, mimeType, blob.size);
                        let off = 0, ci = 0; const tc = Math.ceil(blob.size / CHUNK_SIZE);
                        function next() {
                            if (off >= blob.size) { window.AndroidDownload.finishChunkedDownload(did); return; }
                            blob.slice(off, off + CHUNK_SIZE).arrayBuffer().then(function(ab) {
                                window.AndroidDownload.appendChunk(did, uint8ToBase64(new Uint8Array(ab)), ci, tc);
                                off += CHUNK_SIZE; ci++;
                                setTimeout(next, 0);
                            });
                        }
                        next();
                    }

                    function processSmall(blob, fname) {
                        const reader = new FileReader();
                        reader.onloadend = function() {
                            const base64Data = reader.result.split(',')[1];
                            const mimeType = blob.type || 'application/octet-stream';
                            if (window.AndroidDownload && window.AndroidDownload.saveBase64File) {
                                window.AndroidDownload.saveBase64File(base64Data, fname, mimeType);
                            }
                        };
                        reader.readAsDataURL(blob);
                    }

                    if (blobUrl.startsWith('data:')) {
                        const parts = blobUrl.split(',');
                        const meta = parts[0];
                        const base64Data = parts[1];
                        const mimeMatch = meta.match(/data:([^;]+)/);
                        const mimeType = mimeMatch ? mimeMatch[1] : 'application/octet-stream';
                        if (window.AndroidDownload && window.AndroidDownload.saveBase64File) {
                            window.AndroidDownload.saveBase64File(base64Data, filename, mimeType);
                        }
                    } else if (blobUrl.startsWith('blob:')) {
                        const cachedBlob = window.__wtaBlobMap && window.__wtaBlobMap.get(blobUrl);
                        function dispatch(blob) {
                            if (blob.size > LARGE_FILE_THRESHOLD) {
                                processChunked(blob, filename);
                            } else {
                                processSmall(blob, filename);
                            }
                        }
                        if (cachedBlob) {
                            dispatch(cachedBlob);
                        } else {
                            fetch(blobUrl)
                                .then(function(r) { return r.blob(); })
                                .then(dispatch)
                                .catch(function(err) {
                                    console.error('[FloatingWindow] Blob fetch failed:', err);
                                });
                        }
                    }
                } catch(e) {
                    console.error('[FloatingWindow] Download error:', e);
                }
            })();
        """.trimIndent()
    }
}
