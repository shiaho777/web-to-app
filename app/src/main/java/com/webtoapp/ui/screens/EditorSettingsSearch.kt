package com.webtoapp.ui.screens

import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.AppType
import java.text.Normalizer
import java.util.Locale

internal enum class EditorConfigSection {
    BASIC, BROWSING, CONTENT, EXTENSIONS, EXPORT;

    val title: String get() = when (this) {
        BASIC -> Strings.editorSectionBasic
        BROWSING -> Strings.editorSectionBrowsing
        CONTENT -> Strings.editorSectionContent
        EXTENSIONS -> Strings.editorSectionExtensions
        EXPORT -> Strings.editorSectionExport
    }
}

internal enum class EditorConfigCard(val section: EditorConfigSection) {
    BASIC_INFO(EditorConfigSection.BASIC),
    PWA(EditorConfigSection.BASIC),
    WEB_LAUNCH(EditorConfigSection.BASIC),
    BROWSER_TOOLBAR(EditorConfigSection.BROWSING),
    FULLSCREEN(EditorConfigSection.BROWSING),
    ORIENTATION(EditorConfigSection.BROWSING),
    KEEP_SCREEN_ON(EditorConfigSection.BROWSING),
    CONTROL_ACCENT(EditorConfigSection.BROWSING),
    CONTROLLER(EditorConfigSection.BROWSING),
    FLOATING_WINDOW(EditorConfigSection.BROWSING),
    LONG_PRESS_MENU(EditorConfigSection.BROWSING),
    SPLASH(EditorConfigSection.CONTENT),
    MUSIC(EditorConfigSection.CONTENT),
    ANNOUNCEMENT(EditorConfigSection.CONTENT),
    TRANSLATION(EditorConfigSection.CONTENT),
    PLUGINS(EditorConfigSection.EXTENSIONS),
    AD_BLOCK(EditorConfigSection.EXTENSIONS),
    ACTIVATION(EditorConfigSection.EXTENSIONS),
    DNS(EditorConfigSection.EXTENSIONS),
    DEVICE_DISGUISE(EditorConfigSection.EXTENSIONS),
    AUTO_START(EditorConfigSection.EXTENSIONS),
    BROWSER_ADVANCED(EditorConfigSection.EXTENSIONS),
    SPECIAL(EditorConfigSection.EXTENSIONS),
    EXPORT(EditorConfigSection.EXPORT);

    fun isVisible(appType: AppType, external: Boolean = false): Boolean = when {
        this == CONTROL_ACCENT || this == CONTROLLER -> !external && appType !in listOf(AppType.IMAGE, AppType.VIDEO, AppType.GALLERY)
        appType != AppType.WEB -> this != PWA && this != WEB_LAUNCH
        external -> this == BASIC_INFO || this == WEB_LAUNCH || this == ORIENTATION || this == SPLASH ||
            this == ANNOUNCEMENT || this == ACTIVATION || this == EXPORT
        else -> true
    }

    fun listIndex(appType: AppType, hasError: Boolean, external: Boolean = false): Int =
        entries.take(ordinal).count { it.isVisible(appType, external) } + section.ordinal + 1 + if (hasError) 1 else 0
}

internal data class EditorSetting(
    val card: EditorConfigCard,
    val path: List<String>,
    val aliases: List<String> = emptyList()
) {
    val title: String get() = path.last()
    val key: String get() = "${card.name}/${path.joinToString("/")}"
}

internal class EditorSettingsSearch(settings: List<EditorSetting>) {
    val directory = settings.filter { it.path.size == 1 }.distinctBy { it.card }
    private val index = settings.distinctBy { it.key }.map { setting ->
        setting to SearchDocument(
            setting.title,
            (listOf(setting.card.section.title) + setting.path.dropLast(1)).joinToString(" "),
            setting.aliases
        )
    }

    fun find(query: String): List<EditorSetting> {
        val terms = SearchTerms(query)
        return index.mapNotNull { (setting, document) ->
            document.rank(terms)?.let { setting to it }
        }.sortedBy { it.second }.map { it.first }
    }
}

internal class SearchTerms(value: String) {
    val query = normalize(value)
    val words = query.split(' ')

    companion object {
        private val combiningMarks = Regex("\\p{M}+")
        private val separators = Regex("[^\\p{L}\\p{N}]+")

        fun normalize(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFKD)
            .lowercase(Locale.ROOT)
            .replace(combiningMarks, "")
            .replace(separators, " ")
            .trim()
    }
}

internal class SearchDocument(name: String, path: String, keywords: List<String>) {
    private val title = SearchTerms.normalize(name)
    private val ancestors = SearchTerms.normalize(path)
    private val aliases = keywords.map(SearchTerms::normalize)

    fun rank(input: SearchTerms): Int? = with(input) {
        when {
            query.isEmpty() -> null
            title == query -> 0
            title.startsWith(query) -> 1
            query in title -> 2
            words.all { it in title } -> 3
            aliases.any { query == it } -> 4
            words.all { term -> term in title || aliases.any { term in it } } -> 5
            words.all { term -> term in title || term in ancestors || aliases.any { term in it } } -> 6
            else -> null
        }
    }
}
