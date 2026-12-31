package com.webtoapp.ui.screens

import androidx.compose.material.icons.filled.Edit
import androidx.compose.ui.graphics.lerp
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.market.BrowserExtensionStore
import com.webtoapp.core.market.ModuleMarketRepository
import com.webtoapp.core.market.chromeListing
import com.webtoapp.core.plugin.PluginStore
import com.webtoapp.data.dao.WebAppSummary
import com.webtoapp.ui.components.LanguageSelectionDialog
import com.webtoapp.ui.design.*
import com.webtoapp.ui.navigation.Routes
import com.webtoapp.ui.viewmodel.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun SearchDestination(title: String?, content: @Composable () -> Unit) {
    val reveal = remember(title) { title?.let { WtaSettingReveal(listOf(it)) } }
    LaunchedEffect(reveal) { reveal?.followAnchors() }
    CompositionLocalProvider(LocalWtaSettingReveal provides reveal, content = content)
}

@Composable
internal fun rememberSearchPinyin(): SearchPinyin? {
    val assets = LocalContext.current.assets
    return produceState<SearchPinyin?>(null, assets) {
        value = withContext(Dispatchers.IO) { SearchPinyin(assets.open("search_pinyin.txt").bufferedReader()) }
    }.value
}

private fun Context.history() = getSharedPreferences("home_search", Context.MODE_PRIVATE)

private fun Context.queries() = history().getString("recent", "").orEmpty().lines().filter(String::isNotEmpty)

private fun Context.writeQueries(queries: List<String>) {
    history().edit().putString("recent", queries.joinToString("\n")).apply()
}

internal fun saveSearchQuery(context: Context, query: String) {
    val previous = context.queries()
    val updated = recentQueries(previous, query)
    if (previous != updated) context.writeQueries(updated)
}

@Composable
private fun rememberGlobalIndex(advanced: Boolean, names: List<String>, pinyin: SearchPinyin?): GlobalSearchIndex? {
    val context = LocalContext.current.applicationContext
    val store = remember(context) { PluginStore.getInstance(context) }
    val installed by store.plugins.collectAsStateWithLifecycle()
    val builtIns by store.builtInPlugins.collectAsStateWithLifecycle()
    val repository = remember(context) { ModuleMarketRepository.getInstance(context) }
    val marketState by repository.state.collectAsStateWithLifecycle()
    val language = Strings.lang
    val index by produceState<GlobalSearchIndex?>(null, installed, builtIns, marketState, language, names, advanced, pinyin) {
        if (pinyin == null) return@produceState
        value = withContext(Dispatchers.Default) {
            val market = repository.localListings() + BrowserExtensionStore.catalog.map { chromeListing(it.storeId, it) }
            GlobalSearchIndex(searchCatalog(advanced, names, installed + builtIns, market), pinyin)
        }
    }
    return index
}

