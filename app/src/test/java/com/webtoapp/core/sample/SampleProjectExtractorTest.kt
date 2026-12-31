package com.webtoapp.core.sample

import android.app.Application
import com.google.common.truth.Truth.assertThat
import com.webtoapp.ui.appearance.AppearanceStore
import com.webtoapp.ui.appearance.Palette
import com.webtoapp.ui.appearance.Tint
import com.webtoapp.ui.appearance.appearanceColors
import com.webtoapp.ui.appearance.hex
import com.webtoapp.ui.theme.ThemeManager
import java.io.File
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class SampleProjectExtractorTest {

    @Rule @JvmField
    val koinRule = com.webtoapp.util.KoinCleanupRule()

    private val context = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        SampleSharedPackManager.manifestUnreachable = true
        SampleProjectExtractor.clearExtractedProjects(context)
    }

    @After
    fun tearDown() {
        SampleSharedPackManager.manifestUnreachable = false
        SampleProjectExtractor.clearExtractedProjects(context)
    }

    @Test
    fun `python fastapi sample extraction succeeds without shared pack`() = runBlocking {
        val result = SampleProjectExtractor.extractSampleProject(context, "python-fastapi")

        assertThat(result.isSuccess).isTrue()
        val projectDir = File(requireNotNull(result.getOrNull()))
        assertThat(File(projectDir, "main.py").exists()).isTrue()
        val sitePackagesDir = File(projectDir, ".pypackages")
        assertThat(sitePackagesDir.walkTopDown().any { it.isFile }).isFalse()
    }

    @Test
    fun `python fastapi sample extraction reuses cached shared pack`() = runBlocking {
        seedSharedPack("python-fastapi-shared", ".pypackages/requests/__init__.py")

        val result = SampleProjectExtractor.extractSampleProject(context, "python-fastapi")

        assertThat(result.isSuccess).isTrue()
        val projectDir = File(requireNotNull(result.getOrNull()))
        assertThat(File(projectDir, ".pypackages/requests/__init__.py").isFile).isTrue()
    }

    @Test
    fun `python django sample extraction succeeds without shared pack`() = runBlocking {
        val result = SampleProjectExtractor.extractSampleProject(context, "python-django")

        assertThat(result.isSuccess).isTrue()
        val projectDir = File(requireNotNull(result.getOrNull()))
        assertThat(File(projectDir, "manage.py").exists()).isTrue()
        val sitePackagesDir = File(projectDir, ".pypackages")
        assertThat(sitePackagesDir.walkTopDown().any { it.isFile }).isFalse()
    }

    @Test
    fun `all sample pages include their own assets and locale`() = runBlocking {
        val settings = AppearanceStore(context)
        settings.chooseColor(Palette.IVORY.name, reset = true)
        settings.setTint(Tint.RICH)
        ThemeManager.getInstance(context).setDarkMode(ThemeManager.DarkModeSettings.LIGHT)
        val samples = listOf(
            "vue-demo", "react-demo", "vite-vanilla",
            "nodejs-express", "nodejs-fastify", "nodejs-koa",
            "php-vanilla", "php-slim", "php-laravel",
            "python-flask", "python-fastapi", "python-django",
            "go-gin", "go-fiber", "go-echo",
            "wp-blog", "wp-portfolio", "wp-woocommerce",
            "docs-hexo", "docs-vitepress", "docs-mkdocs", "leaflet-bench-finder"
        )
        for (name in samples) {
            for ((suffix, language) in mapOf("" to "zh", "-en" to "en", "-ar" to "ar")) {
                val id = name + suffix
                val directory = File(SampleProjectExtractor.extractSampleProject(context, id).getOrThrow())
                val path = when {
                    name.startsWith("wp-") -> directory.walk().single { it.name == "page.html" }
                    name.startsWith("docs-") -> File(directory, "index.html")
                    name in setOf("vue-demo", "react-demo", "vite-vanilla", "leaflet-bench-finder") -> File(directory, "dist/index.html")
                    else -> File(directory, "sample.html")
                }
                val html = path.readText()
                val direction = if (language == "ar") "rtl" else "ltr"
                assertThat(html).contains("""<html lang="$language" dir="$direction">""")
                assertThat(html).contains("""data-project="$name"""")
                assertThat(html).contains("--paper:#FFFFFF;")
                assertThat(html).contains("button {\n  background: var(--container);")
                assertThat(html).contains("color: var(--on-container);")
                assertThat(html).contains("--primary:#484639;")
                assertThat(html).contains("color-scheme:light;")
                assertThat(html.substringAfter("</style>")).doesNotContainMatch("#[0-9a-fA-F]{6}\\b")
                assertThat(html).doesNotContain("<script src=\"http")
                if (name.startsWith("nodejs-")) assertThat(File(directory, "http.js").length()).isGreaterThan(0L)
                if (name == "react-demo" || name == "vue-demo") {
                    assertThat(File(directory, "dist/runtime.js").length()).isGreaterThan(1000L)
                }
            }
        }
        settings.chooseColor(Palette.BLUE.name)
        ThemeManager.getInstance(context).setDarkMode(ThemeManager.DarkModeSettings.DARK)
        val expected = context.appearanceColors(Palette.BLUE.name, Tint.RICH).dark
        for (id in samples) {
            val dir = File(SampleProjectExtractor.extractSampleProject(context, id).getOrThrow())
            val pages = dir.walkTopDown().filter { it.extension == "html" }.toList()
            assertThat(pages).isNotEmpty()
            pages.forEach { page ->
                val html = page.readText()
                assertThat(html).contains("""<meta name="theme-color" content="${expected.background.hex()}">""")
                assertThat(html).contains("color-scheme:dark;")
                assertThat(html).contains("--primary:${expected.primary.hex()};")
                assertThat(html).contains("--on-primary:${expected.onPrimary.hex()};")
                assertThat(html).contains("--card:${expected.surface.hex()};")
            }
        }
    }

    @Test
    fun `changes in custom tint only refresh generated colors and preserve sample data`() = runBlocking {
        val settings = AppearanceStore(context)
        val seed = "#AC3388"
        settings.chooseColor(seed, reset = true)
        ThemeManager.getInstance(context).setDarkMode(ThemeManager.DarkModeSettings.LIGHT)
        val dir = File(SampleProjectExtractor.extractSampleProject(context, "nodejs-express").getOrThrow())
        val page = File(dir, "sample.html")
        page.appendText("<footer>custom</footer>")
        val original = page.readText()
        val data = File(dir, "todos.json").apply { writeText("local") }
        val other = File(dir, "index.html").apply { writeText("""<meta name="theme-color" content="#AABBCC"><style>body{}</style>""") }
        val untouched = other.readText()
        settings.setTint(Tint.SOFT)
        val cached = SampleProjectExtractor.extractSampleProject(context, "nodejs-express").getOrThrow()
        assertThat(cached).isEqualTo(dir.absolutePath)
        val updated = page.readText()
        assertThat(updated).isNotEqualTo(original)
        assertThat(updated.substringAfter("</style>")).isEqualTo(original.substringAfter("</style>"))
        val colors = context.appearanceColors(seed, Tint.SOFT).light
        assertThat(updated).contains("--paper:${colors.background.hex()};")
        assertThat(updated).contains("--primary:${colors.primary.hex()};")
        assertThat(data.readText()).isEqualTo("local")
        assertThat(other.readText()).isEqualTo(untouched)
    }

    @Test
    fun `system appearance follows device night mode and leaves edited legacy pages alone`() = runBlocking {
        val store = AppearanceStore(context)
        store.chooseColor(Palette.LAVENDER.name, reset = true)
        ThemeManager.getInstance(context).setDarkMode(ThemeManager.DarkModeSettings.SYSTEM)
        val dir = File(SampleProjectExtractor.extractSampleProject(context, "docs-hexo-ar").getOrThrow())
        val page = File(dir, "index.html")
        val archive = File(dir, "archives/index.html")
        val edited = page.readText().replace(
            Regex("""<meta name="theme-color".*?</style>"""),
            """<meta name="theme-color" content="#ecede7">"""
        ) + "custom"
        archive.writeText(edited)
        try {
            RuntimeEnvironment.setQualifiers("+night")
            SampleColors.refresh(context, dir)
            assertThat(page.readText()).contains("color-scheme:dark;")
            RuntimeEnvironment.setQualifiers("+notnight")
            SampleColors.refresh(context, dir)
            assertThat(page.readText()).contains("color-scheme:light;")
            assertThat(archive.readText()).isEqualTo(edited)
        } finally {
            RuntimeEnvironment.setQualifiers("+notnight")
        }
    }

    @Test
    fun `repair missing runtime without deleting project data or legacy samples`() = runBlocking {
        val legacy = File(context.filesDir, "sample_projects/react-demo/dist/index.html")
        checkNotNull(legacy.parentFile).mkdirs()
        legacy.writeText("legacy")
        val directory = File(SampleProjectExtractor.extractSampleProject(context, "react-demo").getOrThrow())
        val local = File(directory, "custom.json")
        local.writeText("local")
        val runtime = File(directory, "dist/runtime.js")
        assertThat(runtime.delete()).isTrue()
        SampleProjectExtractor.extractSampleProject(context, "react-demo").getOrThrow()
        assertThat(runtime.isFile).isTrue()
        assertThat(local.readText()).isEqualTo("local")
        assertThat(legacy.readText()).isEqualTo("legacy")
    }

    @Test
    fun `concurrent requests share a complete extraction`() = runBlocking {
        val projects = List(6) {
            async { SampleProjectExtractor.extractSampleProject(context, "nodejs-koa-en").getOrThrow() }
        }.awaitAll()
        assertThat(projects.distinct()).hasSize(1)
        val directory = File(projects.first())
        assertThat(File(directory, "sample.html").readText()).contains("Notebook")
        assertThat(File(directory, "server.js").readText()).contains("require('./http')")
    }

    @Test
    fun `new tools do not replace users existing v8 projects or databases`() = runBlocking {
        val saved = File(context.filesDir, "sample_projects/v8/python-fastapi").apply { mkdirs() }
        val old = File(saved, "sample.html").apply { writeText("custom catalog") }
        val database = File(saved, "books.sqlite").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val current = File(SampleProjectExtractor.extractSampleProject(context, "python-fastapi").getOrThrow())
        assertThat(current).isNotEqualTo(saved)
        assertThat(File(current, "main.py").readText()).contains("/api/sites")
        assertThat(File(current, "sample.html").readText()).contains("/api/sites")
        assertThat(old.readText()).isEqualTo("custom catalog")
        assertThat(database.readBytes()).isEqualTo(byteArrayOf(1, 2, 3))
    }

    @Test
    fun `creator catalogs point at working sample directories and Material icons`() = runBlocking {
        val catalogs = listOf(
            com.webtoapp.core.frontend.SampleProjectManager.getSampleProjects(),
            com.webtoapp.core.nodejs.NodeSampleManager.getSampleProjects(),
            com.webtoapp.core.python.PythonSampleManager.getSampleProjects(),
            com.webtoapp.core.php.PhpSampleManager.getSampleProjects(),
            com.webtoapp.core.golang.GoSampleManager.getSampleProjects(),
            com.webtoapp.core.wordpress.WordPressSampleManager.getSampleProjects()
        )
        val samples = catalogs.flatten()
        assertThat(samples.map { it.id }.toSet()).hasSize(18)
        for (sample in samples) {
            assertThat(sample.name).isNotEmpty()
            assertThat(sample.description).isNotEmpty()
            assertThat(sample.icon).matches("[a-z_]+")
            assertThat(com.webtoapp.util.SvgIconMapper.getIcon(sample.icon))
                .isNotEqualTo(com.webtoapp.util.SvgIconMapper.getIcon("unknown-icon"))
            val directory = File(SampleProjectExtractor.extractSampleProject(context, sample.id).getOrThrow())
            assertThat(SamplePage(sample.id).isComplete(directory)).isTrue()
        }
    }

    @Test
    fun `offline frontend sources and shipped pages share the same tools`() = runBlocking {
        for ((id, marker) in mapOf("vue-demo" to "sandbox: ''", "react-demo" to "icon.png", "vite-vanilla" to "JSON.parse(draft.value)")) {
            val directory = File(SampleProjectExtractor.extractSampleProject(context, id).getOrThrow())
            val source = File(directory, "main.js").readText().substringAfter("const root =")
            val dist = File(directory, "dist/index.html").readText()
            assertThat(source).contains(marker)
            assertThat(dist).contains(source)
        }
    }

    private fun seedSharedPack(packName: String, vararg files: String) {
        val payloadDir =
            File(context.filesDir, "sample_shared_packs/$packName/$packName")
        files.forEach { rel ->
            File(payloadDir, rel).apply {
                parentFile?.mkdirs()
                writeText("seed")
            }
        }
    }
}
