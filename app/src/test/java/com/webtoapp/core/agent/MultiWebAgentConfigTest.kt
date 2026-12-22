package com.webtoapp.core.agent

import com.google.common.truth.Truth.assertThat
import com.google.gson.JsonParser
import com.webtoapp.data.converter.Converters
import com.webtoapp.data.model.*
import com.webtoapp.ui.screens.mergeMultiWebDraft
import org.junit.Assert.assertThrows
import org.junit.Test

class MultiWebAgentConfigTest {
    private val site = MultiWebSite(id = "a", name = "A", url = "https://a.example")
    private val old = MultiWebConfig(sites = listOf(site), displayMode = "TOP_TABS")

    @Test
    fun legacySettingsFollowPlacementUntilExplicitlyChanged() {
        val style = Converters.gson.fromJson("""{"showDomains":false}""", MultiWebAppearance::class.java)
        assertThat(style.canSwipe(true)).isTrue()
        assertThat(style.canSwipe(false)).isFalse()
        assertThat(style.animation(false)).isEqualTo("NONE")
        assertThat(style.backgroundMode(true)).isEqualTo("PAGE")
        assertThat(style.copy(followPageColor = false).backgroundMode(true)).isEqualTo("CUSTOM")
        assertThat(style.copy(swipeEnabled = false).canSwipe(true)).isFalse()
        assertThat(style.copy(swipeEnabled = true).canSwipe(false)).isTrue()
        assertThat(style.indicator(false)).isEqualTo("FILL")
        assertThat(style.cardOpacity).isEqualTo(100)
        assertThat(style.drawerFavorites).isTrue()
    }

    @Test
    fun workspaceAndManifestUseTheSameSettingsAndGenerateDistinctSiteIds() {
        val input = """{"displayMode":"TOP_TABS","cardColumns":4,"drawerColumns":3,"startTab":"SITE","startSiteId":"x",
            "sites":[{"id":"x","url":"https://a.example"}],
            "appearance":{"swipeEnabled":false,"tabContent":"ICONS","tabWidth":"EQUAL","drawerGesture":"EDGE","cardShadow":4}}"""
        val config = MultiWebAgentConfig.apply(JsonParser.parseString(input))
        assertThat(MultiWebAgentConfig.importFile("""{"multiWebConfig":$input}""")).isEqualTo(config)
        val imported = MultiWebAgentConfig.importFile("""{"layout":"top_tabs","refreshIntervalMinutes":45,"projectId":"private",
            "sites":[{"url":"https://a.example","iconUrl":"fav","contentSelector":"article","localFilePath":"x"},{"url":"https://b.example"}],
            "appearance":{"swipeEnabled":false}}""")
        assertThat(imported.displayMode).isEqualTo("TOP_TABS")
        assertThat(imported.sites.map { it.id }.distinct()).hasSize(2)
        assertThat(imported.sites.first().cssSelector).isEqualTo("article")
        assertThat(imported.sites.first().faviconUrl).isEqualTo("fav")
        assertThat(imported.sites.first().localFilePath).isEmpty()
        assertThat(imported.projectId).isEmpty()
        assertThat(imported.refreshInterval).isEqualTo(45)
        assertThat(imported.appearance?.swipeEnabled).isFalse()
    }

    @Test
    fun patchAndManualSavePreserveIndependentEditsAndTransientPictures() {
        val picture = MultiWebPicture(pickedUri = "content://local/picture")
        val local = old.copy(sites = listOf(site.copy(name = "Manual")), appearance = MultiWebAppearance(
            background = picture, cardRadius = 25, tabWidth = "EQUAL"))
        val patch = JsonParser.parseString("""{"displayMode":"TABS","appearance":{"swipeEnabled":true,"tabWidth":"SCROLL",
            "swipeArea":"BAR","tabAnimation":"FADE","drawerEnd":true,"loopTabs":true}}""")
        val updated = MultiWebAgentConfig.apply(patch, old)
        assertThat(updated.sites.single().artwork?.legacyPaletteIndex).isEqualTo(0)
        val merged = mergeMultiWebDraft(old, local, updated)
        assertThat(merged.displayMode).isEqualTo("TABS")
        assertThat(merged.appearance).isEqualTo(updated.appearance!!.copy(background = picture, cardRadius = 25, tabWidth = "EQUAL"))
        assertThat(merged.sites.single().name).isEqualTo("Manual")
        val app = WebApp(name = "Test", url = "", appType = AppType.MULTI_WEB, multiWebConfig = updated)
        assertThat(ManifestUtils.fromManifestJson(app.toManifestJson())?.multiWebConfig).isEqualTo(updated)
        val next = MultiWebAgentConfig.apply(JsonParser.parseString("""{"appearance":{"swipeEnabled":false}}"""), updated)
        assertThat(next.appearance).isEqualTo(updated.appearance!!.copy(swipeEnabled = false))
        assertThat(next.sites).isEqualTo(updated.sites)
    }

    @Test
    fun invalidSettingsCannotBeReportedAsSuccessfulEdits() {
        listOf("""{"swipeEnabled":true}""", """{"displayMode":"LEFT"}""", """{"cardColumns":5}""",
            """{"appearance":{"swipeEnabled":"false"}}""", """{"appearance":{"swipeZone":"PAGE"}}""",
            """{"appearance":{"cardRadius":1.5}}""", """{"appearance":{"drawerWidth":100}}""",
            """{"sites":[{"id":"a"},{"id":"a"}]}""").forEach {
            assertThrows(RuntimeException::class.java) { MultiWebAgentConfig.apply(JsonParser.parseString(it), old) }
        }
    }
}
