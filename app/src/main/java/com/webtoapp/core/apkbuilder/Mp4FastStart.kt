package com.webtoapp.core.apkbuilder

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer

internal object Mp4FastStart {
    private data class Box(val type: Int, val start: Long, val size: Long, val headerSize: Int) {
        val end: Long get() = start + size
    }

    private const val FTYP = 0x66747970
    private const val MDAT = 0x6d646174
    private const val MOOV = 0x6d6f6f76
    private const val STCO = 0x7374636f
    private const val CO64 = 0x636f3634
    private val containers = setOf(0x7472616b, 0x6d646961, 0x6d696e66, 0x7374626c)
    private val unsupported = setOf(0x636d6f76, 0x6d766578, 0x70737368, 0x7361696f, 0x696c6f63)

    fun prepare(input: File, directory: File): File? {
        if (!input.extension.equals("mp4", true)) return null
        var staging: File? = null
        return try {
            RandomAccessFile(input, "r").use { reader ->
                val root = mutableListOf<Box>()
                var offset = 0L
                while (offset < reader.length() && root.size < 4096) {
                    reader.seek(offset)
                    val shortSize = reader.readInt().toLong() and 0xffffffff
                    val type = reader.readInt()
                    val header = if (shortSize == 1L) 16 else 8
                    val size = if (header == 16) reader.readLong() else shortSize
                    check(size >= header && size <= reader.length() - offset)
                    root += Box(type, offset, size, header)
                    offset += size
                }
                check(offset == reader.length() && root.firstOrNull()?.type == FTYP)
                val allowed = setOf(FTYP, MDAT, MOOV, 0x66726565, 0x736b6970, 0x77696465)
                check(root.all { it.type in allowed })
                val media = root.single { it.type == MDAT }
                val index = root.single { it.type == MOOV }
                if (index.start < media.start || index.size > 8 * 1024 * 1024) return null
                val metadata = ByteArray(index.size.toInt())
                reader.seek(index.start)
                reader.readFully(metadata)
                val data = ByteBuffer.wrap(metadata)
                check(rewriteOffsets(data, index.headerSize, metadata.size, media, index.size) > 0)

                val file = File.createTempFile("faststart-", ".mp4", directory)
                staging = file
                file.outputStream().buffered().use { output ->
                    val buffer = ByteArray(128 * 1024)
                    fun copy(from: Long, end: Long) {
                        reader.seek(from)
                        var remaining = end - from
                        while (remaining > 0) {
                            val size = minOf(buffer.size.toLong(), remaining).toInt()
                            reader.readFully(buffer, 0, size)
                            output.write(buffer, 0, size)
                            remaining -= size
                        }
                    }
                    copy(0, media.start)
                    output.write(metadata)
                    copy(media.start, index.start)
                    copy(index.end, reader.length())
                }
                file
            }
        } catch (_: Exception) {
            staging?.delete()
            null
        }
    }

    private fun rewriteOffsets(
        data: ByteBuffer, start: Int, end: Int, media: Box, delta: Long, depth: Int = 0
    ): Int {
        check(depth <= 4)
        var position = start
        var rewritten = 0
        while (position < end) {
            check(end - position >= 8)
            val shortSize = data.getInt(position).toLong() and 0xffffffff
            val type = data.getInt(position + 4)
            val header = if (shortSize == 1L) 16 else 8
            check(end - position >= header)
            val size = if (header == 16) data.getLong(position + 8) else shortSize
            check(size in header.toLong()..(end - position).toLong() && type !in unsupported)
            val content = position + header
            val limit = position + size.toInt()
            if (type in containers) {
                rewritten += rewriteOffsets(data, content, limit, media, delta, depth + 1)
            } else if (type == STCO || type == CO64) {
                check(limit - content >= 8 && data.getInt(content) == 0)
                val count = data.getInt(content + 4)
                val width = if (type == STCO) 4 else 8
                check(count >= 0 && (limit - content - 8).toLong() == count.toLong() * width)
                repeat(count) { index ->
                    val slot = content + 8 + index * width
                    val original = if (width == 4) data.getInt(slot).toLong() and 0xffffffff else data.getLong(slot)
                    check(original >= media.start + media.headerSize && original < media.end)
                    val moved = original + delta
                    if (width == 4) {
                        check(moved <= 0xffffffff)
                        data.putInt(slot, moved.toInt())
                    } else data.putLong(slot, moved)
                }
                rewritten += count
            }
            position = limit
        }
        return rewritten
    }
}
