package com.webtoapp.core.apkbuilder

import com.google.common.truth.Truth.assertThat
import com.webtoapp.withHostServices
import com.webtoapp.core.adblock.AdBlockFilterCache
import com.webtoapp.core.shell.StartupAssetIndex
import com.webtoapp.data.model.WebApp
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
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

    @Test
    fun cachedSubscriptionContentControlsReuseAndOverlayOffline() = withHostServices(context) { verifySubscriptionExport() }

    private fun verifySubscriptionExport(): Unit = runBlocking {
        assumeTrue(context.assets.list("template").orEmpty().contains("webview_shell.apk"))
        val builder = ApkBuilder(context)
        val url = "https://filters.example.org/offline"
        val app = WebApp(name = "Filters", url = "https://example.org", adBlockEnabled = true,
            adBlockSubscriptions = listOf(url))
        suspend fun build(input: WebApp = app, force: Boolean = false): Pair<String, String?> {
            val result = builder.buildApk(input, force)
            check(result is BuildResult.Success) { result.toString() }
            return result.buildMode to ZipFile(result.apkFile).use { zip ->
                zip.getEntry("assets/wta_adblock_compiled.txt")?.let {
                    zip.getInputStream(it).bufferedReader().use { reader -> reader.readText() }
                }
            }
        }
        val first = "||first.example.org^"
        val second = "||second.example.org^"
        AdBlockFilterCache.saveSourceContent(context, url, first)
        assertThat(build().second).isEqualTo(first)
        assertThat(build()).isEqualTo(IncrementalBuildMode.REUSE_UNSIGNED.name to first)
        AdBlockFilterCache.saveSourceContent(context, url, second)
        val overlay = build()
        assertThat(overlay).isEqualTo(IncrementalBuildMode.CONTENT_OVERLAY.name to second)
        assertThat(build(force = true).second).isEqualTo(overlay.second)
        assertThat(build(app.copy(adBlockSubscriptions = emptyList())).second.orEmpty()).doesNotContain(second)
        assertThat(build(app.copy(adBlockEnabled = false)).second).isNull()
    }
}
