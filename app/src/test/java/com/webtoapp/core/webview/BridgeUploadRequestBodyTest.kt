package com.webtoapp.core.webview

import com.google.common.truth.Truth.assertThat
import java.io.IOException
import okhttp3.MediaType.Companion.toMediaType
import okio.Buffer
import okio.Sink
import okio.Timeout
import okio.buffer
import org.junit.Assert.assertThrows
import org.junit.Test

class BridgeUploadRequestBodyTest {
    @Test
    fun `reports only bytes written to the sink and keeps the request one shot`() {
        val bytes = ByteArray(256 * 1024 + 17) { it.toByte() }
        val output = Buffer()
        val progress = mutableListOf<Long>()
        val sink = object : Sink {
            override fun write(source: Buffer, byteCount: Long) {
                output.write(source, byteCount)
                Thread.sleep(55)
            }
            override fun flush() = Unit
            override fun close() = Unit
            override fun timeout() = Timeout.NONE
        }.buffer()
        val request = BridgeUploadRequestBody(bytes, "application/octet-stream".toMediaType()) { loaded, total ->
            assertThat(loaded).isEqualTo(output.size)
            assertThat(total).isEqualTo(bytes.size.toLong())
            progress += loaded
        }
        request.writeTo(sink)

        assertThat(request.isOneShot()).isTrue()
        assertThat(progress.first()).isLessThan(bytes.size.toLong())
        assertThat(progress.last()).isEqualTo(bytes.size.toLong())
        assertThat(progress.zipWithNext().all { (before, after) -> before < after }).isTrue()
        assertThat(output.readByteArray()).isEqualTo(bytes)
    }

    @Test
    fun `does not report completion when the sink rejects the bytes`() {
        val sink = object : Sink {
            override fun write(source: Buffer, byteCount: Long) {
                throw IOException("Write failed")
            }
            override fun flush() = Unit
            override fun close() = Unit
            override fun timeout() = Timeout.NONE
        }.buffer()
        val progress = mutableListOf<Long>()
        val request = BridgeUploadRequestBody(byteArrayOf(1, 2, 3), null) { loaded, _ -> progress += loaded }

        assertThrows(IOException::class.java) { request.writeTo(sink) }
        assertThat(progress).isEmpty()
    }
}
