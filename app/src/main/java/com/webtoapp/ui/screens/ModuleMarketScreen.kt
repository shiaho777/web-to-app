package com.webtoapp.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.webtoapp.core.market.BrowserExtensionStore
import com.webtoapp.core.market.BrowserExtensionStore.Category
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.market.*
import com.webtoapp.core.plugin.PluginStore
import com.webtoapp.ui.components.GreasyForkFilters
import com.webtoapp.ui.components.rememberSearchListState
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.viewmodel.ModuleMarketViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModuleMarketScreen(
    onNavigateBack: () -> Unit,
    initialTab: Int = 0,
    initialItemKey: String? = null,
    onOpenHostsAdBlock: () -> Unit = {}
) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val store = remember(context) { PluginStore.getInstance(context) }
    val market = viewModel<ModuleMarketViewModel>()
    val repo = market.repository
    val state by repo.state.collectAsStateWithLifecycle()
    val installed by store.plugins.collectAsStateWithLifecycle()
    val builtIns by store.builtInPlugins.collectAsStateWithLifecycle()
    val loading by store.isLoading.collectAsStateWithLifecycle()
    val index = remember(installed, builtIns) { MarketIndex(installed + builtIns) }
    val installs by market.installs.collectAsStateWithLifecycle()
    val saved by market.bookmarks.collectAsStateWithLifecycle()
    val keys = remember(saved) { saved.mapTo(hashSetOf()) { it.key } }
    val snackbar = remember { SnackbarHostState() }
    val pager = rememberPagerState(initialPage = initialTab.coerceIn(0, 2)) { 3 }
    var favorites by rememberSaveable { mutableStateOf(false) }
    val tab = if (favorites) 3 else pager.currentPage
    val queries = List(4) { rememberSaveable { mutableStateOf("") } }
    val search = queries[tab]
    val discoverQuery = queries[0].value.trim()
    val chromeQuery = queries[1].value.trim()
    val scriptQuery = queries[2].value.trim()
    val favoritesQuery = queries[3].value.trim()
    var category by rememberSaveable { mutableStateOf(Category.FEATURED) }
    var scriptCategory by rememberSaveable { mutableStateOf(GfBrowseCategory.HOT) }
    var sort by rememberSaveable { mutableStateOf(GfSort.DAILY) }
    val discoverList = rememberSearchListState(discoverQuery)
    val chromeBrowse = rememberLazyListState()
    val chromeList = if (chromeQuery.isEmpty()) chromeBrowse else key(chromeQuery) { rememberLazyListState() }
    val categoryList = rememberLazyListState()
    val scriptList = rememberSearchListState(scriptQuery)
    val favoritesList = rememberSearchListState(favoritesQuery)
    var detail by remember { mutableStateOf<MarketModuleView?>(null) }
    val language = Strings.lang
    val community = remember(state) { state.communityListings() }
    val catalog = remember(language) { BrowserExtensionStore.catalog.associateBy { it.storeId } }
    val bundled = remember(catalog) { catalog.mapValues { chromeListing(it.key, it.value) } }
    val featured = remember(bundled, community) {
        val existing = community.mapTo(hashSetOf()) { it.key }
        val byName = bundled.values.associateBy { it.entry.name }
        listOf("Dark Reader", "Google Translate", "Just Read", "Privacy Badger", "Stylus", "JSON Formatter").mapNotNull(byName::get).filterNot { it.key in existing }
    }
    val discover = remember(community, bundled, discoverQuery) {
        (community + bundled.values).distinctBy { it.key }.filter { it.matches(discoverQuery) }
    }
    val chrome = rememberChromeResults(chromeQuery, catalog, !favorites && pager.settledPage == 1)
    val scripts = rememberScriptResults(scriptQuery, sort, scriptCategory, !favorites && pager.settledPage == 2)
    val browsing = remember(bundled, category) {
        bundled.filterKeys { category in catalog.getValue(it).categories }.values.toList()
    }
    val latest = remember(bundled, community, chrome.items, scripts.items) {
        (bundled.values + community + chrome.items + scripts.items).associateBy { it.key }
    }
    var requestedItem by rememberSaveable { mutableStateOf(initialItemKey) }
    LaunchedEffect(requestedItem, latest) {
        val item = requestedItem?.let(latest::get) ?: return@LaunchedEffect
        requestedItem = null
        detail = item
    }
    val bookmarks = remember(saved, latest, favoritesQuery) {
        saved.map { latest[it.key] ?: it }.filter { it.matches(favoritesQuery) }
    }
    val openItem: (MarketModuleView) -> Unit = { focus.clearFocus(); detail = it }
    val pageMotion = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val descriptions = LocalShowDescriptions.current
    fun changeCategory(value: Category) {
        focus.clearFocus()
        queries[1].value = ""
        category = value
        chromeBrowse.requestScrollToItem(0)
        categoryList.requestScrollToItem((value.ordinal - 1).coerceAtLeast(0))
        if (pager.currentPage != 1) scope.launch {
            pager.animateScrollToPage(1, animationSpec = pageMotion)
        }
    }
    fun closeFavorites() {
        favorites = false
        queries[3].value = ""
        focus.clearFocus()
    }
    BackHandler(favorites) { closeFavorites() }
    LaunchedEffect(tab) { focus.clearFocus() }
    LaunchedEffect(market) {
        market.notices.collect { notice ->
            snackbar.currentSnackbarData?.dismiss()
            launch { snackbar.showSnackbar(notice.message) }
        }
    }
    WtaScreen(
        title = if (favorites) Strings.marketSaved else Strings.communityExtStoreTitle,
        onBack = { if (favorites) closeFavorites() else onNavigateBack() },
        snackbarHostState = snackbar,
        actions = {
            if (!favorites) {
                WtaIconButton({ favorites = true }, Icons.Outlined.Bookmarks, Strings.marketSaved)
                when {
                    tab == 0 -> {
                        val refreshing = state is MarketState.Loading || (state as? MarketState.Loaded)?.refreshing == true
                        WtaIconButton({ market.refresh() }, Icons.Outlined.Refresh, Strings.refresh, enabled = !refreshing)
                    }
                    tab == 1 && chrome.retry != null ->
                        WtaIconButton(chrome.retry, Icons.Outlined.Refresh, Strings.refresh, enabled = !chrome.loading)
                    tab == 2 && scripts.retry != null -> WtaIconButton(scripts.retry, Icons.Outlined.Refresh, Strings.refresh, enabled = !scripts.loading)
                }
            }
        }
    ) {
        Column(Modifier.fillMaxSize()) {
            WtaCard(
                Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.ScreenHorizontal, vertical = WtaSpacing.Small),
                contentPadding = PaddingValues(WtaSpacing.Medium)
            ) {
                if (!favorites) {
                    WtaTabRow(listOf(WtaTab(Strings.marketDiscover), WtaTab(Strings.browserExtTab), WtaTab(Strings.greasyForkTab)), pager)
                    Spacer(Modifier.height(WtaSpacing.Small))
                }
                WtaTextField(
                    value = search.value, onValueChange = { search.value = it }, modifier = Modifier.fillMaxWidth(),
                    placeholder = when (tab) {
                        1 -> Strings.marketChromeHint
                        2 -> Strings.gfSearchHint
                        else -> Strings.marketSearch
                    },
                    leadingIcon = Icons.Outlined.Search, singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                    trailingIcon = if (search.value.isEmpty()) null else {
                        { WtaIconButton({ search.value = "" }, Icons.Outlined.Clear, Strings.clear) }
                    }
                )
            }
            val rows = MarketRows(index, keys, installs, openItem)
            if (favorites) {
                MarketList(favoritesList) {
                    if (saved.isEmpty()) item {
                        WtaFullEmptyState(Strings.marketNoSaved, message = Strings.marketSavedHint.takeIf { descriptions },
                            icon = Icons.Outlined.Bookmarks, fillMaxSize = false)
                    } else if (bookmarks.isEmpty()) noResults(Strings.pluginLibraryEmpty) { search.value = "" }
                    else rows.render(this, bookmarks)
                }
            } else HorizontalPager(
                state = pager, modifier = Modifier.fillMaxWidth().weight(1f),
                flingBehavior = PagerDefaults.flingBehavior(pager, snapAnimationSpec = pageMotion)
            ) { page ->
                when (page) {
                    0 -> MarketList(discoverList) {
                        val loaded = state as? MarketState.Loaded
                        if (state is MarketState.Loading || loaded?.refreshing == true) item("refresh") {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                        if (discoverQuery.isBlank()) {
                            item("categories") { DiscoveryCategories(::changeCategory) }
                            if (community.isNotEmpty()) {
                                item("communityTitle") { MarketHeading(Strings.marketCommunity) }
                                rows.render(this, community)
                            }
                            item("featuredTitle") {
                                MarketHeading(Strings.cwsFeaturedTitle, Strings.agentHomeRecentSeeAll) { changeCategory(Category.FEATURED) }
                            }
                            rows.render(this, featured)
                        } else {
                            rows.render(this, discover)
                            if (discover.isEmpty() && loaded?.refreshing != true && state !is MarketState.Loading) {
                                noResults(Strings.pluginLibraryEmpty) { queries[0].value = "" }
                            }
                            item("searchElsewhere") {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                                    listOf(Strings.browserExtTab, Strings.greasyForkTab).forEachIndexed { i, label ->
                                        WtaButton({
                                            queries[i + 1].value = discoverQuery
                                            scope.launch { pager.animateScrollToPage(i + 1, animationSpec = pageMotion) }
                                        }, label, Modifier.weight(1f), WtaButtonVariant.Tonal, leadingIcon = Icons.Outlined.Search)
                                    }
                                }
                            }
                        }
                        if (state is MarketState.Error || loaded?.stale == true) item("failure") {
                            MarketRetry(if (loaded?.stale == true) Strings.marketStale else Strings.marketOffline) { market.refresh() }
                        }
                        if (discoverQuery.isBlank()) item("contribute") {
                            WtaCard({ context.openUrl(repo.contributingUrl) }, Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                                WtaSettingRow(Strings.moduleMarketContribute, icon = Icons.Outlined.Code,
                                    subtitle = Strings.marketNoCommunity.takeIf { descriptions && loaded != null && community.isEmpty() && !loaded.stale }) {
                                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, null)
                                }
                            }
                        }
                    }
                    1 -> MarketList(chromeList) {
                        if (chromeQuery.isBlank()) {
                            item("categories") {
                                LazyRow(state = categoryList, horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                                    items(BrowserExtensionStore.browseCategories(), key = { it.name }) { option ->
                                        WtaChip(category == option, { changeCategory(option) }, option.label(), showSelectedCheck = false)
                                    }
                                }
                            }
                            item("title") {
                                MarketHeading(if (category == Category.FEATURED) Strings.cwsFeaturedTitle else category.label(),
                                    Strings.menuHostsAdBlock, onOpenHostsAdBlock)
                            }
                            rows.render(this, browsing)
                        } else {
                            remoteStatus(chrome, Strings.cwsSearching, Strings.cwsNoResults) { queries[1].value = "" }
                            rows.render(this, chrome.items)
                        }
                    }
                    2 -> MarketList(scriptList) {
                        item("filters") {
                            GreasyForkFilters(scriptQuery.isEmpty(), scriptCategory, sort,
                                { scriptCategory = it; scriptList.requestScrollToItem(0) },
                                { sort = it; scriptList.requestScrollToItem(0) })
                        }
                        remoteStatus(scripts, Strings.gfSearching, Strings.gfNoResults) { queries[2].value = "" }
                        rows.render(this, scripts.items)
                    }
                }
            }
        }
    }
    detail?.let { selected ->
        val item = index.resolve(latest[selected.key] ?: selected)
        val source = item.script?.pageUrl ?: repo.githubUrl(item.entry)
        MarketDetails(
            item, item.key in keys, installs[item.key], loading,
            dismiss = { detail = null },
            toggleSaved = { market.toggleBookmark(item) },
            install = { market.install(item); detail = null },
            openSource = { context.openUrl(source) },
            copyLink = { context.copyToClipboard(item.entry.name, source) },
            iconUrl = repo.resolveIconUrl(item.entry)
        )
    }
}

