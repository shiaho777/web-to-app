package com.webtoapp.core.apkbuilder

import com.android.apksig.apk.ApkUtils
import com.android.apksig.internal.zip.CentralDirectoryRecord
import com.android.apksig.internal.zip.LocalFileRecord
import com.android.apksig.internal.zip.ZipUtils as ApkZip
import com.android.apksig.util.DataSinks
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.Channels
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

internal class TemplateDex {
    private val checksums = mutableMapOf<String, Long>()
    private val buffer = ByteArray(64 * 1024)

    fun collect(zip: ZipFile, entry: ZipEntry): Boolean {
        if (entry.method != ZipEntry.DEFLATED || !dexName.matches(entry.name)) return false
        check(checksums.put(entry.name, entry.crc) == null) { "Duplicate DEX: ${entry.name}" }
        val crc = CRC32()
        var count = 0L
        zip.getInputStream(entry).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                crc.update(buffer, 0, read)
                count += read
            }
        }
        check(crc.value == entry.crc && count == entry.size) { "Invalid DEX: ${entry.name}" }
        return true
    }

    fun appendTo(source: File, unsigned: File) {
        if (checksums.isEmpty()) return
        source.withApkSource { input ->
            val sections = ApkUtils.findZipSections(input)
            val records = ApkZip.parseZipCentralDirectory(input, sections).filter { it.name in checksums }
            check(records.size == checksums.size && records.associate { it.name to it.crc32 } == checksums)
            val dex = records.map { LocalFileRecord.getRecord(input, it, sections.zipCentralDirectoryOffset) }
            val layout = unsigned.withApkSource { target ->
                val output = ApkUtils.findZipSections(target)
                val count = output.zipCentralDirectoryRecordCount + records.size
                val size = output.zipCentralDirectorySizeBytes + records.sumOf { it.size.toLong() }
                val offset = output.zipCentralDirectoryOffset + dex.sumOf { it.size }
                check(count < 0xffff && size <= Int.MAX_VALUE && offset + size < 0xffffffffL)
                val directory = ByteBuffer.allocate(size.toInt()).order(ByteOrder.LITTLE_ENDIAN)
                target.copyTo(output.zipCentralDirectoryOffset, output.zipCentralDirectorySizeBytes.toInt(), directory)
                val existing = directory.duplicate().order(ByteOrder.LITTLE_ENDIAN)
                existing.flip()
                repeat(output.zipCentralDirectoryRecordCount) {
                    val name = CentralDirectoryRecord.getRecord(existing).name
                    check(name !in checksums) { "Duplicate template DEX: $name" }
                }
                check(!existing.hasRemaining())
                val end = output.zipEndOfCentralDirectory
                end.putShort(8, count.toShort())
                end.putShort(10, count.toShort())
                end.putInt(12, size.toInt())
                ApkUtils.setZipEocdCentralDirectoryOffset(end, offset)
                Layout(output.zipCentralDirectoryOffset, directory, end)
            }
            RandomAccessFile(unsigned, "rw").use { output ->
                output.seek(layout.start)
                val sink = DataSinks.asDataSink(Channels.newOutputStream(output.channel))
                records.forEachIndexed { index, record ->
                    record.createWithModifiedLocalFileHeaderOffset(output.filePointer).copyTo(layout.directory)
                    dex[index].outputRecord(input, sink)
                }
                check(!layout.directory.hasRemaining())
                output.write(layout.directory.array())
                sink.consume(layout.end)
                output.setLength(output.filePointer)
            }
        }
    }

    private class Layout(val start: Long, val directory: ByteBuffer, val end: ByteBuffer)

    private companion object {
        val dexName = Regex("""classes[0-9]*\.dex""")
    }
}
