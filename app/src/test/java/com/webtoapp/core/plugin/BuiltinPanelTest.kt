package com.webtoapp.core.plugin

import android.app.Application
import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.apkbuilder.toApkConfigWithModules
import com.webtoapp.data.model.WebApp
import com.webtoapp.ui.theme.AppAccent
import com.webtoapp.ui.theme.AppAccentPalettes
import com.webtoapp.ui.theme.AppThemes
import java.io.File
import java.util.zip.ZipFile
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

class BuiltinPanelTest {
    private val assets = listOf(File("src/main/assets"), File("app/src/main/assets"))
        .first { it.resolve("plugins").isDirectory }

    @Test
    fun standalonePanelsAndPageMenuUseTheDefaultAppPalette() {
        fun Color.hex() = "#%06x".format(toArgb() and 0xffffff)
        val css = assets.resolve("plugin-ui/panel.css").readText()
        val menu = assets.resolve("plugins/builtin-page-menu/plugin.html").readText()
        for (dark in listOf(false, true)) {
            val base = if (dark) AppThemes.Default.darkColors else AppThemes.Default.lightColors
            val scheme = AppAccentPalettes.scheme(AppAccent.DYNAMIC, dark).applyTo(base)
            val panel = if (dark) css.substringAfter("@media (prefers-color-scheme: dark)") else css.substringBefore("@media")
            val page = if (dark) menu.substringAfter("@media (prefers-color-scheme:dark)") else menu.substringBefore("@media")
            assertThat(panel).contains("var(--wta-accent, ${scheme.primary.hex()})")
            assertThat(panel).contains("var(--wta-accent-soft, ${scheme.primaryContainer.hex()})")
            assertThat(panel).contains("var(--wta-surface, ${scheme.surface.hex()})")
            assertThat(page).contains("--action:${scheme.primary.hex()}")
            assertThat(page).contains("--tile:${scheme.primaryContainer.hex()}")
            assertThat(page).contains("--paper:${scheme.surface.hex()}")
        }
    }

    @Test
    fun packagesAreStandaloneAndKeepTheirPageScripts() {
        val plugins = assets.resolve("plugins").listFiles().orEmpty().filter { it.isDirectory }
        assertThat(plugins).isNotEmpty()
        for (folder in plugins) {
            val source = folder.resolve("plugin.html").readText()
            val packed = inlineBuiltinPanel(source) { assets.resolve("plugin-ui/$it").readText() }
            assertThat(packed).doesNotContain("../../plugin-ui/")
            assertThat(extractPageJs(packed)).isNotEmpty()
            assertThat(extractPageJs(packed)).isEqualTo(extractPageJs(source))
            assertThat(inlineBuiltinPanel(packed) { error(it) }).isEqualTo(packed)
            if (hasPanelMarkup(source)) {
                assertThat(packed).contains("function connect(")
                assertThat(packed).contains("--wta-on-surface")
                assertThat(packed).doesNotContain("innerHTML = m.")
            }
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class BuiltinPluginExportTest {
    @Test
    fun previewEditorAndBothExportsUseTheSamePackage() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = PluginStore.getInstance(context)
        try {
            store.awaitLoaded()
            val plugins = store.builtInPlugins.value
            val ids = plugins.map { it.id }
            val expected = listOf(File("src/main/assets"), File("app/src/main/assets"))
                .first { it.resolve("plugins").isDirectory }
                .resolve("plugins").listFiles().orEmpty()
                .filter { it.isDirectory }.map { it.name }
            assertThat(ids).containsExactlyElementsIn(expected)
            val project = WebApp(name = "Panel", url = "https://example.org", pluginsEnabled = true, pluginIds = ids)
            val embedded = project.toApkConfigWithModules("org.example.panel", context).embeddedPlugins.associateBy { it.id }
            assertThat(embedded.keys).containsExactlyElementsIn(ids)
            val preview = store.resolveForInjection(ids).associateBy { it.plugin.id }
            for (plugin in plugins) {
                val source = store.openEditor(plugin.id).files.getValue("plugin.html")
                val archive = requireNotNull(PluginImporter(context).exportHcj(plugin))
                ZipFile(archive).use { zip ->
                    val file = zip.getInputStream(zip.getEntry("plugin.html")).bufferedReader().use { it.readText() }
                    assertThat(file).isEqualTo(source)
                }
                val page = extractPageJs(source)
                val panel = if (hasPanelMarkup(source)) source else ""
                assertThat(source).doesNotContain("../../plugin-ui/")
                assertThat(embedded.getValue(plugin.id).mainJs).isEqualTo(page)
                assertThat(embedded.getValue(plugin.id).panelHtml).isEqualTo(panel)
                assertThat(preview.getValue(plugin.id).mainJs).isEqualTo(page)
                assertThat(preview.getValue(plugin.id).panelHtml).isEqualTo(panel)
            }
        } finally {
            PluginStore.release()
        }
    }
}
