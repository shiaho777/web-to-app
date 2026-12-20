package com.webtoapp.core.engine

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import org.junit.Assume.assumeTrue
import org.junit.Test

class WebViewLoginsTest {
    private val origin = "https://login.example.org"
    private val url = "$origin/sign-in"

    @Test
    fun requiresCommittedSecureMainPageAndOneRecentRealTouch() {
        val page = WebLoginPage()
        page.start(url)
        page.touch(100)
        page.commit(url)
        assertThat(page.accept(url, origin, true, 101)).isNull()
        page.touch(200)
        assertThat(page.accept(url, origin, false, 210)).isNull()
        assertThat(page.accept(url, "$origin:444", true, 210)).isNull()
        assertThat(page.accept("https://other.example.org", origin, true, 210)).isNull()
        assertThat(page.accept(url, origin, true, 211)).isEqualTo(origin)
        assertThat(page.accept(url, origin, true, 212)).isNull()
        page.touch(300)
        assertThat(page.accept(url, origin, true, 2301)).isNull()
        page.touch(null)
        assertThat(page.accept(url, origin, true, 2302)).isNull()
    }

    @Test
    fun navigationFailureAndMismatchedCommitsInvalidateTrust() {
        for (unsafe in listOf(null, "http://login.example.org", "file:///local", "about:blank")) {
            val page = WebLoginPage()
            page.start(url)
            page.commit(url)
            assertThat(page.matches(url, origin)).isTrue()
            page.start(unsafe)
            assertThat(page.matches(url, origin)).isFalse()
            page.commit(url)
            page.touch(10)
            assertThat(page.accept(url, origin, true, 11)).isNull()
        }
        val page = WebLoginPage()
        page.start(url)
        page.commit("https://other.example.org")
        page.touch(10)
        assertThat(page.accept(url, origin, true, 11)).isNull()
    }

    @Test
    fun realDocumentScriptChecksFieldsAndRevalidatesBeforeWriting() {
        val node = System.getenv("NODE_BINARY") ?: System.getenv("PATH").orEmpty().split(File.pathSeparator)
            .map { File(it, "node") }.firstOrNull { it.isFile && it.canExecute() }?.absolutePath
        assumeTrue("Node.js is required to execute the WebView login script", node != null)
        val src = listOf(File("src"), File("app/src")).first { File(it, "main/assets").isDirectory }
        val cases = File(src, "test/resources/webview-login.cjs")
        val script = File(src, "main/assets/webview_login.js")
        val process = ProcessBuilder(node!!, cases.absolutePath, script.absolutePath).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().use { it.readText() }
        assertWithMessage(output).that(process.waitFor()).isEqualTo(0)
    }
}
