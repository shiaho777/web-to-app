package com.webtoapp.ui.screens

import android.app.Application
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.webtoapp.core.adblock.AdBlocker
import com.webtoapp.core.adblock.AdBlockFilterCache
import com.webtoapp.core.adblock.DownloadProgress
import com.webtoapp.core.adblock.HostsSource
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.ifDescriptionsShown
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URI
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import java.util.Locale

internal data class InstalledList(val source: HostsSource, val enabled: Boolean, val count: Int, val updated: Long?) {
    val remote get() = !source.url.startsWith("file:")
}

internal data class HostsOperation(
    val name: String,
    val progress: DownloadProgress? = null,
    val index: Int = 1,
    val total: Int = 1
)

internal class HostsLibraryModel(private val app: Application) : AndroidViewModel(app) {
    private val blocker = org.koin.java.KoinJavaComponent.get<AdBlocker>(AdBlocker::class.java)
    var lists by mutableStateOf(emptyList<InstalledList>())
        private set
    var loaded by mutableStateOf(false)
        private set
    var operation by mutableStateOf<HostsOperation?>(null)
        private set
    var notice by mutableStateOf<String?>(null)
    var failure by mutableStateOf<String?>(null)
    var importRevision by mutableIntStateOf(0)
        private set
    private var running: Job? = null

    init { load() }

    private fun snapshot() {
        val installed = blocker.getAllDownloadedSourceKeys()
        lists = (blocker.getCustomHostsSources() + AdBlocker.getPopularHostsSources())
            .filter { it.url in installed }
            .map { source ->
                InstalledList(source, blocker.isHostsSourceEnabled(source.url),
                    blocker.getSourceRuleCount(source.url), blocker.getSourceLastRefresh(source.url))
            }
    }

    private fun run(name: String, action: suspend () -> Unit) {
        if (operation != null) return
        operation = HostsOperation(name)
        notice = null
        failure = null
        running = viewModelScope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                notice = Strings.downloadCanceled
                throw cancelled
            } catch (error: Exception) {
                failure = listOfNotNull(name, error.localizedMessage).joinToString("\n")
            } finally {
                operation = null
                if (loaded) snapshot()
            }
        }
    }

    fun load() = run(Strings.loading) {
        blocker.loadHostsRules(app).getOrThrow()
        loaded = true
    }

    fun toggle(item: InstalledList, enabled: Boolean) = run(item.source.name) {
        blocker.setHostsSourceEnabled(app, item.source.url, enabled).getOrThrow()
        blocker.saveHostsRules(app).getOrThrow()
    }

    fun delete(item: InstalledList) = run(item.source.name) {
        blocker.removeHostsSource(app, item.source.url).getOrThrow()
        blocker.saveHostsRules(app).getOrThrow()
        notice = Strings.hostsSourceDeleted
    }

    fun clear() = run(Strings.clearHostsRules) {
        blocker.clearHostsFileRules(app).getOrThrow()
        notice = Strings.hostsCleared
    }

    fun importFile(uri: Uri) = run(Strings.importFromFile) {
        val key = "file:$uri"
        val count = blocker.importHostsFromFile(app, uri).getOrThrow()
        finishImport(key, count)
    }

    private suspend fun finishImport(key: String, count: Int) {
        val previous = lists.find { it.source.url == key }
        if (previous?.enabled == false) blocker.setHostsSourceEnabled(app, key, false).getOrThrow()
        blocker.saveHostsRules(app, rebuildSources = previous?.enabled == true).getOrThrow()
        if (previous == null) importRevision++
        notice = if (count == 0) Strings.hostsNoRules else Strings.importHostsSuccess.format(count)
    }

    private fun progress(value: DownloadProgress) {
        val current = operation ?: return
        operation = current.copy(progress = value.takeUnless { it.elapsedMillis == 0L && it.downloadedBytes == it.totalBytes })
    }

    fun importUrl(url: String, name: String?) = run(name ?: URI(url).host) {
        operation = HostsOperation(name ?: URI(url).host, DownloadProgress(0, 0, 0))
        val count = blocker.importHostsFromUrl(url, app, name, forceNetwork = true, onProgress = ::progress).getOrThrow()
        finishImport(url, count)
    }

    fun download(sources: List<HostsSource>) {
        if (sources.isEmpty()) return
        run(sources.first().name) {
            val failures = mutableListOf<String>()
            var updated = 0
            try {
                for ((index, source) in sources.withIndex()) {
                    operation = HostsOperation(source.name, DownloadProgress(0, 0, 0), index + 1, sources.size)
                    val alias = source.name.takeIf { source.url !in presetUrls && it != URI(source.url).host }
                    val download = blocker.importHostsFromUrl(source.url, app, alias, forceNetwork = true, onProgress = ::progress)
                    val error = download.exceptionOrNull()
                    if (error is CancellationException) throw error
                    if (error != null) {
                        failures += listOfNotNull(source.name, error.localizedMessage).joinToString(" · ")
                    } else {
                        if (sources.size == 1) finishImport(source.url, download.getOrThrow())
                        else updated++
                    }
                }
            } finally {
                if (updated > 0) withContext(NonCancellable) {
                    operation = operation?.copy(progress = null)
                    blocker.saveHostsRules(app, rebuildSources = true).getOrThrow()
                }
            }
            if (sources.size > 1) notice = Strings.fileLibraryResult.format(sources.size - failures.size, sources.size)
            if (failures.isNotEmpty()) failure = failures.joinToString("\n")
        }
    }

    fun cancel() {
        if (operation?.progress != null) running?.cancel()
    }
}

