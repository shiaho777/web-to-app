package com.webtoapp.core.desktopbuilder

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.GalleryConfig
import com.webtoapp.data.model.GalleryItem
import com.webtoapp.data.model.GalleryItemType
import com.webtoapp.data.model.GoAppConfig
import com.webtoapp.data.model.HtmlConfig
import com.webtoapp.data.model.MediaConfig
import com.webtoapp.data.model.MultiWebConfig
import com.webtoapp.data.model.MultiWebSite
import com.webtoapp.data.model.NodeJsConfig
import com.webtoapp.data.model.PhpAppConfig
import com.webtoapp.data.model.PythonAppConfig
import com.webtoapp.data.model.ViewportMode
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.data.model.WordPressConfig
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DesktopScriptTest {
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val output = File("build/desktop-fixtures")
    private val origin = "https://fixture.invalid"
    private val sites = listOf(
        MultiWebSite(id = "one", name = "First", url = "$origin/first"),
        MultiWebSite(id = "two", name = "Second", type = "INLINE_HTML", inlineHtml = "<!doctype html><title>Local</title><p>Second</p>")
    )

    private fun sample(type: AppType, mode: String, gecko: Boolean): WebApp {
        val app = WebApp(name = "Desktop Test", url = "", appType = type,
            apkExportConfig = ApkExportConfig(engineType = if (gecko) "GECKOVIEW" else "SYSTEM_WEBVIEW"))
        return when (type) {
            AppType.MULTI_WEB -> app.copy(multiWebConfig = MultiWebConfig(sites = sites, displayMode = mode))
            AppType.GALLERY -> app.copy(galleryConfig = GalleryConfig(items = listOf(
                GalleryItem(path = "$origin/image.png", type = GalleryItemType.IMAGE, name = "Photo")
            )))
            AppType.IMAGE -> app.copy(mediaConfig = MediaConfig("$origin/image.png"))
            AppType.VIDEO -> app.copy(mediaConfig = MediaConfig("$origin/video.mp4", autoPlay = false))
            AppType.WEB -> app.copy(url = "$origin/page")
            AppType.HTML, AppType.FRONTEND -> app.copy(htmlConfig = HtmlConfig(projectId = "sample", entryFile = "index.html"))
            AppType.NODEJS_APP -> app.copy(nodejsConfig = NodeJsConfig())
            AppType.WORDPRESS -> app.copy(wordpressConfig = WordPressConfig())
            AppType.PYTHON_APP -> app.copy(pythonAppConfig = PythonAppConfig())
            AppType.PHP_APP -> app.copy(phpAppConfig = PhpAppConfig())
            AppType.GO_APP -> app.copy(goAppConfig = GoAppConfig())
        }
    }

    @Test
    fun assembleDesktopPagesForBothEngines() = runBlocking {
        val source = File(context.filesDir, "html_projects/sample").apply { mkdirs() }
        File(source, "index.html").writeText("<!doctype html><title>Local</title><p>Sample</p>")
        for (gecko in listOf(false, true)) {
            val engine = if (gecko) "gecko" else "system"
            for (type in AppType.entries.filter { it.supportsDesktop }) {
                val modes = if (type == AppType.MULTI_WEB) listOf("DRAWER", "TABS", "TOP_TABS", "CARDS", "FEED") else listOf(type.name)
                for (mode in modes) {
                    val project = DesktopProject(sample(type, mode, gecko))
                    assertThat(project.problem()).isNull()
                    val config = project.config { it }
                    val page = config.getJSONObject("page")
                    val runtime = File(output, "$engine/$mode")
                    runtime.mkdirs()
                    DesktopContent(context, project, runtime, null).write(page)
                    DesktopFeatures.install(context, project, config, gecko)
                    assertThat(config.getBoolean("gecko")).isEqualTo(gecko)
                    assertThat(config.getString("bootstrap")).contains("function desktopServices(")
                    assertThat(page.has("content")).isEqualTo(project.generated)
                    if (project.generated) {
                        assertThat(File(runtime, "www/index.html").readText()).contains("wta-startup")
                        assertThat(config.getString("bootstrap")).contains("function desktopContent(")
                    }
                    if (gecko) File(runtime, "prefs.js").writeText(project.geckoPreferences())
                    File(runtime, "config.json").writeText(config.toString())
                }
            }
        }
        val project = DesktopProject(sample(AppType.WEB, "", false).copy(webViewConfig = WebViewConfig(
            viewportMode = ViewportMode.FIT_SCREEN,
            virtualController = WebViewConfig().virtualController.copy(enabled = true)
        )))
        val config = project.config { it }
        val page = config.getJSONObject("page")
        for (key in listOf("splash", "recovery", "offline", "environment", "staticPack")) page.put(key, JSONObject())
        page.getJSONObject("desktop").put("inbox", JSONObject()).put("smart", JSONObject())
            .put("bridge", JSONObject().put("directory", true).put("networkScope", "SAME_ORIGIN"))
        DesktopFeatures.install(context, project, config, true)
        val script = config.getString("bootstrap")
        assertThat(script).contains("function smartNotifications(")
        File(output, "combined.js").writeText("($script)($page);")
    }
}
