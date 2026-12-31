package com.webtoapp.ui.codepreview

import com.webtoapp.ui.components.WorkspaceDialog
import com.webtoapp.ui.design.WtaLineViewer
import androidx.compose.ui.text.style.TextOverflow
import com.webtoapp.data.model.shortenForBrowserChrome
import com.webtoapp.ui.shared.configureEdgeToEdge
import androidx.compose.ui.graphics.toArgb
import com.webtoapp.ui.screens.TaskProgressBar
import com.webtoapp.ui.shell.ConsoleLogEntry
import com.webtoapp.ui.shell.ConsoleLevel
import com.webtoapp.ui.shell.ConsolePanel
import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.webkit.*
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import androidx.webkit.WebViewAssetLoader
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.WtaFadeIn
import com.webtoapp.ui.design.WtaFadeOut
import com.webtoapp.ui.appearance.HostAppearanceTheme
import java.io.File
import java.util.*

private const val CONSOLE_LOG_CAP = 500

class HtmlPreviewActivity : ComponentActivity() {

    companion object {
        const val EXTRA_FILE_PATH = "extra_file_path"
        const val EXTRA_HTML_CONTENT = "extra_html_content"
        const val EXTRA_TITLE = "extra_title"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val filePath = intent.getStringExtra(EXTRA_FILE_PATH)
        val htmlContent = intent.getStringExtra(EXTRA_HTML_CONTENT)
        val title = intent.getStringExtra(EXTRA_TITLE) ?: Strings.preview

        setContent {
            HostAppearanceTheme { _ ->
                val background = MaterialTheme.colorScheme.surface.toArgb()
                LaunchedEffect(background) { configureEdgeToEdge(background) }
                HtmlPreviewScreen(
                    filePath = filePath,
                    htmlContent = htmlContent,
                    title = title,
                    onBack = { finish() }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HtmlPreviewScreen(
    filePath: String?,
    htmlContent: String?,
    title: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var isLoading by remember { mutableStateOf(true) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var currentUrl by remember { mutableStateOf("") }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var showDevTools by remember { mutableStateOf(false) }
    var consoleMessages by remember { mutableStateOf<List<ConsoleLogEntry>>(emptyList()) }
    var isDevToolsExpanded by remember { mutableStateOf(false) }
    var showSourceDialog by remember { mutableStateOf(false) }
    var sourceCode by remember { mutableStateOf("") }

    LaunchedEffect(filePath, htmlContent) {
        sourceCode = when {
            filePath != null -> kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                try { File(filePath).readText() } catch (e: java.io.IOException) { Strings.htmlCannotReadFile }
                catch (e: SecurityException) { Strings.htmlCannotReadFile }
            }
            htmlContent != null -> htmlContent
            else -> ""
        }
    }

    val pageColor = MaterialTheme.colorScheme.surfaceContainerLowest
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(title, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (currentUrl.isNotEmpty()) {
                            Text(
                                currentUrl.shortenForBrowserChrome().removePrefix("appassets.androidplatform.net/"),
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.Close, Strings.close)
                    }
                },
                actions = {

                    IconButton(shapes = IconButtonDefaults.shapes(), onClick = { showSourceDialog = true }) {
                        Icon(Icons.Outlined.Description, Strings.viewSourceCode)
                    }

                    IconButton(shapes = IconButtonDefaults.shapes(), onClick = { webView?.reload() }) {
                        Icon(Icons.Default.Refresh, Strings.refresh)
                    }

                    FilledTonalIconToggleButton(checked = showDevTools, onCheckedChange = { showDevTools = it },
                        shapes = IconButtonDefaults.toggleableShapes()) {
                        BadgedBox(
                            badge = {
                                if (consoleMessages.any { it.level == ConsoleLevel.ERROR }) {
                                    Badge { Text("!") }
                                }
                            }
                        ) {
                            Icon(
                                if (showDevTools) Icons.Filled.Code else Icons.Outlined.Code,
                                Strings.developerTools
                            )
                        }
                    }

                    if (filePath != null) IconButton(onClick = {
                        filePath.let { path ->
                            try {
                                val file = File(path)
                                val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                                    FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        file
                                    )
                                } else {
                                    Uri.fromFile(file)
                                }
                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(uri, "text/html")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(Intent.createChooser(intent, Strings.chooseBrowser))
                            } catch (e: Exception) {
                                Toast.makeText(context, "${Strings.cannotOpenInBrowser}: ${e.message}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }) {
                        Icon(Icons.Outlined.OpenInBrowser, Strings.openInBrowser)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {

            if (isLoading) {
                TaskProgressBar(loadProgress / 100f)
            }

            Box(modifier = Modifier.weight(weight = 1f, fill = true)) {
                val activity = context as? ComponentActivity
                val lifecycleScope = activity?.lifecycleScope

                AndroidView(
                    factory = { ctx ->
                        com.webtoapp.core.webview.WtaWebView(ctx).apply {
                            webView = this

                            setBackgroundColor(pageColor.toArgb())

                            try {
                                if (com.webtoapp.BuildConfig.DEBUG) {
                                    WebView.setWebContentsDebuggingEnabled(true)
                                }
                            } catch (_: Throwable) {  }

                            lifecycleScope?.let { scope ->
                                val downloadBridge = com.webtoapp.core.webview.DownloadBridge(
                                    ctx,
                                    scope,
                                    currentPageUrl = { url }
                                )
                                addJavascriptInterface(downloadBridge, com.webtoapp.core.webview.DownloadBridge.JS_INTERFACE_NAME)

                                val printBridge = com.webtoapp.core.webview.PrintBridge(
                                    context = ctx,
                                    scope = scope,
                                    webViewProvider = { this }
                                )
                                addJavascriptInterface(printBridge, com.webtoapp.core.webview.PrintBridge.JS_INTERFACE_NAME)
                            }

                            val projectRoot: File? = filePath?.let { File(it).parentFile }
                            val assetLoader = WebViewAssetLoader.Builder()
                                .setDomain("appassets.androidplatform.net")
                                .apply {
                                    if (projectRoot != null && projectRoot.isDirectory) {
                                        addPathHandler(
                                            "/local/",
                                            WebViewAssetLoader.InternalStoragePathHandler(ctx, projectRoot)
                                        )
                                    }
                                }
                                .build()

                            setupWebView(
                                assetLoader = assetLoader,
                                onProgressChanged = { progress ->
                                    loadProgress = progress
                                    isLoading = progress < 100
                                },
                                onPageStarted = { url ->
                                    currentUrl = url
                                    isLoading = true
                                },
                                onPageFinished = {
                                    isLoading = false
                                },
                                onConsoleMessage = { entry ->
                                    consoleMessages = (consoleMessages + entry).takeLast(CONSOLE_LOG_CAP)
                                }
                            )

                            when {
                                filePath != null -> {
                                    val file = File(filePath)

                                    val url = "https://appassets.androidplatform.net/local/${file.name}"
                                    loadUrl(url)
                                }
                                htmlContent != null -> {

                                    loadDataWithBaseURL(
                                        "https://appassets.androidplatform.net/inline/",
                                        htmlContent,
                                        "text/html",
                                        "UTF-8",
                                        null
                                    )
                                }
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .background(pageColor)
                )
            }

            AnimatedVisibility(
                visible = showDevTools,
                enter = slideInVertically(animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(), initialOffsetY = { it }) + WtaFadeIn,
                exit = slideOutVertically(animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(), targetOffsetY = { it }) + WtaFadeOut
            ) {
                ConsolePanel(
                    consoleMessages = consoleMessages,
                    isExpanded = isDevToolsExpanded,
                    onExpandToggle = { isDevToolsExpanded = !isDevToolsExpanded },
                    onClear = { consoleMessages = emptyList() },
                    onRunScript = { script ->
                        webView?.evaluateJavascript(script) { result ->
                            consoleMessages = (consoleMessages + ConsoleLogEntry(
                                level = ConsoleLevel.LOG,
                                message = "=> $result",
                                source = "eval",
                                lineNumber = 0,
                                timestamp = System.currentTimeMillis()
                            )).takeLast(CONSOLE_LOG_CAP)
                        }
                    },
                    onClose = { showDevTools = false },
                    modifier = Modifier.imePadding()
                )
            }
        }
    }

    if (showSourceDialog) {
        SourceCodeDialog(
            sourceCode = sourceCode,
            onDismiss = { showSourceDialog = false }
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun WebView.setupWebView(
    assetLoader: WebViewAssetLoader,
    onProgressChanged: (Int) -> Unit,
    onPageStarted: (String) -> Unit,
    onPageFinished: () -> Unit,
    onConsoleMessage: (ConsoleLogEntry) -> Unit
) {
    settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        allowFileAccess = true
        allowContentAccess = true
        loadWithOverviewMode = true
        useWideViewPort = true
        builtInZoomControls = true
        displayZoomControls = false
        setSupportZoom(true)

        mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW

        @Suppress("DEPRECATION")
        allowFileAccessFromFileURLs = true
        @Suppress("DEPRECATION")
        allowUniversalAccessFromFileURLs = true

        javaScriptCanOpenWindowsAutomatically = true

        databaseEnabled = true

        mediaPlaybackRequiresUserGesture = false
    }

    webViewClient = object : WebViewClient() {
        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            super.onPageStarted(view, url, favicon)
            url?.let { onPageStarted(it) }
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            super.onPageFinished(view, url)
            onPageFinished()

            view?.evaluateJavascript(com.webtoapp.core.webview.DownloadBridge.getInjectionScript(), null)
            view?.evaluateJavascript(com.webtoapp.core.webview.PrintBridge.getInjectionScript(), null)
        }

        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
            return false
        }

        override fun shouldInterceptRequest(
            view: WebView?,
            request: WebResourceRequest?
        ): WebResourceResponse? {
            val url = request?.url ?: return null
            return assetLoader.shouldInterceptRequest(url)
        }
    }

    webChromeClient = object : WebChromeClient() {
        override fun onProgressChanged(view: WebView?, newProgress: Int) {
            super.onProgressChanged(view, newProgress)
            onProgressChanged(newProgress)
        }

        override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
            consoleMessage?.let {
                val level = when (it.messageLevel()) {
                    ConsoleMessage.MessageLevel.ERROR -> ConsoleLevel.ERROR
                    ConsoleMessage.MessageLevel.WARNING -> ConsoleLevel.WARNING
                    ConsoleMessage.MessageLevel.LOG -> ConsoleLevel.LOG
                    ConsoleMessage.MessageLevel.DEBUG -> ConsoleLevel.DEBUG
                    else -> ConsoleLevel.INFO
                }
                onConsoleMessage(ConsoleLogEntry(
                    level = level,
                    message = it.message(),
                    source = it.sourceId() ?: "unknown",
                    lineNumber = it.lineNumber(),
                    timestamp = System.currentTimeMillis()
                ))
            }
            return true
        }

        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
            super.onShowCustomView(view, callback)
        }

        override fun onHideCustomView() {
            super.onHideCustomView()
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SourceCodeDialog(sourceCode: String, onDismiss: () -> Unit) {
    WorkspaceDialog(onDismissRequest = onDismiss) {
        WtaLineViewer(sourceCode, Strings.sourceCode, onDismiss, Modifier.fillMaxSize())
    }
}