@Composable
internal fun ColumnScope.GlobalSearchContent(
    query: String,
    scope: SearchScope,
    onQuery: (String) -> Unit,
    onScope: (SearchScope) -> Unit,
    appMatches: List<WebAppSummary>,
    advanced: Boolean,
    tools: List<HomeTool>,
    pinyin: SearchPinyin?,
    viewModel: MainViewModel,
    onPreview: (WebAppSummary) -> Unit,
    onNavigate: (String, String) -> Unit,
    onCreate: (CreateRoute) -> Unit,
    onCreateMenu: () -> Unit
) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val index = rememberGlobalIndex(advanced, tools.map { it.label }, pinyin)
    val groups = remember(index, query) { index?.find(query).orEmpty().groupBy { it.scope } }
    val all = scope == SearchScope.ALL
    val start = all && query.isBlank()
    fun count(type: SearchScope): Int = when (type) {
        SearchScope.ALL -> groups.values.sumOf { it.size } + appMatches.size
        SearchScope.APPS -> appMatches.size
        else -> groups[type].orEmpty().size
    }
    val tabs = rememberLazyListState()
    val animate = progressMotionEnabled()
    LaunchedEffect(scope, animate) {
        if (tabs.layoutInfo.visibleItemsInfo.none { it.index == scope.ordinal }) {
            if (animate) tabs.animateScrollToItem(scope.ordinal) else tabs.scrollToItem(scope.ordinal)
        }
    }
    LazyRow(
        state = tabs,
        contentPadding = PaddingValues(horizontal = WtaSpacing.ScreenHorizontal, vertical = WtaSpacing.Small),
        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
    ) {
        items(SearchScope.entries) { type ->
            WtaChip(type == scope, { onScope(type) }, showSelectedCheck = false) {
                val style = MaterialTheme.typography.labelLarge
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(type.label(), style = style, maxLines = 1)
                    WtaInline(query.isNotBlank() && index != null) {
                        WtaReading("  " + count(type), style = style)
                    }
                }
            }
        }
    }
    val resultsMotion = Modifier.wtaPageChange(scope to start, scope.ordinal)
    if (scope == SearchScope.APPS) return
    if (index == null) {
        WtaLoadingState()
        return
    }

    var language by rememberSaveable { mutableStateOf(false) }
    var setting by remember { mutableStateOf<EditorSetting?>(null) }
    fun commit() {
        focus.clearFocus()
        saveSearchQuery(context, query)
    }
    fun open(target: SearchTarget) {
        commit()
        when (target) {
            is SearchTarget.Editor -> setting = target.setting
            is SearchTarget.Tool -> tools.firstOrNull { it.label == target.label }?.onClick?.invoke()
            is SearchTarget.Create -> onCreate(target.route)
            is SearchTarget.Extension -> onNavigate(if (target.installed) Routes.PLUGINS else Routes.pluginMarket(), target.id)
            is SearchTarget.Host -> when (target.page) {
                SearchPage.APPEARANCE -> onNavigate(Routes.SETTINGS, target.title)
                SearchPage.ABOUT -> onNavigate(Routes.ABOUT, target.title)
                SearchPage.LANGUAGE -> language = true
            }
        }
    }
    if (language) LanguageSelectionDialog({}, { language = false })
    setting?.let { selected ->
        SearchProjectPicker(selected, viewModel, advanced, pinyin, { setting = null }, {
            setting = null
            onNavigate(Routes.editApp(it), selected.key)
        }, {
            setting = null
            onCreateMenu()
        })
    }
    var history by remember(start) { mutableStateOf(context.queries()) }
    fun replaceHistory(next: List<String>) {
        history = next
        context.writeQueries(next)
    }
    val list = key(scope, query.trim()) { rememberLazyListState() }
    LazyColumn(
        state = list,
        modifier = Modifier.weight(1f).fillMaxWidth().imePadding().then(resultsMotion),
        contentPadding = PaddingValues(horizontal = WtaSpacing.ScreenHorizontal, vertical = WtaSpacing.Small),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
    ) {
        if (start) {
            if (history.isNotEmpty()) {
                item { SearchHeading(Strings.globalSearchRecent, Strings.clearAll) { replaceHistory(emptyList()) } }
                items(history, key = { it }) { previous ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { onQuery(previous) }, modifier = Modifier.weight(1f)) {
                            Text(previous, Modifier.fillMaxWidth(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        HomeActionIcon({ replaceHistory(history - previous) }, Icons.Outlined.Close, Strings.btnDelete, description = "${Strings.btnDelete} · $previous")
                    }
                }
            }
            item { SearchHeading(Strings.globalSearchCommon) }
            items(quickSearchEntries(groups)) { entry -> SearchResult(entry, query) { open(entry.target) } }
        } else if (count(scope) == 0) {
            item { WtaFullEmptyState(Strings.noSearchResults, icon = Icons.Outlined.SearchOff, fillMaxSize = false) }
        } else {
            val sections = if (all) listOf(SearchScope.APPS) + groups.keys else listOf(scope)
            for (type in sections) {
                val total = count(type)
                if (total == 0) continue
                val limit = if (all) minOf(4, total) else total
                if (all) item {
                    SearchHeading(type.label() + " · " + total, Strings.more.takeIf { total > limit }) { onScope(type) }
                }
                if (type == SearchScope.APPS) {
                    items(appMatches.take(limit)) { app ->
                        WtaCard(onClick = { commit(); onPreview(app) }, contentPadding = PaddingValues(WtaSpacing.Medium)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
                                ProjectIcon(app, null)
                                Column(Modifier.weight(1f)) {
                                    SearchText(app.name, query)
                                    val location = app.url.substringBefore('?').substringBefore('#')
                                    SearchText(location.ifBlank { app.appType.homeTypePresentation().second }, query, secondary = true)
                                }
                                HomeActionIcon(
                                    onClick = {
                                        commit()
                                        onNavigate(Routes.editApp(app.id), "")
                                    },
                                    icon = Icons.Filled.Edit,
                                    label = Strings.editApp,
                                    description = "${Strings.editApp} · ${app.name}",
                                    emphasis = true
                                )
                            }
                        }
                    }
                } else {
                    items(groups[type].orEmpty().take(limit)) { entry -> SearchResult(entry, query) { open(entry.target) } }
                }
            }
        }
    }
}

