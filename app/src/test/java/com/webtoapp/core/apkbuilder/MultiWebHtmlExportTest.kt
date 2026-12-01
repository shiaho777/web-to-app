package com.webtoapp.core.apkbuilder

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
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
    fun `multi site exports the HTML project with and without resource encryption`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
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
