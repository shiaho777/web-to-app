package com.webtoapp.core.market

import com.webtoapp.core.extension.ModuleAuthor
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.plugin.Plugin
import com.webtoapp.core.plugin.PluginKind

internal val MarketModuleView.key: String
    get() = when {
        script != null -> "gf-${script.id}"
        entry.storeId != null -> "cws-${entry.storeId}"
        else -> "community-${entry.id}"
    }

internal fun MarketModuleView.matches(query: String): Boolean {
    val term = query.trim()
    if (term.isEmpty()) return true
    return with(entry) {
        listOf(name, description, author?.name, id, storeId, homepage, submission?.submitter?.login)
            .any { it?.contains(term, ignoreCase = true) == true } ||
            tags.any { it.contains(term, true) } || urlMatches.any { it.pattern.contains(term, true) }
    }
}

internal class MarketIndex(plugins: List<Plugin>) {
    private val byId = plugins.associateBy { it.id }
    private val chrome = plugins.filter { it.kind == PluginKind.CHROME_EXTENSION && it.chromeExtId.isNotBlank() }
        .associateBy { it.chromeExtId }

    fun resolve(item: MarketModuleView): MarketModuleView {
        val entry = item.entry
        val installed = when {
            item.script != null -> byId[item.key]?.takeIf { it.kind == PluginKind.USERSCRIPT }
            entry.storeId != null -> chrome[entry.storeId]
            else -> byId[entry.id]
        }
        val state = when {
            installed == null -> MarketInstallState.NotInstalled
            entry.version.isNotBlank() && compareSemver(entry.version, installed.versionName) > 0 -> MarketInstallState.UpdateAvailable
            else -> MarketInstallState.UpToDate
        }
        return item.copy(state = state, installedVersion = installed?.versionName)
    }
}

internal fun MarketState.communityListings(): List<MarketModuleView> {
    if (this !is MarketState.Loaded) return emptyList()
    return entries.mapNotNull { entry ->
        val submission = submissions[entry.id] ?: return@mapNotNull null
        MarketModuleView(entry, MarketInstallState.NotInstalled, submission = submission)
    }.distinctBy { it.key }
}

internal fun chromeListing(
    id: String,
    local: BrowserExtensionStore.StoreEntry? = null,
    remote: CwsSearchResult? = null
): MarketModuleView {
    val entry = ModuleMarketEntry(
        id = "cws-$id", path = "", storeId = id, sourceType = "CHROME_EXTENSION",
        name = remote?.name?.takeIf { it.isNotBlank() } ?: local?.name ?: id,
        icon = local?.symbol ?: "package",
        description = local?.description.orEmpty(), author = local?.let { ModuleAuthor(it.author) },
        version = remote?.version.orEmpty(), iconUrl = remote?.iconUrl ?: local?.iconUrl,
        homepage = BrowserExtensionStore.storePageUrl(id),
        tags = local?.categories.orEmpty().filter { it != BrowserExtensionStore.Category.FEATURED }.map { it.label() }
    )
    return MarketModuleView(
        entry, MarketInstallState.NotInstalled,
        catalogStats = local != null && (remote?.rating.isNullOrBlank() || remote?.userCount.isNullOrBlank()),
        ratingLabel = remote?.rating?.takeIf { it.isNotBlank() } ?: local?.ratingLabel.orEmpty(),
        ratingCountLabel = remote?.ratingCountLabel?.takeIf { it.isNotBlank() } ?: local?.ratingCountLabel.orEmpty(),
        userCountLabel = remote?.userCount?.takeIf { it.isNotBlank() } ?: local?.userCountLabel.orEmpty()
    )
}

internal fun GfSearchResult.listing(): MarketModuleView = MarketModuleView(
    ModuleMarketEntry(
        id = "gf-$id", path = "", sourceType = "GREASYFORK", name = name, description = description,
        author = ModuleAuthor(author), version = version, homepage = pageUrl
    ),
    MarketInstallState.NotInstalled,
    ratingLabel = if (fanScore > 0) GreasyForkSearch.formatScore(fanScore) else "",
    ratingCountLabel = if (ratingsTotal > 0) GreasyForkSearch.formatInstallCount(ratingsTotal) else "",
    userCountLabel = if (totalInstalls > 0) GreasyForkSearch.formatInstallCount(totalInstalls) else "",
    script = this
)

internal fun BrowserExtensionStore.Category.label(): String = when (this) {
    BrowserExtensionStore.Category.FEATURED -> Strings.cwsCategoryFeatured
    BrowserExtensionStore.Category.AD_BLOCKING -> Strings.cwsCategoryAdBlocking
    BrowserExtensionStore.Category.PRIVACY -> Strings.cwsCategoryPrivacy
    BrowserExtensionStore.Category.YOUTUBE -> Strings.cwsCategoryYoutube
    BrowserExtensionStore.Category.PRODUCTIVITY -> Strings.cwsCategoryProductivity
    BrowserExtensionStore.Category.DEVELOPER -> Strings.cwsCategoryDeveloper
    BrowserExtensionStore.Category.STYLING -> Strings.cwsCategoryStyling
}
