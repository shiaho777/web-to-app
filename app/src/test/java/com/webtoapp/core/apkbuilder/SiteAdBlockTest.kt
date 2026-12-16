package com.webtoapp.core.apkbuilder

import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.shell.APP_AD_BLOCK_ASSET
import com.webtoapp.core.shell.MultiWebSiteShellConfig
import com.webtoapp.core.shell.SITE_AD_BLOCK_DIRECTORY
import com.webtoapp.core.shell.ShellConfig
import com.webtoapp.core.shell.ownAdBlock
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.WebApp
import kotlinx.coroutines.runBlocking
import org.junit.Test

class SiteAdBlockTest {
    private val source = ShellConfig(
        adBlockEnabled = true,
        adBlockRules = listOf("/only-here.js"),
        adBlockSubscriptions = listOf("https://example.org/one")
    )
    private val linked = MultiWebSiteShellConfig(id = "linked", siteShellConfig = source)
    private val disabled = linked.copy(id = "off", siteShellConfig = source.copy(adBlockEnabled = false))
    private val plain = MultiWebSiteShellConfig(id = "plain")
    private val config = WebApp(name = "Sites", url = "", appType = AppType.MULTI_WEB)
        .toApkConfig("org.example.sites")

    @Test
    fun independentSitesOverrideParentWhilePlainAndInheritedSitesUseParent() {
        assertThat(linked.ownAdBlock(false)).isNull()
        assertThat(plain.ownAdBlock(true)).isNull()
        assertThat(disabled.ownAdBlock(true)?.enabled).isFalse()
        val filter = checkNotNull(linked.ownAdBlock(true))
        assertThat(filter.enabled).isTrue()
        assertThat(filter.rules).containsExactly("/only-here.js")
        assertThat(filter.subscriptions).isEqualTo(source.adBlockSubscriptions)
    }

    @Test
    fun subscriptionAssetsAreUniqueAndOnlyCompiledForActiveSources(): Unit = runBlocking {
        val other = linked.copy(id = "other", siteShellConfig = source.copy(adBlockSubscriptions = listOf("other")))
        val inactive = linked.copy(id = "hidden", enabled = false, siteShellConfig = source.copy(adBlockSubscriptions = listOf("unused")))
        val duplicate = linked.copy(id = "duplicate", siteShellConfig = source.copy(adBlockRules = listOf("different")))
        val multi = MultiWebBlock(
            sites = listOf(plain, disabled, linked, duplicate, inactive, other),
            sitesUseOwnConfig = true
        )
        val app = config.copy(multiWeb = multi)
        val calls = mutableListOf<List<String>>()
        val assets = app.compileAdBlockAssets {
            calls.add(it)
            it.single()
        }
        assertThat(calls).containsExactly(source.adBlockSubscriptions, listOf("other"))
        val path = checkNotNull(linked.ownAdBlock(true)).asset(false, emptyList())
        assertThat(path).startsWith(SITE_AD_BLOCK_DIRECTORY)
        assertThat(assets).hasSize(2)
        assertThat(assets.getValue(path).decodeToString()).isEqualTo(source.adBlockSubscriptions.single())
        assertThat(assets).doesNotContainKey(APP_AD_BLOCK_ASSET)

        val inherited = app.copy(multiWeb = multi.copy(sitesUseOwnConfig = false))
        assertThat(inherited.compileAdBlockAssets { error("disabled") }).isEmpty()
        val parent = app.copy(adBlock = AdBlockBlock(enabled = true, subscriptions = source.adBlockSubscriptions))
        val shared = parent.compileAdBlockAssets { it.single() }
        assertThat(shared).hasSize(2)
        assertThat(shared.getValue(APP_AD_BLOCK_ASSET).decodeToString()).isEqualTo(source.adBlockSubscriptions.single())
    }
}
