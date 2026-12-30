package com.webtoapp.core.shell

import com.google.common.truth.Truth.assertWithMessage
import com.webtoapp.core.apkbuilder.toApkConfig
import com.webtoapp.core.apkbuilder.withPreviewBrowserSettings
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.WebViewConfig
import org.junit.Test
import java.io.File

class PreviewExportBehaviorParityTest {

    private val activitySrc = readSanitized("com/webtoapp/ui/webview/WebViewActivity.kt")
    private val scaffoldSrc = readSanitized("com/webtoapp/ui/shell/ShellScaffoldLayout.kt")
    private val configMapperSrc = readSanitized("com/webtoapp/core/apkbuilder/ApkConfigMapper.kt")

    @Test
    fun `shell renders the floating back button the host preview renders`() {
        listOf(scaffoldSrc, activitySrc).forEach { source ->
            val gate = "backButtonPosition == BackButtonPosition.FLOATING && backAvailable"
            assertWithMessage("only show floating back when available").that(source).contains(gate)
            assertWithMessage("route back through the activity dispatcher")
                .that(source.substringAfter(gate)).contains("activity.onBackPressedDispatcher.onBackPressed()")
        }
    }

    @Test
    fun `preview mirrors the export cache and offline gate under clear-on-launch`() {
        assertWithMessage("the preview must resolve browser policy").that(activitySrc).contains("webApp?.withPreviewBrowserSettings()")
        for (clear in listOf(false, true)) {
            val app = WebApp(name = "Offline", url = "https://example.org", webViewConfig = WebViewConfig(
                cacheEnabled = true, pwaOfflineEnabled = true, clearBrowsingDataOnLaunch = clear
            ))
            val preview = app.withPreviewBrowserSettings().webViewConfig
            val export = app.toApkConfig("org.example.offline")
            assertWithMessage("preview cache").that(preview.cacheEnabled).isEqualTo(!clear)
            assertWithMessage("preview offline").that(preview.pwaOfflineEnabled).isEqualTo(!clear)
            assertWithMessage("export cache").that(export.cacheEnabled).isEqualTo(preview.cacheEnabled)
            assertWithMessage("export offline").that(export.pwaOfflineEnabled).isEqualTo(preview.pwaOfflineEnabled)
        }
    }

    @Test
    fun `preview initializes the isolation environment like the shell does`() {
        assertWithMessage("WebViewActivity must initialize IsolationManager from the app config")
            .that(activitySrc).contains("IsolationManager.getInstance(context)")
        assertWithMessage("the preview init must consume the app's isolationConfig")
            .that(activitySrc).contains("isolationConfig")
    }

    @Test
    fun `export bakes perf scripts only behind the performance switch`() {
        val fn = configMapperSrc.substringAfter("internal fun buildExportInjectScripts")
            .substringBefore("private fun", "")
        assertWithMessage("perf baking must be gated on performanceOptimization")
            .that(fn).contains("config.performanceOptimization")
        assertWithMessage("kernel baking must respect the BASIC level gate")
            .that(fn).contains("KernelDisguiseLevel.BASIC")
    }

    @Test
    fun `kernel spoof script is idempotent against double injection`() {
        val javaRoot = listOf("app/src/main/java", "src/main/java").asSequence()
            .map(::File).firstOrNull(File::exists) ?: error("Cannot locate java directory")
        val kotlin = File(javaRoot, "com/webtoapp/core/kernel/BrowserKernel.kt").readText()
        assertWithMessage("the fallback kernel JS must guard against re-injection")
            .that(kotlin).contains("__wta_kernel_injected")
        val cppRoot = listOf("app/src/main/cpp", "../app/src/main/cpp").asSequence()
            .map(::File).firstOrNull(File::exists) ?: error("Cannot locate cpp directory")
        val native = File(cppRoot, "browser_kernel.c").readText()
        assertWithMessage("the native kernel JS must guard against re-injection")
            .that(native).contains("__wta_kernel_injected")
    }

    private fun readSanitized(relativePath: String): String {
        val javaRoot = listOf("app/src/main/java", "src/main/java").asSequence()
            .map(::File).firstOrNull(File::exists)
            ?: error("Cannot locate java directory")
        val file = File(javaRoot, relativePath)
        assertWithMessage("Parity harness cannot find source file: $relativePath")
            .that(file.isFile).isTrue()
        var s = file.readText()
        s = Regex("\"\"\".*?\"\"\"", RegexOption.DOT_MATCHES_ALL).replace(s, "\"\"")
        s = Regex("\"(?:\\\\.|[^\"\\\\])*\"").replace(s, "\"\"")
        s = Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL).replace(s, " ")
        s = s.lines().joinToString("\n") { it.substringBefore("//") }
        return s
    }
}
