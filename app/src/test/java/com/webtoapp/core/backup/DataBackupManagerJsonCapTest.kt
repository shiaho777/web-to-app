package com.webtoapp.core.backup

import com.google.common.truth.Truth.assertThat
import com.webtoapp.util.SafeZip
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.RandomAccessFile
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class DataBackupManagerJsonCapTest {

    @get:Rule
    val files = TemporaryFolder()

    @Test
    fun `readJsonEntry returns a small json entry`() {
        val json = """{"version":1,"apps":[]}""".toByteArray()
        val archive = ByteArrayOutputStream()
        ZipOutputStream(archive).use { zip ->
            zip.putNextEntry(ZipEntry("apps.json"))
            zip.write(json)
        }
        ZipInputStream(archive.toByteArray().inputStream()).use { zip ->
            zip.nextEntry
            assertThat(DataBackupManager.readJsonEntry(zip, SafeZip.EntryGuard())).isEqualTo(json)
        }
    }

    @Test
    fun `readJsonEntry aborts mid-stream past the per-entry cap`() {
        val limit = 64L * 1024 * 1024
        val entry = files.newFile()
        RandomAccessFile(entry, "rw").use { it.setLength(limit + 1) }

        val guard = SafeZip.EntryGuard()
        entry.inputStream().use { input ->
            val error = assertThrows(SafeZip.ZipBombException::class.java) {
                DataBackupManager.readJsonEntry(input, guard)
            }
            assertThat(error.kind).isEqualTo(SafeZip.ZipBombException.Kind.TOTAL_SIZE)
            assertThat(guard.totalBytes).isEqualTo(limit)
        }
    }
}
