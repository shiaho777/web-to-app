package com.webtoapp.core.sample

import com.google.common.truth.Truth.assertThat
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
@Config(sdk = [33])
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
                assertThat(html).contains("#ecede7")
                assertThat(html).doesNotContain("<script src=\"http")
                if (name.startsWith("nodejs-")) assertThat(File(directory, "http.js").length()).isGreaterThan(0L)
                if (name == "react-demo" || name == "vue-demo") {
                    assertThat(File(directory, "dist/runtime.js").length()).isGreaterThan(1000L)
                }
            }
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
