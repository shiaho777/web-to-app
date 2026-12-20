package com.webtoapp.core.sample

import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.apkbuilder.ApkBuildInputs
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.MultiWebConfig
import com.webtoapp.data.model.MultiWebSite
import com.webtoapp.data.model.WebApp
import com.webtoapp.ui.appearance.AppearanceStore
import com.webtoapp.ui.appearance.Palette
import com.webtoapp.ui.theme.ThemeManager
import java.io.File
import java.util.zip.ZipInputStream
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

internal object SamplePages311 {
    val files by lazy {
        ZipInputStream(checkNotNull(javaClass.getResourceAsStream("/sample-pages-v6.zip"))).use { zip ->
            buildMap {
                while (true) {
                    val entry = zip.nextEntry ?: break
                    put(entry.name, zip.readBytes().decodeToString())
                }
            }
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LegacySamplePageTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val style = Regex("""<style id="webtoapp-sample-v6"[^>]*>[^<]+</style>""")

    @Test
    fun `cached 3 1 1 previews follow appearance and retain every localized template and database`(): Unit = runBlocking {
        val cache = File(context.filesDir, "sample_projects")
        val fixtures = SamplePages311.files
        fixtures.forEach { (name, source) -> File(cache, name).apply { parentFile!!.mkdirs() }.writeText(source) }
        val pages = fixtures.keys.filterNot { it.endsWith("style.css") }
        assertThat(pages).hasSize(65)
        val theme = ThemeManager.getInstance(context)
        theme.setDarkMode(ThemeManager.DarkModeSettings.LIGHT)
        val data = byteArrayOf(0, 1, -1, 3)
        pages.forEach { name ->
            val dir = File(cache, name.substringBefore('/'))
            File(dir, "db.sqlite3").writeBytes(data)
            SampleColors.refresh(context, dir)
            val html = File(cache, name).readText()
            assertThat(html).contains("color-scheme:light;")
            assertThat(html).contains("--bg:var(--paper);")
            assertThat(html).contains(if (name.endsWith("views.py")) ":root{{color-scheme:" else ":root{color-scheme:")
        }
        theme.setDarkMode(ThemeManager.DarkModeSettings.DARK)
        pages.forEach { name ->
            val dir = File(cache, name.substringBefore('/'))
            SampleColors.refresh(context, dir)
            val html = File(cache, name).readText()
            assertThat(style.findAll(html).count()).isEqualTo(1)
            assertThat(html).contains("color-scheme:dark;")
            assertThat(html.replace(style, "")).isEqualTo(fixtures.getValue(name))
            assertThat(File(dir, "db.sqlite3").readBytes()).isEqualTo(data)
        }
        fixtures.filterKeys { it.endsWith("style.css") }.forEach { (name, css) ->
            assertThat(File(cache, name).readText()).isEqualTo(css)
        }
    }

    @Test
    fun `edits before and after migration including user styles are never rewritten`(): Unit = runBlocking {
        val root = File(context.filesDir, "projects/saved").apply { mkdirs() }
        val original = SamplePages311.files.getValue("nodejs-express/server.js")
        val server = File(root, "server.js")
        val edited = original.replaceFirst("<title>", "<title>Mine ")
        server.writeText(edited)
        SampleColors.refresh(context, root)
        assertThat(server.readText()).isEqualTo(edited)
        server.writeText(original)
        val appearance = AppearanceStore(context)
        appearance.chooseColor(Palette.IVORY.name, reset = true)
        SampleColors.refresh(context, root)
        val migrated = server.readText()
        assertThat(migrated).contains("webtoapp-sample-v6")
        appearance.chooseColor(Palette.BLUSH.name)
        for (custom in listOf(migrated + "\n", migrated.replace("--paper:", "--custom:"))) {
            server.writeText(custom)
            SampleColors.refresh(context, root)
            assertThat(server.readText()).isEqualTo(custom)
        }
        val theme = "wp-content/themes/flavor-blog"
        val dir = File(root, theme).apply { mkdirs() }
        val php = SamplePages311.files.getValue("wp-blog/$theme/index.php")
        File(dir, "index.php").writeText(php)
        File(dir, "style.css").writeText(SamplePages311.files.getValue("wp-blog/$theme/style.css") + "body{}")
        SampleColors.refresh(context, root)
        assertThat(File(dir, "index.php").readText()).isEqualTo(php)
    }

    @Test
    fun `multi site refresh handles flattened pages and leaves unrelated projects and placeholders alone`(): Unit = runBlocking {
        val sources = File(context.filesDir, "html_projects")
        val original = SamplePages311.files.getValue("react-demo-ar/dist/index.html")
        val site = File(sources, "legacy/index.html").apply { parentFile!!.mkdirs(); writeText(original) }
        val other = site.copyTo(File(sources, "other/index.html"))
        val placeholder = File(sources, "legacy/archives/index.html").apply { parentFile!!.mkdirs(); writeText("{}\n") }
        val app = WebApp(
            name = "Sites", url = "", appType = AppType.MULTI_WEB,
            multiWebConfig = MultiWebConfig(sites = listOf(
                MultiWebSite(id = "a", appType = "FRONTEND", sourceProjectId = "legacy"),
                MultiWebSite(id = "b", appType = "HTML", sourceProjectId = "legacy")
            ), projectId = "sites")
        )
        ApkBuildInputs(context, app).prepareProjects()
        assertThat(site.readText()).contains("webtoapp-sample-v6")
        assertThat(site.readText().replace(style, "")).isEqualTo(original)
        assertThat(other.readText()).isEqualTo(original)
        assertThat(placeholder.readText()).isEqualTo("{}\n")
    }
}
