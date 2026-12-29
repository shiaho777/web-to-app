package com.webtoapp.ui.screens

import com.webtoapp.data.model.ViewportMode
import com.webtoapp.data.model.individualPadding
import com.webtoapp.data.model.pageScale
import com.webtoapp.data.model.activeViewport
import com.webtoapp.data.model.unifyBrowserContent
import com.webtoapp.data.model.hasToolbarControls
import com.webtoapp.data.model.preserveBackState
import com.webtoapp.data.model.BackButtonPosition
import com.webtoapp.data.model.backButtonPosition
import com.webtoapp.core.apkbuilder.androidNetworkTrust
import com.webtoapp.data.model.readingPolicy
import com.webtoapp.data.model.legacyNotifications
import com.webtoapp.data.model.notificationCapabilities
import com.webtoapp.data.model.hasProjectProxy
import com.webtoapp.data.model.activeHostsMapping
import com.webtoapp.data.model.activeHttp3
import com.webtoapp.data.model.activeTlsFingerprint
import com.webtoapp.core.kernel.browserIdentity
import com.webtoapp.core.kernel.projectUserAgent
import com.webtoapp.data.model.popupPolicy
import com.webtoapp.data.model.JsOpenWindowsPolicy
import com.webtoapp.core.host.AdvancedAppTypes
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.market.MarketModuleView
import com.webtoapp.core.market.key
import com.webtoapp.core.plugin.Plugin
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.BrowserLaunchConfig
import com.webtoapp.data.model.WebApp
import java.io.BufferedReader

internal enum class SearchScope(val label: () -> String) {
    ALL({ Strings.all }),
    APPS({ Strings.searchScopeApps }),
    EDITOR({ Strings.searchScopeEditor }),
    TOOLS({ Strings.searchScopeTools }),
    HOST({ Strings.searchScopeHost }),
    CREATE({ Strings.searchScopeCreate }),
    PLUGINS({ Strings.searchScopePlugins })
}

internal class SearchPinyin(reader: BufferedReader) {
    private val syllables = arrayOfNulls<String>(0x5200)

    init {
        reader.useLines { lines ->
            lines.forEach { line ->
                val latin = line.substringBefore(' ')
                line.substringAfter(' ').forEach { syllables[it.code - 0x4e00] = latin }
            }
        }
    }

    fun spell(text: String): String {
        if (text.none { it in '\u4e00'..'\u9fff' }) return ""
        val full = StringBuilder()
        val initials = StringBuilder()
        for (char in text) {
            val syllable = syllables.getOrNull(char.code - 0x4e00)
            if (syllable != null) {
                full.append(syllable)
                initials.append(syllable.first())
            } else if (char.isLetterOrDigit()) {
                full.append(char)
                initials.append(char)
            }
        }
        return "$full $initials"
    }
}

internal sealed interface SearchTarget {
    data class Editor(val setting: EditorSetting) : SearchTarget
    data class Tool(val label: String) : SearchTarget
    data class Create(val route: CreateRoute) : SearchTarget
    data class Host(val page: SearchPage, val title: String) : SearchTarget
    data class Extension(val id: String, val installed: Boolean) : SearchTarget
}

internal enum class SearchPage { APPEARANCE, ABOUT, LANGUAGE }

internal data class SearchEntry(
    val scope: SearchScope,
    val title: String,
    val path: String,
    val target: SearchTarget,
    val keywords: List<String> = emptyList()
)

internal class GlobalSearchIndex(entries: List<SearchEntry>, pinyin: SearchPinyin?) {
    private val index = entries.map { entry ->
        val aliases = buildList {
            addAll(entry.keywords)
            if (pinyin != null) {
                (listOf(entry.title) + entry.keywords.filter { it.length <= 24 }).forEach { word ->
                    val spelling = pinyin.spell(word)
                    if (spelling.isNotEmpty()) addAll(spelling.split(' '))
                }
            }
        }
        entry to SearchDocument(entry.title, entry.path, aliases)
    }

    fun find(query: String): List<SearchEntry> {
        if (query.isBlank()) return index.map { it.first }
        val terms = SearchTerms(query)
        return index.mapNotNull { (entry, document) ->
            document.rank(terms)?.let { entry to it }
        }.sortedBy { it.second }.map { it.first }
    }
}

