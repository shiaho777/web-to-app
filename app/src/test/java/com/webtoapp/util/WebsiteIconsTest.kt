package com.webtoapp.util

import com.google.common.truth.Truth.assertThat
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Test
import com.webtoapp.core.host.icons.IconImage
import com.webtoapp.core.host.icons.IconSource
import java.nio.file.Files

class WebsiteIconsTest {
    private val page = "https://example.org/app/start".toHttpUrl()

    @Test
    fun resolvesBaseAndManifestIndependentlyAndKeepsFallbacks() {
        val icons = WebsiteIcons.parse(page, """
            <base href='../static/'>
            <link href='icon-32.png' rel='shortcut icon' sizes='16x16 32x32'>
            <link rel="apple-touch-icon" href="touch.png?v=1&amp;b=2">
            <link href=manifest.json rel=manifest>
            <meta content='//cdn.example.org/card' property='og:image'>
        """.trimIndent())
        assertThat(icons.manifest.toString()).isEqualTo("https://example.org/static/manifest.json")
        val manifest = WebsiteIcons.manifestIcons("https://cdn.example.org/assets/app.json".toHttpUrl(), """
            {"icons":[{"src":"large.png","sizes":"512x512"},{"src":"mono","purpose":"monochrome"},{"src":"file:///local"}]}
        """.trimIndent())
        val candidates = icons.candidates(manifest)
        assertThat(candidates.map { it.url.toString() }).containsExactly(
            "https://cdn.example.org/assets/large.png", "https://example.org/static/touch.png?v=1&b=2",
            "https://example.org/static/icon-32.png", "https://example.org/favicon.ico", "https://cdn.example.org/card"
        ).inOrder()
        assertThat(candidates[2].size).isEqualTo(32)
        assertThat(candidates.last().score(1200, 630)).isEqualTo(0)
        assertThat(candidates.last().score(256, 256)).isGreaterThan(0)
        assertThat(candidates[1].score(180, 180)).isGreaterThan(candidates.first().score(16, 16))
    }

    @Test
    fun ignoresInvalidSchemesCredentialsAndMalformedManifest() {
        assertThat(WebsiteIcons.pageUrl("content://icons/1")).isNull()
        assertThat(WebsiteIcons.pageUrl("https://user:password@example.org/")).isNull()
        val icons = WebsiteIcons.parse(page, "<link rel='icon' href='javascript:void(0)'><link rel='icon' href='/favicon.ico'>")
        assertThat(icons.candidates(WebsiteIcons.manifestIcons(page, "<html>"))).hasSize(1)
    }

    @Test
    fun keepsQuotedSvgAndManifestDataWithoutMistakingExamplesForIcons() {
        val svg = "<svg xmlns='http://www.w3.org/2000/svg'><text>🌙 +</text></svg>"
        val inline = "data:image/svg+xml;charset=utf-8,$svg"
        val parsed = WebsiteIcons.parse(page, """
            <script>let text = "<link rel='icon' href='unsafe.png'>"</script>
            <!-- <link rel="icon" href="missing.png"> -->
            <link rel="shortcut ICON" href="$inline">
            <link href="data:image/svg+xml,%3Csvg%3E%2B%3C/svg%3E" rel="icon">
            <svg><circle r="9"/></svg>
        """)
        val entries = WebsiteIcons.manifestIcons(page, """{"icons":[{"src":"data:image/png;base64,QUJD"}]}""")
        val data = parsed.candidates(entries).mapNotNull { it.inline }.map { IconImage.inline(it)?.decodeToString() }
        assertThat(data).containsExactly(svg, "<svg>+</svg>", "ABC")
        assertThat(parsed.icons.filter { it.inline == null }.map { it.kind }).containsExactly(WebsiteIcon.Kind.ROOT)
        val percent = "<svg width='100%' height='100%'></svg>"
        assertThat(IconImage.inline("data:image/svg+xml,$percent")?.decodeToString()).isEqualTo(percent)
        assertThat(IconImage.inline("data:image/svg+xml,%xx")).isNull()
        assertThat(IconImage.inline("data:text/html,hello")).isNull()
        assertThat(IconImage.inline("data:image/png;base64,!")).isNull()
    }

    @Test
    fun readsOnlyProjectFilesAndRejectsLinksOutsideTheRoot() {
        val root = Files.createTempDirectory("icons").toFile()
        try {
            val dir = root.resolve("project").apply { mkdir() }
            val file = dir.resolve("app icon.png").apply { writeText("image") }
            val outside = root.resolve("outside.png").apply { writeText("private") }
            Files.createSymbolicLink(dir.resolve("leak").toPath(), outside.toPath())
            val project = IconSource.Project(dir.path, "pages/app.html")
            fun read(value: String) = project.read(project.page.resolve(value)!!, 8)?.decodeToString()
            assertThat(read("../app%20icon.png?v=3")).isEqualTo("image")
            assertThat(read("../../outside.png")).isNull()
            assertThat(read("/leak")).isNull()
            assertThat(read("/..%2foutside.png")).isNull()
            assertThat(read("https://example.com/app%20icon.png")).isNull()
            val manual = IconSource.Project(files = mapOf("alias.svg" to file.path))
            assertThat(manual.read(manual.page.resolve("alias.svg")!!, 5)?.decodeToString()).isEqualTo("image")
            assertThat(manual.read(manual.page.resolve("alias.svg")!!, 3)).isNull()
            assertThat(manual.read(manual.page.resolve("app%20icon.png")!!, 10)).isNull()
        } finally {
            root.deleteRecursively()
        }
    }
}
