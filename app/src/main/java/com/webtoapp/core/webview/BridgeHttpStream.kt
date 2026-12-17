package com.webtoapp.core.webview

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal class BridgeHttpStream : Closeable {
    private companion object {
        const val READ_SIZE = 8192
        const val READ_AHEAD = 8
        const val MAX_CHUNK_SIZE = READ_SIZE * READ_AHEAD
        const val IDLE_TIMEOUT_MS = 120_000L
    }

    val transfer = BridgeHttpCancellation()
    private val demand = Channel<Unit>(1)

    fun pull(): Boolean = demand.trySend(Unit).isSuccess

    override fun close() {
        demand.cancel()
        transfer.close()
    }

    suspend fun send(input: InputStream, deliver: suspend (ByteArray?) -> Boolean) = coroutineScope {
        val chunks = Channel<ByteArray>(READ_AHEAD)
        val reader = launch {
            try {
                while (true) {
                    val buffer = ByteArray(READ_SIZE)
                    val count = input.read(buffer)
                    if (count == -1) break
                    if (count > 0) chunks.send(if (count == buffer.size) buffer else buffer.copyOf(count))
                }
                chunks.close()
            } catch (failure: IOException) {
                chunks.close(failure)
            }
        }
        try {
            while (withTimeoutOrNull(IDLE_TIMEOUT_MS) { demand.receiveCatching().getOrNull() } != null) {
                val next = chunks.receiveCatching()
                if (next.isClosed) {
                    deliver(if (next.exceptionOrNull() == null) ByteArray(0) else null)
                    break
                }
                if (!deliver(collectAvailable(next.getOrThrow(), chunks))) break
            }
        } finally {
            close()
            reader.cancel()
        }
    }

    private fun collectAvailable(first: ByteArray, chunks: Channel<ByteArray>): ByteArray {
        val second = chunks.tryReceive().getOrNull() ?: return first
        val batch = ByteArrayOutputStream(MAX_CHUNK_SIZE)
        batch.write(first)
        batch.write(second)
        while (batch.size() <= MAX_CHUNK_SIZE - READ_SIZE) {
            batch.write(chunks.tryReceive().getOrNull() ?: break)
        }
        return batch.toByteArray()
    }
}
