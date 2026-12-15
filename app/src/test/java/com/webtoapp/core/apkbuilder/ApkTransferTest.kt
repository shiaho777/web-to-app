package com.webtoapp.core.apkbuilder

import com.android.apksig.util.DataSink
import com.android.apksig.util.DataSinks
import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ApkTransferTest {
    @get:Rule val temp = TemporaryFolder()

    private fun archive(write: ZipOutputStream.() -> Unit): File =
        temp.newFile().apply { ZipOutputStream(outputStream()).use(write) }

    @Test
    fun `signing output reads only written bytes and can resume after digesting a slice`() {
        val apk = temp.newFile().apply { writeBytes(ByteArray(2_000_000)) }
        val bytes = ByteArray(1_100_017) { (it * 23).toByte() }
        apk.withApkOutput { sink, written ->
            assertThat(written.size()).isEqualTo(0)
            sink.consume(bytes, 0, bytes.size)
            val buffers = mutableSetOf<Int>()
            val output = ByteArrayOutputStream()
            val digest = object : DataSink {
                override fun consume(buf: ByteBuffer) {
                    assertThat(buf.isDirect).isTrue()
                    buffers.add(System.identityHashCode(buf))
                    val part = ByteArray(buf.remaining())
                    buf.get(part)
                    output.write(part)
                }

                override fun consume(buf: ByteArray, offset: Int, size: Int) = error("Expected direct buffer")
            }
            written.slice(100, 1_099_900L).feed(0, 1_099_900, digest)
            written.feed(0, 100, digest)
            assertThat(buffers).hasSize(1)
            assertThat(output.toByteArray()).isEqualTo(bytes.copyOfRange(100, 1_100_000) + bytes.copyOf(100))
            sink.consume(byteArrayOf(7), 0, 1)
            assertThat(written.size()).isEqualTo(bytes.size + 1L)
        }
        assertThat(apk.readBytes()).isEqualTo(bytes + 7.toByte())
    }

    @Test
    fun `template stores small low savings resources and keeps project assets and large resources compressed`() {
        val small = "small".toByteArray()
        val large = ByteArray(8192)
        val input = archive {
            ZipUtils.writeEntryDeflated(this, "res/small.xml", small)
            ZipUtils.writeEntryDeflated(this, "META-INF/library.version", small)
            ZipUtils.writeEntryDeflated(this, "assets/project.js", small)
            ZipUtils.writeEntryDeflated(this, "res/compressible.xml", ByteArray(2048))
            ZipUtils.writeEntryStoredSimple(this, "res/large.xml", large)
        }
        for (overlay in listOf(false, true)) {
            val output = temp.newFile()
            ZipFile(input).use { source ->
                StartupIndexedZipOutputStream(output.outputStream()).use { zip ->
                    for (entry in source.entries()) ZipUtils.copyTemplateEntry(source, zip, entry, overlay)
                }
                ZipFile(output).use { zip ->
                    for (entry in zip.entries()) {
                        val expected = when (entry.name) {
                            "res/small.xml", "META-INF/library.version" -> ZipEntry.STORED
                            "res/large.xml" -> if (overlay) ZipEntry.STORED else ZipEntry.DEFLATED
                            else -> ZipEntry.DEFLATED
                        }
                        assertThat(entry.method).isEqualTo(expected)
                        assertThat(zip.getInputStream(entry).use { it.readBytes() }).isEqualTo(
                            source.getInputStream(source.getEntry(entry.name)).use { it.readBytes() }
                        )
                    }
                }
            }
        }
    }

    @Test
    fun `signing reads bounded slices and preserves partial chunks`() {
        val bytes = ByteArray(200_013) { (it * 17).toByte() }
        temp.newFile().apply { writeBytes(bytes) }.withApkSource { source ->
            val slice = source.slice(27, 180_000).slice(500, 160_000)
            val output = ByteArrayOutputStream()
            val sink = DataSinks.asDataSink(output)
            slice.feed(9, 159_991, sink)
            slice.feed(160_000, 0, sink)
            assertThat(output.toByteArray()).isEqualTo(bytes.copyOfRange(536, 160_527))
            assertThrows(IllegalArgumentException::class.java) { slice.feed(1, Long.MAX_VALUE, sink) }
            assertThrows(IllegalArgumentException::class.java) { slice.feed(-1, 3, sink) }
        }
    }

    @Test
    fun `compressed dex survives repacking with directories comments and descriptors`() {
        val bytes = ByteArray(190_017) { it.toByte() }
        val names = listOf("classes.dex", "classes2.dex")
        val input = archive {
            setLevel(Deflater.NO_COMPRESSION)
            names.forEach { ZipUtils.writeEntryDeflated(this, it, bytes) }
            ZipUtils.writeEntryDeflated(this, "assets/classes.dex", bytes)
            ZipUtils.writeEntryStoredSimple(this, "classes3.dex", bytes)
        }
        val target = archive {
            setComment("archive")
            putNextEntry(ZipEntry("assets/"))
            closeEntry()
            ZipUtils.writeEntryStoredSimple(this, "assets/文本", "example".toByteArray())
        }
        val dex = TemplateDex()
        ZipFile(input).use { source ->
            assertThat(source.entries().asSequence().filter { dex.collect(source, it) }.map { it.name }.toList())
                .containsExactlyElementsIn(names)
            dex.appendTo(input, target)
            ZipFile(target).use { zip ->
                assertThat(zip.size()).isEqualTo(4)
                assertThat(zip.comment).isEqualTo("archive")
                assertThat(zip.getEntry("assets/").isDirectory).isTrue()
                assertThat(zip.getInputStream(zip.getEntry("assets/文本")).bufferedReader().use { it.readText() })
                    .isEqualTo("example")
                for (name in names) {
                    val entry = zip.getEntry(name)
                    assertThat(entry.compressedSize).isEqualTo(source.getEntry(name).compressedSize)
                    assertThat(zip.getInputStream(entry).use { it.readBytes() }).isEqualTo(bytes)
                }
            }
            val original = target.readBytes()
            assertThrows(IllegalStateException::class.java) { dex.appendTo(input, target) }
            assertThat(target.readBytes()).isEqualTo(original)
        }
    }

    @Test
    fun `dex crc mismatch fails before writing the output`() {
        val input = archive { ZipUtils.writeEntryDeflated(this, "classes.dex", byteArrayOf(1, 2)) }
        ZipFile(input).use { source ->
            val entry = ZipEntry(source.getEntry("classes.dex")).apply { crc = 0 }
            assertThrows(IllegalStateException::class.java) { TemplateDex().collect(source, entry) }
        }
    }

    @Test
    fun `stored assets and libraries align after compressed entries`() {
        val output = temp.newFile()
        val data = ByteArray(513) { it.toByte() }
        val paths = listOf("assets/短", "assets/a.bin", "assets/sub/abc", "lib/arm64-v8a/libtest.so")
        StartupIndexedZipOutputStream(output.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("first"))
            zip.write(data)
            paths.forEach { ZipUtils.writeEntryStoredSimple(zip, it, data) }
        }
        val bytes = ByteBuffer.wrap(output.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        ZipFile(output).use { zip ->
            val first = zip.getEntry("first")
            var header = 30 + first.name.length + first.compressedSize.toInt() + 16
            for (path in paths) {
                assertThat(bytes.getInt(header)).isEqualTo(0x04034b50)
                val offset = header + 30 + bytes.getShort(header + 26) + bytes.getShort(header + 28)
                assertThat(offset % if (path.endsWith(".so")) 16384 else 4).isEqualTo(0)
                assertThat(zip.getInputStream(zip.getEntry(path)).use { it.readBytes() }).isEqualTo(data)
                header = offset + data.size
            }
        }
    }

    @Test
    fun `reused buffers never append stale tails to short files`() {
        val sizes = listOf(65536, 1, 0, 65535, 65537)
        val files = sizes.map { size -> temp.newFile().apply { writeBytes(ByteArray(size) { it.toByte() }) } }
        val output = temp.newFile()
        StartupIndexedZipOutputStream(output.outputStream()).use { zip ->
            for (deflate in listOf(true, false)) {
                files.forEach { file -> ZipUtils.writeFile(zip, "$deflate/${file.name}", file, deflate) }
            }
        }
        ZipFile(output).use { zip ->
            for (deflate in listOf(true, false)) {
                files.forEach { file ->
                    val entry = zip.getEntry("$deflate/${file.name}")
                    assertThat(entry.method).isEqualTo(if (deflate) ZipEntry.DEFLATED else ZipEntry.STORED)
                    assertThat(zip.getInputStream(entry).use { it.readBytes() }).isEqualTo(file.readBytes())
                }
            }
        }
    }
}
