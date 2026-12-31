package com.webtoapp.core.linux

import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import org.junit.Test

class NativeNodeEngineExecPathTest {

    private val src = readSanitized("com/webtoapp/core/linux/NativeNodeEngine.kt")

    @Test
    fun `esbuild launches through HostProcessLauncher`() {
        val execute = src.substringAfter("suspend fun executeEsbuild")
            .substringBefore("suspend fun reset")
        assertWithMessage("executeEsbuild must route through HostProcessLauncher")
            .that(execute).contains("HostProcessLauncher.start")
        assertWithMessage("executeEsbuild must not use a raw ProcessBuilder")
            .that(execute).doesNotContain("ProcessBuilder(")
    }

    @Test
    fun `downloads use the extended-timeout download client`() {
        val esbuild = src.substringAfter("private suspend fun downloadEsbuild", "")
            .substringBefore("private fun extractEsbuildFromTgz")
        assertWithMessage("esbuild must use the shared build tool downloader")
            .that(esbuild).contains("LocalBuildEnvironment.downloadFile(")
        val download = readSanitized("com/webtoapp/core/linux/LocalBuildEnvironment.kt")
            .substringAfter("internal suspend fun downloadFile", "")
            .substringBefore("private suspend fun extractTarGz")
        assertWithMessage("downloadFile must use NetworkModule.downloadClient")
            .that(download).contains("ArtifactDownload.fetch(NetworkModule.downloadClient,")
        assertWithMessage("build tools require a pinned archive digest")
            .that(download).contains("sha256 = tarballHashes.getValue(")
        assertWithMessage("esbuild downloads must not open raw HttpURLConnections")
            .that(esbuild + download).doesNotContain("HttpURLConnection")
    }

    private fun readSanitized(relativePath: String): String {
        val javaRoot = listOf("app/src/main/java", "src/main/java").asSequence()
            .map(::File).firstOrNull(File::exists)
            ?: error("Cannot locate java directory")
        val file = File(javaRoot, relativePath)
        assertWithMessage("Test harness cannot find source file: $relativePath")
            .that(file.isFile).isTrue()
        var s = file.readText()
        s = Regex("\"\"\".*?\"\"\"", RegexOption.DOT_MATCHES_ALL).replace(s, "\"\"")
        s = Regex("\"(?:\\\\.|[^\"\\\\])*\"").replace(s, "\"\"")
        s = Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL).replace(s, " ")
        s = s.lines().joinToString("\n") { it.substringBefore("//") }
        return s
    }
}
