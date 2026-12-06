package com.webtoapp.ui.shell

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.webkit.WebView
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.webtoapp.core.logging.AppLogger
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal data class PdfThumbnailBatch(val document: String, val pages: List<Int>, val edge: Int) {
    companion object {
        fun decode(request: JsonObject): PdfThumbnailBatch {
            val document = request.get("document").takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString
            require(!document.isNullOrBlank() && document.length <= 64)
            val pages = request.getAsJsonArray("pages").map { requireNotNull(it.toString().toIntOrNull()) }
            require(pages.size in 1..16 && pages.all { it >= 0 } && pages.distinct().size == pages.size)
            val edge = request.get("edge")?.let { requireNotNull(it.toString().toIntOrNull()) } ?: 256
            require(edge in 96..480)
            return PdfThumbnailBatch(document, pages, edge)
        }
    }
}

internal class PackagedNativePdfHost(
    context: Context,
    routeUrl: String,
    private val documents: Map<String, String>,
) {
    private val appContext = context.applicationContext
    private val origin = Uri.parse(routeUrl).let { "${it.scheme}://${it.encodedAuthority}" }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var view: WebView? = null
    private var activeJob: Job? = null
    private var activeId: Int? = null

    fun attach(webView: WebView) {
        if (view === webView ||
            !WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER) ||
            !WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_ARRAY_BUFFER)
        ) return
        close()
        WebViewCompat.addWebMessageListener(webView, CHANNEL, setOf(origin)) { sender, message, source, mainFrame, reply ->
            if (sender !== view || !mainFrame || source.toString().trimEnd('/') != origin ||
                message.type != WebMessageCompat.TYPE_STRING
            ) return@addWebMessageListener
            val data = message.data?.takeIf { it.length <= 2048 } ?: return@addWebMessageListener
            receive(data, reply)
        }
        view = webView
    }

    fun cancelBatch() {
        activeJob?.cancel()
    }

    fun close() {
        cancelBatch()
        view?.let { WebViewCompat.removeWebMessageListener(it, CHANNEL) }
        view = null
    }

    private fun receive(data: String, reply: JavaScriptReplyProxy) {
        val request = try {
            JsonParser.parseString(data).asJsonObject
        } catch (_: RuntimeException) {
            reply.status("invalid", 0)
            return
        }
        val id = request.get("id")?.toString()?.toIntOrNull()?.takeIf { it > 0 }
        if (id == null) {
            reply.status("invalid", 0)
            return
        }
        if (request.get("cancel")?.toString() == "true") {
            if (id == activeId) cancelBatch()
            return
        }
        val batch = try {
            PdfThumbnailBatch.decode(request)
        } catch (_: RuntimeException) {
            reply.status("invalid", id)
            return
        }
        val path = documents[batch.document]
        if (path == null) {
            reply.status("unavailable", id)
            return
        }
        if (activeJob?.isCompleted == false) {
            reply.status("busy", id)
            return
        }
        activeId = id
        activeJob = scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    render(path, batch, id) { bytes ->
                        withContext(Dispatchers.Main.immediate) { reply.postMessage(bytes) }
                    }
                }
                reply.status("completed", id)
            } catch (error: CancellationException) {
                reply.status("cancelled", id)
                throw error
            } catch (error: Exception) {
                AppLogger.w("PackagedNativePdf", "PDF thumbnail rendering failed", error)
                reply.status("error", id)
            } finally {
                activeId = null
            }
        }
    }

    private suspend fun render(path: String, batch: PdfThumbnailBatch, id: Int, emit: suspend (ByteArray) -> Unit) {
        val file = File.createTempFile("wta_pdf_", ".pdf", appContext.cacheDir)
        try {
            appContext.assets.open(path).use { input ->
                file.outputStream().buffered().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var copied = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        copied += count
                        require(copied <= MAX_PDF_BYTES)
                        output.write(buffer, 0, count)
                    }
                }
            }
            val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = try {
                PdfRenderer(descriptor)
            } catch (error: Exception) {
                descriptor.close()
                throw error
            }
            renderer.use {
                file.delete()
                require(batch.pages.all { it < renderer.pageCount })
                for (index in batch.pages) {
                    currentCoroutineContext().ensureActive()
                    val thumbnail = renderer.openPage(index).use { page -> thumbnail(page, batch.edge, id, index) }
                    emit(thumbnail)
                }
            }
        } finally {
            file.delete()
        }
    }

    private fun thumbnail(page: PdfRenderer.Page, edge: Int, id: Int, index: Int): ByteArray {
        val scale = edge.toFloat() / maxOf(page.width, page.height)
        val width = maxOf(1, (page.width * scale).roundToInt())
        val height = maxOf(1, (page.height * scale).roundToInt())
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            val output = ByteArrayOutputStream()
            output.write(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putInt(id).putInt(index).array())
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
            return output.toByteArray()
        } finally {
            bitmap.recycle()
        }
    }

    private fun JavaScriptReplyProxy.status(event: String, id: Int) {
        postMessage(JSONObject().put("event", event).put("id", id).toString())
    }

    private companion object {
        const val CHANNEL = "WebToAppNativePdf"
        const val MAX_PDF_BYTES = 64L * 1024 * 1024
    }
}
