package com.webtoapp.ui.webview

import com.webtoapp.core.apkbuilder.previewCleartextPolicy
import com.webtoapp.core.webview.blockedCleartextResponse
import com.webtoapp.core.i18n.Strings
import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.webtoapp.core.agent.tool.builtin.PreviewScript
import com.webtoapp.core.webview.LocalHttpServer
import com.webtoapp.core.webview.SiteWebProfiles
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.PortConflictMode
import com.webtoapp.data.model.WebApp
import java.io.File
import kotlin.coroutines.resume
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

class PreviewSessions : AutoCloseable {
    internal class Live(val sessionId: String, val view: WebView)
    internal data class Result(val url: String, val title: String?, val script: String?, val snapshot: String)
    private data class Target(val sessionId: String, val appId: Long?, val revision: Long?, val url: String)
    private val owner = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val serial = Mutex()
    private val _live = MutableStateFlow<Live?>(null)
    internal val live = _live.asStateFlow()
    private var page: Page? = null
    private var expiry: Job? = null
    private var cleanup: Job? = null
    internal val approvedScripts = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    @Volatile private var closed = false

    internal suspend fun inspect(
        context: Context,
        sessionId: String,
        app: WebApp?,
        url: String,
        script: String,
        waitMs: Int,
        reload: Boolean
    ): Result = withContext(Dispatchers.Main.immediate) {
        serial.withLock {
            check(!closed)
            expiry?.cancel()
            val target = Target(sessionId, app?.id, app?.updatedAt, if (app == null) url else "")
            try {
                withTimeoutOrNull(30_000) {
                    val current = page?.takeIf { it.target == target }?.also {
                        if (reload) it.load()
                    } ?: run {
                        discard()
                        cleanup?.join()
                        check(!closed)
                        val fresh = Page(target, context.applicationContext)
                        page = fresh
                        fresh.prepare(app)
                        check(page === fresh && !closed)
                        fresh.load()
                        _live.value = Live(sessionId, fresh.view)
                        fresh
                    }
                    current.awaitPage()
                    val report = if (script.isBlank()) null else {
                        val raw = current.evaluate(PreviewScript.wrap(script))
                        PreviewScript.truncate(PreviewScript.unwrap(raw).ifBlank { "(no result)" })
                    }
                    delay(waitMs.coerceIn(0, PreviewScript.MAX_WAIT_MS).toLong())
                    current.awaitPage()
                    val raw = current.evaluate(PreviewScript.snapshot())
                    val snapshot = PreviewScript.unwrap(raw)
                    check(snapshot.isNotBlank()) { "Preview snapshot unavailable" }
                    Result(current.view.url.orEmpty(), current.view.title, report, PreviewScript.truncate(snapshot))
                } ?: error("Preview timed out after 30 seconds")
            } catch (e: Throwable) {
                discard()
                throw e
            } finally {
                if (page != null) expiry = owner.launch {
                    do {
                        delay(120_000)
                    } while (page?.view?.isAttachedToWindow == true)
                    serial.withLock { discard() }
                }
            }
        }
    }

    private inner class Page(val target: Target, private val context: Context) {
        val view = WebView(context)
        private var ready = CompletableDeferred<Unit>()
        private lateinit var initialUrl: String
        private var server: AutoCloseable? = null

        @SuppressLint("SetJavaScriptEnabled")
        suspend fun prepare(app: WebApp?) {
            check(app?.webViewConfig?.javaScriptEnabled != false && app?.htmlConfig?.enableJavaScript != false) {
                "JavaScript is disabled for this app"
            }
            check(app?.activationEnabled != true && app?.webViewConfig?.antiCapture != true &&
                app?.apkExportConfig?.isolationConfig?.enabled != true) { "This protected app requires manual preview" }
            app?.apkExportConfig?.networkTrustConfig?.let {
                check(!it.trustUserCa && it.trustSystemCa && it.customCaCertificates.isEmpty()) {
                    "This certificate policy requires manual preview"
                }
            }
            initialUrl = withContext(Dispatchers.IO) {
                when {
                    app == null -> target.url
                    app.appType == AppType.WEB -> app.url
                    app.appType == AppType.MULTI_WEB -> app.multiWebConfig?.sites
                        ?.firstOrNull { it.enabled && it.url.isNotBlank() }?.url ?: error("No web entry")
                    app.appType == AppType.HTML || app.appType == AppType.FRONTEND -> htmlUrl(app)
                    app.appType.hasPreviewServer() -> {
                        if (app.appType == AppType.WORDPRESS) {
                            val id = app.wordpressConfig?.projectId.orEmpty()
                            check(id.isNotEmpty() && File(com.webtoapp.core.wordpress.WordPressManager.getProjectDir(context, id),
                                "wp-includes/version.php").isFile) { "Finish WordPress setup manually first" }
                        }
                        val policy = PortConflictMode.ALERT
                        val project = app.copy(
                            phpAppConfig = app.phpAppConfig?.copy(portConflictMode = policy),
                            nodejsConfig = app.nodejsConfig?.copy(portConflictMode = policy),
                            pythonAppConfig = app.pythonAppConfig?.copy(portConflictMode = policy),
                            goAppConfig = app.goAppConfig?.copy(portConflictMode = policy),
                            wordpressConfig = app.wordpressConfig?.copy(portConflictMode = policy)
                        )
                        val runtime = PreviewServerSession(context, project, {}, {})
                        server = runtime
                        runtime.start() ?: error("Start the project manually to finish setup")
                    }
                    else -> error("No web preview for this app type")
                }
            }
            check(initialUrl.toHttpUrlOrNull() != null) { "Expected an HTTP or HTTPS preview" }
            val cleartext = app?.previewCleartextPolicy()
            check(cleartext?.permits(initialUrl) != false) { Strings.cleartextBlocked }
            SiteWebProfiles.applyTo(view, if (target.sessionId == "mcp") "agent_mcp" else "agent_preview")
            view.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = app?.webViewConfig?.domStorageEnabled != false && app?.htmlConfig?.enableLocalStorage != false
                allowFileAccess = false
                allowContentAccess = false
                mediaPlaybackRequiresUserGesture = true
                javaScriptCanOpenWindowsAutomatically = false
                cacheMode = WebSettings.LOAD_NO_CACHE
                useWideViewPort = true
                loadWithOverviewMode = true
                setSupportMultipleWindows(true)
            }
            view.setDownloadListener { _, _, _, _, _ -> }
            view.webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) =
                    if (cleartext?.permits(request.url.toString()) == false) blockedCleartextResponse() else null

                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                    request.url.scheme !in setOf("http", "https") || cleartext?.permits(request.url.toString()) == false

