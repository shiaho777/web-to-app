package com.webtoapp.ui.shell

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.shell.StartupAsset
import com.webtoapp.core.shell.StartupAssetIndex
import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class InstalledWebAssetsTest {
    @get:Rule val files = TemporaryFolder()

    private val host = ApplicationProvider.getApplicationContext<Application>()
    private val root = "html"
    private val path = "测试-修复.html"
    private val original = "original".toByteArray()
    private val indexed = StartupAsset(path, original.size.toLong(), crc(original), "a".repeat(64), true)

    private fun crc(bytes: ByteArray) = CRC32().apply { update(bytes) }.value

    private fun archive(
        content: String,
        folder: String = root,
        name: String = path,
        stored: Boolean = false
    ): File {
        val file = files.newFile()
        ZipOutputStream(file.outputStream()).use { zip ->
            val bytes = content.toByteArray()
            val item = ZipEntry("assets/$folder/$name")
            if (stored) {
                item.method = ZipEntry.STORED
                item.size = bytes.size.toLong()
                item.crc = crc(bytes)
            }
            zip.putNextEntry(item)
            zip.write(bytes)
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("assets/${StartupAssetIndex.path(folder)}"))
            StartupAssetIndex.write(zip, listOf(indexed))
            zip.closeEntry()
        }
        return file
    }

    @Test
    fun shorterLongerEmptyAndEqualLengthReplacementsDropOldValidators() {
        for (text in listOf("short", "a longer replacement", "", "modified", "测试替换")) {
            val file = archive(text)
            InstalledWebAssets(listOf(file.path)).use { site ->
                val actual = requireNotNull(site.resolve(root, indexed))
                assertThat(actual.size).isEqualTo(text.toByteArray().size.toLong())
                assertThat(actual.crc).isEqualTo(crc(text.toByteArray()))
                assertThat(actual.sha256).isNull()
                assertThat(actual.seekable).isFalse()
            }
        }
    }

    @Test
    fun editedFilesRevalidateAcrossRestartsWithoutReusingTheirExportValidator() {
        val file = archive("modified")
        val tag = InstalledWebAssets(listOf(file.path)).use { site ->
            val edited = requireNotNull(site.resolve(root, indexed))
            assertThat(site.validator(indexed)).isEqualTo("\"sha256-${indexed.sha256}\"")
            site.validator(edited)
        }
        assertThat(tag).startsWith("\"apk-")
        InstalledWebAssets(listOf(file.path)).use { site ->
            assertThat(site.validator(requireNotNull(site.resolve(root, indexed)))).isEqualTo(tag)
        }
        InstalledWebAssets(listOf(archive("modified").path)).use { site ->
            assertThat(site.validator(requireNotNull(site.resolve(root, indexed)))).isNotEqualTo(tag)
        }
    }

    @Test
    fun unchangedBytesKeepStrongValidatorsAndInstalledCompressionControlsRanges() {
        val stored = archive("original", stored = true)
        InstalledWebAssets(listOf(stored.path)).use { site ->
            assertThat(site.resolve(root, indexed)).isSameInstanceAs(indexed)
            assertThat(site.resolve(root, indexed.copy(seekable = false))).isEqualTo(indexed)
            assertThat(site.resolve(root, indexed.copy(sha256 = null))?.sha256).isNull()
        }
        InstalledWebAssets(listOf(archive("original").path)).use { site ->
            assertThat(site.resolve(root, indexed)).isEqualTo(indexed.copy(seekable = false))
        }
    }

    @Test
    fun splitAndMultiSiteReplacementsStayWithinTheSelectedSite() {
        val nested = "multiweb_sites/site1/frontend_app"
        val base = archive("original", folder = nested)
        val split = archive("second", folder = nested, stored = true)
        val extra = archive("script", folder = nested, name = "js/app.js")
        InstalledWebAssets(listOf(base.path, split.path, extra.path)).use { site ->
            val actual = requireNotNull(site.resolve(nested, indexed))
            assertThat(actual.size).isEqualTo(6L)
            assertThat(actual.seekable).isTrue()
            assertThat(actual.sha256).isNull()
            assertThat(site.resolve(root, indexed)).isNull()
            val extracted = requireNotNull(site.extractionIndex(nested)).associateBy { it.path }
            assertThat(extracted.keys).containsExactly(path, "js/app.js")
            assertThat(extracted[path]?.crc).isEqualTo(actual.crc)
            assertThat(site.extractionIndex("multiweb_sites/site2/frontend_app")).isNull()
        }
    }

    @Test
    fun deletedFilesCannotReturnAnIndexedNotModifiedResponse() {
        InstalledWebAssets(listOf(archive("new", name = "new.html").path)).use { site ->
            assertThat(site.resolve(root, indexed)).isNull()
            assertThat(site.extractionIndex(root)?.single()?.path).isEqualTo("new.html")
        }
    }

    @Test
    fun extractionRejectsUnsafeArchiveNames() {
        InstalledWebAssets(listOf(archive("bad", name = "../bad").path)).use { site ->
            assertThat(site.extractionIndex(root)).isNull()
        }
    }

    @Test
    fun onlyAnUpdateWithPreviouslyImmutableResourcesNeedsCacheRefresh() {
        val prefs = host.getSharedPreferences("site", Context.MODE_PRIVATE)
        val first = InstalledWebAssets(listOf(archive("first").path), prefs)
        val next = InstalledWebAssets(listOf(archive("next").path), prefs)
        val last = InstalledWebAssets(listOf(archive("last").path), prefs)
        assertThat(first.prepareCache(host)).isFalse()
        assertThat(next.prepareCache(host)).isFalse()
        next.noteImmutableResponse()
        assertThat(next.prepareCache(host)).isFalse()
        assertThat(last.prepareCache(host)).isTrue()
        var clears = 0
        last.refreshCacheIfNeeded { clears++ }
        last.refreshCacheIfNeeded { clears++ }
        assertThat(clears).isEqualTo(1)
        assertThat(last.prepareCache(host)).isFalse()
        assertThat(prefs.getBoolean("immutable", false)).isFalse()
    }
}
