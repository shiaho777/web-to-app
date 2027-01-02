package com.webtoapp.ui.screens

import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.i18n.AppLanguage
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.market.chromeListing
import com.webtoapp.core.market.BrowserExtensionStore
import com.webtoapp.core.plugin.Plugin
import com.webtoapp.data.dao.WebAppSummary
import com.webtoapp.data.home.HomeProjectIndex
import com.webtoapp.data.home.HomeProjects
import com.webtoapp.data.home.ProjectFeature
import com.webtoapp.data.home.ProjectFilter
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.BrowserLaunchConfig
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.WebViewConfig
import java.io.File
import org.junit.After
import org.junit.Before
import org.junit.Test

class GlobalSearchTest {
    private val previous = Strings.lang
    private val pinyin by lazy {
        val file = File("src/main/assets/search_pinyin.txt")
        SearchPinyin((if (file.exists()) file else File("app", file.path)).bufferedReader())
    }

    @Before
    fun prepare() = Strings.setLanguage(AppLanguage.ENGLISH)

    @After
    fun restore() = Strings.setLanguage(previous)

    private fun entries(advanced: Boolean = false) =
        searchCatalog(advanced, listOf(Strings.menuBrowserKernel, Strings.menuAiSettings), emptyList(), emptyList())

    private fun target(title: String) = entries().mapNotNull { it.target as? SearchTarget.Editor }
        .first { it.setting.title == title }.setting

    @Test
    fun darkFindsTwoDifferentDestinationsAndPreservesTheNestedPath() {
        val index = GlobalSearchIndex(entries(), pinyin)
        val hits = index.find("dark")
        assertThat(hits.map { it.scope }).containsAtLeast(SearchScope.HOST, SearchScope.EDITOR)
        assertThat(hits.single { it.scope == SearchScope.HOST }.target)
            .isEqualTo(SearchTarget.Host(SearchPage.APPEARANCE, Strings.settingsDarkMode))
        val match = hits.single { it.title == Strings.followSystemDarkModeTitle }
        val setting = (match.target as SearchTarget.Editor).setting
        assertThat(setting.path).containsExactly(
            Strings.specialSettingsTitle, Strings.specialBrowsingSectionTitle, Strings.followSystemDarkModeTitle
        ).inOrder()
        assertThat(index.find("ＢＲＯＷＳＩＮＧ dark")).contains(match)
        assertThat(index.find("夜间模式")).contains(match)
        assertThat(index.find("JS").map { it.title }).contains(Strings.userScripts)
    }

    @Test
    fun chineseFullSpellingAndInitialsWorkForSettingsAppsAndCategories() {
        Strings.setLanguage(AppLanguage.CHINESE)
        val index = GlobalSearchIndex(entries(), pinyin)
        for (query in listOf("GGLJ", "guanggaolanjie", "guanggao lanjie")) {
            assertThat(index.find(query).map { it.title }).contains(Strings.adBlocking)
        }
        assertThat(index.find("dark").map { it.title }).contains(Strings.followSystemDarkModeTitle)
        val app = WebAppSummary(
            id = 1, name = "新闻阅读", url = "https://example.org", iconPath = null, appType = AppType.WEB,
            updatedAt = 0, categoryId = 10, activationEnabled = false, adBlockEnabled = true,
            announcementEnabled = false, createdAt = 0, homeSortIndex = 0
        )
        val indexApps = HomeProjectIndex(listOf(app, app.copy(id = 2, adBlockEnabled = false)),
            mapOf(10L to "资讯"), phonetics = pinyin::spell)
        val matches = indexApps.search("xwyd zixun example.org")
        assertThat(matches).hasSize(2)
        assertThat(HomeProjects(matches, ProjectFilter().toggle(ProjectFeature.AD_BLOCK)).visible(10L)).containsExactly(app)
        assertThat(indexApps.search("xinwenyuedu")).isEqualTo(matches)
    }