@Composable
private fun SearchHeading(title: String, action: String? = null, onClick: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        if (action != null) TextButton(onClick = onClick) { Text(action) }
    }
}

@Composable
private fun SearchResult(entry: SearchEntry, query: String, open: () -> Unit) {
    val icon = when (entry.scope) {
        SearchScope.EDITOR -> Icons.Outlined.Tune
        SearchScope.HOST -> Icons.Outlined.Settings
        SearchScope.TOOLS -> Icons.Outlined.Build
        SearchScope.PLUGINS -> Icons.Outlined.Extension
        SearchScope.CREATE -> Icons.Outlined.AddCircleOutline
        else -> Icons.Outlined.Search
    }
    WtaCard(onClick = open, contentPadding = PaddingValues(WtaSpacing.Medium)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
            val colors = MaterialTheme.colorScheme
            WtaIconPlate(
                modifier = Modifier.size(WtaSize.IconPlate),
                containerColor = lerp(colors.surfaceContainer, colors.primary, .105f)
            ) {
                Icon(icon, null, tint = colors.primary, modifier = Modifier.size(WtaSize.Icon))
            }
            Column(Modifier.weight(1f)) {
                SearchText(entry.title, query)
                SearchText(entry.path, query, secondary = true)
            }
        }
    }
}

@Composable
private fun SearchText(value: String, query: String, secondary: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val highlight = SpanStyle(color = colors.primary, fontWeight = FontWeight.Bold)
    val text = remember(value, query, highlight) {
        buildAnnotatedString {
            append(value)
            for (term in query.split(' ').filter { it.isNotBlank() }.distinct()) {
                var offset = value.indexOf(term, ignoreCase = true)
                while (offset >= 0) {
                    val end = offset + term.length
                    addStyle(highlight, offset, end)
                    offset = value.indexOf(term, startIndex = end, ignoreCase = true)
                }
            }
        }
    }
    Text(text, style = if (secondary) MaterialTheme.typography.bodySmall else MaterialTheme.typography.titleSmall,
        color = if (secondary) colors.onSurfaceVariant else colors.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun SearchProjectPicker(
    setting: EditorSetting,
    viewModel: MainViewModel,
    advanced: Boolean,
    pinyin: SearchPinyin?,
    dismiss: () -> Unit,
    open: (Long) -> Unit,
    create: () -> Unit
) {
    val projects by produceState<List<SearchProject>?>(null, setting, advanced) {
        value = withContext(Dispatchers.Default) { compatibleProjects(viewModel.searchProjects(), setting, advanced) }
    }
    val candidates = projects
    if (candidates?.size == 1) {
        LaunchedEffect(candidates) { open(candidates.single().id) }
        return
    }
    var filter by rememberSaveable { mutableStateOf("") }
    HostModalSheet(dismiss) { close ->
        Column(Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.ScreenHorizontal).imePadding(),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
            Text(setting.title, style = MaterialTheme.typography.titleLarge)
            when {
                candidates == null -> WtaLoadingState()
                candidates.isEmpty() -> {
                    Text(Strings.globalSearchNoApps)
                    WtaButton(onClick = { close(create) }, text = Strings.createApp)
                }
                else -> {
                    Text(Strings.globalSearchChoose, style = MaterialTheme.typography.titleSmall)
                    WtaTextField(value = filter, onValueChange = { filter = it }, placeholder = Strings.searchApps,
                        singleLine = true, modifier = Modifier.fillMaxWidth(), leadingIcon = Icons.Outlined.Search)
                    val visible = remember(candidates, filter, pinyin) {
                        val input = SearchTerms(filter)
                        candidates.filter {
                            filter.isBlank() || SearchDocument(it.name, it.type.homeTypePresentation().second,
                                listOf(pinyin?.spell(it.name).orEmpty())).rank(input) != null
                        }
                    }
                    LazyColumn(Modifier.weight(1f, fill = false)) {
                        if (visible.isEmpty()) item { Text(Strings.noSearchResults) }
                        items(visible, key = { it.id }) { project ->
                            WtaSettingRow(
                                title = project.name,
                                subtitle = project.type.homeTypePresentation().second,
                                icon = project.type.homeTypePresentation().first,
                                onClick = { close { open(project.id) } }
                            ) {
                                project.enabled?.let { Text(if (it) Strings.hostsSourceEnabled else Strings.hostsSourceDisabled) }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(WtaSpacing.Medium))
        }
    }
}
