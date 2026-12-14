package com.webtoapp.ui.screens

import androidx.compose.runtime.*
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.plugin.*
import com.webtoapp.ui.components.CodeEditorDraft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

internal enum class PluginStarter(val icon: String) {
    BLANK("extension"), TOP("menu"), READING("palette"), INFO("insights");

    val label get() = when (this) {
        BLANK -> Strings.editorPluginBlank
        TOP -> Strings.editorPluginScroll
        READING -> Strings.editorPluginReading
        INFO -> Strings.editorPluginPage
    }

    val description get() = when (this) {
        BLANK -> ""
        TOP -> Strings.editorPluginScrollDesc
        READING -> Strings.editorPluginReadingDesc
        INFO -> Strings.editorPluginPageDesc
    }

    val files: Map<String, String> get() = when (this) {
        BLANK -> mapOf(PluginStore.PLUGIN_FILE to "<script type=\"hcj/page\">\n\n</script>\n")
        TOP -> mapOf(PluginStore.PLUGIN_FILE to buildPluginHtml("""
            hcj.on('action', () => {
              window.scrollTo({ top: 0, behavior: 'smooth' });
            });
        """.trimIndent(), ""))
        READING -> mapOf(PluginStore.CSS_FILE to """
            article {
              max-width: 72ch;
              margin-inline: auto;
              padding-inline: 1rem;
              line-height: 1.8;
            }
            article img { max-width: 100%; height: auto; }
        """.trimIndent())
        INFO -> mapOf(PluginStore.PLUGIN_FILE to buildPluginHtml("""
            hcj.panel.onMessage(() => {
              hcj.panel.send({ title: document.title, url: location.href });
            });
        """.trimIndent(), """
            <meta name="color-scheme" content="light dark">
            <style>body { padding: 1rem; overflow-wrap: anywhere; }</style>
            <h2></h2><p></p>
            <script>
              hcjPanel.onMessage(({ title, url }) => {
                document.querySelector('h2').textContent = title;
                document.querySelector('p').textContent = url;
              });
              hcjPanel.send({ action: 'info' });
            </script>
        """.trimIndent()))
    }
}

internal fun newPluginId() = "plugin-" + UUID.randomUUID().toString().take(8)

internal data class PluginDraft(
    val manifest: PluginManifest,
    val files: Map<String, String>,
    val starter: PluginStarter? = null
) {
    fun choose(template: PluginStarter): PluginDraft {
        val name = if (manifest.name.isBlank() || manifest.name == starter?.label) {
            if (template == PluginStarter.BLANK) "" else template.label
        } else manifest.name
        return copy(manifest = manifest.copy(
            name = name,
            description = if (manifest.description.isBlank() || manifest.description == starter?.description) {
                template.description
            } else manifest.description,
            icon = if (manifest.icon == starter?.icon) template.icon else manifest.icon,
            toolbar = template != PluginStarter.READING
        ), files = template.files, starter = template)
    }

    fun setFile(file: String, text: String): PluginDraft =
        copy(files = if (text.isBlank()) files - file else files + (file to text))

    fun normalized() = manifest.copy(
        id = manifest.id.trim(), name = manifest.name.trim(), version = manifest.version.trim().ifBlank { "1.0.0" },
        author = manifest.author.trim(), description = manifest.description.trim(), homepage = manifest.homepage.trim(),
        matches = cleanRules(manifest.matches), excludeMatches = cleanRules(manifest.excludeMatches)
    )

    fun validate(new: Boolean): PluginProblem? {
        val data = normalized()
        if (data.name.isEmpty()) return PluginProblem.NAME
        if (new && (!data.id.matches(Regex("[A-Za-z0-9_-][A-Za-z0-9._-]{0,95}")) ||
                !isPluginPackageDirName(data.id))) return PluginProblem.ID
        if (data.matches.isEmpty()) return PluginProblem.RULES
        for (rule in data.matchRules()) {
            if (rule.isRegex && runCatching { Regex(rule.pattern) }.isFailure) {
                return if (rule.exclude) PluginProblem.EXCLUDE else PluginProblem.INCLUDE
            }
        }
        val html = files[PluginStore.PLUGIN_FILE].orEmpty()
        if (extractPageJs(html).isBlank() && !hasPanelMarkup(html) &&
            files.none { (path, text) -> path != PluginStore.PLUGIN_FILE && text.isNotBlank() }) return PluginProblem.CODE
        return null
    }
}

private fun cleanRules(lines: List<String>) = lines.map(String::trim).filter(String::isNotEmpty).distinct()