private val presetUrls = AdBlocker.getPopularHostsSources().mapTo(mutableSetOf()) { it.url }

internal fun validHostsAddress(text: String): Boolean = runCatching {
    val uri = URI(text.trim())
    uri.scheme?.lowercase() in setOf("https", "http") && !uri.host.isNullOrBlank() &&
        uri.rawUserInfo == null && (uri.port == -1 || uri.port in 1..65535)
}.getOrDefault(false)

private enum class HostsFilter { ALL, DOWNLOADED, AVAILABLE }

private val regionalLanguages = mapOf(
    "EasyList Germany" to "de", "Liste FR (France)" to "fr", "EasyList Dutch" to "nl",
    "EasyList Italy" to "it", "EasyList Spanish" to "es", "EasyList Portuguese" to "pt",
    "AdGuard Japanese" to "ja", "EasyList China" to "zh"
)

private fun HostsSource.summary(): String {
    if (url.startsWith("file:")) return Strings.hostsLocal
    if (url !in presetUrls) return Uri.parse(url).host ?: name
    regionalLanguages[name]?.let { code ->
        return Strings.hostsRegional + " · " + Locale.forLanguageTag(code).getDisplayLanguage(Strings.lang.locale)
    }
    return when (name) {
        "EasyList", "uBlock Filters", "AdGuard Base" -> Strings.hostsAdsGlobal
        "EasyPrivacy", "uBlock Privacy", "AdGuard Tracking Protection" -> Strings.hostsAntiTracking
        "AdGuard Annoyances" -> Strings.hostsAnnoyances
        "Peter Lowe's List" -> Strings.hostsDomainFilters
        else -> description
    }
}

