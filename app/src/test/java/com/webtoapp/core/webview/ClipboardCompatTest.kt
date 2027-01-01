package com.webtoapp.core.webview

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.webtoapp.data.model.WebViewConfig
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ClipboardCompatTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test
    fun clipboardNeedsBothProjectGrantsAndJavaScript() {
        val config = WebViewConfig(popupBlockerEnabled = false)
        assertThat(config.usesClipboardCompat).isTrue()
        for (disabled in listOf(
            config.copy(javaScriptEnabled = false),
            config.copy(enableClipboardPolyfill = false),
            config.copy(enableNativeBridge = false),
            config.copy(nativeBridgeCapabilities = config.nativeBridgeCapabilities.copy(clipboard = false))
        )) {
            assertThat(disabled.usesClipboardCompat).isFalse()
            assertThat(BrowserCompatibilityScripts.build(disabled, false, null) { null })
                .doesNotContain("__webtoapp_clipboard_polyfill__")
        }
    }

    @Test
    fun browserAndNativeClipboardContracts() {
        val node = System.getenv("NODE_BINARY")?.takeIf { it.isNotBlank() }
            ?: System.getenv("PATH").orEmpty().split(File.pathSeparator)
                .map { File(it, "node") }.firstOrNull { it.canExecute() }?.absolutePath
        assumeTrue("Node.js is required for clipboard script tests", node != null)
        val cases = tmp.newFile("clipboard.cjs")
        requireNotNull(javaClass.getResourceAsStream("/clipboard-cases.cjs"))
            .use { input -> cases.outputStream().use { input.copyTo(it) } }
        val web = tmp.newFile("webview.js").apply { writeText(BrowserCompatibilityScripts.CLIPBOARD_POLYFILL_JS) }
        val shared = tmp.newFile("install.js").apply { writeText(ClipboardCompat.install) }
        val gecko = listOf(File("."), File(".."))
            .map { File(it, "app/src/main/assets/web_extensions/wta_native_bridge/clipboard.js") }.first { it.isFile }
        val log = tmp.newFile("clipboard.log")
        val process = ProcessBuilder(node!!, cases.path, web.path, shared.path, gecko.path)
            .redirectErrorStream(true).redirectOutput(log).start()
        try {
            assertThat(process.waitFor(20, TimeUnit.SECONDS)).isTrue()
            assertWithMessage(log.readText()).that(process.exitValue()).isEqualTo(0)
        } finally {
            if (process.isAlive) process.destroyForcibly()
        }
    }
}
