package com.webtoapp.core.desktopbuilder

import com.webtoapp.core.i18n.Strings
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.File
import java.io.RandomAccessFile
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream

internal object DesktopLauncherDelta {
    private fun DataInputStream.number(): Long {
        val encoded = java.lang.Long.reverseBytes(readLong())
        val value = encoded and Long.MAX_VALUE
        require(value <= Int.MAX_VALUE) { Strings.desktopCorrupt }
        return if (encoded < 0) -value else value
    }

    suspend fun apply(source: File, patch: ByteArray, output: File, expected: Long) {
        val header = DataInputStream(ByteArrayInputStream(patch))
        require(header.readLong() == 0x4253444946463430L) { Strings.desktopCorrupt }
        val control = header.number().toInt()
        val diff = header.number().toInt()
        require(control > 0 && diff > 0 && 32L + control + diff < patch.size &&
            expected in 1L..67108864L && header.number() == expected) { Strings.desktopCorrupt }
        fun stream(from: Int, length: Int) = DataInputStream(
            BZip2CompressorInputStream(ByteArrayInputStream(patch, from, length)).buffered()
        )
        val start = 32 + control + diff
        stream(32, control).use { commands ->
            stream(32 + control, diff).use { differences ->
                stream(start, patch.size - start).use { extra ->
                    RandomAccessFile(source, "r").use { old ->
                        output.outputStream().buffered().use { out ->
                            val buffer = ByteArray(65536)
                            val base = ByteArray(buffer.size)
                            val limit = old.length()
                            var offset = 0L
                            var written = 0L
                            var remaining = expected + 1
                            while (written < expected) {
                                currentCoroutineContext().ensureActive()
                                val count = commands.number()
                                val added = commands.number()
                                val seek = commands.number()
                                require(remaining-- > 0 && count >= 0 && added >= 0 &&
                                    written + count + added <= expected) { Strings.desktopCorrupt }
                                var left = count
                                while (left > 0) {
                                    currentCoroutineContext().ensureActive()
                                    val size = minOf(left, buffer.size.toLong()).toInt()
                                    differences.readFully(buffer, 0, size)
                                    val from = (-offset).coerceIn(0, size.toLong()).toInt()
                                    val to = (limit - offset).coerceIn(0, size.toLong()).toInt()
                                    if (to > from) {
                                        old.seek(offset + from)
                                        old.readFully(base, from, to - from)
                                        for (i in from until to) buffer[i] = (buffer[i] + base[i]).toByte()
                                    }
                                    out.write(buffer, 0, size)
                                    left -= size
                                    offset += size
                                }
                                left = added
                                while (left > 0) {
                                    currentCoroutineContext().ensureActive()
                                    val size = minOf(left, buffer.size.toLong()).toInt()
                                    extra.readFully(buffer, 0, size)
                                    out.write(buffer, 0, size)
                                    left -= size
                                }
                                written += count + added
                                offset += seek
                            }
                        }
                    }
                }
            }
        }
    }
}