internal fun quickSearchEntries(groups: Map<SearchScope, List<SearchEntry>>): List<SearchEntry> {
    val tools = groups[SearchScope.TOOLS].orEmpty().associateBy { it.title }
    val export = groups[SearchScope.EDITOR].orEmpty().firstOrNull {
        val setting = (it.target as? SearchTarget.Editor)?.setting
        setting?.card == EditorConfigCard.EXPORT && setting.path.size == 1
    }
    return listOfNotNull(tools[Strings.menuBrowserKernel], tools[Strings.pluginsManageTitle], export,
        tools[Strings.dataBackupTitle], tools[Strings.multiWebAppearance], tools[Strings.menuAiSettings])
}

internal fun searchCatalog(
    advanced: Boolean,
    tools: List<String>,
    plugins: List<Plugin>,
    market: List<MarketModuleView>
): List<SearchEntry> = buildList {
    val embedded = editorSettingsCatalog(AppType.WEB, true)
    val twa = editorSettingsCatalog(AppType.WEB, true, BrowserLaunchConfig.TWA)
    for (setting in (embedded + twa).distinctBy { it.key }) {
        val path = (listOf(setting.card.section.title) + setting.path.dropLast(1)).joinToString(" › ")
        add(SearchEntry(SearchScope.EDITOR, setting.title, path, SearchTarget.Editor(setting), setting.aliases))
    }
    for (label in tools) {
        val aliases = when (label) {
            Strings.menuAiSettings -> listOf("AI", "API key", "LLM", "模型", "密钥")
            Strings.menuBrowserKernel -> listOf("WebView", "GeckoView", "browser")
            Strings.dataBackupTitle -> listOf("backup", "restore", "备份", "恢复")
            Strings.menuHostsAdBlock -> listOf("adblock", "hosts")
            else -> emptyList()
        }
        add(SearchEntry(SearchScope.TOOLS, label, Strings.homeToolbox, SearchTarget.Tool(label), aliases))
    }
    fun host(page: SearchPage, title: String, vararg aliases: String) {
        val parent = when (page) {
            SearchPage.APPEARANCE -> Strings.multiWebAppearance
            SearchPage.ABOUT -> Strings.about
            SearchPage.LANGUAGE -> Strings.searchScopeHost
        }
        add(SearchEntry(SearchScope.HOST, title, parent, SearchTarget.Host(page, title), aliases.toList()))
    }
    host(SearchPage.LANGUAGE, Strings.languageSettings, "language", "语言")
    host(SearchPage.APPEARANCE, Strings.settingsDarkMode, "dark", "night mode", "深色模式", "夜间模式", "暗黑模式", Strings.appearanceTheme)
    host(SearchPage.APPEARANCE, Strings.settingsThemeColor, "palette")
    listOf(Strings.appearanceFont, Strings.appearanceSize, Strings.cornerStyleTitle, Strings.settingsAnimation,
        Strings.animEnableAll, Strings.animSpeedTitle, Strings.animHaptics).forEach { host(SearchPage.APPEARANCE, it) }
    listOf(Strings.showDescriptions, Strings.showListThumbnails, Strings.autoHealthChecks,
        Strings.webAppSeparateTasks, Strings.advancedFeatures, Strings.localMcp, Strings.hostPermissionsTitle
    ).forEach { host(SearchPage.ABOUT, it) }
    for (route in HomeCreateCatalog(advanced).routes) {
        add(SearchEntry(SearchScope.CREATE, route.title(), route.group.heading(), SearchTarget.Create(route), listOf(route.searchText())))
    }
    for (plugin in plugins.distinctBy { it.id }) {
        add(SearchEntry(SearchScope.PLUGINS, plugin.name, Strings.pluginsManageTitle,
            SearchTarget.Extension(plugin.id, true), listOf(plugin.description, plugin.authorName)))
    }
    for (item in market.distinctBy { it.key }) {
        add(SearchEntry(SearchScope.PLUGINS, item.entry.name, Strings.communityExtStoreTitle,
            SearchTarget.Extension(item.key, false), item.entry.tags + item.entry.description))
    }
}

internal data class SearchProject(val id: Long, val name: String, val type: AppType, val enabled: Boolean?)