                @Deprecated("API 23")
                override fun shouldOverrideUrlLoading(view: WebView, url: String) = url.toHttpUrlOrNull() == null || cleartext?.permits(url) == false

                override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                    if (url != null && cleartext?.permits(url) == false) {
                        view.stopLoading()
                        ready.completeExceptionally(IllegalStateException(Strings.cleartextBlocked))
                        return
                    }
                    if (ready.isCompleted) ready = CompletableDeferred()
                }

                override fun onPageFinished(view: WebView, url: String?) {
                    if (url == view.url && url != "about:blank") ready.complete(Unit)
                }

                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (request.isForMainFrame) ready.completeExceptionally(IllegalStateException(error.description.toString()))
                }

                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    if (page === this@Page) discard()
                    return true
                }
            }
            val metrics = context.resources.displayMetrics
            val width = metrics.widthPixels.coerceAtLeast(1)
            val height = metrics.heightPixels.coerceAtLeast(1)
            view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
            view.layout(0, 0, width, height)
        }

        private fun htmlUrl(app: WebApp): String {
            val config = requireNotNull(app.htmlConfig)
            val projects = File(context.filesDir, "html_projects").canonicalFile
            val root = File(projects, config.projectId).canonicalFile
            val entry = config.getValidEntryFile().trimStart('/').ifBlank { "index.html" }
            val file = File(root, entry).canonicalFile
            check(root.parentFile == projects && file.path.startsWith(root.path + File.separator) && file.isFile) {
                "HTML project entry unavailable"
            }
            val http = LocalHttpServer(context)
            server = AutoCloseable { http.stop() }
            val base = http.start(root, app.webViewConfig.enableCrossOriginIsolation, "Agent preview")
            return "$base/${Uri.encode(entry, "/")}"
        }

        fun load() {
            if (ready.isCompleted) ready = CompletableDeferred()
            view.loadUrl(initialUrl)
        }

        suspend fun awaitPage() {
            ready.await()
            check(page === this && !closed)
        }

        suspend fun evaluate(script: String): String? = suspendCancellableCoroutine { cont ->
            view.evaluateJavascript(script) { value -> if (cont.isActive) cont.resume(value) }
        }

        fun release() {
            ready.completeExceptionally(IllegalStateException("Preview closed"))
            (view.parent as? ViewGroup)?.removeView(view)
            view.destroy()
        }

        fun stopServer() = server?.close()
    }

    private fun discard() {
        val old = page ?: return
        page = null
        _live.value = null
        old.release()
        cleanup = owner.launch(Dispatchers.IO) {
            runCatching { old.stopServer() }.onFailure {
                com.webtoapp.core.logging.AppLogger.w("AgentPreview", "Failed to stop preview backend", it)
            }
        }
    }

    internal fun leave(sessionId: String) {
        owner.launch {
            serial.withLock {
                approvedScripts.removeAll { it.startsWith("$sessionId|") }
                if (page?.target?.sessionId == sessionId) {
                    expiry?.cancel()
                    discard()
                }
            }
        }
    }

    override fun close() {
        closed = true
        owner.launch {
            serial.withLock {
                discard()
                cleanup?.join()
                approvedScripts.clear()
            }
            owner.cancel()
        }
    }
}