@Composable
private fun MarketList(state: LazyListState, content: LazyListScope.() -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(), state = state,
        contentPadding = PaddingValues(start = WtaSpacing.ScreenHorizontal, end = WtaSpacing.ScreenHorizontal,
            top = WtaSpacing.Small, bottom = WtaSpacing.Large),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.CardGap), content = content
    )
}

private class MarketRows(
    val index: MarketIndex, val saved: Set<String>, val progress: Map<String, InstallProgress>,
    val open: (MarketModuleView) -> Unit
) {
    fun render(scope: LazyListScope, entries: List<MarketModuleView>) {
        scope.items(entries, key = { it.key }, contentType = { "listing" }) { entry ->
            val view = index.resolve(entry)
            MarketCard(view, view.key in saved, progress[view.key], { open(view) }, Modifier.animateItem(
                MaterialTheme.motionScheme.fastEffectsSpec(), MaterialTheme.motionScheme.fastSpatialSpec(),
                MaterialTheme.motionScheme.fastEffectsSpec()
            ))
        }
    }
}

private fun LazyListScope.noResults(message: String, reset: () -> Unit) {
    item("empty") {
        WtaFullEmptyState(message, icon = Icons.Outlined.SearchOff, fillMaxSize = false,
            action = { WtaButton(reset, Strings.projectResetSearch, variant = WtaButtonVariant.Tonal) })
    }
}

private fun LazyListScope.remoteStatus(results: MarketResults, progress: String, empty: String, reset: () -> Unit) {
    when {
        results.loading && results.items.isEmpty() -> item("busy") { WtaLoadingState(message = progress, fillMaxSize = false) }
        results.loading -> item("refresh") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        results.error != null -> item("error") { MarketRetry(results.error, if (results.retry == null) Strings.clear else Strings.retry, results.retry ?: reset) }
        results.items.isEmpty() -> noResults(empty, reset)
    }
}

@Composable
private fun MarketHeading(title: String, action: String? = null, onClick: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = WtaSpacing.Small), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmallEmphasized)
        if (action != null) TextButton(onClick) {
            Text(action)
            Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(WtaSize.IconSmall))
        }
    }
}

@Composable
private fun MarketRetry(message: String, label: String = Strings.retry, retry: () -> Unit) {
    WtaCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(WtaSpacing.Medium)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
            Icon(Icons.Outlined.CloudOff, null)
            Text(message, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            TextButton(retry) { Text(label) }
        }
    }
}
