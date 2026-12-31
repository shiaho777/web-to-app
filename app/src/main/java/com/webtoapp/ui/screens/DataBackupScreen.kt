package com.webtoapp.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.webtoapp.core.backup.BackupReview
import com.webtoapp.core.backup.ExportResult
import com.webtoapp.core.backup.ImportResult
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.components.BackupProjectList
import com.webtoapp.ui.components.SigningBackupPasswordDialog
import com.webtoapp.ui.components.WtaErrorDialog
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.ifDescriptionsShown
import com.webtoapp.ui.viewmodel.ImportState
import com.webtoapp.ui.viewmodel.MainViewModel
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch

@Composable
internal fun DataBackupScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val model = viewModel.backupImport
    val state by model.state.collectAsStateWithLifecycle()
    val document by model.documentName.collectAsStateWithLifecycle()
    val lastFull by model.lastFullBackup.collectAsStateWithLifecycle()
    val signingIds by model.signingIds.collectAsStateWithLifecycle(initialValue = null)
    val apps = viewModel.webAppSummaries.collectAsStateWithLifecycle().value.orEmpty()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var choosing by rememberSaveable { mutableStateOf(false) }
    var selection by rememberSaveable { mutableStateOf(longArrayOf()) }
    var requested by rememberSaveable { mutableStateOf<LongArray?>(null) }
    var keysOmitted by rememberSaveable { mutableStateOf(false) }
    var keyRequested by rememberSaveable { mutableStateOf(false) }
    var askPassword by rememberSaveable { mutableStateOf(false) }
    var secret by remember { mutableStateOf<String?>(null) }
    var pending by rememberSaveable { mutableStateOf<Uri?>(null) }
    var pickerError by remember { mutableStateOf<Exception?>(null) }
    var pickerOpen by rememberSaveable { mutableStateOf(false) }

    fun write(uri: Uri, password: String?) {
        model.export(uri, password, requested?.toSet(), keysOmitted)
    }

    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        pickerOpen = false
        val password = secret
        secret = null
        if (uri != null) {
            if (keyRequested && password == null) {
                pending = uri
                askPassword = true
            } else write(uri, password)
        }
    }

    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pickerOpen = false
        if (uri != null) model.open(uri)
    }

    fun chooseFile(password: String?) {
        askPassword = false
        val destination = pending
        pending = null
        if (destination != null) {
            write(destination, password)
            return
        }
        secret = password
        keyRequested = password != null
        pickerOpen = true
        try {
            create.launch(model.filename(requested != null))
        } catch (e: Exception) {
            pickerOpen = false
            secret = null
            pickerError = e
        }
    }

    fun startBackup(ids: Set<Long>?) {
        val keys = signingIds ?: return
        if (pickerOpen || state != null || ids?.isEmpty() == true) return
        keysOmitted = false
        requested = ids?.toLongArray()
        val hostKey = ids == null && com.webtoapp.core.backup.HostSigningBackup.present(context).isNotEmpty()
        if (hostKey || keys.any { ids == null || it in ids }) askPassword = true else chooseFile(null)
    }

    fun leave() {
        when (state) {
            is ImportState.Working -> Unit
            is ImportState.Unlocking, is ImportState.Reviewing -> model.dismiss()
            is ImportState.Exported, is ImportState.Finished -> {
                choosing = false
                selection = longArrayOf()
                model.dismiss()
            }
            null -> if (choosing) {
                choosing = false
                selection = longArrayOf()
            } else onBack()
        }
    }

    BackHandler(enabled = state != null || choosing) { leave() }
    val title = when (state) {
        is ImportState.Reviewing -> Strings.backupReviewTitle
        null -> if (choosing) Strings.backupPick else Strings.dataBackupTitle
        else -> Strings.dataBackupTitle
    }

    WtaScreen(title = title, onBack = if (state is ImportState.Working) null else ::leave) {
        AnimatedContent(
            targetState = state,
            contentKey = { it?.javaClass ?: Unit },
            transitionSpec = { (WtaFadeIn togetherWith WtaFadeOut).using(null) },
            modifier = Modifier.fillMaxSize(),
            label = "backupStep"
        ) { step ->
            when (step) {
                null -> if (choosing) {
                    val projects = remember(apps, categories) {
                        val names = categories.associate { it.id to it.name }
                        apps.map { app ->
                            BackupReview.Project(
                                app.id, app.name, app.appType, names[app.categoryId],
                                app.url.takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }
                                    ?.substringBefore('?')?.substringBefore('#')?.substringAfterLast('@'),
                                duplicate = false
                            )
                        }
                    }
                    val selected = remember(selection, projects) {
                        selection.toSet().intersect(projects.mapTo(hashSetOf()) { it.id })
                    }
                    BackupProjectList(
                        projects = projects,
                        selected = selected,
                        onSelection = { selection = it.toLongArray() },
                        onConfirm = { startBackup(selected) },
                        onCancel = ::leave,
                        ready = signingIds != null && !pickerOpen
                    )
                } else {
                    BackupOverview(
                        apps.size, categories.size, lastFull,
                        exportReady = signingIds != null && !pickerOpen,
                        onExport = { startBackup(null) },
                        onChoose = { choosing = true },
                        onImport = {
                            if (!pickerOpen && state == null) {
                                pickerOpen = true
                                try {
                                    open.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
                                } catch (e: Exception) {
                                    pickerOpen = false
                                    pickerError = e
                                }
                            }
                        }
                    )
                }
                is ImportState.Reviewing -> BackupProjectList(
                    projects = step.preview.projects,
                    selected = step.selected,
                    onSelection = model::select,
                    onConfirm = model::confirm,
                    onCancel = model::dismiss,
                    preview = step.preview,
                    filename = document
                )
                is ImportState.Working -> TransferProgress(step, document, model::dismiss)
                is ImportState.Unlocking -> key(step.response) {
                    SigningBackupPasswordDialog(
                        exporting = false,
                        invalidPassword = step.invalid,
                        onConfirm = model::unlock,
                        onDismiss = model::dismiss
                    )
                }
                is ImportState.Exported -> BackupOutcome(
                    filename = document,
                    exported = step.result.getOrNull(),
                    selectedOnly = step.selectedOnly,
                    keysOmitted = step.keysOmitted,
                    error = step.result.exceptionOrNull(),
                    onDone = ::leave
                )
                is ImportState.Finished -> BackupOutcome(
                    filename = document,
                    imported = step.result.getOrNull(),
                    error = step.result.exceptionOrNull(),
                    onRestart = model::restart,
                    onDone = ::leave
                )
            }
        }
    }

    if (askPassword) {
        SigningBackupPasswordDialog(
            exporting = true,
            onConfirm = ::chooseFile,
            onDismiss = {
                askPassword = false
                pending?.let { uri -> scope.launch { model.discardUnfinishedDocument(uri) } }
                pending = null
            },
            onWithoutKeys = if (pending == null) ({
                keysOmitted = true
                chooseFile(null)
            }) else null
        )
    }
    pickerError?.let { error ->
        WtaErrorDialog(Strings.dataBackupTitle, error.message, error) { pickerError = null }
    }
}

