package com.webtoapp.core.apkbuilder

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.withHostServices
import com.webtoapp.core.webview.PackagedWebMetadata
import com.webtoapp.data.database.AppDatabase
import com.webtoapp.data.model.ApkEncryptionConfig
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.HtmlConfig
import com.webtoapp.data.model.MultiWebConfig
import com.webtoapp.data.model.MultiWebSite
import com.webtoapp.data.model.WebApp
import java.io.File
import java.util.zip.ZipFile
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], shadows = [DemoApkExportTest.ArchivePackageManager::class])
class MultiWebHtmlExportTest {
    @Test
    fun `editing a linked project refreshes the multi site APK even when its collection copy is unchanged`(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assumeTrue("shell template required", "webview_shell.apk" in context.assets.list("template").orEmpty())
        val projects = File(context.filesDir, "html_projects")
        val source = File(projects, "source").apply { mkdirs() }
        val collection = File(projects, "collection")
        val page = File(source, "index.html").apply { writeText("first") }
        val copy = page.copyTo(File(collection, "local/index.html"))
        val site = MultiWebSite(
            id = "local", name = "Local", type = "EXISTING", appType = "HTML",
            sourceProjectId = source.name, localFilePath = "local/index.html"
        )
        val app = WebApp(
            name = "Linked", url = "", appType = AppType.MULTI_WEB,
            multiWebConfig = MultiWebConfig(sites = listOf(site), projectId = collection.name),
            apkExportConfig = ApkExportConfig(customPackageName = "com.example.linked")
        )
        val builder = ApkBuilder(context)
        suspend fun export(expectedMode: IncrementalBuildMode) {
            val result = builder.buildApk(app)
            check(result is BuildResult.Success) { result.toString() }
            ZipFile(result.apkFile).use { zip ->
                val entry = zip.getEntry("assets/multiweb_sites/local/html/index.html")
                assertThat(zip.getInputStream(entry).bufferedReader().use { it.readText() }).isEqualTo(page.readText())
            }
            assertThat(result.buildMode).isEqualTo(expectedMode.name)
        }

        export(IncrementalBuildMode.FULL)
        export(IncrementalBuildMode.REUSE_UNSIGNED)
        val stamp = page.lastModified()
        page.writeText("other")
        assertThat(page.setLastModified(stamp)).isTrue()
        assertThat(copy.readText()).isEqualTo("first")
        export(IncrementalBuildMode.CONTENT_OVERLAY)
        assertThat(copy.delete()).isTrue()
        val inputs = ApkBuildInputs(context, app)
        assertThat(BuildInputPreflight.check(inputs.preflight()).passed).isTrue()
        export(IncrementalBuildMode.CONTENT_OVERLAY)
        export(IncrementalBuildMode.REUSE_UNSIGNED)
        assertThat(page.delete()).isTrue()
        copy.writeText("stale")
        assertThat(BuildInputPreflight.check(inputs.preflight()).passed).isFalse()
    }

    @Test
    fun `multi site exports the HTML project with and without resource encryption`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        withHostServices(context) { exportCollection(context) }
    }

    private fun exportCollection(context: Context) = runBlocking {
        assumeTrue("shell template required", "webview_shell.apk" in context.assets.list("template").orEmpty())
        val projects = File(context.filesDir, "html_projects")
        val source = File(projects, "source")
        val collection = File(projects, "collection")
        val entry = "pages/home.html"
        val page = File(source, entry).apply {
            parentFile?.mkdirs()
            writeText("<html>Multi-site export</html>")
        }
        val localPath = "first/$entry"
        page.copyTo(File(collection, localPath))
        val sourceId = AppDatabase.getInstance(context).webAppDao().insert(
            WebApp(name = "Source", url = "", appType = AppType.HTML, htmlConfig = HtmlConfig(projectId = source.name, entryFile = entry))
        )
        val site = MultiWebSite(
            id = "first", name = "Local page", type = "EXISTING", appType = "HTML",
            sourceAppId = sourceId, sourceProjectId = source.name, localFilePath = localPath
        )
        val sites = listOf(site, MultiWebSite(id = "web", name = "Web", url = "https://example.org"))
        val builder = ApkBuilder(context)
        for (encrypted in listOf(false, true)) {
            val app = WebApp(
                name = "HTML Collection", url = "", appType = AppType.MULTI_WEB,
                multiWebConfig = MultiWebConfig(sites = sites, projectId = collection.name),
                apkExportConfig = ApkExportConfig(
                    customPackageName = "com.example.htmlcollection",
                    encryptionConfig = ApkEncryptionConfig(enabled = encrypted, keyMode = "EMBEDDED")
                )
            )
            val result = builder.buildApk(app)
            check(result is BuildResult.Success) { "Export with encryption=$encrypted failed: $result" }
            ZipFile(result.apkFile).use { zip ->
                val root = "multiweb_sites/first/html"
                val path = "assets/$root/$entry"
                assertThat(zip.getEntry("$path.enc") != null).isEqualTo(encrypted)
                assertThat(zip.getEntry(path) != null).isEqualTo(!encrypted)
                val metadata = zip.getInputStream(zip.getEntry("assets/${PackagedWebMetadata.path(root)}"))
                    .use { checkNotNull(PackagedWebMetadata.decode(it)) }
                assertThat(metadata.entry).isEqualTo(entry)
                assertThat(metadata.encrypted).isEqualTo(encrypted)
            }
        }
    }
}
