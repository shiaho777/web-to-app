package com.webtoapp.core.errorpage

import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ErrorPageFileTest {

    private lateinit var cacheDir: File

    @Before
    fun setUp() {
        cacheDir = Files.createTempDirectory("wta-error-page").toFile()
    }

    @After
    fun tearDown() {
        cacheDir.deleteRecursively()
    }

    @Test
    fun `write stores the page and returns a file uri`() {
        val html = "<!DOCTYPE html><html><body>离线</body></html>"

        val uri = ErrorPageFile.write(cacheDir, html)

        assertThat(uri).isNotNull()
        val file = File(uri!!.removePrefix("file://"))
        assertThat(file.isFile).isTrue()
        assertThat(file.readText(Charsets.UTF_8)).isEqualTo("\uFEFF$html")
        assertThat(ErrorPageFile.isOwnPage(uri, cacheDir)).isTrue()
    }

    @Test
    fun `write keeps only the newest pages`() {
        val uris = (1..5).map { ErrorPageFile.write(cacheDir, "<p>$it</p>") }

        val dir = File(cacheDir, "gecko_error_pages")
        assertThat(dir.listFiles()?.size).isEqualTo(3)
        assertThat(File(uris.last()!!.removePrefix("file://")).isFile).isTrue()
    }

    @Test
    fun `only uris inside the error page dir count as own pages`() {
        assertThat(ErrorPageFile.isOwnPage(null, cacheDir)).isFalse()
        assertThat(ErrorPageFile.isOwnPage("https://example.com/", cacheDir)).isFalse()
        assertThat(ErrorPageFile.isOwnPage("file://${cacheDir.absolutePath}/other.html", cacheDir)).isFalse()
        assertThat(
            ErrorPageFile.isOwnPage("file://${cacheDir.absolutePath}/gecko_error_pages/error_1.html", cacheDir)
        ).isTrue()
    }

    @Test
    fun `write fails when the error page dir cannot be created`() {
        val blocked = File(cacheDir, "blocked").apply { writeText("not a directory") }

        assertThat(ErrorPageFile.write(blocked, "<p>x</p>")).isNull()
    }
}
