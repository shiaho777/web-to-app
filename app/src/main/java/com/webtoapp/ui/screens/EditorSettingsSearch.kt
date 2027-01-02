package com.webtoapp.ui.screens

import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.AppType
import java.text.Normalizer
import java.util.Locale

internal enum class EditorConfigSection {
    BASIC, DISPLAY, FEATURES, BROWSER, EXPORT;

    val title: String get() = when (this) {
        BASIC -> Strings.editorSectionBasic
        DISPLAY -> Strings.editorSectionDisplay
        FEATURES -> Strings.editorSectionFeatures
        BROWSER -> Strings.editorSectionBrowser
        EXPORT -> Strings.editorSectionExport
    }
}

internal fun editorCards(type: AppType, external: Boolean = false) =
    EditorConfigCard.entries.filter { it != EditorConfigCard.WEB_LAUNCH && it.isVisible(type, external) }

internal enum class EditorConfigCard(val section: EditorConfigSection) {
    BASIC_INFO(EditorConfigSection.BASIC),
    WEB_LAUNCH(EditorConfigSection.BASIC),
    PWA(EditorConfigSection.BASIC),
    SPLASH(EditorConfigSection.BASIC),
    MUSIC(EditorConfigSection.BASIC),
    ANNOUNCEMENT(EditorConfigSection.BASIC),
    BROWSER_TOOLBAR(EditorConfigSection.DISPLAY),
    FULLSCREEN(EditorConfigSection.DISPLAY),
    ORIENTATION(EditorConfigSection.DISPLAY),
    KEEP_SCREEN_ON(EditorConfigSection.DISPLAY),
    CONTROL_ACCENT(EditorConfigSection.DISPLAY),
    CONTROLLER(EditorConfigSection.DISPLAY),
    FLOATING_WINDOW(EditorConfigSection.DISPLAY),
    LONG_PRESS_MENU(EditorConfigSection.DISPLAY),
    TRANSLATION(EditorConfigSection.FEATURES),
    PLUGINS(EditorConfigSection.FEATURES),
    AD_BLOCK(EditorConfigSection.FEATURES),
    ACTIVATION(EditorConfigSection.FEATURES),
    AUTO_START(EditorConfigSection.FEATURES),
    NOTIFICATIONS(EditorConfigSection.FEATURES),
    DNS(EditorConfigSection.BROWSER),
    DEVICE_DISGUISE(EditorConfigSection.BROWSER),
    BROWSER_ADVANCED(EditorConfigSection.BROWSER),
    SPECIAL(EditorConfigSection.BROWSER),
    APP_BUILD(EditorConfigSection.EXPORT),
    RUNTIME_PERMISSIONS(EditorConfigSection.EXPORT);

    fun isVisible(appType: AppType, external: Boolean = false): Boolean = when {
        this == CONTROL_ACCENT || this == CONTROLLER -> !external && appType !in listOf(AppType.IMAGE, AppType.VIDEO, AppType.GALLERY)
        appType != AppType.WEB -> this != PWA && this != WEB_LAUNCH
        external -> this == BASIC_INFO || this == WEB_LAUNCH || this == ORIENTATION || this == SPLASH ||
            this == ANNOUNCEMENT || this == ACTIVATION || section == EditorConfigSection.EXPORT
        else -> true
    }

    fun listIndex(appType: AppType, hasError: Boolean, external: Boolean = false): Int {
        val position = if (this == WEB_LAUNCH) 0 else editorCards(appType, external).indexOf(this)
        return position + if (hasError) 1 else 0
    }
}

internal data class EditorSetting(
    val card: EditorConfigCard,
    val path: List<String>,
    val aliases: List<String> = emptyList()
) {
    val title: String get() = path.last()
    val location: String get() {
        val root = if (card == EditorConfigCard.WEB_LAUNCH) Strings.editorTopBar else card.section.title
        return (listOf(root) + path.dropLast(1)).joinToString(" › ")
    }
    val key: String get() = "${card.name}/${path.joinToString("/")}"
}

internal class EditorSettingsSearch(settings: List<EditorSetting>) {
    val directory = settings.filter { it.path.size == 1 }.distinctBy { it.card }
    private val index = settings.distinctBy { it.key }.map { setting ->
        setting to SearchDocument(
            setting.title,
            setting.location,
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
