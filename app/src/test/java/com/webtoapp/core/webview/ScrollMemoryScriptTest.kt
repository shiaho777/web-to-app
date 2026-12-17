package com.webtoapp.core.webview

import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ScrollMemoryScriptTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun `scroll snapshots stay with their own route and leave callback navigation alone`() {
        val node = System.getenv("NODE_BINARY")?.takeIf { it.isNotBlank() }
            ?: System.getenv("PATH").orEmpty().split(File.pathSeparator)
                .map { File(it, "node") }.firstOrNull { it.isFile && it.canExecute() }?.absolutePath
        assumeTrue("Node.js is required to execute the scroll memory script", node != null)

        val script = tmp.newFile("scroll.js").apply {
            writeText(ScrollMemoryScript.INSTALL)
        }
        val cases = tmp.newFile("cases.cjs").apply {
            requireNotNull(ScrollMemoryScriptTest::class.java.getResourceAsStream("/scroll-memory.cjs"))
                .use { input -> outputStream().use { input.copyTo(it) } }
        }
        val output = tmp.newFile("node.log")
        val process = ProcessBuilder(node!!, cases.absolutePath, script.absolutePath)
            .redirectErrorStream(true)
            .redirectOutput(output)
            .start()
        try {
            assertWithMessage("Scroll memory test timed out: ${output.readText()}")
                .that(process.waitFor(20, TimeUnit.SECONDS)).isTrue()
            assertWithMessage(output.readText()).that(process.exitValue()).isEqualTo(0)
        } finally {
            if (process.isAlive) process.destroyForcibly()
        }
    }
}
