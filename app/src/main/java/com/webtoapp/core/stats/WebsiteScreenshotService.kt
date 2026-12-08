package com.webtoapp.core.stats

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import android.view.View
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebSettings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.data.model.WebApp
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume

class WebsiteScreenshotService(private val context: Context) {

    companion object {
        private const val TAG = "WebsiteScreenshot"
        private const val SCREENSHOT_DIR = "screenshots"
        private const val SCREENSHOT_WIDTH = 540
        private const val SCREENSHOT_HEIGHT = 960
        private const val THUMBNAIL_QUALITY = 80
        private const val LOAD_TIMEOUT_MS = 20_000L
        private const val RENDER_DELAY_MS = 2000L
        private const val STYLE_SCRIPT_TIMEOUT_MS = 5_000L

        private var slowDrawEnabled = false

        @Volatile
        private var INSTANCE: WebsiteScreenshotService? = null

        fun getInstance(context: Context): WebsiteScreenshotService {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: WebsiteScreenshotService(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    private val screenshotDir: File by lazy {
        File(context.filesDir, SCREENSHOT_DIR).also { it.mkdirs() }
    }

    // Captures run an offscreen WebView on the main thread and take seconds each;
    // serialize so list auto-capture and manual taps queue instead of piling up.
    private val captureMutex = Mutex()

    suspend fun captureScreenshot(appId: Long, url: String, app: WebApp? = null): String? = captureMutex.withLock {
        captureScreenshotLocked(appId, url, app)
    }

    fun getScreenshotPath(appId: Long): String {
        return File(screenshotDir, "app_${appId}.webp").absolutePath
    }

    fun hasScreenshot(appId: Long): Boolean {
        return File(getScreenshotPath(appId)).exists()
    }

    private suspend fun captureScreenshotLocked(appId: Long, url: String, app: WebApp?): String? {
        val scheme = android.net.Uri.parse(url).scheme?.lowercase(java.util.Locale.ROOT)
        if (scheme != "http" && scheme != "https" && scheme != "file") {
            val invalidUrlMessage = "service skipped invalid url: appId=$appId, url=$url"
            AppLogger.i("ScreenshotFlow", invalidUrlMessage)
            Log.i("ScreenshotFlow", invalidUrlMessage)
            return null
        }

        // Rule parsing and plugin reads overlap the page load. A miss still
        // captures the raw page; the card must not fail closed.
        return coroutineScope {
        val styles = app?.let {
            async(Dispatchers.IO) {
                runCatching { PreparedThumbnailStyles.prepare(context, it) }
                    .onFailure { error ->
                        AppLogger.w(TAG, "Thumbnail styles skipped: ${error.message}")
                    }
                    .getOrNull()
            }
        }

        withContext(Dispatchers.Main) {

            try {
                val startMessage = "service start: appId=$appId, url=$url"
                AppLogger.i("ScreenshotFlow", startMessage)
                Log.i("ScreenshotFlow", startMessage)
                val isFileUrl = scheme == "file"

                if (!slowDrawEnabled) {
                    try {
                        WebView.enableSlowWholeDocumentDraw()
                        slowDrawEnabled = true
                    } catch (_: Exception) {}
                }

                val pageLoaded = CompletableDeferred<Boolean>()

                val webView = WebView(context).apply {
                    setBackgroundColor(android.graphics.Color.WHITE)
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        loadWithOverviewMode = true
                        useWideViewPort = true
                        allowFileAccess = true
                        allowContentAccess = true
                        allowFileAccessFromFileURLs = isFileUrl
                        allowUniversalAccessFromFileURLs = isFileUrl
                        setSupportZoom(false)
                        cacheMode = WebSettings.LOAD_DEFAULT
                        blockNetworkImage = false
                        loadsImagesAutomatically = true
                        mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        userAgentString = "Mozilla/5.0 (Linux; Android 15; Pixel 9 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                    }
                }

                webView.measure(
                    View.MeasureSpec.makeMeasureSpec(SCREENSHOT_WIDTH, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(SCREENSHOT_HEIGHT, View.MeasureSpec.EXACTLY)
                )
                webView.layout(0, 0, SCREENSHOT_WIDTH, SCREENSHOT_HEIGHT)

                webView.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, loadUrl: String?) {
                        super.onPageFinished(view, loadUrl)
                        val finishedMessage = "service page finished: appId=$appId, loadUrl=$loadUrl"
                        AppLogger.i("ScreenshotFlow", finishedMessage)
                        Log.i("ScreenshotFlow", finishedMessage)
                        if (pageLoaded.isActive) {
                            pageLoaded.complete(true)
                        }
                    }

                    override fun onReceivedError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        error: WebResourceError?
                    ) {
                        super.onReceivedError(view, request, error)
                        if (request?.isForMainFrame != true) return
                        val failingUrl = request.url?.toString()
                        val description = error?.description?.toString()
                        AppLogger.w(TAG, "页面加载出错: $failingUrl → $description")
                        val errorMessage = "service page error: appId=$appId, code=${error?.errorCode}, failingUrl=$failingUrl, description=$description"
                        AppLogger.i("ScreenshotFlow", errorMessage)
                        Log.i("ScreenshotFlow", errorMessage)
                        if (pageLoaded.isActive) {
                            pageLoaded.complete(false)
                        }
                    }
                }

                AppLogger.d(TAG, "开始加载: $url")
                val loadMessage = "service loadUrl: appId=$appId, url=$url"
                AppLogger.i("ScreenshotFlow", loadMessage)
                Log.i("ScreenshotFlow", loadMessage)
                webView.loadUrl(url)

                val loadCompleted = withTimeoutOrNull(LOAD_TIMEOUT_MS) {
                    pageLoaded.await()
                }
                val waitMessage = "service wait finished: appId=$appId, pageLoaded=$loadCompleted"
                AppLogger.i("ScreenshotFlow", waitMessage)
                Log.i("ScreenshotFlow", waitMessage)

                if (loadCompleted == false) {
                    val skipMessage = "service capture skipped: appId=$appId, url=$url, reason=main frame load failed"
                    AppLogger.w("ScreenshotFlow", skipMessage)
                    Log.w("ScreenshotFlow", skipMessage)
                    destroyWebView(webView)
                    return@withContext null
                }

                val pageUrl = webView.url?.takeIf { it.isNotBlank() } ?: url
                val styleScript = withContext(Dispatchers.IO) {
                    styles?.await()?.scriptFor(pageUrl).orEmpty()
                }
                if (styleScript.isNotEmpty()) {
                    evaluatePageScript(webView, styleScript)
                }

                delay(RENDER_DELAY_MS)

                val path = doCapture(webView, appId)
                destroyWebView(webView)
                val resultMessage = "service capture finished: appId=$appId, path=$path"
                AppLogger.i("ScreenshotFlow", resultMessage)
                Log.i("ScreenshotFlow", resultMessage)
                path
            } catch (e: Exception) {
                AppLogger.e(TAG, "截图失败: $url → ${e.message}")
                val exceptionMessage = "service exception: appId=$appId, url=$url, error=${e.message}"
                AppLogger.e("ScreenshotFlow", exceptionMessage, e)
                Log.e("ScreenshotFlow", exceptionMessage, e)
                null
            }
        }
        }
    }

    private suspend fun evaluatePageScript(webView: WebView, script: String) {
        try {
            withTimeoutOrNull(STYLE_SCRIPT_TIMEOUT_MS) {
                suspendCancellableCoroutine { cont ->
                    webView.evaluateJavascript(script) {
                        if (cont.isActive) cont.resume(Unit)
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.w(TAG, "Thumbnail style script failed: ${e.message}")
        }
    }

    private fun doCapture(webView: WebView, appId: Long): String? {
        return try {

            webView.measure(
                View.MeasureSpec.makeMeasureSpec(SCREENSHOT_WIDTH, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(SCREENSHOT_HEIGHT, View.MeasureSpec.EXACTLY)
            )
            webView.layout(0, 0, SCREENSHOT_WIDTH, SCREENSHOT_HEIGHT)

            val bitmap = Bitmap.createBitmap(SCREENSHOT_WIDTH, SCREENSHOT_HEIGHT, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bitmap)
            webView.draw(canvas)

            val pixel = bitmap.getPixel(SCREENSHOT_WIDTH / 2, SCREENSHOT_HEIGHT / 2)
            if (pixel == android.graphics.Color.WHITE.toInt()) {
                val pixel2 = bitmap.getPixel(SCREENSHOT_WIDTH / 4, SCREENSHOT_HEIGHT / 4)
                if (pixel2 == android.graphics.Color.WHITE.toInt()) {
                    AppLogger.w(TAG, "截图疑似空白，仍然保存")
                }
            }

            saveBitmap(appId, bitmap)
        } catch (e: Exception) {
            AppLogger.e(TAG, "捕获 Bitmap 失败: ${e.message}")
            null
        }
    }

    private fun destroyWebView(webView: WebView) {
        try {
            webView.stopLoading()
            webView.destroy()
        } catch (_: Exception) {}
    }

    private fun saveBitmap(appId: Long, bitmap: Bitmap): String? {
        return try {
            val file = File(getScreenshotPath(appId))
            FileOutputStream(file).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.WEBP, THUMBNAIL_QUALITY, fos)
                fos.flush()
            }
            bitmap.recycle()
            AppLogger.d(TAG, "截图已保存: ${file.absolutePath} (${file.length()} bytes)")
            file.absolutePath
        } catch (e: Exception) {
            AppLogger.e(TAG, "保存截图失败: ${e.message}")
            bitmap.recycle()
            null
        }
    }

    fun deleteScreenshot(appId: Long) {
        try { File(getScreenshotPath(appId)).delete() } catch (_: Exception) {}
    }

    fun clearAllScreenshots() {
        screenshotDir.listFiles()?.forEach { it.delete() }
    }
}