@Composable
internal fun backupDate(time: Long): String {
    val locale = Strings.lang.locale
    return remember(time, locale) {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale).format(Date(time))
    }
}

@Composable
private fun BackupOverview(
    count: Int,
    categoryCount: Int,
    lastFull: Long?,
    exportReady: Boolean,
    onExport: () -> Unit,
    onChoose: () -> Unit,
    onImport: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(WtaSpacing.Large),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.SectionGap)
    ) {
        WtaSettingCard(contentPadding = PaddingValues()) {
            Column(
                Modifier.fillMaxWidth().padding(WtaSpacing.Large),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)
            ) {
                BackupHeading(Icons.Outlined.Inventory2, Strings.backupFull)
                Row(horizontalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
                    BackupMetric(Strings.myApps, count, Modifier.weight(1f))
                    BackupMetric(Strings.category, categoryCount, Modifier.weight(1f))
                }
                if (LocalShowDescriptions.current) {
                    Text(Strings.backupFullScope, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
                WtaButton(
                    onClick = onExport, text = Strings.exportData,
                    modifier = Modifier.fillMaxWidth(), enabled = exportReady,
                    leadingIcon = Icons.Outlined.Upload
                )
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                ) {
                    Icon(Icons.Outlined.History, null, Modifier.size(16.dp), tint = colors.onSurfaceVariant)
                    Text(Strings.backupLastFull, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    Text(
                        when (lastFull) {
                            null -> Strings.loading
                            0L -> Strings.backupNever
                            else -> backupDate(lastFull)
                        },
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
            WtaSectionDivider()
            WtaSettingRow(
                title = Strings.backupPick,
                subtitle = if (count == 0) Strings.msgNoApps else Strings.backupPickHint.ifDescriptionsShown(),
                icon = Icons.Outlined.Checklist,
                enabled = count > 0,
                onClick = onChoose
            ) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null)
            }
        }
        WtaSettingCard(contentPadding = PaddingValues(WtaSpacing.Large)) {
            Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
                BackupHeading(Icons.Outlined.Restore, Strings.backupRestore)
                if (LocalShowDescriptions.current) {
                    Text(Strings.backupPreviewHint, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
                WtaButton(
                    onClick = onImport, text = Strings.selectZipFile, modifier = Modifier.fillMaxWidth(),
                    leadingIcon = Icons.Outlined.FolderOpen, variant = WtaButtonVariant.Tonal
                )
            }
        }
        BackupNotice(Strings.backupPrivate)
    }
}

@Composable
private fun BackupHeading(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.titleMediumEmphasized)
    }
}

