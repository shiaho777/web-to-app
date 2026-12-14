package com.webtoapp.ui.screens

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.gson.JsonParser
import com.webtoapp.core.plugin.*
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class PluginEditorDraftTest {
    private val manifest = PluginManifest(id = newPluginId(), name = "我的插件")

    @Test
    fun templatesHaveUsableFilesAndNoImplicitGrants() {
        val blank = PluginDraft(manifest, PluginStarter.BLANK.files, PluginStarter.BLANK)
        assertThat(blank.validate(true)).isEqualTo(PluginProblem.CODE)
        val top = blank.choose(PluginStarter.TOP)
        assertThat(top.manifest.name).isEqualTo(manifest.name)
        assertThat(top.manifest.permissions).isEmpty()
        assertThat(top.validate(true)).isNull()
        assertThat(hasPanelMarkup(top.files.getValue(PluginStore.PLUGIN_FILE))).isFalse()
        val info = top.choose(PluginStarter.INFO)
        assertThat(hasPanelMarkup(info.files.getValue(PluginStore.PLUGIN_FILE))).isTrue()
        val style = info.choose(PluginStarter.READING)
        assertThat(style.manifest.toolbar).isFalse()
        assertThat(style.validate(true)).isNull()
        assertThat(style.setFile(PluginStore.CSS_FILE, "").validate(true)).isEqualTo(PluginProblem.CODE)
    }

    @Test
    fun ruleTestUsesRuntimeExclusionsAndRejectsInvalidRules() {
        val rules = manifest.copy(matches = listOf(" https://example.org/* ", ""), excludeMatches = listOf("*/private/*"))
        assertThat(checkPluginUrl(rules, "https://example.org/")).isEqualTo(RuleOutcome.MATCH)
        assertThat(checkPluginUrl(rules, "https://example.org/private/a")).isEqualTo(RuleOutcome.EXCLUDED)
        assertThat(checkPluginUrl(rules, "https://example.com/")).isEqualTo(RuleOutcome.MISS)
        val draft = PluginDraft(rules.copy(matches = listOf(" ")), PluginStarter.TOP.files)
        assertThat(draft.validate(true)).isEqualTo(PluginProblem.RULES)
        assertThat(draft.copy(manifest = rules.copy(excludeMatches = listOf("/[/"))).validate(true))
            .isEqualTo(PluginProblem.EXCLUDE)
    }

    @Test
    fun standaloneTemplatesRunAtTheConfiguredPhaseWithoutOtherPlugins() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val session = PluginSession(PluginConfigStore(context), { "en" }, {})
        val page = "https://example.org/"
        try {
            val plugin = Plugin(id = manifest.id, name = manifest.name, runAt = PluginRunAt.DOCUMENT_END)
            val style = PluginSession.Resolved(plugin, css = PluginStarter.READING.files.getValue(PluginStore.CSS_FILE))
            session.setPlugins(listOf(style))
            assertThat(session.injectionFor(PluginRunAt.DOCUMENT_START, page)).isEmpty()
            assertThat(session.injectionFor(PluginRunAt.DOCUMENT_END, page)).contains("72ch")
            assertThat(GeckoPluginHost.pageScript(listOf(style), page, "en", "{}")).contains("72ch")
            val script = extractPageJs(PluginStarter.TOP.files.getValue(PluginStore.PLUGIN_FILE))
            session.setPlugins(listOf(PluginSession.Resolved(plugin, mainJs = script)))
            val injection = session.injectionFor(PluginRunAt.DOCUMENT_END, page)
            assertThat(injection).contains(PluginInjection.BOOTSTRAP_JS)
            assertThat(injection).contains(script)
            assertThat(session.injectionFor(PluginRunAt.DOCUMENT_IDLE, page)).isEmpty()
        } finally {
            session.destroy()
        }
    }

    @Test
    fun legacyFilesAndResourcesSurviveEditsAndStaleDraftsCannotOverwrite() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val store = PluginStore.getInstance(context)
        try {
            store.awaitLoaded()
            val original = manifest.copy(icon = "assets/icon.png", gmGrants = listOf("GM_getValue"))
            val files = mapOf("main.js" to "void 0;", "panel.html" to "<p>Test</p>", "style.css" to "body {}")
            store.installPackage(original, PluginKind.USERSCRIPT, files).getOrThrow()
            val dir = File(context.filesDir, "plugins/${original.id}")
            val icon = byteArrayOf(0, -3, 12)
            File(dir, original.icon).apply { parentFile!!.mkdirs(); writeBytes(icon) }
            val metadata = File(dir, "plugin.json")
            metadata.writeText(JsonParser.parseString(metadata.readText()).asJsonObject.apply {
                addProperty("extra", "kept")
            }.toString())
            val source = store.openEditor(original.id)
            assertThat(store.saveEditor(original, files, null).exceptionOrNull()).isInstanceOf(PluginIdInUse::class.java)
            val next = source.manifest.copy(version = "2")
            store.saveEditor(next, files, source).getOrThrow()
            val result = store.openEditor(original.id)
            assertThat(result.manifest).isEqualTo(next)
            assertThat(result.plugin.kind).isEqualTo(PluginKind.USERSCRIPT)
            assertThat(result.resources.getValue(original.icon)).isEqualTo(icon)
            assertThat(result.files).isEqualTo(files)
            assertThat(JsonParser.parseString(result.rawManifest).asJsonObject["extra"].asString).isEqualTo("kept")
            assertThat(store.saveEditor(original, files, source).exceptionOrNull()).isInstanceOf(PluginEditConflict::class.java)
            val copy = store.saveEditor(original.copy(id = newPluginId()), files, source).getOrThrow()
            assertThat(store.openEditor(copy.id).resources.getValue(original.icon)).isEqualTo(icon)
            assertThat(store.openEditor(original.id).manifest.version).isEqualTo("2")
        } finally {
            PluginStore.release()
        }
    }
}