@Composable
fun HostsAdBlockScreen(onBack: () -> Unit) {
    val model: HostsLibraryModel = viewModel()
    val snackbar = remember { SnackbarHostState() }
    val lists = model.lists
    val installed = remember(lists) { lists.associateBy { it.source.url } }
    val active = remember(lists) { lists.filter { it.enabled } }
    val refreshable = remember(active) { active.filter { it.remote }.map { it.source } }
    val presets = remember(Strings.lang) { AdBlocker.getPopularHostsSources() }
    val busy = model.operation != null
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf(HostsFilter.ALL) }
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    var preview by rememberSaveable { mutableStateOf<String?>(null) }
    var showUrl by rememberSaveable { mutableStateOf(false) }
    var check by rememberSaveable { mutableStateOf(false) }
    var clear by rememberSaveable { mutableStateOf(false) }
    var remove by rememberSaveable { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    val scroll = rememberLazyListState()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) model.importFile(uri)
    }
    val filtered = remember(lists, presets, query, filter) {
        val term = query.trim()
        buildList {
            if (filter != HostsFilter.AVAILABLE) addAll(lists.map { it.source })
            if (filter != HostsFilter.DOWNLOADED) addAll(presets.filter { it.url !in installed })
        }.filter {
            term.isEmpty() || it.name.contains(term, true) || it.summary().contains(term, true) ||
                it.description.contains(term, true) || it.url.contains(term, true)
        }
    }
    fun closeSearch() {
        query = ""
        searching = false
    }
    fun back() {
        if (searching) closeSearch() else onBack()
    }
    BackHandler(enabled = searching, onBack = ::closeSearch)
    LaunchedEffect(model.notice) {
        model.notice?.let {
            snackbar.showSnackbar(it)
            if (model.notice == it) model.notice = null
        }
    }
    var seenImport by rememberSaveable { mutableIntStateOf(model.importRevision) }
    LaunchedEffect(model.importRevision) {
        if (seenImport != model.importRevision) {
            seenImport = model.importRevision
            closeSearch()
            expanded = null
            if (filter == HostsFilter.AVAILABLE) filter = HostsFilter.ALL
            scroll.animateScrollToItem(0)
        }
    }
    WtaScreen(title = Strings.hostsAdBlock, onBack = ::back, snackbarHostState = snackbar, actions = {
        WtaIconButton({ if (searching) closeSearch() else searching = true },
            if (searching) Icons.Outlined.Close else Icons.Outlined.Search,
            if (searching) Strings.close else Strings.search)
        Box {
            WtaIconButton({ menu = true }, Icons.Outlined.MoreVert, Strings.moreOptions, enabled = !busy && model.loaded)
            WtaDropdownMenu(menu, { menu = false }) {
                WtaDropdownMenuItem(Strings.hostsRefreshEnabled, {
                    menu = false
                    model.download(refreshable)
                }, leadingIcon = Icons.Outlined.Refresh, enabled = refreshable.isNotEmpty())
                WtaDropdownMenuItem(Strings.clearHostsRules, {
                    menu = false
                    clear = true
                }, leadingIcon = Icons.Outlined.DeleteSweep, destructive = true, enabled = lists.isNotEmpty())
            }
        }
    }) {
        when {
            !model.loaded && busy -> WtaLoadingState()
            !model.loaded -> WtaFullEmptyState(Strings.loadFailed, icon = Icons.Outlined.ErrorOutline,
                action = { WtaButton(model::load, Strings.retry) })
            else -> Column(Modifier.fillMaxSize()) {
                model.operation?.let { OperationPanel(it, model::cancel) }
                if (searching) SearchHosts(query) { query = it }
                LazyColumn(
                    Modifier.fillMaxSize().imePadding(), state = scroll,
                    contentPadding = PaddingValues(horizontal = WtaSpacing.ScreenHorizontal, vertical = WtaSpacing.Medium),
                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                ) {
                    if (!searching) item("summary") {
                        HostsOverview(lists, active, !busy, {
                            try {
                                picker.launch("*/*")
                            } catch (error: android.content.ActivityNotFoundException) {
                                model.failure = Strings.importHostsFailed
                            }
                        }, { showUrl = true }, { check = true })
                    }
                    item("filters") {
                        WtaSettingCard {
                            Row(Modifier.fillMaxWidth().padding(start = WtaSpacing.RowHorizontal, end = WtaSpacing.Tiny),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text(Strings.adBlockSubscriptions, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                Text(filtered.size.toString(), style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                WtaIconButton({ model.download(refreshable) }, Icons.Outlined.Refresh,
                                    Strings.hostsRefreshEnabled, enabled = !busy && refreshable.isNotEmpty())
                            }
                            WtaSegmentedRow(
                                options = listOf(Strings.all, Strings.hostsFilterDownloaded, Strings.hostsFilterNotDownloaded),
                                selectedIndex = filter.ordinal,
                                onSelect = { filter = HostsFilter.entries[it]; expanded = null },
                                modifier = Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.Small).padding(bottom = WtaSpacing.Small)
                            )
                        }
                    }
                    if (filtered.isEmpty()) item("empty") {
                        WtaEmptyState(
                            title = if (query.isBlank() && filter == HostsFilter.DOWNLOADED) Strings.adBlockNoSubscriptionSelected else Strings.hostsNoMatch,
                            message = Strings.hostsNoMatchHint.ifDescriptionsShown(),
                            icon = Icons.Outlined.Search,
                            actionLabel = Strings.btnReset,
                            onAction = { closeSearch(); filter = HostsFilter.ALL }
                        )
                    }
                    items(filtered, key = { it.url }) { source ->
                        val item = installed[source.url]
                        HostsListRow(
                            source, item, !busy, expanded == source.url,
                            modifier = Modifier.animateItem(
                                placementSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                                fadeInSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                                fadeOutSpec = MaterialTheme.motionScheme.fastEffectsSpec()
                            ),
                            onExpand = { expanded = if (expanded == source.url) null else source.url },
                            onDownload = { model.download(listOf(source)) },
                            onToggle = { if (item != null) model.toggle(item, it) },
                            onPreview = { preview = source.url },
                            onRemove = { remove = source.url }
                        )
                    }
                }
            }
        }
    }
    if (showUrl) HostsUrlDialog(installed.keys, { showUrl = false }) { url, alias ->
        showUrl = false
        model.importUrl(url, alias)
    }
    installed[preview]?.let { HostsPreviewDialog(it.source) { preview = null } }
    if (check) HostsCheckDialog { check = false }
    val target = installed[remove]
    if (clear || target != null) {
        fun dismiss() { clear = false; remove = null }
        WtaAlertDialog(
            onDismissRequest = ::dismiss,
            icon = if (clear) Icons.Outlined.DeleteSweep else Icons.Outlined.DeleteOutline,
            iconTint = MaterialTheme.colorScheme.error,
            title = if (clear) Strings.clearHostsRules else Strings.deleteHostsSource,
            text = if (clear) Strings.clearHostsConfirm else Strings.deleteHostsSourceConfirm.format(target?.source?.name),
            dismissButton = { TextButton(::dismiss) { Text(Strings.cancel) } },
            confirmButton = {
                TextButton({
                    if (target == null) model.clear() else model.delete(target)
                    dismiss()
                }, enabled = !busy) { Text(if (clear) Strings.clear else Strings.delete, color = MaterialTheme.colorScheme.error) }
            }
        )
    }
    model.failure?.let { error ->
        WtaAlertDialog(onDismissRequest = { model.failure = null }, title = Strings.hostsAdBlock,
            icon = Icons.Outlined.ErrorOutline, content = {
                SelectionContainer { Text(error, Modifier.verticalScroll(rememberScrollState())) }
            }, confirmButton = { TextButton({ model.failure = null }) { Text(Strings.close) } })
    }
}

