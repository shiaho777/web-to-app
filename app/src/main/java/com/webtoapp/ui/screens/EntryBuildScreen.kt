package com.webtoapp.ui.screens

import com.webtoapp.core.host.files.ExportNames
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.outlined.AppShortcut
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.webtoapp.core.apkbuilder.ApkInstaller
import com.webtoapp.core.desktopbuilder.supportsDesktop
import com.webtoapp.core.host.AdvancedAppTypes
import com.webtoapp.core.host.files.DocumentSource
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.lightentry.EntryBuilder
import com.webtoapp.core.lightentry.EntryIdentity
import com.webtoapp.core.lightentry.EntryVersion
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.repository.WebAppRepository
import com.webtoapp.ui.components.InstallPermissionDialog
import com.webtoapp.ui.components.WtaAppIcon
import com.webtoapp.ui.design.*
import com.webtoapp.ui.screens.files.rememberDocumentSaver
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.ifDescriptionsShown
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal val LocalBuildModePosition = staticCompositionLocalOf<State<Float>?> { null }

internal enum class BuildSurface { Apk, Entry, Desktop }

@Composable
internal fun BuildModeRow(app: WebApp, current: BuildSurface, select: (BuildSurface) -> Unit) {
    val modes = buildList {
        add(Strings.entryStandalone to Icons.Outlined.Smartphone)
        add(Strings.entryMode to Icons.Outlined.AppShortcut)
        if (app.supportsDesktop) add(Strings.desktopExport to Icons.Outlined.DesktopWindows)
    }
    val position = LocalBuildModePosition.current
    WtaSelectionStrip(
        pagerPosition = position?.let { state -> { state.value } },
        count = modes.size,
        selectedIndex = current.ordinal,
        onSelect = { select(BuildSurface.entries[it]) },
        role = Role.Tab,
        prominent = true
    ) { index, _ ->
        val (title, icon) = modes[index]
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            WtaInline(index == current.ordinal) {
                Icon(icon, null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(title, textAlign = TextAlign.Center)
        }
    }
}

internal class EntryBuildSession : ViewModel() {
    var progress by mutableStateOf<String?>(null)
        private set
    var result by mutableStateOf<File?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    fun reset() {
        result = null
        error = null
    }

    fun build(context: Context, repository: WebAppRepository, ids: List<Long>, version: EntryVersion?) {
        if (progress != null || ids.isEmpty()) return
        reset()
        progress = Strings.shareApkBuilding
        viewModelScope.launch {
            try {
                result = EntryBuilder(context, repository).build(ids, version) { index, label ->
                    progress = "$index / ${ids.size}  $label"
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = failure.message ?: Strings.apkBuildFailed
            } finally {
                progress = null
            }
        }
    }
}

@Composable
internal fun EntryBuildScreen(
    repository: WebAppRepository,
    app: WebApp,
    onBack: () -> Unit,
    select: (BuildSurface) -> Unit
) {
    val context = LocalContext.current
    val session = viewModel<EntryBuildSession>(key = "entry-${app.id}")
    val projects by repository.allWebAppSummaries.collectAsStateWithLifecycle(initialValue = emptyList())
    val available = remember(projects) { projects.filter { AdvancedAppTypes.isUsable(context, it.appType) } }
    val showDescriptions = LocalShowDescriptions.current
    val defaults = EntryVersion.forProject(app)
    var code by rememberSaveable(app.id) { mutableStateOf(defaults.code.toString()) }
    var name by rememberSaveable(app.id) { mutableStateOf(defaults.name) }
    var batch by rememberSaveable(app.id) { mutableStateOf(false) }
    var selected by rememberSaveable(app.id) { mutableStateOf(listOf(app.id)) }
    var permission by remember { mutableStateOf(false) }
    val save = rememberDocumentSaver {}
    val output = session.result
    val running = session.progress != null
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(running, output, session.error) {
        if (running || output != null || session.error != null) list.scrollToItem(0)
    }
    val ids = if (batch) available.map { it.id }.filter { it in selected } else listOf(app.id)
    val validCode = code.toIntOrNull()?.takeIf { it in 1..2100000000 }
    val validName = name.isNotBlank() && name.length <= 100
    val buildable = if (batch) ids.size >= 2 else validCode != null && validName
    if (permission) InstallPermissionDialog(onDismiss = { permission = false })
    BackHandler(enabled = running) { Toast.makeText(context, Strings.shareApkBuilding, Toast.LENGTH_SHORT).show() }
    BuildPage(
        title = if (app.supportsDesktop) Strings.buildAppTitle else Strings.buildDialogTitle,
        onBack = { if (!running) onBack() },
        bottomBar = {
            BuildActions {
                val result = output
                if (running) {
                    Box(Modifier.fillMaxWidth().padding(12.dp)) { TaskProgressBar(null) }
                } else if (result == null) {
                    WtaButton(
                        onClick = {
                            val version = if (batch) null else EntryVersion(requireNotNull(validCode), name.trim())
                            session.build(context.applicationContext, repository, ids, version)
                        },
                        text = if (batch) "${Strings.export} ZIP (${ids.size})" else Strings.btnStartBuild,
                        enabled = buildable && !running,
                        leadingIcon = if (batch) Icons.Outlined.FolderZip else Icons.Outlined.Build,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WtaButton(onClick = { openApkWithChooser(context, result) }, text = Strings.share,
                            variant = WtaButtonVariant.Tonal, modifier = Modifier.weight(1f))
                        WtaButton(onClick = { save(DocumentSource(result, ExportNames.launcher(result))) }, text = Strings.save,
                            variant = if (result.extension == "apk") WtaButtonVariant.Text else WtaButtonVariant.Primary,
                            modifier = Modifier.weight(1f))
                        if (result.extension == "apk") {
                            WtaButton(onClick = {
                                if (!ApkInstaller.canInstallFromThisApp(context)) permission = true
                                else if (!ApkInstaller.install(context, result)) {
                                    Toast.makeText(context, Strings.fileManagerInstallFailed, Toast.LENGTH_LONG).show()
                                }
                            }, text = Strings.install, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    ) { actionHeight ->
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(start = WtaSpacing.ScreenHorizontal, end = WtaSpacing.ScreenHorizontal,
                top = WtaSpacing.Small, bottom = WtaSpacing.Small + actionHeight),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
            if (!running) item { BuildModeRow(app, BuildSurface.Entry, select) }
            if (output != null) {
                item {
                    WtaSettingCard {
                        WtaSettingRow(title = Strings.buildSummaryTitle, icon = Icons.Outlined.CheckCircle, subtitleMaxLines = 5,
                            subtitle = "${ExportNames.launcher(output)} · ${android.text.format.Formatter.formatFileSize(context, output.length())}")
                    }
                }
                item {
                    WtaButton(
                        onClick = session::reset, text = Strings.buildAgain, leadingIcon = Icons.Outlined.Refresh,
                        variant = WtaButtonVariant.Text, modifier = Modifier.fillMaxWidth()
                    )
                }
                return@LazyColumn
            }
            session.progress?.let { status ->
                item {
                    Text(status, style = MaterialTheme.typography.titleSmall)
                }
            }
            session.error?.let { error -> item { Text(error, color = MaterialTheme.colorScheme.error) } }
            item {
                WtaSettingCard {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.Medium),
                        verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                    ) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.IconTextGap)) {
                            WtaAppIcon(app, size = WtaSize.IconPlate)
                            val id = EntryIdentity.packageFor(app.entryId)
                            Column(Modifier.weight(1f)) {
                                Text(app.name, style = MaterialTheme.typography.titleMediumEmphasized)
                                Text(id, maxLines = 1, overflow = TextOverflow.MiddleEllipsis,
                                    style = MaterialTheme.typography.bodySmall.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            WtaIconButton({ context.copyToClipboard(Strings.agentApkPackage, id) },
                                Icons.Outlined.ContentCopy, "${Strings.copy} · ${Strings.agentApkPackage}")
                        }
                    }
                    if (showDescriptions) {
                        Text(Strings.entryHint, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = WtaSpacing.RowHorizontal).padding(bottom = WtaSpacing.Medium))
                    }
                    WtaToggleRow(title = Strings.entryBatch, icon = Icons.Outlined.FolderZip, checked = batch, enabled = !running,
                        onCheckedChange = { batch = it }, subtitle = if (batch) Strings.entryBatchHint.ifDescriptionsShown() else null)
                }
            }
            if (batch) {
                item(key = "batch") {
                    val all = available.isNotEmpty() && ids.size == available.size
                    WtaSettingRow(
                        title = "${ids.size} / ${available.size}", icon = Icons.Outlined.Checklist,
                        modifier = Modifier.animateItem()
                    ) {
                        androidx.compose.material3.TextButton(
                            enabled = !running && available.isNotEmpty(),
                            onClick = { selected = if (all) emptyList() else available.map { it.id } }
                        ) { Text(if (all) Strings.deselectAll else Strings.selectAll) }
                    }
                }
                items(available, key = { it.id }) { project ->
                    val included = project.id in selected
                    WtaSelectableRow(title = project.name, modifier = Modifier.animateItem(), selected = included, enabled = !running, multiple = true,
                        leading = {
                            Box(Modifier.size(34.dp).clip(MaterialTheme.shapes.small)) {
                                val path = project.iconPath
                                if (path.isNullOrBlank()) com.webtoapp.ui.components.GeneratedAppIcon(project.name, null, project.name)
                                else com.webtoapp.ui.components.AppIconImage(path, null, Modifier.fillMaxSize())
                            }
                        },
                        onClick = { selected = if (included) selected - project.id else selected + project.id })
                }
            } else {
                item(key = "version") {
                    WtaSettingCard(modifier = Modifier.animateItem(), contentPadding = PaddingValues(WtaSpacing.RowHorizontal)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
                            WtaTextField(value = name, onValueChange = { name = it },
                                label = Strings.versionName, enabled = !running, isError = !validName,
                                singleLine = true, modifier = Modifier.weight(1f))
                            WtaTextField(value = code, onValueChange = { code = it.filter(Char::isDigit) },
                                label = Strings.versionCode, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), enabled = !running, isError = validCode == null,
                                singleLine = true, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}
