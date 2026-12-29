package com.webtoapp.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.webtoapp.core.apkbuilder.ApkInstaller
import com.webtoapp.core.host.AdvancedAppTypes
import com.webtoapp.core.desktopbuilder.supportsDesktop
import com.webtoapp.core.host.files.DocumentSource
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.lightentry.EntryBuilder
import com.webtoapp.core.lightentry.EntryIdentity
import com.webtoapp.core.lightentry.EntryVersion
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.repository.WebAppRepository
import com.webtoapp.ui.components.InstallPermissionDialog
import com.webtoapp.ui.design.*
import com.webtoapp.ui.screens.files.rememberDocumentSaver
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.ifDescriptionsShown
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal enum class BuildSurface { Apk, Entry, Desktop }

@Composable
internal fun BuildModeRow(app: WebApp, current: BuildSurface, select: (BuildSurface) -> Unit) {
    WtaSegmentedRow(
        options = buildList {
            add(Strings.entryStandalone)
            add(Strings.entryMode)
            if (app.supportsDesktop) add(Strings.desktopExport)
        },
        selectedIndex = current.ordinal,
        onSelect = { select(BuildSurface.entries[it]) }
    )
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
    val ids = if (batch) available.map { it.id }.filter { it in selected } else listOf(app.id)
    val validCode = code.toIntOrNull()?.takeIf { it in 1..2100000000 }
    val validName = name.isNotBlank() && name.length <= 100
    val buildable = if (batch) ids.size >= 2 else validCode != null && validName
    if (permission) InstallPermissionDialog(onDismiss = { permission = false })
    BackHandler(enabled = running) { Toast.makeText(context, Strings.shareApkBuilding, Toast.LENGTH_SHORT).show() }
    WtaScreen(
        title = if (app.supportsDesktop) Strings.buildAppTitle else Strings.buildDialogTitle,
        onBack = { if (!running) onBack() },
        bottomBar = {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) {
                val result = output
                if (result == null) {
                    WtaButton(
                        onClick = {
                            val version = if (batch) null else EntryVersion(requireNotNull(validCode), name.trim())
                            session.build(context.applicationContext, repository, ids, version)
                        },
                        text = if (batch) "${Strings.export} ZIP (${ids.size})" else Strings.btnStartBuild,
                        enabled = buildable && !running,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WtaButton(onClick = { openApkWithChooser(context, result) }, text = Strings.share,
                            variant = WtaButtonVariant.Outlined, modifier = Modifier.weight(1f))
                        WtaButton(onClick = { save(DocumentSource(result)) }, text = Strings.save,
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
    ) { _ ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!running) item { BuildModeRow(app, BuildSurface.Entry, select) }
            if (output != null) {
                item {
                    WtaSettingCard {
                        WtaSettingRow(title = Strings.buildSummaryTitle,
                            subtitle = "${output.name} · ${android.text.format.Formatter.formatFileSize(context, output.length())}")
                    }
                }
                item {
                    WtaButton(
                        onClick = session::reset, text = Strings.buildAgain,
                        variant = WtaButtonVariant.Outlined, modifier = Modifier.fillMaxWidth()
                    )
                }
                return@LazyColumn
            }
            session.progress?.let { status -> item { Text(status) } }
            session.error?.let { error -> item { Text(error, color = MaterialTheme.colorScheme.error) } }
            item {
                WtaSettingCard {
                    WtaSettingRow(title = app.name, subtitle = EntryIdentity.packageFor(app.entryId))
                    WtaSectionDivider()
                    WtaToggleRow(title = Strings.entryBatch, checked = batch, enabled = !running,
                        onCheckedChange = { batch = it }, subtitle = Strings.entryBatchHint.ifDescriptionsShown())
                }
            }
            if (showDescriptions) item {
                Text(Strings.entryHint, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (batch) {
                item {
                    val all = available.isNotEmpty() && ids.size == available.size
                    WtaButton(
                        text = if (all) Strings.deselectAll else Strings.selectAll,
                        variant = WtaButtonVariant.Outlined,
                        enabled = !running && available.isNotEmpty(),
                        onClick = { selected = if (all) emptyList() else available.map { it.id } }
                    )
                }
                items(available, key = { it.id }) { project ->
                    val included = project.id in selected
                    WtaSelectableRow(title = project.name, selected = included, enabled = !running, multiple = true,
                        onClick = { selected = if (included) selected - project.id else selected + project.id })
                }
            } else {
                item {
                    WtaTextField(value = name, onValueChange = { name = it },
                        label = Strings.versionName, enabled = !running, isError = !validName,
                        modifier = Modifier.fillMaxWidth())
                }
                item {
                    WtaTextField(value = code, onValueChange = { code = it.filter(Char::isDigit) },
                        label = Strings.versionCode, enabled = !running, isError = validCode == null,
                        modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}