@Composable
private fun HostsOverview(
    lists: List<InstalledList>, active: List<InstalledList>, enabled: Boolean, onFile: () -> Unit, onUrl: () -> Unit, onCheck: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val formatter = remember(Strings.lang) { NumberFormat.getIntegerInstance(Strings.lang.locale) }
    WtaCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val tint = if (active.isNotEmpty()) WtaColors.semantic.success else colors.primary
            Icon(Icons.Outlined.Shield, null, Modifier.size(WtaSize.Icon), tint = tint)
            Spacer(Modifier.width(WtaSpacing.Small))
            Text(if (lists.isEmpty()) Strings.adBlockNoSubscriptionSelected else Strings.hostsSourcesEnabledSummary.format(active.size, lists.size),
                Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = tint)
            TextButton(onCheck, enabled = enabled && lists.isNotEmpty()) {
                Icon(Icons.Outlined.Policy, null, Modifier.size(WtaSize.IconSmall))
                Spacer(Modifier.width(WtaSpacing.Tiny))
                Text(Strings.hostsCheck)
            }
        }
        if (lists.isNotEmpty()) {
            Spacer(Modifier.height(WtaSpacing.Small))
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                listOf(Strings.hostsEnabledRules to active, Strings.hostsImportedRules to lists).forEachIndexed { i, (label, sources) ->
                    if (i == 1) {
                        VerticalDivider(Modifier.padding(vertical = WtaSpacing.Tiny), color = colors.outlineVariant)
                        Spacer(Modifier.width(WtaSpacing.Large))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(formatter.format(sources.sumOf { it.count.toLong() }), style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold)
                        Text(label, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                }
            }
        }
        if (LocalShowDescriptions.current) {
            Spacer(Modifier.height(WtaSpacing.Medium))
            Text(if (lists.isEmpty()) Strings.hostsStartHint else Strings.hostsScope, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        Spacer(Modifier.height(WtaSpacing.Large))
        Row(horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
            WtaButton(onFile, Strings.importFromFile, modifier = Modifier.weight(1f), enabled = enabled,
                leadingIcon = Icons.Outlined.FileOpen, contentPadding = PaddingValues(WtaSpacing.Small))
            WtaButton(onUrl, Strings.importFromUrl, modifier = Modifier.weight(1f), variant = WtaButtonVariant.Tonal,
                enabled = enabled, leadingIcon = Icons.Outlined.Link, contentPadding = PaddingValues(WtaSpacing.Small))
        }
    }
}

@Composable
private fun SearchHosts(value: String, onChange: (String) -> Unit) {
    val requester = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    LaunchedEffect(Unit) { requester.requestFocus() }
    WtaTextField(value, onChange, Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.ScreenHorizontal).focusRequester(requester),
        placeholder = Strings.hostsSearchHint, leadingIcon = Icons.Outlined.Search, singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        trailingIcon = {
            if (value.isNotBlank()) WtaIconButton({ onChange("") }, Icons.Outlined.Clear, Strings.clearText)
        })
}

