package com.webtoapp.core.apkbuilder

import com.webtoapp.core.logging.AppLogger
import java.io.DataInputStream
import java.io.File
import java.io.InputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

object ZipUtils {

    const val ASSET_UNCOMPRESSED_STORE_THRESHOLD = 1024 * 1024

    fun configBytesShouldBeStored(uncompressedSize: Int): Boolean =
        uncompressedSize >= ASSET_UNCOMPRESSED_STORE_THRESHOLD

    fun writeEntryDeflated(zipOut: ZipOutputStream, name: String, data: ByteArray) {
        val entry = ZipEntry(name)
        entry.method = ZipEntry.DEFLATED
        zipOut.putNextEntry(entry)
        zipOut.write(data)
        zipOut.closeEntry()
    }

    fun writeEntryStoredSimple(zipOut: ZipOutputStream, name: String, data: ByteArray) =
        writeEntryStoredSimple(zipOut, name, data, data.size)

    private fun writeEntryStoredSimple(zipOut: ZipOutputStream, name: String, data: ByteArray, count: Int) {
        val entry = ZipEntry(name)
        entry.method = ZipEntry.STORED
        entry.size = count.toLong()
        entry.compressedSize = count.toLong()

        val crc = CRC32()
        crc.update(data, 0, count)
        entry.crc = crc.value

        zipOut.putNextEntry(entry)
        zipOut.write(data, 0, count)
        zipOut.closeEntry()
    }

    fun writeEntryStored(zipOut: ZipOutputStream, name: String, data: ByteArray) {
        val entry = ZipEntry(name)
        entry.method = ZipEntry.STORED
        entry.size = data.size.toLong()
        entry.compressedSize = data.size.toLong()

        if (name == "resources.arsc") {
            val nameBytes = name.toByteArray(Charsets.UTF_8)
            val baseHeaderSize = 30
            val base = baseHeaderSize + nameBytes.size

            val padLen = (4 - (base + 4) % 4) % 4
            if (padLen > 0) {

                val extra = ByteArray(4 + padLen)
                extra[0] = 0xFF.toByte()
                extra[1] = 0xFF.toByte()

                extra[2] = (padLen and 0xFF).toByte()
                extra[3] = ((padLen shr 8) and 0xFF).toByte()

                entry.extra = extra
            }
        }

        val crc = CRC32()
        crc.update(data)
        entry.crc = crc.value

        zipOut.putNextEntry(entry)
        zipOut.write(data)
        zipOut.closeEntry()
    }

    internal fun writeFile(zip: ZipOutputStream, path: String, file: File, deflate: Boolean) {
        val buffer = (zip as? StartupIndexedZipOutputStream)?.transferBuffer
        val length = file.length()
        when {
            deflate -> file.inputStream().use { input -> writeDeflated(zip, path, input) }
            buffer != null && length <= buffer.size -> {
                DataInputStream(file.inputStream()).use { input ->
                    input.readFully(buffer, 0, length.toInt())
                    check(input.read() == -1) { "File changed during export: $path" }
                }
                writeEntryStoredSimple(zip, path, buffer, length.toInt())
            }
            length > 2L * 1024 * 1024 -> writeEntryStoredStreaming(zip, path, file)
            else -> writeEntryStoredSimple(zip, path, file.readBytes())
        }
    }

    private fun transferBuffer(zip: ZipOutputStream) =
        (zip as? StartupIndexedZipOutputStream)?.transferBuffer ?: ByteArray(DEFAULT_BUFFER_SIZE)

    private fun writeDeflated(zip: ZipOutputStream, name: String, input: InputStream) {
        zip.putNextEntry(ZipEntry(name).apply { method = ZipEntry.DEFLATED })
        val buffer = transferBuffer(zip)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            zip.write(buffer, 0, count)
        }
        zip.closeEntry()
    }

    fun writeEntryStoredStreaming(zipOut: ZipOutputStream, name: String, file: File) =
        writeEntryStoredStreaming(zipOut, name) { file.inputStream() }

    internal fun writeEntryStoredStreaming(zipOut: ZipOutputStream, name: String, open: () -> InputStream) {
        val crc = CRC32()
        val buffer = transferBuffer(zipOut)
        var size = 0L
        open().use { input ->
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                crc.update(buffer, 0, count)
                size += count
            }
        }
        val entry = ZipEntry(name)
        entry.method = ZipEntry.STORED
        entry.size = size
        entry.compressedSize = size
        entry.crc = crc.value
        open().use { input ->
            zipOut.putNextEntry(entry)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                zipOut.write(buffer, 0, count)
            }
            zipOut.closeEntry()
        }
        AppLogger.d("ZipUtils", "Large file streaming embedded(STORED): $name (${size / 1024} KB)")
    }

    fun writeEntryDeflatedStreaming(zipOut: ZipOutputStream, name: String, file: File) {
        file.inputStream().use { input -> writeDeflated(zipOut, name, input) }
        AppLogger.d("ZipUtils", "Large file streaming embedded(DEFLATED): $name (${file.length() / 1024} KB raw)")
    }

    internal fun copyTemplateEntry(zipIn: ZipFile, zipOut: ZipOutputStream, entry: ZipEntry, preserveMethod: Boolean) {
        val smallResource = !entry.isDirectory &&
            (entry.name.startsWith("res/") || entry.name.startsWith("META-INF/")) &&
            entry.size in 0..4096L && entry.compressedSize >= 0 && entry.size - entry.compressedSize <= 128
        when {
            smallResource && entry.crc >= 0 -> {
                val stored = ZipEntry(entry.name).apply {
                    method = ZipEntry.STORED
                    size = entry.size
                    compressedSize = size
                    crc = entry.crc
                }
                zipOut.putNextEntry(stored)
                zipIn.getInputStream(entry).use { input ->
                    val buffer = transferBuffer(zipOut)
                    DataInputStream(input).readFully(buffer, 0, entry.size.toInt())
                    check(input.read() == -1) { "Incorrect entry size: ${entry.name}" }
                    zipOut.write(buffer, 0, entry.size.toInt())
                }
                zipOut.closeEntry()
            }
            preserveMethod -> copyEntryPreserveMethod(zipIn, zipOut, entry)
            else -> copyEntry(zipIn, zipOut, entry)
        }
    }

    fun copyEntry(zipIn: ZipFile, zipOut: ZipOutputStream, entry: ZipEntry) {
        zipIn.getInputStream(entry).use { writeDeflated(zipOut, entry.name, it) }
    }

    fun copyEntryPreserveMethod(zipIn: ZipFile, zipOut: ZipOutputStream, entry: ZipEntry) {
        if (entry.method != ZipEntry.STORED) {
            copyEntry(zipIn, zipOut, entry)
            return
        }
        if (entry.size > 2L * 1024 * 1024 && entry.crc != -1L) {
            val stored = ZipEntry(entry.name).apply {
                method = ZipEntry.STORED
                size = entry.size
                compressedSize = entry.size
                crc = entry.crc
                extra = entry.extra
            }
            zipOut.putNextEntry(stored)
            zipIn.getInputStream(entry).use { it.copyTo(zipOut, 64 * 1024) }
            zipOut.closeEntry()
            return
        }
        val data = zipIn.getInputStream(entry).use { it.readBytes() }
        if (entry.name == "resources.arsc") writeEntryStored(zipOut, entry.name, data)
        else writeEntryStoredSimple(zipOut, entry.name, data)
    }
}