    @Test
    fun eligibleProjectsRespectEngineModeAndDoNotChangeValues() {
        val app = WebApp(id = 1, name = "Web", url = "https://example.org", adBlockEnabled = true)
        val off = app.copy(id = 2, adBlockEnabled = false)
        val twa = app.copy(id = 3, webViewConfig = WebViewConfig(browserLaunch = BrowserLaunchConfig("TWA")))
        val tabs = app.copy(id = 4, webViewConfig = WebViewConfig(browserLaunch = BrowserLaunchConfig("CUSTOM_TABS")))
        val server = app.copy(id = 5, appType = AppType.PYTHON_APP)
        val projects = listOf(app, off, twa, tabs, server)
        val adBlock = target(Strings.adBlocking)
        assertThat(compatibleProjects(projects, adBlock, false).associate { it.id to it.enabled })
            .containsExactly(1L, true, 2L, false)
        assertThat(compatibleProjects(projects, adBlock, true).map { it.id }).containsExactly(1L, 2L, 5L)
        assertThat(compatibleProjects(projects, target(Strings.twaImmersive), true).single().id).isEqualTo(3L)
        assertThat(compatibleProjects(projects, target(Strings.webLaunchMode), true).map { it.id })
            .containsExactly(1L, 2L, 3L, 4L)
        assertThat(compatibleProjects(listOf(twa, tabs), target(Strings.followSystemDarkModeTitle), true)).isEmpty()
        assertThat(off.adBlockEnabled).isFalse()
        assertThat(twa.adBlockEnabled).isTrue()
    }

    @Test
    fun hostToolsAndCreationUseAvailableRoutesOnly() {
        val limited = GlobalSearchIndex(entries(false), null)
        val advanced = GlobalSearchIndex(entries(true), null)
        val server = SearchTarget.Create(CreateRoute.Python)
        assertThat(limited.find("Python").map { it.target }).doesNotContain(server)
        assertThat(advanced.find("flask").map { it.target }).contains(server)
        assertThat(limited.find("GeckoView").map { it.target }).contains(SearchTarget.Tool(Strings.menuBrowserKernel))
        assertThat(limited.find("API key").map { it.target }).contains(SearchTarget.Tool(Strings.menuAiSettings))
        for (language in AppLanguage.entries) {
            Strings.setLanguage(language)
            val catalog = entries()
            assertThat(catalog.map { it.target }).containsNoDuplicates()
            assertThat(catalog.map { it.title }).doesNotContain("")
        }
    }

    @Test
    fun quickAccessDistinguishesTheAppearanceToolFromTheFloatingWindowGroup() {
        val title = Strings.multiWebAppearance
        val entries = searchCatalog(false, listOf(title), emptyList(), emptyList())
        val quick = quickSearchEntries(entries.groupBy { it.scope })
        assertThat(quick.single { it.title == title }.target).isEqualTo(SearchTarget.Tool(title))
        val export = quick.mapNotNull { it.target as? SearchTarget.Editor }.single()
        assertThat(export.setting.card).isEqualTo(EditorConfigCard.APP_BUILD)
        assertThat(export.setting.path).hasSize(1)
    }

    @Test
    fun pluginsUseMetadataOnlyAndKeepTheirOwnDestination() {
        val plugin = Plugin(id = "test", name = "Book reader", authorName = "Library Team", packageDir = "sensitive-path")
        val store = BrowserExtensionStore.catalog.first()
        val item = chromeListing(store.storeId, store)
        val index = GlobalSearchIndex(searchCatalog(true, emptyList(), listOf(plugin, plugin), listOf(item, item)), null)
        assertThat(index.find("library reader").single().target).isEqualTo(SearchTarget.Extension("test", true))
        assertThat(index.find(store.name).map { it.target }).contains(SearchTarget.Extension("cws-" + store.storeId, false))
        assertThat(index.find("sensitive-path")).isEmpty()
    }

    @Test
    fun historyIsBoundedDeduplicatedAndSkipsLinksAndCredentials() {
        val previous = listOf("dark", "theme")
        assertThat(recentQueries(previous, " Theme ")).containsExactly("Theme", "dark").inOrder()
        for (input in listOf("  ", "user@example.org", "https://example.org/path?token=secret", "token=value", "a\nb")) {
            assertThat(recentQueries(previous, input)).isEqualTo(previous)
        }
        assertThat((1..20).fold(emptyList<String>()) { list, n -> recentQueries(list, "Query $n") }).hasSize(10)
    }
}
