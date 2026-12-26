package com.webtoapp.util

import com.google.common.truth.Truth.assertThat
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Test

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
}