@Composable
private fun BackupMetric(name: String, count: Int, modifier: Modifier) {
    Surface(modifier, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(horizontal = WtaSpacing.Large, vertical = WtaSpacing.Medium)) {
            Text(count.toString(), style = MaterialTheme.typography.headlineMediumEmphasized)
            Text(name, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
internal fun BackupNotice(message: String, warning: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.Small),
        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
    ) {
        Icon(
            if (warning) Icons.Outlined.WarningAmber else Icons.Outlined.Lock,
            null, Modifier.size(18.dp), tint = if (warning) colors.error else colors.onSurfaceVariant
        )
        Text(message, style = MaterialTheme.typography.bodySmall, color = if (warning) colors.error else colors.onSurfaceVariant)
    }
}

@Composable
private fun TransferProgress(step: ImportState.Working, filename: String?, cancel: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(WtaSpacing.Large),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)
    ) {
        WtaSettingCard(contentPadding = PaddingValues(WtaSpacing.Large)) {
            Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
                BackupHeading(
                    if (step.exporting) Icons.Outlined.Upload else Icons.Outlined.Download,
                    if (step.exporting) Strings.exportData else Strings.importData
                )
                filename?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                TaskProgressBar(step.fraction)
                Row(horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                    Text(
                        step.message, modifier = Modifier.weight(1f),
                        maxLines = 3, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall
                    )
                    step.fraction?.let { Text("${(it * 100).toInt()}%", style = MaterialTheme.typography.labelLarge) }
                }
                if (step.exporting) {
                    WtaButton(onClick = cancel, text = Strings.cancel, variant = WtaButtonVariant.Text)
                }
            }
        }
    }
}

@Composable
private fun BackupOutcome(
    filename: String?,
    error: Throwable?,
    exported: ExportResult? = null,
    selectedOnly: Boolean = false,
    keysOmitted: Boolean = false,
    imported: ImportResult? = null,
    onRestart: () -> Unit = {},
    onDone: () -> Unit
) {
    if (error != null) {
        WtaErrorDialog(Strings.dataBackupTitle, error.message, error, onDismiss = onDone)
        return
    }
    val restart = imported?.localFilesRestored == true
    val incomplete = imported?.let { it.missingProjectFiles || !it.selectedProjects && it.skippedCount > 0 } == true
    val missing = imported?.missingSigningKeys ?: exported?.missingSigningKeys ?: 0
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(WtaSpacing.Large),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.SectionGap)
    ) {
        WtaSettingCard(contentPadding = PaddingValues(WtaSpacing.Large)) {
            Column(
                Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)
            ) {
                BackupHeading(
                    if (incomplete || missing > 0 || keysOmitted) Icons.Outlined.WarningAmber else Icons.Outlined.CheckCircle,
                    if (exported != null) Strings.backupExportComplete else Strings.backupImportComplete
                )
                filename?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                if (exported != null) {
                    Text(if (selectedOnly) Strings.backupProjects else Strings.backupFull, style = MaterialTheme.typography.labelLarge)
                    Text(Strings.backupExportSuccess.format(exported.appCount, exported.resourceCount))
                    if (keysOmitted) BackupNotice(Strings.backupNoKeys, warning = true)
                    if (exported.signingKeyCount > 0) Text("${Strings.backupSigningCount} · ${exported.signingKeyCount}")
                }
                if (imported != null) {
                    Text(
                        if (imported.legacySourceBundle && imported.duplicateCount == 0) {
                            Strings.backupImportLegacySuccess.format(imported.importedCount, imported.totalCount)
                        } else {
                            Strings.selectedBackupImported.format(imported.importedCount, imported.duplicateCount)
                        }
                    )
                    if (!imported.selectedProjects && imported.skippedCount > 0) {
                        BackupNotice(Strings.backupSkipped.format(imported.skippedCount), warning = true)
                    }
                    if (imported.missingProjectFiles) BackupNotice(Strings.backupMissingFiles, warning = true)
                }
                if (missing > 0) BackupNotice(Strings.signingBackupMissingKey, warning = true)
                if (restart) Text(Strings.backupRestartMessage, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (restart) WtaButton(onClick = onRestart, text = Strings.backupRestartNow, modifier = Modifier.fillMaxWidth())
        WtaButton(
            onClick = onDone,
            text = if (restart) Strings.backupRestartLater else Strings.done,
            variant = if (restart) WtaButtonVariant.Tonal else WtaButtonVariant.Primary,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
