package com.webtoapp.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.plugin.*
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.components.WtaCodeEditorDialog
import com.webtoapp.ui.design.*
import com.webtoapp.ui.plugin.kindLabel
import com.webtoapp.ui.plugin.pluginIcon
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PluginEditorScreen(pluginId: String?, onNavigateBack: () -> Unit) {
    CompositionLocalProvider(LocalTonalControls provides true) {
        PluginEditorContent(pluginId, onNavigateBack)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PluginEditorContent(pluginId: String?, onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val model = viewModel(key = pluginId) { PluginEditorModel(PluginStore.getInstance(context.applicationContext), pluginId) }
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val pager = rememberPagerState { 3 }
    val motion = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val draft = model.draft
    val error = model.problem
    var leaving by rememberSaveable { mutableStateOf(false) }
    var confirmBuiltIn by rememberSaveable { mutableStateOf(false) }
    var template by rememberSaveable { mutableStateOf<PluginStarter?>(null) }
    var iconPicker by rememberSaveable { mutableStateOf(false) }
    var file by rememberSaveable { mutableStateOf<String?>(null) }
    val editScroll = rememberScrollState()
    val ruleScroll = rememberScrollState()
    val permissionScroll = rememberScrollState()
    fun leave() {
        if (model.busy || model.saved) return
        if (model.dirty) leaving = true else onNavigateBack()
    }
    fun save() {
        focus.clearFocus()
        leaving = false
        if (model.builtIn) confirmBuiltIn = true else model.save()
    }
    fun selectTemplate(next: PluginStarter) {
        val current = model.draft ?: return
        model.update(current.choose(next))
        file = if (next == PluginStarter.READING) PluginStore.CSS_FILE else PluginStore.PLUGIN_FILE
        template = null
    }
    BackHandler(enabled = (model.busy || model.dirty) && !model.saved) { leave() }
    LaunchedEffect(model.saved) {
        if (model.saved) {
            Toast.makeText(context, Strings.saveSuccess, Toast.LENGTH_SHORT).show()
            onNavigateBack()
        }
    }
    LaunchedEffect(pager.currentPage) { focus.clearFocus() }
    LaunchedEffect(error) {
        if (error == null) return@LaunchedEffect
        pager.animateScrollToPage(error.tab, animationSpec = motion)
        if (error.tab == 0) editScroll.scrollTo(0) else ruleScroll.scrollTo(0)
    }
    WtaScreen(
        title = if (model.new) Strings.pluginNew else Strings.pluginEditorEdit,
        onBack = ::leave, snackbarHostState = snackbar,
        actions = {
            if (!model.new && draft != null) {
                WtaIconButton({ model.save(copy = true) }, Icons.Outlined.FileCopy, Strings.editorPluginSaveCopy,
                    enabled = !model.busy)
            }
            WtaButton(::save, if (model.busy) Strings.saving else Strings.save,
                modifier = Modifier.padding(end = WtaSpacing.Small), size = WtaButtonSize.Small,
                enabled = draft != null && !model.busy && (model.new || model.dirty),
                leadingIcon = Icons.Outlined.Check)
        }
    ) {
        when {
            model.loadingFailed -> WtaFullEmptyState(Strings.loadFailed, icon = Icons.Outlined.ErrorOutline,
                action = { WtaButton(model::load, Strings.retry) })
            draft == null -> WtaLoadingState(message = Strings.loading)
            else -> Column(Modifier.fillMaxSize().imePadding()) {
                Box(Modifier.padding(horizontal = WtaSpacing.ScreenHorizontal, vertical = WtaSpacing.Small)) {
                    WtaCategoryTabs(
                        labels = listOf(
                            Strings.editorPluginTitle,
                            Strings.editorPluginRun,
                            Strings.pluginFieldPermissions + " · " + draft.manifest.resolvedPermissions().size
                        ),
                        index = pager.currentPage,
                        position = { pager.currentPage + pager.currentPageOffsetFraction },
                        embedded = true
                    ) { page ->
                        focus.clearFocus()
                        scope.launch { pager.animateScrollToPage(page, animationSpec = motion) }
                    }
                }
                if (model.busy) TaskProgressBar(null)
                if (error != null) {
                    Text(error.message, Modifier.padding(horizontal = WtaSpacing.ScreenHorizontal, vertical = WtaSpacing.Small),
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                HorizontalPager(
                    state = pager, modifier = Modifier.fillMaxWidth().weight(1f),
                    flingBehavior = PagerDefaults.flingBehavior(pager, snapAnimationSpec = motion)
                ) { page ->
                    val scroll = when (page) { 1 -> ruleScroll; 2 -> permissionScroll; else -> editScroll }
                    Column(
                        Modifier.fillMaxSize().verticalScroll(scroll)
                            .padding(horizontal = WtaSpacing.ScreenHorizontal).padding(top = WtaSpacing.Small, bottom = WtaSpacing.Large),
                        verticalArrangement = Arrangement.spacedBy(WtaSpacing.SectionGap)
                    ) {
                        val update: (PluginManifest) -> Unit = { model.update(draft.copy(manifest = it)) }
                        when (page) {
                            0 -> {
                                if (draft.starter != null) StarterCard(draft.starter) { next ->
                                    if (next != draft.starter) {
                                        if (draft.files == draft.starter.files) selectTemplate(next) else template = next
                                    }
                                }
                                PluginIdentityCard(draft.manifest, model.new, model.builtIn, model.kind, error,
                                    pickIcon = { iconPicker = true }, update = update)
                                PluginFilesCard(draft, file, { file = it }, model::editFile)
                            }
                            1 -> PluginRuleCards(draft.manifest, error, update)
                            2 -> PluginPermissionCards(draft.manifest, update)
                        }
                    }
                }
            }
        }
    }
    if (draft == null) return
    if (leaving) WtaAlertDialog(
        onDismissRequest = { leaving = false }, title = Strings.unsavedChangesTitle,
        icon = Icons.Outlined.Save, text = Strings.editorLeavePrompt,
        confirmButton = { WtaButton(::save, Strings.save, size = WtaButtonSize.Small) },
        dismissButton = {
            FlowRow(horizontalArrangement = Arrangement.End) {
                TextButton({ leaving = false; onNavigateBack() }) { Text(Strings.discardChanges, color = MaterialTheme.colorScheme.error) }
                TextButton({ leaving = false }) { Text(Strings.keepEditing) }
            }
        }
    )
    if (confirmBuiltIn) WtaAlertDialog(
        onDismissRequest = { confirmBuiltIn = false }, title = Strings.pluginSectionBuiltIn,
        icon = Icons.Outlined.Save, text = Strings.editorPluginBuiltIn,
        confirmButton = { TextButton({ confirmBuiltIn = false; model.save() }) { Text(Strings.save) } },
        dismissButton = {
            FlowRow {
                TextButton({ confirmBuiltIn = false }) { Text(Strings.cancel) }
                TextButton({ confirmBuiltIn = false; model.save(copy = true) }) { Text(Strings.editorPluginSaveCopy) }
            }
        }
    )
    template?.let { next ->
        WtaAlertDialog(onDismissRequest = { template = null }, title = next.label, text = Strings.editorPluginReplace,
            confirmButton = { TextButton({ selectTemplate(next) }) { Text(Strings.confirm) } },
            dismissButton = { TextButton({ template = null }) { Text(Strings.cancel) } })
    }
    if (iconPicker) PluginIconPicker(draft.manifest.icon, { iconPicker = false }) { selected ->
        model.update(draft.copy(manifest = draft.manifest.copy(icon = selected)))
        iconPicker = false
    }
    model.code?.let { (path, editor) ->
        val previous = draft.files[path].orEmpty()
        WtaCodeEditorDialog(
            language = pluginFileLanguage(path), initialContent = previous, placeholder = path,
            canSaveEmpty = true, draft = editor,
            onDismiss = { model.closeFile() },
            onSave = { text ->
                model.closeFile(text)
                if (text != previous) scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    snackbar.showSnackbar(Strings.editorPluginCodeSaved)
                }
            }
        )
    }
}

@Composable
private fun StarterCard(selected: PluginStarter, select: (PluginStarter) -> Unit) {
    WtaCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(WtaSpacing.Medium)) {
        Text(Strings.editorPluginTemplate, style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(WtaSpacing.Small))
        WtaSelectionStrip(PluginStarter.entries.size, selected.ordinal, { select(PluginStarter.entries[it]) }) { index, _ ->
            val template = PluginStarter.entries[index]
            Icon(when (template) {
                PluginStarter.BLANK -> Icons.AutoMirrored.Outlined.InsertDriveFile
                PluginStarter.TOP -> Icons.Outlined.VerticalAlignTop
                PluginStarter.READING -> Icons.AutoMirrored.Outlined.Article
                PluginStarter.INFO -> Icons.Outlined.Info
            }, null, Modifier.size(21.dp))
            Text(template.label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PluginIdentityCard(
    data: PluginManifest, new: Boolean, builtIn: Boolean, kind: PluginKind, problem: PluginProblem?,
    pickIcon: () -> Unit, update: (PluginManifest) -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(problem) { if (problem == PluginProblem.ID) expanded = true }
    val open = expanded
    val context = LocalContext.current
    WtaSettingCard {
        Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
                Surface(onClick = pickIcon, modifier = Modifier.size(56.dp), shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primaryContainer) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(pluginIcon(data.icon), Strings.icon, Modifier.size(28.dp))
                        Icon(Icons.Outlined.Edit, null, Modifier.align(Alignment.BottomEnd).padding(5.dp).size(13.dp))
                    }
                }
                WtaTextField(data.name, { update(data.copy(name = it)) }, Modifier.weight(1f),
                    label = Strings.pluginFieldName, placeholder = Strings.pluginNamePlaceholder,
                    isError = problem == PluginProblem.NAME, singleLine = true)
            }
            WtaTextField(data.description, { update(data.copy(description = it)) }, Modifier.fillMaxWidth(),
                label = Strings.description, placeholder = Strings.pluginDescriptionPlaceholder, minLines = 2, maxLines = 5)
        }
        WtaChoiceRow(Strings.labelBasicInfo,
            listOfNotNull(kindLabel(kind), data.version.ifBlank { "1.0.0" }, Strings.pluginSectionBuiltIn.takeIf { builtIn }).joinToString(" · "),
            icon = Icons.Outlined.Badge, isExpanded = open, onClick = { expanded = !open })
        AnimatedVisibility(open, enter = CardExpandTransition, exit = CardCollapseTransition) {
            Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
                Row(horizontalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
                    WtaTextField(data.version, { update(data.copy(version = it)) }, Modifier.weight(1f),
                        label = Strings.pluginFieldVersion, singleLine = true)
                    WtaTextField(data.author, { update(data.copy(author = it)) }, Modifier.weight(1f),
                        label = Strings.author, singleLine = true)
                }
                WtaTextField(data.homepage, { update(data.copy(homepage = it)) }, Modifier.fillMaxWidth(),
                    label = Strings.editorPluginHomepage, singleLine = true)
                WtaTextField(data.id, { if (new) update(data.copy(id = it)) }, Modifier.fillMaxWidth(),
                    label = Strings.editorPluginId, singleLine = true, readOnly = !new, isError = problem == PluginProblem.ID,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    trailingIcon = {
                        WtaIconButton({ context.copyToClipboard(Strings.editorPluginId, data.id) }, Icons.Outlined.ContentCopy, Strings.copy)
                    })
            }
        }
    }
}

@Composable
private fun PluginIconPicker(current: String, close: () -> Unit, choose: (String) -> Unit) {
    val options = listOf(
        "extension" to Strings.pluginsTitle, "dark_mode" to Strings.builtinDarkMode,
        "download" to Strings.download, "search" to Strings.search,
        "insights" to Strings.builtinWebAnalyzer, "movie" to Strings.video,
        "shield" to Strings.builtinPrivacyProtection, "block" to Strings.catSecurity,
        "visibility" to Strings.preview, "palette" to Strings.selectColor,
        "menu" to Strings.builtinPageMenu, "language" to Strings.languageSettings
    )
    WtaAlertDialog(onDismissRequest = close, title = Strings.icon, content = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
            options.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    row.forEach { (key, label) ->
                        WtaIconButton({ choose(key) }, pluginIcon(key), label, tonal = pluginIcon(current) == pluginIcon(key))
                    }
                }
            }
        }
    }, confirmButton = { TextButton(close) { Text(Strings.cancel) } })
}

internal fun pluginPermissionLabel(permission: PluginPermission): String = when (permission) {
    PluginPermission.STORAGE -> Strings.pluginPermStorage
    PluginPermission.FETCH -> Strings.pluginPermFetch
    PluginPermission.NOTIFY -> Strings.pluginPermNotify
    PluginPermission.BADGE -> Strings.pluginPermBadge
    PluginPermission.CLIPBOARD -> Strings.pluginPermClipboard
    PluginPermission.DOWNLOAD -> Strings.pluginPermDownload
    PluginPermission.SHARE -> Strings.pluginPermShare
    PluginPermission.OPEN_EXTERNAL -> Strings.pluginPermOpenExternal
    PluginPermission.CLEAR_DATA -> Strings.pluginPermClearData
    PluginPermission.EXIT_APP -> Strings.pluginPermExitApp
}
