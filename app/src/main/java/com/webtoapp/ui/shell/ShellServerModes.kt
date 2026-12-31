package com.webtoapp.ui.shell

import android.net.Uri
import android.webkit.WebView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.port.PortConflictException
import com.webtoapp.core.port.PortManager
import com.webtoapp.core.shell.ShellConfig
import com.webtoapp.core.shell.ShellServerKind
import com.webtoapp.core.shell.ShellServerLauncher
import com.webtoapp.core.shell.findStaticDocumentRoot
import com.webtoapp.core.shell.prepareRuntimeProject
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.webview.WebViewCallbacks
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.ui.design.WtaLoadingIndicator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

private sealed interface ServerScreenState {
    data object Preparing : ServerScreenState
    data object Starting : ServerScreenState
    data class Ready(val url: String) : ServerScreenState
    data class Failed(val message: String, val cause: Throwable?) : ServerScreenState
}

private fun ShellServerKind.progressText(preparing: Boolean): String = when (this) {
    ShellServerKind.WORDPRESS, ShellServerKind.PHP ->
        if (preparing) Strings.wpCheckingDeps else Strings.wpStartingServer
    ShellServerKind.NODE -> if (preparing) Strings.preparingNodeEnv else Strings.startingNodeServer
    ShellServerKind.PYTHON -> if (preparing) Strings.preparingPythonEnv else Strings.startingPythonServer
    ShellServerKind.GO -> if (preparing) Strings.goBinaryDetection else Strings.startingGoServer
}

