package com.webtoapp.core.apkbuilder

import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.shell.StartupAssetIndex
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [DemoApkExportTest.ArchivePackageManager::class])
class RuntimeRefreshExportTest {
    private val context get() = RuntimeEnvironment.getApplication()

    @Test
    fun contentDigestTracksNamesAndBytesButIgnoresOrderAndTime() {
        fun digest(root: String, files: List<Pair<String, String>>, time: Long = 0): String {
            val archive = File(context.cacheDir, "content.zip")
            StartupIndexedZipOutputStream(archive.outputStream()).use { output ->
                for ((name, content) in files) {
                    output.putNextEntry(ZipEntry("assets/$root/$name").also { it.time = time })
                    output.write(content.toByteArray())
                }
                output.writeStartupIndices()
            }
            return ZipFile(archive).use { zip ->
                zip.getInputStream(zip.getEntry("assets/${StartupAssetIndex.digestPath(root)}"))
                    .bufferedReader().use { it.readText() }
            }
        }
        for (root in listOf("nodejs_app", "go_app", "python_app", "python_runtime/lib", "wordpress", "php_app", "multiweb_sites/site1/html")) {
            val files = listOf("index" to "old", "sub/f.enc" to "one")
            val first = digest(root, files)
            assertThat(first).hasLength(64)
            assertThat(digest(root, files.reversed(), 1500000000000)).isEqualTo(first)
            assertThat(digest(root, files.dropLast(1))).isNotEqualTo(first)
            assertThat(digest(root, listOf("index" to "new", files.last()))).isNotEqualTo(first)
            assertThat(digest(root, listOf("other" to "old", files.last()))).isNotEqualTo(first)
            assertThat(digest(root, listOf(files.first(), "sub/f.enc" to "two"))).isNotEqualTo(first)
        }
    }
}
