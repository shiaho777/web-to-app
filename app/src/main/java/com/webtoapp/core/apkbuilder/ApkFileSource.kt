package com.webtoapp.core.apkbuilder

import com.android.apksig.util.DataSink
import com.android.apksig.util.DataSinks
import com.android.apksig.util.DataSource
import com.android.apksig.util.DataSources
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicReference

internal inline fun <T> File.withApkSource(block: (DataSource) -> T): T =
    RandomAccessFile(this, "r").use { file ->
        block(ApkFileSource(DataSources.asDataSource(file, 0, file.length())))
    }

internal inline fun <T> File.withApkOutput(block: (DataSink, DataSource) -> T): T =
    RandomAccessFile(this, "rw").use { file ->
        file.setLength(0)
        val output = ApkFileSource(DataSources.asDataSource(file), direct = true)
        block(DataSinks.asDataSink(file), output)
    }

internal class ApkFileSource(
    private val source: DataSource,
    private val direct: Boolean = false,
    private val available: AtomicReference<ByteBuffer> = AtomicReference()
) : DataSource by source {
    override fun slice(offset: Long, size: Long): DataSource =
        ApkFileSource(source.slice(offset, size), direct, available)

    override fun feed(offset: Long, size: Long, sink: DataSink) {
        val length = source.size()
        require(offset >= 0 && size >= 0 && offset <= length - size)
        if (size == 0L) return
        val buffer = available.getAndSet(null) ?: if (direct) {
            ByteBuffer.allocateDirect(1024 * 1024)
        } else {
            ByteBuffer.allocate(64 * 1024)
        }
        try {
            var position = offset
            val end = offset + size
            while (position < end) {
                val count = minOf(end - position, buffer.capacity().toLong()).toInt()
                buffer.clear()
                source.copyTo(position, count, buffer)
                buffer.flip()
                sink.consume(buffer)
                position += count
            }
        } finally {
            available.compareAndSet(null, buffer)
        }
    }
}
