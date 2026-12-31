package com.webtoapp.core.apkbuilder

import java.io.File
import java.util.zip.ZipFile
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ZipAlignerTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `align stores native libraries at 16KB data offsets`() {
        val input = temp.newFile("input.apk")
        val output = temp.newFile("output.apk")
        ZipOutputStream(input.outputStream()).use { zipOut ->
            zipOut.putNextEntry(ZipEntry("assets/a.txt"))
            zipOut.write("hello".toByteArray())
            zipOut.closeEntry()
            val data = ByteArray(128) { it.toByte() }
            val entry = ZipEntry("lib/arm64-v8a/libnode.so")
            entry.method = ZipEntry.STORED
            entry.size = data.size.toLong()
            entry.compressedSize = data.size.toLong()
            entry.crc = CRC32().apply { update(data) }.value
            zipOut.putNextEntry(entry)
            zipOut.write(data)
            zipOut.closeEntry()
        }

        val aligned = ZipAligner.align(input, output)

        assertThat(aligned).isTrue()
        assertThat(ZipAligner.verifyNativeLibAlignment(output)).isTrue()
    }

    @Test
    fun `verify detects misaligned native lib behind data-descriptor entries`() {
        val apk = temp.newFile("untested.apk")
        ZipOutputStream(apk.outputStream()).use { zipOut ->
            zipOut.putNextEntry(ZipEntry("META-INF/com/android/build/gradle/app-metadata.properties"))
            zipOut.write(ByteArray(4_096) { (it % 251).toByte() })
            zipOut.closeEntry()
            zipOut.putNextEntry(ZipEntry("classes.dex"))
            zipOut.write(ByteArray(8_192) { (it % 241).toByte() })
            zipOut.closeEntry()

            val data = ByteArray(100) { it.toByte() }
            val entry = ZipEntry("lib/arm64-v8a/libtest.so")
            entry.method = ZipEntry.STORED
            entry.size = data.size.toLong()
            entry.compressedSize = data.size.toLong()
            entry.crc = CRC32().apply { update(data) }.value
            zipOut.putNextEntry(entry)
            zipOut.write(data)
            zipOut.closeEntry()
        }

        assertThat(ZipAligner.verifyNativeLibAlignment(apk)).isFalse()

        val output = temp.newFile("realigned.apk")
        assertThat(ZipAligner.align(apk, output)).isTrue()
        assertThat(ZipAligner.verifyNativeLibAlignment(output)).isTrue()
    }

    @Test
    fun `verify accepts deflated native libs that are extracted at install`() {
        val apk = temp.newFile("deflated-lib.apk")
        ZipOutputStream(apk.outputStream()).use { zipOut ->
            zipOut.putNextEntry(ZipEntry("lib/arm64-v8a/libandroidx.graphics.path.so"))
            zipOut.write(ByteArray(4_096) { (it % 251).toByte() })
            zipOut.closeEntry()
            zipOut.putNextEntry(ZipEntry("lib/arm64-v8a/libc++_shared.so"))
            zipOut.write(ByteArray(8_192) { (it % 241).toByte() })
            zipOut.closeEntry()
        }

        assertThat(ZipAligner.verifyNativeLibAlignment(apk)).isTrue()
    }

    @Test
    fun alignmentPreservesDeflatedBytesAndVerifiesStoredResources() {
        val input = temp.newFile("source.apk")
        val output = temp.newFile("aligned.apk")
        val bytes = ByteArray(512 * 1024) { (it % 71).toByte() }
        ZipOutputStream(input.outputStream()).use { zip ->
            zip.setLevel(0)
            zip.putNextEntry(ZipEntry("classes.dex"))
            zip.write(bytes)
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("assets/empty"))
            zip.closeEntry()
            zip.setLevel(9)
            zip.putNextEntry(ZipEntry("assets/文档.txt"))
            zip.write(bytes)
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("resources.arsc"))
            zip.write(bytes)
            zip.closeEntry()
        }
        assertThat(ZipAligner.align(input, output)).isTrue()
        assertThat(ZipAligner.verifyAlignment(output)).isTrue()
        ZipFile(input).use { original ->
            ZipFile(output).use { aligned ->
                for (entry in original.entries()) {
                    val result = aligned.getEntry(entry.name)
                    assertThat(result.crc).isEqualTo(entry.crc)
                    if (entry.name != "resources.arsc") {
                        assertThat(result.compressedSize).isEqualTo(entry.compressedSize)
                        assertThat(result.method).isEqualTo(ZipEntry.DEFLATED)
                    }
                    assertThat(aligned.getInputStream(result).use { it.readBytes() })
                        .isEqualTo(original.getInputStream(entry).use { it.readBytes() })
                }
            }
        }
        val source = input.readBytes()
        val target = output.readBytes()
        val length = ZipFile(input).use { it.getEntry("classes.dex").compressedSize.toInt() }
        val offset = target.indexOfSlice("classes.dex".toByteArray()) + "classes.dex".length
        assertThat(target.copyOfRange(offset, offset + length)).isEqualTo(source.copyOfRange(41, 41 + length))
    }

    private fun ByteArray.indexOfSlice(needle: ByteArray) =
        indices.first { offset -> needle.indices.all { this[offset + it] == needle[it] } }

    @Test
    fun corruptDataCannotReplaceTheOriginalApk() {
        val input = temp.newFile("corrupt.apk")
        ZipOutputStream(input.outputStream()).use { zip ->
            zip.setLevel(0)
            zip.putNextEntry(ZipEntry("classes.dex"))
            zip.write(ByteArray(4096))
            zip.closeEntry()
            val data = byteArrayOf(1, 2, 3)
            zip.putNextEntry(ZipEntry("lib/arm64-v8a/bad.so").apply {
                method = ZipEntry.STORED
                size = data.size.toLong()
                crc = CRC32().apply { update(data) }.value
            })
            zip.write(data)
            zip.closeEntry()
        }
        val damaged = input.readBytes().apply { this[64] = 1 }
        input.writeBytes(damaged)
        assertThat(ZipAligner.alignInPlace(input)).isFalse()
        assertThat(input.readBytes()).isEqualTo(damaged)
        assertThat(File(input.parentFile, input.name + ".aligned").exists()).isFalse()
    }
}
