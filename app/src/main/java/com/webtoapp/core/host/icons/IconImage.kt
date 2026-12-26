package com.webtoapp.core.host.icons

import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.Xml
import com.caverock.androidsvg.SVG
import com.webtoapp.util.BoundedBitmaps
import okio.ByteString.Companion.decodeBase64
import org.xmlpull.v1.XmlPullParser
import java.net.URLDecoder
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal object IconImage {
    const val LIMIT = 4L * 1024 * 1024
    private const val SIDE = BoundedBitmaps.ICON_MAX_DIMENSION
    private const val SVG_LIMIT = 256 * 1024
    private val literalPercentage = Regex("""(?<=\d)%(?![\da-fA-F]{2})""")
    private val mime = setOf("svg+xml", "png", "apng", "jpeg", "jpg", "webp", "gif", "x-icon", "vnd.microsoft.icon", "ico", "bmp", "avif")
    private val unsupported = setOf("script", "foreignobject", "image", "use", "pattern", "mask", "marker", "textpath", "filter", "animate", "set")

    fun inline(value: String): ByteArray? {
        val comma = value.indexOf(',')
        if (comma !in 11..128 || !value.startsWith("data:image/", true) || value.length > LIMIT * 2) return null
        val header = value.substring(11, comma).lowercase().split(';')
        if (header.first() !in mime) return null
        val body = try {
            val payload = value.substring(comma + 1)
            if ('%' !in payload) payload
            else URLDecoder.decode(payload.replace(literalPercentage, "%25").replace("+", "%2B"), "UTF-8")
        } catch (_: IllegalArgumentException) {
            return null
        }
        return (if ("base64" in header) body.decodeBase64()?.toByteArray() else body.toByteArray())
            ?.takeIf { it.isNotEmpty() && it.size <= LIMIT }
    }

    fun decode(bytes: ByteArray): Bitmap? {
        if (bytes.isEmpty() || bytes.size > LIMIT) return null
        val bitmap = when {
            bytes.size >= 6 && bytes[0].toInt() == 0 && bytes[1].toInt() == 0 &&
                bytes[2].toInt() == 1 && bytes[3].toInt() == 0 -> ico(bytes)
            bytes.size <= SVG_LIMIT && bytes.decodeToString(0, minOf(bytes.size, 128))
                .trimStart { it.isWhitespace() || it == '\uFEFF' }.startsWith('<') -> svg(bytes)
            else -> raster(bytes)
        } ?: return null
        if (!bitmap.hasAlpha()) return bitmap
        val row = IntArray(bitmap.width)
        for (y in 0 until bitmap.height) {
            bitmap.getPixels(row, 0, row.size, 0, y, row.size, 1)
            if (row.any { it ushr 24 > 0 }) return bitmap
        }
        bitmap.recycle()
        return null
    }

    private fun raster(bytes: ByteArray) = BoundedBitmaps.decodeBoundedBitmapBytes(bytes, SIDE)

    private fun ico(bytes: ByteArray): Bitmap? {
        val data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val count = data.getShort(4).toInt()
        if (count !in 1..64 || 6 + count * 16 > bytes.size) return null
        fun dimension(at: Int) = (bytes[at].toInt() and 255).takeUnless { it == 0 } ?: 256
        val offsets = (0 until count).map { 6 + 16 * it }.sortedByDescending {
            minOf(dimension(it), dimension(it + 1)) * 256 + data.getShort(it + 6).toInt().coerceIn(0, 64)
        }
        var budget = LIMIT * 2
        for (entry in offsets) {
            val length = data.getInt(entry + 8)
            val start = data.getInt(entry + 12)
            if (length !in 8..bytes.size || start !in (6 + count * 16)..(bytes.size - length)) continue
            budget -= length
            if (budget < 0) break
            val image = if (bytes[start] == 0x89.toByte()) {
                bytes.copyOfRange(start, start + length)
            } else {
                ByteBuffer.allocate(22 + length).order(ByteOrder.LITTLE_ENDIAN)
                    .put(bytes, 0, 4).putShort(1).put(bytes, entry, 12).putInt(22).put(bytes, start, length).array()
            }
            raster(image)?.let { return it }
        }
        return null
    }

    private fun svg(bytes: ByteArray): Bitmap? {
        val text = bytes.decodeToString().removePrefix("\uFEFF").trim()
        if (!text.contains("<svg") || text.contains("<!DOCTYPE", true) ||
            text.contains("<!ENTITY", true) || text.contains("@import", true)
        ) return null
        return try {
            val parser = Xml.newPullParser()
            parser.setInput(text.reader())
            var nodes = 0
            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                if (parser.eventType != XmlPullParser.START_TAG) continue
                if (++nodes > 2048 || parser.depth > 48 || parser.name.lowercase() in unsupported) return null
                if (nodes == 1 && parser.name != "svg") return null
                for (index in 0 until parser.attributeCount) {
                    val name = parser.getAttributeName(index).lowercase()
                    if (name == "href" || name.startsWith("on")) return null
                }
            }
            val svg = SVG.getFromString(text)
            if (svg.documentViewBox == null) {
                val width = svg.documentWidth.takeIf { it > 0 } ?: 300f
                svg.setDocumentViewBox(0f, 0f, width, svg.documentHeight.takeIf { it > 0 } ?: width)
            }
            svg.setDocumentWidth(SIDE.toFloat())
            svg.setDocumentHeight(SIDE.toFloat())
            Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888).also { svg.renderToCanvas(Canvas(it)) }
        } catch (_: Exception) {
            null
        }
    }
}
