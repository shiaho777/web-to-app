package com.webtoapp.ui.screens

import androidx.compose.runtime.*
import com.webtoapp.core.market.BrowserExtensionStore
import com.webtoapp.core.market.BrowserExtensionStore.StoreEntry
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.market.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive

internal data class MarketResults(
    val items: List<MarketModuleView> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val retry: (() -> Unit)? = null
)

private fun marketLocale() = when (val code = Strings.lang.code) {
    "zh" -> "zh-CN"
    "pt" -> "pt-BR"
    else -> code
}

@Composable
internal fun rememberChromeResults(query: String, catalog: Map<String, StoreEntry>, active: Boolean): MarketResults {
    val locale = marketLocale()
    val id = BrowserExtensionStore.extractStoreId(query)
    if (query.isBlank()) return MarketResults()
    if (id != null) return MarketResults(listOf(chromeListing(id, catalog[id])))
    if (query.contains("://") || query.matches(Regex("[a-zA-Z0-9]{32}"))) {
        return MarketResults(error = Strings.marketBadLink)
    }
    val local = remember(query, catalog) {
        catalog.values.map { chromeListing(it.storeId, it) }.filter { it.matches(query) }
    }
    var retry by remember { mutableIntStateOf(0) }
    var results by remember(query, locale) { mutableStateOf(MarketResults(local, loading = true)) }
    var completed by remember(query, locale) { mutableIntStateOf(-1) }
    LaunchedEffect(query, locale, active, retry) {
        if (!active || completed == retry) return@LaunchedEffect
        results = results.copy(loading = true, error = null)
        delay(380)
        val fetched = ChromeWebStoreSearch.search(query, locale)
        ensureActive()
        val matches = fetched.getOrNull()
        if (matches == null) {
            results = results.copy(loading = false, error = if (local.isEmpty()) Strings.cwsSearchFailed else Strings.marketLocalMatches)
        } else {
            fun listings(remote: List<CwsSearchResult>): List<MarketModuleView> {
                val online = remote.map { chromeListing(it.storeId, catalog[it.storeId], it) }
                return (online + local).distinctBy { it.key }
            }
            results = MarketResults(listings(matches))
            val enriched = ChromeWebStoreSearch.enrichResults(matches, locale)
            ensureActive()
            results = MarketResults(listings(enriched))
        }
        completed = retry
    }
    return results.copy(retry = { retry++ })
}

@Composable
internal fun rememberScriptResults(
    query: String, sort: GfSort, category: GfBrowseCategory, active: Boolean
): MarketResults {
    val locale = marketLocale()
    var retry by remember { mutableIntStateOf(0) }
    var results by remember(query, sort, category, locale) { mutableStateOf(MarketResults(loading = true)) }
    var completed by remember(query, sort, category, locale) { mutableIntStateOf(-1) }
    LaunchedEffect(query, sort, category, locale, active, retry) {
        if (!active || completed == retry) return@LaunchedEffect
        results = results.copy(loading = true, error = null)
        val fetched = if (query.isEmpty()) {
            GreasyForkSearch.browse(locale, sort, category)
        } else {
            delay(380)
            GreasyForkSearch.search(query, locale, sort)
        }
        ensureActive()
        results = fetched.fold(
            onSuccess = { scripts ->
                MarketResults(scripts.filter { it.id > 0 }.distinctBy { it.id }.map { it.listing() })
            },
            onFailure = { results.copy(loading = false, error = Strings.gfSearchFailed) }
        )
        completed = retry
    }
    return results.copy(retry = { retry++ })
}
