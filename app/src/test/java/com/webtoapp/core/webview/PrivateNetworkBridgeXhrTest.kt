package com.webtoapp.core.webview

import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PrivateNetworkBridgeXhrTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun `both engines preserve native uploads and report bytes before the bridge response`() {
        val node = System.getenv("NODE_BINARY")?.takeIf { it.isNotBlank() }
            ?: System.getenv("PATH").orEmpty().split(File.pathSeparator)
                .map { File(it, "node") }.firstOrNull { it.isFile && it.canExecute() }?.absolutePath
        assumeTrue("Node.js is required to execute the network bridge scripts", node != null)
        val webView = tmp.newFile("webview.js").apply {
            writeText(WebViewManager.PrivateNetworkApiBridgeScriptHolder.SCRIPT)
        }
        val gecko = listOf(File("."), File(".."))
            .map { File(it, "app/src/main/assets/web_extensions/wta_native_bridge/content_script.js") }
            .first { it.isFile }
        val cases = tmp.newFile("xhr-upload.cjs").apply {
            requireNotNull(PrivateNetworkBridgeXhrTest::class.java.getResourceAsStream("/private-network-xhr-upload-cases.cjs"))
                .use { input -> outputStream().use { input.copyTo(it) } }
        }
        val output = tmp.newFile("node.log")
        val process = ProcessBuilder(node!!, cases.absolutePath, webView.absolutePath, gecko.absolutePath)
            .redirectErrorStream(true)
            .redirectOutput(output)
            .start()
        try {
            assertWithMessage("Upload scenarios timed out: ${output.readText()}")
                .that(process.waitFor(20, TimeUnit.SECONDS)).isTrue()
            assertWithMessage(output.readText()).that(process.exitValue()).isEqualTo(0)
        } finally {
            if (process.isAlive) process.destroyForcibly()
        }
    }
}