@Composable
internal fun RuntimeServerShellMode(
    kind: ShellServerKind,
    config: ShellConfig,
    webViewRecreationKey: Int,
    webViewConfig: WebViewConfig,
    webViewCallbacks: WebViewCallbacks,
    webViewManager: com.webtoapp.core.webview.WebViewManager,
    onWebViewCreated: (WebView) -> Unit,
    onBrowserSurfaceCreated: (com.webtoapp.core.engine.BrowserSurface) -> Unit = {},
    onWebViewRefUpdated: (WebView) -> Unit = {},
    swipeRefreshEnabled: Boolean = false,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {}
) {
    val context = LocalContext.current.applicationContext
    var state by remember(kind, config) { mutableStateOf<ServerScreenState>(ServerScreenState.Preparing) }

    LaunchedEffect(kind, config) {
        val result = ShellServerLauncher.resolveServerBackedTargetUrl(context, config, kind) {
            withContext(Dispatchers.Main.immediate) { state = ServerScreenState.Starting }
        }
        if (result.error != null) {
            state = ServerScreenState.Failed(result.error, result.cause)
            return@LaunchedEffect
        }
        try {
            state = ServerScreenState.Ready(result.resolvedUrl)
            awaitCancellation()
        } finally {
            result.stopper.stop()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val current = state
        if (current is ServerScreenState.Failed) {
            ShellErrorScreen(config = config, mode = kind.label, message = current.message, throwable = current.cause)
        } else {
            ShellBrowserAndroidView(
                config = config,
                webViewRecreationKey = webViewRecreationKey,
                webViewConfig = webViewConfig,
                webViewCallbacks = webViewCallbacks,
                webViewManager = webViewManager,
                swipeRefreshEnabled = swipeRefreshEnabled,
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                onWebViewCreated = onWebViewCreated,
                onWebViewRefUpdated = onWebViewRefUpdated,
                onSurfaceCreated = onBrowserSurfaceCreated,
                initialUrl = (current as? ServerScreenState.Ready)?.url,
                deferInitialNavigation = true
            )
            if (current !is ServerScreenState.Ready) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    WtaLoadingIndicator()
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = kind.progressText(current == ServerScreenState.Preparing),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}

@Composable
fun HtmlFrontendShellMode(
    config: ShellConfig,
    webViewRecreationKey: Int,
    webViewConfig: WebViewConfig,
    webViewCallbacks: WebViewCallbacks,
    webViewManager: com.webtoapp.core.webview.WebViewManager,
    onWebViewCreated: (WebView) -> Unit,
    onBrowserSurfaceCreated: (com.webtoapp.core.engine.BrowserSurface) -> Unit = {},
    onWebViewRefUpdated: (WebView) -> Unit,
    swipeRefreshEnabled: Boolean = false,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activity = context as? ShellActivity
    val startup = remember(context, config) {
        activity?.htmlSiteStartup(config) ?: HtmlShellStartup(context, config)
    }
    DisposableEffect(startup) {
        startup.start(scope)
        onDispose { startup.close() }
    }
    val currentRoute = startup.route
    val playerComposition = androidx.compose.runtime.rememberCompositionContext()
    val nativeVideo = remember(activity, currentRoute, config.htmlConfig.enableJavaScript, playerComposition) {
        if (activity != null && currentRoute is HtmlShellRoute.Ready &&
            currentRoute.nativeVideos.isNotEmpty() && config.htmlConfig.enableJavaScript
        ) PackagedNativeVideoHost(activity, currentRoute.url, currentRoute.nativeVideos, playerComposition) else null
    }
    val nativePdf = remember(context, currentRoute, config.htmlConfig.enableJavaScript) {
        if (currentRoute is HtmlShellRoute.Ready && currentRoute.nativeDocuments.isNotEmpty() &&
            config.htmlConfig.enableJavaScript
        ) PackagedNativePdfHost(context, currentRoute.url, currentRoute.nativeDocuments) else null
    }
    val callbacks = remember(webViewCallbacks, nativePdf, nativeVideo) {
        if (nativePdf == null && nativeVideo == null) webViewCallbacks else object : WebViewCallbacks by webViewCallbacks {
            override fun onPageStarted(url: String?) {
                nativePdf?.cancelBatch()
                nativeVideo?.closeInline()
                webViewCallbacks.onPageStarted(url)
            }
        }
    }
    DisposableEffect(nativeVideo, nativePdf) {
        onDispose {
            nativePdf?.close()
            nativeVideo?.close()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (val route = currentRoute) {
            is HtmlShellRoute.Ready -> ShellLocalFileWebView(
                config = config,
                webViewRecreationKey = webViewRecreationKey,
                webViewConfig = webViewConfig,
                webViewCallbacks = callbacks,
                webViewManager = webViewManager,
                targetUrl = route.url,
                enableJavaScript = config.htmlConfig.enableJavaScript,
                enableLocalStorage = config.htmlConfig.enableLocalStorage,
                disableDiskCache = route.encrypted,
                swipeRefreshEnabled = swipeRefreshEnabled,
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                onWebViewCreated = { view ->
                    com.webtoapp.core.webview.LocalMediaBridge.bindRuntime(view, route.url)
                    startup.prepareWebView(view)
                    if (webViewConfig.pwaOfflineEnabled) {
                        com.webtoapp.core.webview.PwaOfflineSupport.markPackagedSite(view, route.url)
                    }
                    nativeVideo?.attach(view)
                    nativePdf?.attach(view)
                    if (config.appType == "FRONTEND" && !route.encrypted &&
                        !webViewConfig.pwaOfflineEnabled && webViewConfig.proxyMode == "NONE" &&
                        webViewConfig.dnsMode == "SYSTEM" && !webViewConfig.enablePrivateNetworkBridge
                    ) webViewManager.attachLocalResourceServer(view, startup.server)
                    onWebViewCreated(view)
                },
                onWebViewRefUpdated = onWebViewRefUpdated,
                onBrowserSurfaceCreated = onBrowserSurfaceCreated
            )

            HtmlShellRoute.Loading -> {
                var showLoadingUi by remember(startup) { mutableStateOf(false) }
                LaunchedEffect(startup) {
                    delay(600)
                    showLoadingUi = true
                }
                if (showLoadingUi) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        WtaLoadingIndicator()
                    }
                }
            }

            is HtmlShellRoute.Failed -> {
                val error = route.error
                ShellErrorScreen(
                    config = config,
                    mode = "HTML",
                    message = if (error is PortConflictException) "${Strings.portConflictTitle}: ${error.port}"
                        else error.message ?: Strings.serverStartFailed,
                    throwable = error
                )
            }
        }
    }
}

@Composable
fun NodeJsStaticShellMode(
    config: ShellConfig,
    webViewRecreationKey: Int,
    webViewConfig: WebViewConfig,
    webViewCallbacks: WebViewCallbacks,
    webViewManager: com.webtoapp.core.webview.WebViewManager,
    onWebViewCreated: (WebView) -> Unit,
    onBrowserSurfaceCreated: (com.webtoapp.core.engine.BrowserSurface) -> Unit = {},
    onWebViewRefUpdated: (WebView) -> Unit,
    swipeRefreshEnabled: Boolean = false,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {}
) {
    val context = LocalContext.current
    var phase by remember { mutableStateOf("extracting") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var errorThrowable by remember { mutableStateOf<Throwable?>(null) }
    var targetUrl by remember { mutableStateOf<String?>(null) }
    val portOwner = remember(config.packageName, config.siteId) {
        if (config.siteId.isNotBlank()) "${config.packageName}_${config.siteId}" else config.packageName
    }
    val stableHttpPort = remember(portOwner) {
        com.webtoapp.core.webview.LocalHttpServer.stablePortForPackageName(portOwner)
    }
    val httpServer = remember(stableHttpPort) {
        com.webtoapp.core.webview.LocalHttpServer(context, stableHttpPort)
    }

    DisposableEffect(httpServer) {
        onDispose { httpServer.stop() }
    }

    LaunchedEffect(config.versionCode) {
        withContext(Dispatchers.IO) {
            try {
                val siteDir = File(context.filesDir, config.siteDirName.ifBlank { "nodejs_static_site" })
                prepareRuntimeProject(context, config.siteAssetBase.ifBlank { "nodejs_app" }, siteDir)

                phase = "starting"
                val docRoot = findStaticDocumentRoot(siteDir) ?: siteDir
                val resolvedEntry = resolveExtractedHtmlEntry(docRoot, config.nodejsConfig.entryFile)
                val baseUrl = httpServer.start(
                    rootDir = docRoot,
                    owner = portOwner,
                    conflictPolicy = PortManager.ConflictPolicy.AUTO_KILL,
                    preferredPort = stableHttpPort
                )
                targetUrl = buildLocalHttpTargetUrl(baseUrl, resolvedEntry)
                AppLogger.i(
                    "NodeJsStaticShell",
                    "Node static ready (HTTP server): url=$targetUrl, docRoot=${docRoot.absolutePath}, port=$stableHttpPort"
                )
                phase = "ready"
            } catch (e: Exception) {
                AppLogger.e("NodeJsStaticShell", "Node static shell launch failed", e)
                phase = "error"
                errorMsg = e.message ?: Strings.serverStartFailed
                errorThrowable = e
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (phase) {
            "ready" -> {
                val url = targetUrl ?: return@Box
                ShellLocalFileWebView(
                    config = config,
                    webViewRecreationKey = webViewRecreationKey,
                    webViewConfig = webViewConfig,
                    webViewCallbacks = webViewCallbacks,
                    webViewManager = webViewManager,
                    targetUrl = url,
                    enableJavaScript = true,
                    enableLocalStorage = true,
                    swipeRefreshEnabled = swipeRefreshEnabled,
                    isRefreshing = isRefreshing,
                    onRefresh = onRefresh,
                    onWebViewCreated = { view ->
                        com.webtoapp.core.webview.LocalMediaBridge.bindRuntime(view, url)
                        onWebViewCreated(view)
                    },
                    onWebViewRefUpdated = onWebViewRefUpdated,
                    onBrowserSurfaceCreated = onBrowserSurfaceCreated
                )
            }

            "extracting", "starting" -> {
                var showLoadingUi by remember { mutableStateOf(false) }
                LaunchedEffect(phase) {
                    delay(600)
                    showLoadingUi = true
                }
                if (showLoadingUi) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        WtaLoadingIndicator()
                    }
                }
            }

            "error" -> {
                ShellErrorScreen(
                    config = config,
                    mode = "Node.js (static)",
                    message = errorMsg ?: Strings.serverStartFailed,
                    throwable = errorThrowable
                )
            }
        }
    }
}

internal fun buildLocalHttpTargetUrl(baseUrl: String, relativePath: String): String {
    val normalizedPath = relativePath.removePrefix("/").ifBlank { "index.html" }
    return "$baseUrl/${Uri.encode(normalizedPath, "/")}"
}
