package com.webtoapp.ui.screens

import android.content.ClipData
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.plugin.*
import com.webtoapp.ui.animation.rememberReorderMotion
import com.webtoapp.ui.design.*
import com.webtoapp.ui.plugin.kindLabel
import com.webtoapp.ui.plugin.pluginIcon
import com.webtoapp.ui.shell.moveListItem
import com.webtoapp.ui.theme.AppAccent
import com.webtoapp.ui.theme.AppAccentPalettes
import com.webtoapp.ui.theme.LocalIsDarkTheme
import com.webtoapp.ui.theme.LocalShowDescriptions
import kotlinx.coroutines.launch
import org.koin.compose.currentKoinScope

private enum class PluginAction { DETAILS, EDIT, STYLE, EXPORT, SHARE, REMOVE, RESTORE }
private enum class PluginSource { ALL, INSTALLED, BUILT_IN, HIDDEN }

@Composable
fun PluginManagerScreen(
    onNavigateBack: () -> Unit,
    onNavigateToEditor: (String?) -> Unit,
    onNavigateToMarket: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = currentKoinScope()
    val model = viewModel { PluginManagerModel(context.applicationContext, scope.get()) }
    val store = model.store
    val installed by store.plugins.collectAsStateWithLifecycle()
    val builtIns by store.builtInPlugins.collectAsStateWithLifecycle()
    val hidden by store.hiddenPlugins.collectAsStateWithLifecycle()
    val loading by store.isLoading.collectAsStateWithLifecycle()
    val projects by model.projects.collectAsStateWithLifecycle(initialValue = null)
    val links = remember(projects, installed) { projects?.let { pluginLinks(it, store::canonicalPluginId) } }
    val snackbar = remember { SnackbarHostState() }
    val focus = LocalFocusManager.current
    val list = rememberLazyListState()
    var query by rememberSaveable { mutableStateOf("") }
    var source by rememberSaveable { mutableStateOf(PluginSource.ALL) }
    var type by rememberSaveable { mutableStateOf<PluginKind?>(null) }
    var sorting by rememberSaveable { mutableStateOf(false) }
    var help by rememberSaveable { mutableStateOf(false) }
    var detail by rememberSaveable { mutableStateOf<String?>(null) }
    var style by rememberSaveable { mutableStateOf<String?>(null) }
    var remove by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) model.preview(uri)
    }
    val output = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val plugin = model.exportId?.let(store::getPlugin)
        model.exportId = null
        if (uri != null) {
            if (plugin != null) model.export(plugin, uri) else model.failure = Strings.pluginLibraryExportError
        }
    }
    LaunchedEffect(model) {
        model.messages.collect { message ->
            snackbar.currentSnackbarData?.dismiss()
            launch { snackbar.showSnackbar(message) }
        }
    }
    LaunchedEffect(model.share) {
        val file = model.share ?: return@LaunchedEffect
        model.share = null
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                this.type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri(file.name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, file.name))
        } catch (error: Exception) {
            model.failure = Strings.shareFailed
        }
    }
    LaunchedEffect(model.imported) {
        if (model.imported != null) {
            source = PluginSource.INSTALLED
            type = null
            query = ""
            sorting = false
            list.scrollToItem(0)
            model.imported = null
        }
    }
    LaunchedEffect(hidden, loading) {
        if (!loading && hidden.isEmpty() && source == PluginSource.HIDDEN) source = PluginSource.ALL
    }
    fun resetFilters() {
        query = ""
        type = null
        source = PluginSource.ALL
        focus.clearFocus()
    }
    fun act(plugin: Plugin, action: PluginAction) {
        focus.clearFocus()
        detail = null
        when (action) {
            PluginAction.DETAILS -> detail = plugin.id
            PluginAction.EDIT -> onNavigateToEditor(plugin.id)
            PluginAction.STYLE -> style = plugin.id
            PluginAction.SHARE -> model.export(plugin)
            PluginAction.EXPORT -> {
                model.exportId = plugin.id
                output.launch(plugin.name.replace('/', '_').take(80) + ".hcj")
            }
            PluginAction.REMOVE -> remove = plugin.id
            PluginAction.RESTORE -> model.restore(plugin.id)
        }
    }
    val language = Strings.lang
    val user = remember(installed, query, type, language) { installed.filter { it.libraryMatches(query, type) } }
    val system = remember(builtIns, query, type, language) { builtIns.filter { it.libraryMatches(query, type) } }
    val archived = remember(hidden, query, type, language) { hidden.filter { it.libraryMatches(query, type) } }
    val groups = buildList<List<Plugin>> {
        if (source == PluginSource.ALL || source == PluginSource.INSTALLED) add(model.displayed(user, false))
        if (source == PluginSource.ALL || source == PluginSource.BUILT_IN) add(model.displayed(system, true))
        if (source == PluginSource.HIDDEN) add(archived)
    }.filter { it.isNotEmpty() }
    val canSort = !loading && source != PluginSource.HIDDEN && groups.any { it.size > 1 }
    val reordering = sorting && canSort
    val installedMotion = rememberReorderMotion(WtaSpacing.CardGap)
    val builtinMotion = rememberReorderMotion(WtaSpacing.CardGap)
    BackHandler(enabled = sorting) { sorting = false }
    WtaScreen(
        title = Strings.pluginsManageTitle,
        onBack = { if (sorting) sorting = false else onNavigateBack() },
        snackbarHostState = snackbar,
        actions = {
            if (sorting) TextButton({ sorting = false }) { Text(Strings.done) }
            else {
                WtaIconButton({ help = true }, Icons.Outlined.Info, Strings.pluginsTitle)
                if (canSort) WtaIconButton({ focus.clearFocus(); sorting = true },
                    Icons.Outlined.SwapVert, Strings.pluginLibraryReorder)
            }
        }
    ) {
        LazyColumn(
            state = list, modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = WtaSpacing.ScreenHorizontal, vertical = WtaSpacing.Small),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.CardGap)
        ) {
            item("library") {
                WtaCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(WtaSpacing.Medium)) {
                    AnimatedVisibility(!sorting, enter = WtaExpandIn, exit = WtaShrinkOut) {
                        Column {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                                LibraryAction(Strings.communityExtStoreTitle, Icons.Outlined.Storefront, 0, onNavigateToMarket)
                                LibraryAction(Strings.pluginImport, Icons.Outlined.FileOpen, 1) { picker.launch("*/*") }
                                LibraryAction(Strings.pluginNew, Icons.Outlined.Add, 2) { onNavigateToEditor(null) }
                            }
                            Spacer(Modifier.height(WtaSpacing.Medium))
                            WtaTextField(
                                value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
                                placeholder = Strings.pluginLibrarySearch, leadingIcon = Icons.Outlined.Search, singleLine = true,
                                trailingIcon = if (query.isEmpty()) null else {
                                    { WtaIconButton({ query = "" }, Icons.Outlined.Clear, Strings.clear) }
                                }
                            )
                            Spacer(Modifier.height(WtaSpacing.Medium))
                        }
                    }
                    val tabs = buildList {
                        add(WtaTab(Strings.all, user.size + system.size))
                        add(WtaTab(Strings.pluginSectionInstalled, user.size))
                        add(WtaTab(Strings.pluginSectionBuiltIn, system.size))
                        if (hidden.isNotEmpty()) add(WtaTab(Strings.pluginLibraryHidden, archived.size))
                    }
                    WtaTabRow(tabs, source.ordinal.coerceAtMost(tabs.lastIndex), {
                        focus.clearFocus()
                        source = PluginSource.entries[it]
                        sorting = false
                    })
                    if (reordering && LocalShowDescriptions.current) {
                        Text(Strings.pluginLibraryOrderHint, Modifier.padding(WtaSpacing.Small),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item("tools") {
                Row(Modifier.fillMaxWidth().padding(start = WtaSpacing.Small), verticalAlignment = Alignment.CenterVertically) {
                    if (source == PluginSource.HIDDEN && archived.isNotEmpty() && query.isBlank() && type == null) {
                        TextButton({ model.restore(null) }, enabled = model.busy == null) { Text(Strings.pluginLibraryRestoreAll) }
                    } else {
                        Text(when {
                            groups.isEmpty() -> Strings.pluginsTitle
                            groups.first().first().builtIn -> if (source == PluginSource.HIDDEN) Strings.pluginLibraryHidden else Strings.pluginSectionBuiltIn
                            else -> Strings.pluginSectionInstalled
                        }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.weight(1f))
                    PluginTypeFilter(type) { type = it; sorting = false }
                }
            }
            if (loading) item("loading") { WtaLoadingState(message = Strings.loading, fillMaxSize = false) }
            else if (groups.isEmpty()) item("empty") {
                val filtered = query.isNotBlank() || type != null
                WtaFullEmptyState(
                    title = if (filtered) Strings.pluginLibraryEmpty else Strings.pluginsEmpty,
                    message = (if (filtered) Strings.fileManagerNoMatchHint else Strings.pluginsEmptyHint)
                        .takeIf { LocalShowDescriptions.current },
                    icon = if (filtered) Icons.Outlined.SearchOff else Icons.Outlined.Extension,
                    fillMaxSize = false,
                    action = {
                        if (filtered) WtaButton(::resetFilters, Strings.projectResetSearch, variant = WtaButtonVariant.Tonal)
                        else WtaButton(onNavigateToMarket, Strings.communityExtStoreTitle, variant = WtaButtonVariant.Tonal)
                    }
                )
            }
            else groups.forEachIndexed { groupIndex, plugins ->
                val builtIn = plugins.first().builtIn
                val motion = if (builtIn) builtinMotion else installedMotion
                val ids = plugins.map { it.id }
                fun move(from: Int, to: Int) {
                    if (from in ids.indices && to in ids.indices && from != to) model.reorder(moveListItem(ids, from, to), builtIn)
                }
                if (groupIndex > 0) item("separator") {
                    Text(Strings.pluginSectionBuiltIn, Modifier.padding(start = WtaSpacing.Small, top = WtaSpacing.Medium),
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
                itemsIndexed(plugins, key = { _, p -> "plugin:${p.id}" }) { index, plugin ->
                    val moving = reordering && ids.size > 1
                    val restore = source == PluginSource.HIDDEN
                    val drag = if (restore || ids.size < 2) Modifier else motion.handle(plugin.id, ids, ::move)
                    PluginLibraryRow(
                        plugin, links?.count(plugin.id), restore, moving,
                        modifier = motion.row(plugin.id, index),
                        handle = drag,
                        onUp = if (index > 0) ({ move(index, index - 1) }) else null,
                        onDown = if (index < ids.lastIndex) ({ move(index, index + 1) }) else null,
                        action = { act(plugin, it) }
                    )
                }
            }
        }
    }
    if (help) WtaAlertDialog(
        onDismissRequest = { help = false }, title = Strings.pluginsManageTitle, icon = Icons.Outlined.Extension,
        content = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
                Text(Strings.pluginsEmptyHint)
                Text(Strings.pluginAttachHint)
                Text(Strings.pluginLibraryScope)
                Text(Strings.pluginLibraryOrderHint)
            }
        },
        confirmButton = { TextButton({ help = false }) { Text(Strings.close) } }
    )
    fun find(id: String?) = if (id == null) null else (installed + builtIns + hidden).firstOrNull { it.id == id }
    find(detail)?.let { plugin ->
        val isHidden = hidden.any { it.id == plugin.id }
        PluginDetailsSheet(plugin, if (isHidden) null else links, { detail = null },
            onStyle = { act(plugin, PluginAction.STYLE) },
            onEdit = { act(plugin, PluginAction.EDIT) },
            onRestore = if (isHidden) ({ act(plugin, PluginAction.RESTORE) }) else null)
    }
    find(style)?.let { plugin ->
        PluginStyleDialog(plugin, { style = null }) { entry, panel ->
            style = null
            model.saveStyle(plugin, entry, panel)
        }
    }
    find(remove)?.let { plugin ->
        PluginRemoveDialog(plugin, links, { remove = null }) {
            remove = null
            model.remove(plugin)
        }
    }
    model.review?.let { review ->
        val existing = (installed + builtIns + hidden).firstOrNull {
            it.id == review.plugin.id || (it.chromeExtId.isNotBlank() && it.chromeExtId == review.plugin.chromeExtId)
        }
        PluginImportDialog(review, existing, model.busy == null, model::cancelImport, model::install)
    }
    if (model.review == null) model.busy?.let { text ->
        WtaAlertDialog(onDismissRequest = {}, title = text,
            content = { LinearProgressIndicator(Modifier.fillMaxWidth()) }, confirmButton = {})
    }
    model.failure?.let { error ->
        WtaAlertDialog(onDismissRequest = { model.failure = null }, title = Strings.failed,
            icon = Icons.Outlined.Warning, text = error,
            confirmButton = { TextButton({ model.failure = null }) { Text(Strings.close) } })
    }
}

@Composable
private fun RowScope.LibraryAction(label: String, icon: ImageVector, tone: Int, click: () -> Unit) {
    Surface(onClick = click, modifier = Modifier.weight(1f), shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(vertical = WtaSpacing.Medium), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
            Icon(icon, null, tint = when (tone) {
                0 -> WtaColors.semantic.info
                1 -> WtaColors.semantic.success
                else -> MaterialTheme.colorScheme.tertiary
            })
            Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun PluginTypeFilter(type: PluginKind?, select: (PluginKind?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val types = listOf(null, PluginKind.HCJ, PluginKind.USERSCRIPT, PluginKind.CHROME_EXTENSION)
    val labels = listOf(Strings.pluginLibraryTypes, "HCJ", Strings.agentKindUserScript, Strings.agentKindChromeExtension)
    Box {
        TextButton({ open = true }) {
            Icon(Icons.AutoMirrored.Outlined.Sort, null, Modifier.size(WtaSize.IconSmall))
            Spacer(Modifier.width(WtaSpacing.Small))
            Text(labels[types.indexOf(type)])
            Icon(Icons.Outlined.ArrowDropDown, null)
        }
        WtaDropdownMenu(open, { open = false }) {
            types.forEachIndexed { index, kind ->
                WtaDropdownMenuItem(labels[index], { open = false; select(kind) },
                    leadingIcon = if (kind == type) Icons.Outlined.Check else null)
            }
        }
    }
}

@Composable
internal fun PluginLibraryIcon(plugin: Plugin, modifier: Modifier = Modifier) {
    val palette = AppAccentPalettes.scheme(AppAccent.PERIWINKLE_MINT, LocalIsDarkTheme.current)
    val semantic = WtaColors.semantic
    val colors = MaterialTheme.colorScheme
    val (background, foreground) = when (plugin.icon) {
        "dark_mode", "dark-mode", "movie", "video" -> palette.primaryContainer to palette.onPrimaryContainer
        "shield", "block", "security", "download" -> semantic.successContainer to semantic.success
        "search", "language", "analytics" -> semantic.infoContainer to semantic.info
        "auto_awesome", "palette" -> semantic.warningContainer to semantic.warning
        else -> colors.primaryContainer to colors.onPrimaryContainer
    }
    WtaIconPlate(modifier.size(44.dp), containerColor = background) {
        Icon(pluginIcon(plugin.icon), null, tint = foreground)
    }
}

@Composable
private fun PluginLibraryRow(
    plugin: Plugin, projectCount: Int?, hidden: Boolean, sorting: Boolean,
    modifier: Modifier, handle: Modifier, onUp: (() -> Unit)?, onDown: (() -> Unit)?,
    action: (PluginAction) -> Unit
) {
    val detailsLabel = Strings.pluginLibraryDetails
    WtaCard({ action(PluginAction.DETAILS) }, modifier.fillMaxWidth().semantics { onClick(detailsLabel, null) },
        contentPadding = PaddingValues(start = WtaSpacing.RowHorizontal, end = WtaSpacing.Tiny,
            top = WtaSpacing.Medium, bottom = WtaSpacing.Medium)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PluginLibraryIcon(plugin, handle)
            Spacer(Modifier.width(WtaSpacing.IconTextGap))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                    Text(plugin.localizedName(), Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    WtaBadge(kindLabel(plugin.kind), compact = true)
                }
                if (LocalShowDescriptions.current && !sorting && plugin.localizedDescription().isNotBlank()) {
                    Text(plugin.localizedDescription(), style = MaterialTheme.typography.bodySmall.copy(lineBreak = LineBreak.Paragraph),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (!hidden && projectCount != null && projectCount > 0) {
                    Text("${Strings.pluginLibraryProjects} · $projectCount",
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
            when {
                hidden -> TextButton({ action(PluginAction.RESTORE) }) { Text(Strings.pluginLibraryRestore) }
                sorting -> {
                    WtaIconButton({ onUp?.invoke() }, Icons.Outlined.KeyboardArrowUp, Strings.moveUp, enabled = onUp != null)
                    WtaIconButton({ onDown?.invoke() }, Icons.Outlined.KeyboardArrowDown, Strings.moveDown, enabled = onDown != null)
                }
                else -> PluginMenu(plugin, action)
            }
        }
    }
}

@Composable
private fun PluginMenu(plugin: Plugin, action: (PluginAction) -> Unit) {
    var open by remember { mutableStateOf(false) }
    fun choose(next: PluginAction) { open = false; action(next) }
    Box {
        WtaIconButton({ open = true }, Icons.Outlined.MoreVert, Strings.more)
        WtaDropdownMenu(open, { open = false }) {
            if (plugin.isScriptPlugin) WtaDropdownMenuItem(Strings.edit, { choose(PluginAction.EDIT) }, leadingIcon = Icons.Outlined.Edit)
            WtaDropdownMenuItem(Strings.pluginHostStyle, { choose(PluginAction.STYLE) }, leadingIcon = Icons.Outlined.Tune)
            if (plugin.isScriptPlugin) {
                WtaDropdownMenuItem(Strings.pluginExportHcj, { choose(PluginAction.EXPORT) }, leadingIcon = Icons.Outlined.SaveAlt)
                WtaDropdownMenuItem(Strings.share, { choose(PluginAction.SHARE) }, leadingIcon = Icons.Outlined.Share)
            }
            WtaDropdownMenuItem(if (plugin.builtIn) Strings.pluginHideBuiltIn else Strings.delete,
                { choose(PluginAction.REMOVE) },
                leadingIcon = if (plugin.builtIn) Icons.Outlined.VisibilityOff else Icons.Outlined.DeleteOutline,
                destructive = !plugin.builtIn)
        }
    }
}
