package com.webtoapp.core.webview

import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DirectoryPickerScriptTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun backupApplicationsCanPickWriteAndReopenWithStandardHandles() {
        val node = System.getenv("NODE_BINARY")?.takeIf { it.isNotBlank() }
            ?: System.getenv("PATH").orEmpty().split(File.pathSeparator)
                .map { File(it, "node") }.firstOrNull { it.isFile && it.canExecute() }?.absolutePath
        assumeTrue("Node.js is required to execute the directory picker script", node != null)

        val script = tmp.newFile("bridge.js").apply {
            writeText(LocalDirectoryScript.SOURCE)
        }
        val cases = tmp.newFile("cases.cjs").apply {
            requireNotNull(DirectoryPickerScriptTest::class.java.getResourceAsStream("/directory-picker-cases.cjs"))
                .use { input -> outputStream().use { input.copyTo(it) } }
        }
        val output = tmp.newFile("node.log")
        val process = ProcessBuilder(node!!, cases.absolutePath, script.absolutePath)
            .redirectErrorStream(true)
            .redirectOutput(output)
            .start()
        try {
            assertWithMessage("Bridge execution timed out: ${output.readText()}")
                .that(process.waitFor(20, TimeUnit.SECONDS)).isTrue()
            assertWithMessage(output.readText()).that(process.exitValue()).isEqualTo(0)
        } finally {
            if (process.isAlive) process.destroyForcibly()
        }
    }
}