@Composable
private fun HostsListRow(
    source: HostsSource, item: InstalledList?, enabled: Boolean, expanded: Boolean,
    modifier: Modifier, onExpand: () -> Unit, onDownload: () -> Unit,
    onToggle: (Boolean) -> Unit, onPreview: () -> Unit, onRemove: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val palette = WtaColors.semantic
    val (icon, tint) = when {
        item?.remote == false -> Icons.Outlined.Description to palette.warning
        source.url !in presetUrls -> Icons.Outlined.Link to palette.info
        source.name in regionalLanguages -> Icons.Outlined.Language to palette.info
        source.name.contains("Privacy") || source.name.contains("Tracking") -> Icons.Outlined.PrivacyTip to palette.info
        source.name.startsWith("uBlock") -> Icons.Outlined.Security to colors.tertiary
        source.name.contains("AdGuard") -> Icons.Outlined.VerifiedUser to palette.success
        source.name == "EasyList" -> Icons.Outlined.Shield to palette.success
        else -> Icons.Outlined.Dns to palette.warning
    }
    WtaCard(modifier = modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
        Row(Modifier.fillMaxWidth()
            .clickable(interactionSource = null, indication = wtaControlIndication(), onClickLabel = Strings.details,
                onClick = rememberHapticClick(onExpand))
            .padding(start = WtaSpacing.RowHorizontal, end = WtaSpacing.Small, top = WtaSpacing.Medium, bottom = WtaSpacing.Medium),
            verticalAlignment = Alignment.CenterVertically) {
            WtaIconPlate(Modifier.size(WtaSize.IconPlate), containerColor = tint.copy(alpha = .13f)) {
                Icon(icon, null, Modifier.size(WtaSize.Icon), tint = tint)
            }
            Spacer(Modifier.width(WtaSpacing.IconTextGap))
            Column(Modifier.weight(1f).padding(end = WtaSpacing.Small)) {
                Text(source.name, style = MaterialTheme.typography.titleSmall, maxLines = if (expanded) 6 else 2,
                    overflow = TextOverflow.Ellipsis)
                if (item != null) {
                    val status = if (item.enabled) Strings.hostsSourceEnabled else Strings.hostsSourceDisabled
                    Text(status + " · " + Strings.hostsSourceRuleCount.format(item.count),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (item.enabled) palette.success else colors.onSurfaceVariant)
                }
                if (LocalShowDescriptions.current && (item == null || expanded)) {
                    Text(source.summary(), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
            if (item != null) {
                WtaSwitch(checked = item.enabled, onCheckedChange = onToggle, enabled = enabled)
            } else {
                WtaIconButton(onDownload, Icons.Outlined.Download, Strings.downloadAndImport + " · " + source.name,
                    enabled = enabled, tonal = true)
            }
        }
        AnimatedVisibility(visible = expanded, enter = WtaExpandIn, exit = WtaShrinkOut) {
            Column(Modifier.fillMaxWidth()) {
                WtaSectionDivider()
                Column(Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.Medium),
                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                    if (item?.remote != false) {
                        SelectionContainer {
                            Text(source.url, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                    }
                    item?.updated?.let { time ->
                        val date = remember(time, Strings.lang) {
                            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Strings.lang.locale).format(Date(time))
                        }
                        Text(Strings.hostsUpdated + " · " + date, style = MaterialTheme.typography.bodySmall)
                    }
                    if (item?.count == 0) Text(Strings.hostsNoRules, color = colors.error, style = MaterialTheme.typography.bodySmall)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        if (item != null) {
                            WtaIconButton(onRemove, Icons.Outlined.DeleteOutline, Strings.delete, enabled = enabled,
                                colors = IconButtonDefaults.iconButtonColors(contentColor = colors.error))
                            TextButton(onPreview, enabled = enabled, modifier = Modifier.weight(1f, fill = false)) {
                                Text(Strings.hostsPreview)
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        if (item?.remote != false) {
                            WtaButton(onDownload, if (item == null) Strings.downloadAndImport else Strings.refresh,
                                enabled = enabled, size = WtaButtonSize.Small, variant = WtaButtonVariant.Tonal,
                                leadingIcon = if (item == null) Icons.Outlined.Download else Icons.Outlined.Refresh)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OperationPanel(operation: HostsOperation, cancel: () -> Unit) {
    val progress = operation.progress
    Column(Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.ScreenHorizontal)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = WtaSpacing.Small)) {
                val prefix = if (operation.total > 1) "${operation.index} / ${operation.total} · " else ""
                Text(prefix + operation.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(progress?.let(::formatDownloadStats) ?: Strings.hostsSaving, style = MaterialTheme.typography.bodySmall)
            }
            if (progress != null) TextButton(cancel) { Text(Strings.cancel) }
        }
        if (progress == null || progress.isIndeterminate) LinearProgressIndicator(Modifier.fillMaxWidth())
        else LinearProgressIndicator({ progress.fraction }, Modifier.fillMaxWidth())
    }
}

@Composable
private fun HostsUrlDialog(installed: Set<String>, dismiss: () -> Unit, submit: (String, String?) -> Unit) {
    var address by rememberSaveable { mutableStateOf("") }
    var alias by rememberSaveable { mutableStateOf("") }
    val url = address.trim()
    val error = when {
        url.isBlank() -> null
        !validHostsAddress(url) -> Strings.hostsInvalidUrl
        url in installed -> Strings.hostsSourceExists
        else -> null
    }
    WtaAlertDialog(onDismissRequest = dismiss, title = Strings.importFromUrl, icon = Icons.Outlined.Link,
        content = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
                WtaTextField(address, { address = it }, Modifier.fillMaxWidth(), label = Strings.hostsSourceUrl,
                    isError = error != null, supportingText = error, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next))
                WtaTextField(alias, { alias = it.filterNot(Char::isISOControl).take(80) }, Modifier.fillMaxWidth(),
                    label = Strings.aliasOptional, enabled = url !in presetUrls, singleLine = true)
            }
        },
        confirmButton = {
            TextButton({ submit(url, alias.trim().takeIf { it.isNotEmpty() && url !in presetUrls }) },
                enabled = url.isNotEmpty() && error == null) { Text(Strings.downloadAndImport) }
        }, dismissButton = { TextButton(dismiss) { Text(Strings.cancel) } })
}

@Composable
private fun HostsCheckDialog(dismiss: () -> Unit) {
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext
    var url by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableIntStateOf(0) }
    var result by remember(url, kind) { mutableStateOf<Boolean?>(null) }
    var failure by remember(url, kind) { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val invalid = url.isNotBlank() && !validHostsAddress(url)
    WtaAlertDialog(onDismissRequest = dismiss, title = Strings.hostsCheck, icon = Icons.Outlined.Policy,
        content = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
                if (LocalShowDescriptions.current) Text(Strings.hostsCheckScope, style = MaterialTheme.typography.bodySmall)
                WtaTextField(url, { url = it }, Modifier.fillMaxWidth(), label = Strings.hostsUrl,
                    isError = invalid, supportingText = Strings.hostsInvalidUrl.takeIf { invalid },
                    enabled = !running, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                WtaSegmentedRow(listOf(Strings.hostsScript, Strings.image, Strings.appTypeWeb), kind, { kind = it },
                    Modifier.fillMaxWidth(), enabled = !running)
                if (running) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (failure) Text(Strings.loadFailed, color = MaterialTheme.colorScheme.error)
                result?.let { blocked ->
                    Text(if (blocked) Strings.hostsCheckBlocked else Strings.hostsCheckAllowed,
                        style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        },
        confirmButton = {
            TextButton({
                running = true
                result = null
                failure = false
                scope.launch {
                    try {
                        result = withContext(Dispatchers.IO) {
                            val probe = AdBlocker()
                            probe.loadHostsRules(app).getOrThrow()
                            probe.setEnabled(true)
                            probe.shouldBlock(url.trim(), resourceType = listOf("script", "image", "document")[kind], isThirdParty = true)
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        failure = true
                    } finally {
                        running = false
                    }
                }
            }, enabled = !running && url.isNotBlank() && !invalid) { Text(Strings.test) }
        }, dismissButton = { TextButton(dismiss) { Text(Strings.close) } })
}

private fun formatDownloadStats(p: DownloadProgress): String {
    val downloaded = formatBytes(p.downloadedBytes)
    return if (p.isIndeterminate) {
        downloaded
    } else {
        val total = formatBytes(p.totalBytes)
        val percent = (p.fraction * 100).toInt()
        val eta = p.etaSeconds
        val etaStr = if (eta < 0) "" else " · ${formatEta(eta)}"
        "$downloaded / $total ($percent%)$etaStr"
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "${bytes} B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.getDefault(), "%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.getDefault(), "%.1f MB", mb)
}

private fun formatEta(seconds: Long): String {
    return when {
        seconds < 60 -> "${seconds}s"
        seconds < 3600 -> "${seconds / 60}m ${seconds % 60}s"
        else -> "${seconds / 3600}h ${(seconds % 3600) / 60}m"
    }
}

@Composable
private fun HostsPreviewDialog(source: HostsSource, dismiss: () -> Unit) {
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext
    var query by rememberSaveable(source.url) { mutableStateOf("") }
    var content by remember(source.url) { mutableStateOf<String?>(null) }
    var missing by remember(source.url) { mutableStateOf(false) }
    LaunchedEffect(source.url) {
        content = AdBlockFilterCache.getSourceContent(app, source.url)
        missing = content == null
    }
    var lines by remember(content, query) { mutableStateOf<List<IndexedValue<String>>?>(null) }
    LaunchedEffect(content, query) {
        val text = content ?: return@LaunchedEffect
        val term = query.trim()
        if (term.isNotEmpty()) delay(170)
        lines = withContext(Dispatchers.Default) {
            text.lineSequence().withIndex().filter {
                ensureActive()
                it.value.isNotBlank() && it.value.contains(term, ignoreCase = true)
            }.take(201).toList()
        }
    }
    WtaAlertDialog(onDismissRequest = dismiss, title = source.name, content = {
        WtaTextField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = Strings.codeEditorFind,
            leadingIcon = Icons.Outlined.Search, singleLine = true, trailingIcon = {
                if (query.isNotEmpty()) WtaIconButton({ query = "" }, Icons.Outlined.Clear, Strings.clearText)
            })
        Spacer(Modifier.height(WtaSpacing.Medium))
        val matches = lines
        when {
            missing -> Text(Strings.loadFailed, color = MaterialTheme.colorScheme.error)
            matches == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            matches.isEmpty() -> Text(Strings.codeEditorNoMatches)
            else -> {
                if (matches.size > 200) Text(Strings.hostsPreviewLimit, style = MaterialTheme.typography.labelSmall)
                SelectionContainer {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 340.dp)) {
                        items(matches.take(200), key = { it.index }) { match ->
                            Row(Modifier.fillMaxWidth().padding(vertical = WtaSpacing.Small)) {
                                Text((match.index + 1).toString(), style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(WtaSpacing.Small))
                                Text(match.value, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }, confirmButton = { TextButton(dismiss) { Text(Strings.close) } })
}
