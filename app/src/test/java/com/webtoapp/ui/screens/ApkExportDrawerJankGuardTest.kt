package com.webtoapp.ui.screens

import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import org.junit.Test

class ApkExportDrawerJankGuardTest {

    @Test
    fun `export config drawer keeps expanded content composed`() {
        val src = readSanitized("com/webtoapp/ui/screens/CreateAppScreen.kt")
        val build = readSanitized("com/webtoapp/ui/screens/CreateAppApkSection.kt")
        assertWithMessage("Build settings use the shared disclosure").that(build)
            .contains("EditorDisclosureCard(Strings.editorAppBuild, EditorConfigCard.APP_BUILD")
        assertWithMessage("Runtime settings use the shared disclosure").that(src)
            .contains("EditorDisclosureCard(Strings.editorRuntimePermissions, EditorConfigCard.RUNTIME_PERMISSIONS")
        val drawer = src.substringAfter("fun EditorDisclosureCard(").substringBefore("\n}")
        assertWithMessage("Collapsed export groups must retain their content").that(drawer)
            .contains("WtaPersistentExpandedContent(expanded = expanded")
        assertWithMessage("Collapsing must not dispose the drawer").that(drawer).doesNotContain("AnimatedVisibility(")
    }

    @Test
    fun `persistent expanded container animates height without disposing`() {
        val src = readSanitized("com/webtoapp/ui/animation/AnimationUtils.kt")
        assertWithMessage(
            "WtaPersistentExpandedContent must keep children composed and animate a " +
                "height fraction instead of adding/removing nodes"
        ).that(src).contains("fun WtaPersistentExpandedContent")
        assertWithMessage("The container must animate a layout height fraction")
            .that(src).contains("placeable.height * progress")
    }

    @Test
    fun `network trust presets load off the composition thread`() {
        val src = readSanitized("com/webtoapp/ui/screens/CreateAppApkSection.kt")
        assertWithMessage(
            "ConfigPresetStorage.loadNetworkTrust must not run synchronously inside " +
                "remember{} during composition — it does SharedPreferences + Gson work"
        ).that(src).doesNotContain("mutableStateOf(ConfigPresetStorage.loadNetworkTrust")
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
