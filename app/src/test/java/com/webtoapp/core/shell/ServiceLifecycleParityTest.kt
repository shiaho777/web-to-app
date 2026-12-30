package com.webtoapp.core.shell

import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import java.io.File

class ServiceLifecycleParityTest {

    private fun read(relativePath: String): String {
        val javaRoot = listOf("app/src/main/java", "src/main/java").asSequence()
            .map(::File).firstOrNull(File::exists)
            ?: error("Cannot locate java directory")
        val file = File(javaRoot, relativePath)
        assertWithMessage("Parity harness cannot find source file: $relativePath")
            .that(file.isFile).isTrue()
        var s = file.readText()
        s = Regex("\"\"\".*?\"\"\"", RegexOption.DOT_MATCHES_ALL).replace(s, "\"\"")
        s = Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL).replace(s, " ")
        s = s.lines().joinToString("\n") { it.substringBefore("//") }
        return s
    }

    @Test
    fun `background service is stopped when the exported config disables it`() {
        val init = read("com/webtoapp/ui/shell/ShellActivityInit.kt")
        val fn = init.substringAfter("fun initBackgroundService")
            .substringBefore("fun initNotificationService", "")
        assertWithMessage("disabling background run must stop the persisted service")
            .that(fn).contains("BackgroundRunService.stop(activity)")
    }

    @Test
    fun `notification services are stopped when disabled or switched away`() {
        val init = read("com/webtoapp/ui/shell/ShellActivityInit.kt")
        val fn = init.substringAfter("fun initNotificationService")
            .substringBefore("fun setTaskDescription", "")
        assertWithMessage("the shell must apply notification policy").that(fn).contains("SmartNotifications.start(activity, config)")
        val policy = read("com/webtoapp/core/notification/SmartNotifications.kt")
        assertWithMessage("polling service must be stopped unless the active type is polling")
            .that(policy).contains("if (!polling) NotificationPollingService.stop(context)")
        assertWithMessage("websocket service must be stopped unless the active type is websocket")
            .that(policy).contains("if (!realtime) NotificationWebSocketService.stop(context)")
    }

    @Test
    fun `notification polyfill implies the native bridge on both runtimes`() {
        val shell = read("com/webtoapp/ui/shell/ShellActivity.kt")
        assertWithMessage("shell must register the full bridge when the polyfill is on")
            .that(shell).contains("enableNativeBridge || config.webViewConfig.enableNotificationPolyfill")
        val preview = read("com/webtoapp/ui/webview/WebViewActivity.kt")
        assertWithMessage("preview must register the full bridge when the polyfill is on")
            .that(preview).contains("effectiveWebApp.webViewConfig.enableNotificationPolyfill")
    }

    @Test
    fun `shell and floating windows use the same launcher for custom extensions`() {
        val launcher = read("com/webtoapp/core/shell/ShellServerLauncher.kt")
        for (source in listOf("ui/shell/ShellServerModes", "core/floatingwindow/FloatingWindowService")) {
            val content = read("com/webtoapp/$source.kt")
            assertWithMessage(source).that(content).contains("ShellServerLauncher.resolveServerBackedTargetUrl(")
            assertWithMessage(source).that(content).doesNotContain(".startServer(")
        }
        for ((config, field) in listOf(
            "wordpress" to "customPhpExtensions",
            "php" to "customPhpExtensions",
            "python" to "customPythonExtensions",
            "node" to "customNodeExtensions"
        )) {
            assertWithMessage(config).that(launcher).contains("$field = $config.$field")
        }
    }

    @Test
    fun `scheduled start registration carries the repeat flag`() {
        val init = read("com/webtoapp/ui/shell/ShellActivityInit.kt")
        assertWithMessage("shell scheduled-start registration must pass scheduledRepeat")
            .that(init).contains("repeat = autoStartConfig.scheduledRepeat")
    }

    @Test
    fun `multi-web site icons consume faviconUrl`() {
        val mode = read("com/webtoapp/ui/shell/MultiWebShellMode.kt")
        fun body(name: String) = mode.substringAfter("fun $name(", "").substringBefore("\n}")
        val content = body("SiteIconContent")
        assertWithMessage("site icon rendering must fall back to faviconUrl")
            .that(content).contains("site.faviconUrl")
        for (name in listOf("MultiWebTabStrip", "FeedItemCard", "DrawerSiteIcon")) {
            assertWithMessage("$name must share the icon renderer").that(body(name)).contains("SiteIconContent(")
        }
        for (name in listOf("DrawerSiteItem", "DrawerSiteTile")) {
            assertWithMessage("$name must use the full drawer image").that(body(name)).contains("DrawerSiteIcon(")
        }
        assertWithMessage("drawer images must use the plate diameter")
            .that(body("DrawerSiteIcon")).contains("drawerDiameter = diameter")
        assertWithMessage("remote drawer icons must crop to fill the circle")
            .that(content).contains("ContentScale.Crop")
    }
}