internal enum class PluginProblem(val tab: Int) {
    NAME(0), ID(0), CODE(0), RULES(1), INCLUDE(1), EXCLUDE(1), CONFLICT(0), SAVE(0);

    val message get() = when (this) {
        NAME -> Strings.pluginNameRequired
        ID -> Strings.editorPluginBadId
        CODE -> Strings.editorPluginEmptyCode
        RULES -> Strings.editorPluginRulesEmpty
        INCLUDE, EXCLUDE -> Strings.editorPluginRegexError
        CONFLICT -> Strings.editorPluginConflict
        SAVE -> Strings.saveFailed
    }
}

internal enum class RuleOutcome { MATCH, MISS, EXCLUDED, INVALID }

internal fun checkPluginUrl(manifest: PluginManifest, url: String): RuleOutcome {
    val data = manifest.copy(matches = cleanRules(manifest.matches), excludeMatches = cleanRules(manifest.excludeMatches))
    val rules = data.matchRules()
    if (data.matches.isEmpty() || rules.any { it.isRegex && runCatching { Regex(it.pattern) }.isFailure }) return RuleOutcome.INVALID
    val plugin = Plugin(name = data.name, matches = rules)
    if (plugin.matchesUrl(url.trim())) return RuleOutcome.MATCH
    return if (rules.any { it.exclude && pluginGlobMatches(url.trim(), it) }) RuleOutcome.EXCLUDED else RuleOutcome.MISS
}

internal class PluginEditorModel(private val store: PluginStore, val id: String?) : ViewModel() {
    private var source: PluginEditSource? = null
    private var original: PluginDraft? = null
    var draft by mutableStateOf<PluginDraft?>(null)
        private set
    var loadingFailed by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var saved by mutableStateOf(false)
        private set
    var problem by mutableStateOf<PluginProblem?>(null)
        private set
    var code by mutableStateOf<Pair<String, CodeEditorDraft>?>(null)
        private set
    val new get() = id == null
    val builtIn get() = source?.plugin?.builtIn == true
    val kind get() = source?.plugin?.kind ?: PluginKind.HCJ
    val dirty get() = draft != original

    init { load() }

    fun load() {
        loadingFailed = false
        viewModelScope.launch {
            try {
                store.awaitLoaded()
                val opened = id?.let { store.openEditor(it) }
                source = opened
                val start = if (opened == null) {
                    PluginDraft(PluginManifest(id = newPluginId(), name = ""), PluginStarter.BLANK.files, PluginStarter.BLANK)
                } else {
                    val meta = if (opened.plugin.builtIn) opened.manifest.copy(
                        name = opened.plugin.localizedName(), description = opened.plugin.localizedDescription()
                    ) else opened.manifest
                    PluginDraft(meta.copy(matches = meta.matches.ifEmpty { listOf("*") }), opened.files)
                }
                original = start
                draft = start
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppLogger.e("PluginEditor", "Plugin load failed", error)
                loadingFailed = true
            }
        }
    }

    fun update(next: PluginDraft) {
        if (busy || saved) return
        draft = next
        problem = null
    }

    fun editFile(path: String) {
        if (busy || saved) return
        val text = draft?.files?.get(path).orEmpty()
        val editor = CodeEditorDraft(text)
        if (path == PluginStore.PLUGIN_FILE && text == PluginStarter.BLANK.files[path]) {
            editor.value.value = editor.value.value.copy(selection = TextRange(text.indexOf('\n') + 1))
        }
        code = path to editor
    }

    fun closeFile(text: String? = null) {
        val path = code?.first ?: return
        if (text != null) draft?.let { update(it.setFile(path, text)) }
        code = null
    }

    fun save(copy: Boolean = false) {
        val current = draft ?: return
        if (busy || saved) return
        busy = true
        problem = null
        viewModelScope.launch {
            try {
                val invalid = withContext(Dispatchers.Default) { current.validate(new) }
                if (invalid != null) {
                    problem = invalid
                    return@launch
                }
                val data = current.normalized()
                val next = if (copy) data.copy(id = newPluginId(), name = data.name + Strings.copySuffix) else data
                val result = store.saveEditor(next, current.files, source)
                if (result.isSuccess) saved = true
                else problem = when (result.exceptionOrNull()) {
                    is PluginIdInUse -> PluginProblem.ID
                    is PluginEditConflict -> PluginProblem.CONFLICT
                    else -> PluginProblem.SAVE
                }
            } finally {
                busy = false
            }
        }
    }
}
