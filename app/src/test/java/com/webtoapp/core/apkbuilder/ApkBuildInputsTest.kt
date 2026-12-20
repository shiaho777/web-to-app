package com.webtoapp.core.apkbuilder

import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.host.HostRuntimePrefs
import com.webtoapp.core.shell.ShellConfig
import com.webtoapp.core.sample.SamplePages311
import com.webtoapp.core.sample.SampleProjectExtractor
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.HtmlConfig
import com.webtoapp.data.model.HtmlFile
import com.webtoapp.data.model.HtmlFileType
import com.webtoapp.ui.appearance.AppearanceStore
import com.webtoapp.ui.appearance.Palette
import com.webtoapp.ui.theme.ThemeManager
import com.webtoapp.data.model.MediaConfig
import com.webtoapp.data.model.MultiWebConfig
import com.webtoapp.data.model.MultiWebSite
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.util.GsonProvider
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
    fun rebuildingUpdatesBothLoginFlagsWithoutIncludingTheHostVault(): Unit = runBlocking {
        assumeTrue("webview_shell.apk" in context.assets.list("template").orEmpty())
        val app = WebApp(
            name = "Autofill", url = "https://example.com",
            apkExportConfig = ApkExportConfig(customPackageName = "com.example.autofill")
        )
        val builder = ApkBuilder(context)
        File(context.noBackupFilesDir, "gecko-logins/project-1-1.bin").apply {
            parentFile!!.mkdirs()
            writeText("vault-fixture")
        }
        for (enabled in listOf(true, false)) {
            val result = builder.buildApk(app.copy(webViewConfig = WebViewConfig(
                systemAutofillEnabled = enabled, geckoLoginsEnabled = enabled, webViewLoginsEnabled = !enabled
            )))
            check(result is BuildResult.Success) { result.toString() }
            ZipFile(result.apkFile).use { zip ->
                val config = zip.getInputStream(zip.getEntry("assets/app_config.json")).bufferedReader().use {
                    GsonProvider.gson.fromJson(it, ShellConfig::class.java)
                }
                assertThat(config.webViewConfig.systemAutofillEnabled).isEqualTo(enabled)
                assertThat(config.webViewConfig.geckoLoginsEnabled).isEqualTo(enabled)
                assertThat(config.webViewConfig.webViewLoginsEnabled).isEqualTo(!enabled)
                assertThat(zip.getEntry("assets/webview_login.js")).isNotNull()
                assertThat(zip.entries().asSequence().any { it.name.contains("gecko-logins") }).isFalse()
            }
        }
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

    @Test
    fun `rebuilding a saved weather sample uses current colors before cache lookup`(): Unit = runBlocking {
        assumeTrue("webview_shell.apk" in context.assets.list("template").orEmpty())
        val sample = SampleProjectExtractor.extractSampleProject(context, "vite-vanilla").getOrThrow()
        checkWeatherExports(File(sample, "dist/index.html").readText(), "webtoapp-sample-colors")
    }

    @Test
    fun `rebuilding a 3 1 1 weather sample updates colors without replacing its script`(): Unit = runBlocking {
        assumeTrue("webview_shell.apk" in context.assets.list("template").orEmpty())
        checkWeatherExports(SamplePages311.files.getValue("vite-vanilla/dist/index.html"), "function searchCity()")
    }

    private suspend fun checkWeatherExports(source: String, marker: String) {
        val appearance = AppearanceStore(context)
        appearance.chooseColor(Palette.IVORY.name, reset = true)
        ThemeManager.getInstance(context).setDarkMode(ThemeManager.DarkModeSettings.LIGHT)
        val root = File(context.filesDir, "html_projects/weather").apply { mkdirs() }
        val index = File(root, "index.html").apply { writeText(source) }
        val app = WebApp(
            name = "Weather", url = "", appType = AppType.FRONTEND,
            htmlConfig = HtmlConfig(
                projectId = root.name,
                files = listOf(HtmlFile(index.name, index.absolutePath, HtmlFileType.HTML))
            ),
            apkExportConfig = ApkExportConfig(customPackageName = "com.example.sampleweather")
        )
        val builder = ApkBuilder(context)
        suspend fun export(expected: String) {
            val result = builder.buildApk(app)
            check(result is BuildResult.Success) { result.toString() }
            ZipFile(result.apkFile).use { zip ->
                val page = zip.getInputStream(zip.getEntry("assets/frontend_app/index.html")).bufferedReader().use { it.readText() }
                assertThat(page).contains("--primary:#$expected;")
                assertThat(page).contains(marker)
            }
        }
        export("484639")
        appearance.chooseColor(Palette.BLUSH.name)
        export("802F50")
    }
}
