package com.webtoapp.core.apkbuilder

import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.host.HostRuntimePrefs
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.MediaConfig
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
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [DemoApkExportTest.ArchivePackageManager::class])
class ApkBuildInputsTest {
    private val context get() = RuntimeEnvironment.getApplication()

    @Test
    fun `shared site sources are fingerprinted once and unrelated web roots are excluded`() {
        val projects = File(context.filesDir, "html_projects")
        val shared = File(projects, "shared").apply { mkdirs() }
        val unrelated = File(projects, "unrelated").apply { mkdirs() }
        val collection = File(projects, "collection").apply { mkdirs() }
        val sites = listOf(
            MultiWebSite(id = "one", appType = "HTML", sourceProjectId = shared.name),
            MultiWebSite(id = "two", appType = "FRONTEND", sourceProjectId = shared.name),
            MultiWebSite(id = "remote", appType = "WEB", sourceProjectId = unrelated.name)
        )
        val app = WebApp(
            name = "Collection", url = "", appType = AppType.MULTI_WEB,
            multiWebConfig = MultiWebConfig(sites = sites, projectId = collection.name)
        )
        val inputs = ApkBuildInputs(context, app)
        assertThat(inputs.cacheDirectories(null)).containsExactly(collection, shared)
        assertThat(inputs.multiWebSiteSourceDirs).containsExactly("one", shared, "two", shared)
        assertThat(inputs.preflight().multiWebSiteSourceDirs).isEqualTo(inputs.multiWebSiteSourceDirs)
        val request = inputs.verification(File(context.cacheDir, "unsigned.apk"), app.toApkConfig("org.example.collection"), false)
        assertThat(request.multiWebSiteSourceDirs).isEqualTo(inputs.multiWebSiteSourceDirs)
    }

    @Test
    fun `preflight and the exported APK use the same selected media file`(): Unit = runBlocking {
        assumeTrue("webview_shell.apk" in context.assets.list("template").orEmpty())
        val old = File(context.cacheDir, "old.png").apply { writeText("old") }
        val selected = File(context.cacheDir, "selected.png").apply { writeText("selected") }
        val app = WebApp(
            name = "Media", url = old.path, appType = AppType.IMAGE,
            mediaConfig = MediaConfig(mediaPath = selected.path)
        )
        val request = with(ApkExportPreflight) { app.toBuildInputPreflightRequest(context) }
        assertThat(request.mediaContentPath).isEqualTo(selected.path)
        assertThat(ApkBuildInputs(context, app.copy(mediaConfig = MediaConfig(""))).mediaContentPath).isEqualTo(old.path)
        val prefs = HostRuntimePrefs.getInstance(context)
        val previous = prefs.isAdvancedFeaturesEnabledBlocking()
        val result = try {
            prefs.setAdvancedFeaturesEnabled(true)
            ApkBuilder(context).buildApk(app)
        } finally {
            prefs.setAdvancedFeaturesEnabled(previous)
        }
        check(result is BuildResult.Success) { result.toString() }
        ZipFile(result.apkFile).use { zip ->
            val media = zip.getEntry("assets/media_content.png")
            assertThat(zip.getInputStream(media).use { it.readBytes() }).isEqualTo(selected.readBytes())
        }
    }
}
