package com.webtoapp.core.webview

import okhttp3.MediaType
import okhttp3.RequestBody
import okio.BufferedSink

internal class BridgeUploadRequestBody(
    private val bytes: ByteArray,
    private val mediaType: MediaType?,
    private val onProgress: ((Long, Long) -> Unit)?
) : RequestBody() {
    override fun contentType(): MediaType? = mediaType
    override fun contentLength(): Long = bytes.size.toLong()
    override fun isOneShot(): Boolean = true

    override fun writeTo(sink: BufferedSink) {
        val progress = onProgress
        if (progress == null) {
            sink.write(bytes)
            return
        }
        var offset = 0
        var lastReportedAt = System.nanoTime()
        while (offset < bytes.size) {
            val count = minOf(64 * 1024, bytes.size - offset)
            sink.write(bytes, offset, count)
            offset += count
            val now = System.nanoTime()
            if (offset == bytes.size || now - lastReportedAt >= 50_000_000L) {
                sink.emit()
                progress(offset.toLong(), contentLength())
                lastReportedAt = now
            }
        }
    }
}
