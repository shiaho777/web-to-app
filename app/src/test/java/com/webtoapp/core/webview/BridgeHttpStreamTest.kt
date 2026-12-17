package com.webtoapp.core.webview

import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BridgeHttpStreamTest {
    @Test
    fun `large binary responses stay bounded and respect demand`() = runTest {
        val stream = BridgeHttpStream()
        val payload = ByteArray(1024 * 1024 + 7) { (it * 31).toByte() }
        val input = payload.inputStream()
        val received = ByteArrayOutputStream()
        var deliveries = 0
        var done = false
        val sending = launch {
            stream.send(input) { chunk ->
                deliveries++
                assertThat(chunk).isNotNull()
                checkNotNull(chunk)
                assertThat(chunk.size).isAtMost(65536)
                done = chunk.isEmpty()
                received.write(chunk)
                true
            }
        }
        runCurrent()
        assertThat(deliveries).isEqualTo(0)
        assertThat(input.available()).isGreaterThan(payload.size / 2)
        while (!done) {
            val before = deliveries
            assertThat(stream.pull()).isTrue()
            runCurrent()
            assertThat(deliveries).isEqualTo(before + 1)
        }
        sending.join()
        assertThat(received.toByteArray()).isEqualTo(payload)
        assertThat(stream.pull()).isFalse()
    }

    @Test
    fun `a failed read after partial data never reports clean EOF`() = runTest {
        val stream = BridgeHttpStream()
        val input = object : InputStream() {
            var first = true
            override fun read(): Int = throw IOException("truncated")
            override fun read(bytes: ByteArray, offset: Int, length: Int): Int {
                if (!first) throw IOException("truncated")
                first = false
                bytes[offset] = 42
                return 1
            }
        }
        val chunks = mutableListOf<ByteArray?>()
        val sending = launch {
            stream.send(input) { chunks.add(it) }
        }
        repeat(2) {
            assertThat(stream.pull()).isTrue()
            runCurrent()
        }
        sending.join()
        assertThat(chunks).hasSize(2)
        assertThat(chunks.first()).isEqualTo(byteArrayOf(42))
        assertThat(chunks.last()).isNull()
    }

    @Test
    fun `closing the page releases a paused reader without another pull`() = runTest {
        val stream = BridgeHttpStream()
        val sending = launch {
            stream.send(ByteArray(200000).inputStream()) { error("unexpected delivery") }
        }
        runCurrent()
        stream.close()
        runCurrent()
        assertThat(sending.isCompleted).isTrue()
        assertThat(stream.transfer.isClosed()).isTrue()
        assertThat(stream.pull()).isFalse()
    }

    @Test
    fun `an abandoned body expires`() = runTest {
        val stream = BridgeHttpStream()
        stream.send(ByteArrayInputStream(byteArrayOf(1))) { error("unexpected delivery") }
        assertThat(stream.transfer.isClosed()).isTrue()
        assertThat(stream.pull()).isFalse()
    }
}
