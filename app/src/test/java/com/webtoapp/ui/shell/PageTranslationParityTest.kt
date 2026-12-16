package com.webtoapp.ui.shell

import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.apkbuilder.ApkConfigJsonFactory
import com.webtoapp.core.apkbuilder.buildTranslateBlock
import com.webtoapp.core.apkbuilder.toApkConfig
import com.webtoapp.core.backup.toRestoredWebApp
import com.webtoapp.core.shell.ShellConfig
import com.webtoapp.data.model.TranslateConfig
import com.webtoapp.data.model.TranslateEngine
import com.webtoapp.data.model.WebApp
import com.webtoapp.util.GsonProvider
import org.junit.Test

class PageTranslationParityTest {
    @Test
    fun normalWebPagesKeepTranslationOnLoopbackWhileEmbeddedServicesDoNot() {
        for (host in listOf("127.0.0.1", "LOCALHOST", "[::1]")) {
            val url = "http://$host:18000/index.html"
            assertThat(shouldTranslatePage("WEB", url)).isTrue()
            for (type in listOf("GO_APP", "PYTHON_APP", "NODEJS_APP", "PHP_APP", "WORDPRESS", "HTML", "FRONTEND")) {
                assertThat(shouldTranslatePage(type, url)).isFalse()
                assertThat(shouldTranslatePage(type, "https://example.org")).isTrue()
            }
        }
        assertThat(shouldTranslatePage("WEB", "about:blank")).isFalse()
        assertThat(shouldTranslatePage("WEB", null)).isFalse()
    }

    @Test
    fun engineAndAutoTranslateSurviveExportAndReachTheScript() {
        val app = WebApp(
            name = "Translation", url = "http://localhost:8080", translateEnabled = true,
            translateConfig = TranslateConfig(autoTranslateOnLoad = false, preferredEngine = TranslateEngine.LINGVA)
        )
        val preview = app.buildTranslateBlock()
        val json = ApkConfigJsonFactory.toShellConfigJson(app.toApkConfig("org.example.translate"))
        val shell = GsonProvider.gson.fromJson(json, ShellConfig::class.java)
        assertThat(shell.translateAutoOnLoad).isFalse()
        assertThat(shell.translatePreferredEngine).isEqualTo("LINGVA")
        assertThat(shell.toRestoredWebApp().translateConfig).isEqualTo(app.translateConfig)
        assertThat(translatePageScript(preview.targetLanguage, preview.showButton, preview.autoOnLoad, preview.preferredEngine))
            .isEqualTo(translatePageScript(shell.translateTargetLanguage, shell.translateShowButton, shell.translateAutoOnLoad, shell.translatePreferredEngine))
        val legacy = GsonProvider.gson.fromJson("""{"translateEnabled":true}""", ShellConfig::class.java)
        assertThat(legacy.translateAutoOnLoad).isTrue()
        assertThat(legacy.translatePreferredEngine).isEqualTo("AUTO")
    }
}