internal fun compatibleProjects(
    projects: List<WebApp>,
    setting: EditorSetting,
    advanced: Boolean
): List<SearchProject> {
    val eligibility = mutableMapOf<Pair<AppType, String>, Boolean>()
    return projects.mapNotNull { app ->
        val type = app.appType
        if (!advanced && AdvancedAppTypes.isAdvanced(type)) return@mapNotNull null
        val mode = if (type == AppType.WEB) app.webViewConfig.browserLaunch.mode else BrowserLaunchConfig.EMBEDDED
        val eligible = eligibility.getOrPut(type to mode) {
            val audio = type !in listOf(AppType.IMAGE, AppType.VIDEO, AppType.GALLERY)
            editorSettingsCatalog(type, audio, mode).any { it.key == setting.key }
        }
        if (eligible) SearchProject(app.id, app.name, type, app.settingState(setting)) else null
    }
}

private fun WebApp.settingState(setting: EditorSetting): Boolean? {
    val config = unifyBrowserContent().webViewConfig
    val notifications = config.legacyNotifications || apkExportConfig?.notificationEnabled == true
    return when (setting.title) {
        Strings.followSystemDarkModeTitle -> config.followSystemDarkMode
        Strings.systemAutofillTitle -> config.systemAutofillEnabled
        Strings.webViewLogins -> config.webViewLoginsEnabled
        Strings.geckoLogins -> config.geckoLoginsEnabled
        readingPositionTitle() -> config.readingPolicy(appType == AppType.WEB).mode != com.webtoapp.data.model.ReadingMode.OFF
        Strings.cookiePersistenceTitle -> config.enableCookiePersistence && !config.clearBrowsingDataOnLaunch
        Strings.antiCaptureTitle -> config.antiCapture
        Strings.trustSystemCa -> androidNetworkTrust().trustSystemCa
        Strings.trustUserCa -> androidNetworkTrust().trustUserCa
        Strings.importCustomCa -> androidNetworkTrust().customCaCertificates.isNotEmpty()
        backPositionTitle() -> config.backButtonPosition != BackButtonPosition.HIDDEN
        Strings.backStatePreservationTitle -> config.preserveBackState
        Strings.autoRefreshShowCountdownLabel -> config.autoRefreshEnabled && config.autoRefreshShowCountdown
        Strings.swipeRefreshSetting -> config.swipeRefreshEnabled
        manualZoomTitle() -> config.zoomEnabled
        Strings.pageZoomSettingLabel -> config.pageScale != 10000
        Strings.viewportModeDefault -> config.pageScale == 10000 && config.activeViewport == ViewportMode.DEFAULT
        Strings.viewportModeFitScreen -> config.activeViewport == ViewportMode.FIT_SCREEN
        Strings.viewportModeDesktop -> config.activeViewport == ViewportMode.DESKTOP
        Strings.viewportCustomWidth -> config.activeViewport == ViewportMode.CUSTOM
        Strings.fullscreenPaddingPerSide -> config.hideToolbar && config.individualPadding
        Strings.domStorageSetting -> config.domStorageEnabled
        Strings.crossOriginIsolationSetting -> config.enableCrossOriginIsolation
        Strings.databaseStorageTitle -> config.databaseEnabled
        Strings.overscrollEffectSetting -> config.overscrollEffectEnabled
        Strings.openLinksInApp -> config.linkOpeningMode == LinkOpeningMode.IN_APP
        Strings.externalLinksOnlyInBrowser -> config.linkOpeningMode == LinkOpeningMode.EXTERNAL_ONLY
        Strings.openAllTappedLinks -> config.linkOpeningMode == LinkOpeningMode.ALL_TAPPED
        Strings.apkLoggingTitle -> apkExportConfig?.loggingEnabled == true
        Strings.documentsProvider -> apkExportConfig?.appDocuments?.enabled == true
        Strings.volumeKeyRouting -> config.forwardVolumeKeys
        Strings.receiveShare -> config.enableShareReceive
        Strings.openWithTitle -> config.openWithEnabled
        Strings.outboundShareTitle -> config.enableShareBridge
        Strings.receiveShareDeliveryMode -> config.hasIncomingContent
        Strings.receiveSharePromptBeforeUse -> config.prefillsFileChooser && config.sharePromptBeforeUse
        Strings.receiveShareShowToast -> config.prefillsFileChooser && config.shareShowReceivedToast
        Strings.fullscreenVideoSetting -> config.fullscreenEnabled
        Strings.hideStatusBarInVideoFullscreenTitle -> config.fullscreenEnabled && config.hideStatusBarInVideoFullscreen
        Strings.nativeBridgeTitle -> config.enableNativeBridge
        Strings.nativeBridgeCapsClipboard -> config.enableNativeBridge && config.nativeBridgeCapabilities.clipboard
        Strings.nativeBridgeCapsOrientation -> config.enableNativeBridge && config.nativeBridgeCapabilities.orientation
        Strings.nativeBridgeCapsPrint -> config.enablePrintBridge
        Strings.allowWebsiteDownloads -> config.downloadEnabled
        Strings.openDownloadedApks -> config.downloadEnabled && config.openDownloadedApks
        Strings.blobDownloadTitle -> config.downloadEnabled && config.enableBlobDownloadInterception
        Strings.freshSessionModeTitle -> config.clearBrowsingDataOnLaunch
        Strings.downloadBridgeLabel -> config.downloadEnabled && config.enableNativeBridge && config.nativeBridgeCapabilities.download
        Strings.cache -> !config.clearBrowsingDataOnLaunch && config.cacheEnabled
        Strings.proxyModeLabel -> config.hasProjectProxy
        Strings.forceHttp3Title -> config.activeHttp3
        Strings.tlsFingerprintTitle -> config.activeTlsFingerprint
        Strings.hostsMappingTitle -> config.activeHostsMapping
        Strings.kernelDisguiseTitle -> config.enableKernelDisguise
        Strings.desktopModeLabel -> config.browserIdentity(
            deviceDisguiseConfig, apkExportConfig?.isolationConfig.projectUserAgent()
        ).desktop
        Strings.popupBlockerSetting -> config.popupPolicy != JsOpenWindowsPolicy.BLOCK && config.popupBlockerEnabled
        Strings.autoRefreshSettingLabel -> config.autoRefreshEnabled
        Strings.mediaAutoplayTitle -> config.mediaAutoplayEnabled
        Strings.enableMediaSessionTitle -> config.enableMediaSession
        Strings.notificationConfigTitle -> notifications
        Strings.nativeBridgeCapsNotificationScheduled -> config.notificationCapabilities(notifications).notificationScheduled
        Strings.nativeBridgeCapsNotificationPersistent -> config.notificationCapabilities(notifications).notificationPersistent
        Strings.showStatusBar -> config.showStatusBarInFullscreen
        Strings.showNavigationBar -> config.showNavigationBarInFullscreen
        Strings.clientCertificateAuthTitle -> config.clientCertificateAuthEnabled
        Strings.twaImmersive -> config.browserLaunch.immersive
        "JavaScript" -> config.javaScriptEnabled
        else -> if (setting.path.size != 1) null else when (setting.card) {
            EditorConfigCard.CONTROL_ACCENT -> config.controlAccent.enabled || config.controlAccent.selectionEnabled
            EditorConfigCard.CONTROLLER -> config.virtualController.enabled
            EditorConfigCard.FULLSCREEN -> config.hideToolbar
            EditorConfigCard.BROWSER_TOOLBAR -> config.browserToolbarEnabled && config.hasToolbarControls
            EditorConfigCard.ACTIVATION -> activationEnabled
            EditorConfigCard.AD_BLOCK -> adBlockEnabled
            EditorConfigCard.SPLASH -> splashEnabled
            EditorConfigCard.ANNOUNCEMENT -> announcementEnabled
            EditorConfigCard.PLUGINS -> pluginsEnabled
            EditorConfigCard.TRANSLATION -> translateEnabled
            EditorConfigCard.MUSIC -> bgmEnabled
            else -> null
        }
    }
}

internal fun recentQueries(previous: List<String>, input: String): List<String> {
    val query = input.trim()
    if (query.length !in 1..80 || query.any { it in "/\\?@=&#:" || it.isISOControl() }) return previous
    return (listOf(query) + previous.filterNot { it.equals(query, ignoreCase = true) }).take(10)
}
