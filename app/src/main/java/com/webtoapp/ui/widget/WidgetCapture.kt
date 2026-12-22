package com.webtoapp.ui.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.view.View
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.webtoapp.util.BoundedBitmaps.toBoundedBitmap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.math.roundToInt

internal fun webAddress(input: String): String? {
    val address = input.trim().let { if ("://" in it) it else "https://$it" }
    val uri = Uri.parse(address)
    return address.takeIf {
        uri.scheme in setOf("https", "http") && !uri.host.isNullOrBlank() && uri.userInfo == null &&
            it.none { c -> c.isWhitespace() || c == '\\' }
    }
}

internal suspend fun readWidgetHtml(context: Context, uri: Uri): String = withContext(Dispatchers.IO) {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(16384)
    val input = context.contentResolver.openInputStream(uri) ?: throw IOException()
    input.use {
        while (true) {
            val size = it.read(buffer)
            if (size < 0) break
            if (size + output.size() > 4 * 1024 * 1024) throw IOException()
            output.write(buffer, 0, size)
        }
    }
    output.toString("UTF-8").also { if (it.isBlank()) throw IOException() }
}

internal suspend fun readWidgetPhoto(context: Context, uri: Uri): Bitmap {
    val request = ImageRequest.Builder(context).data(uri).allowHardware(false).size(1600, 1600).build()
    val result = context.imageLoader.execute(request) as? SuccessResult ?: throw IOException()
    return result.drawable.toBoundedBitmap(1600) ?: throw IOException()
}

private fun localUrl(layer: WidgetLayer) = "https://${layer.id}.invalid/index.html"

internal fun widgetBrowser(context: Context, layer: WidgetLayer, html: String?, loaded: (Boolean?) -> Unit): WebView {
    return WebView(context).apply {
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowContentAccess = false
            allowFileAccess = false
            mediaPlaybackRequiresUserGesture = true
            setSupportZoom(false)
        }
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false
        webViewClient = object : WebViewClient() {
            private var failed = false

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                if (html == null || request.url.toString() != localUrl(layer)) return null
                return WebResourceResponse("text/html", "UTF-8", html.byteInputStream())
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                webAddress(request.url.toString()) == null || request.url.scheme !in setOf("http", "https")

            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                failed = false
                loaded(null)
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) {
                    failed = true
                    loaded(false)
                }
            }

            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                if (request.isForMainFrame && response.statusCode >= 400) {
                    failed = true
                    loaded(false)
                }
            }

            override fun onPageFinished(view: WebView, url: String) {
                if (!failed && url != "about:blank") loaded(true)
            }
        }
    }
}

internal fun WebView.displaySource(layer: WidgetLayer) {
    if (layer.kind == SourceKind.HTML) {
        loadUrl(localUrl(layer))
    } else {
        loadUrl(requireNotNull(webAddress(layer.url)))
    }
}

internal fun WebView.snapshot(): Bitmap {
    require(width > 0 && height > 0)
    val scale = minOf(1f, 1600f / maxOf(width, height))
    val bitmap = Bitmap.createBitmap((width * scale).roundToInt().coerceAtLeast(1),
        (height * scale).roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.scale(scale, scale)
    canvas.translate(-scrollX.toFloat(), -scrollY.toFloat())
    draw(canvas)
    return bitmap
}

internal suspend fun recapture(
    context: Context, layer: WidgetLayer, html: String?, waitSeconds: Int
): Bitmap? = withContext(Dispatchers.Main.immediate) {
    val ready = CompletableDeferred<Boolean>()
    var failed = false
    val web = widgetBrowser(context.applicationContext, layer, html) {
        failed = it != true
        if (it != null) ready.complete(it)
    }
    try {
        val width = layer.viewportWidth
        val height = layer.viewportHeight
        web.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        web.layout(0, 0, width, height)
        web.displaySource(layer)
        val loaded = withTimeoutOrNull(20000L) { ready.await() }
        if (loaded != true) return@withContext null
        delay(waitSeconds * 500L)
        web.scrollTo(layer.scrollX, layer.scrollY)
        delay(waitSeconds * 500L)
        web.scrollTo(layer.scrollX, layer.scrollY)
        if (failed || web.contentHeight <= 0 || web.scrollY + 4 < layer.scrollY) null else web.snapshot()
    } finally {
        web.stopLoading()
        web.destroy()
    }
}
