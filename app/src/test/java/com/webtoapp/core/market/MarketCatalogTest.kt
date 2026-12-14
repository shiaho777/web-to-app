package com.webtoapp.core.market

import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.plugin.Plugin
import com.webtoapp.core.plugin.PluginKind
import org.junit.Test

class MarketCatalogTest {
    private val id = "abcdefghijklmnopabcdefghijklmnop"

    @Test
    fun acceptsOnlyExtensionIdsAndStoreLinks() {
        assertThat(BrowserExtensionStore.extractStoreId("  $id ")).isEqualTo(id)
        assertThat(BrowserExtensionStore.extractStoreId("https://chromewebstore.google.com/detail/tool/$id?hl=en")).isEqualTo(id)
        assertThat(BrowserExtensionStore.extractStoreId("https://chrome.google.com/webstore/detail/$id")).isEqualTo(id)
        assertThat(BrowserExtensionStore.extractStoreId("https://example.org/detail/tool/$id")).isNull()
        assertThat(BrowserExtensionStore.extractStoreId("0".repeat(32))).isNull()
        assertThat(BrowserExtensionStore.extractStoreId(id + "b")).isNull()
    }

    @Test
    fun everyCategoryHasDistinctInstallableEntries() {
        val catalog = BrowserExtensionStore.catalog
        assertThat(catalog.map { it.storeId }).containsNoDuplicates()
        catalog.forEach { assertThat(BrowserExtensionStore.extractStoreId(it.storeId)).isEqualTo(it.storeId) }
        BrowserExtensionStore.browseCategories().forEach {
            assertThat(BrowserExtensionStore.byCategory(it)).isNotEmpty()
        }
    }

    @Test
    fun extensionIdentityDoesNotDependOnItsLocalizedTitle() {
        val other = Plugin(id = "local", name = "Reader")
        val listing = chromeListing(id, remote = CwsSearchResult("Reader", id, version = "2.0"))
        assertThat(MarketIndex(listOf(other)).resolve(listing).state).isEqualTo(MarketInstallState.NotInstalled)
        val plugin = Plugin(id = "installed", name = "Localized", kind = PluginKind.CHROME_EXTENSION,
            chromeExtId = id, versionName = "1.1")
        val index = MarketIndex(listOf(plugin))
        assertThat(index.resolve(listing).state).isEqualTo(MarketInstallState.UpdateAvailable)
        assertThat(index.resolve(chromeListing(id)).state).isEqualTo(MarketInstallState.UpToDate)
    }

    @Test
    fun submittedItemsAreSearchableByAuthorTagAndSite() {
        val entry = ModuleMarketEntry("reader", "reader", "Reader", homepage = "https://example.org", tags = listOf("night"))
        val loaded = MarketState.Loaded(listOf(entry, entry.copy(id = "missing")),
            mapOf("reader" to ModuleSubmission(submitter = ModuleSubmitter(login = "Contributor"))), false)
        val listing = loaded.communityListings().single()
        assertThat(listing.matches(" CONTRIBUTOR ")).isTrue()
        assertThat(listing.matches("example.org")).isTrue()
        assertThat(listing.matches("night")).isTrue()
        assertThat(listing.matches("video")).isFalse()
    }
}
