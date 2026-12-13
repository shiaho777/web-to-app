package com.webtoapp.ui.components

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalDensity
import com.webtoapp.ui.design.WtaSpacing
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.webtoapp.data.repository.WebAppRepository
import org.koin.java.KoinJavaComponent
import com.webtoapp.core.backup.DataBackupManager
import com.webtoapp.core.backup.PerAppSigningBackup
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.webtoapp.ui.viewmodel.BackupImport
import com.webtoapp.ui.viewmodel.ImportState
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.WtaAlertDialog
import com.webtoapp.ui.design.WtaButton
import com.webtoapp.ui.design.WtaButtonSize
import com.webtoapp.ui.design.WtaButtonVariant
import com.webtoapp.ui.design.WtaMotion
import com.webtoapp.ui.design.WtaStatusBanner
import com.webtoapp.ui.design.WtaStatusTone
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.ifDescriptionsShown
import kotlinx.coroutines.launch

@Composable
internal fun DataBackupDialog(model: BackupImport, onDismiss: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    WtaAlertDialog(
        onDismissRequest = { if (state == null) onDismiss() },
        icon = Icons.Outlined.Inventory2,
        title = Strings.dataBackupTitle,
        confirmButton = {
            WtaButton(
                onClick = onDismiss,
                enabled = state == null,
                text = Strings.close,
                variant = WtaButtonVariant.Text,
                size = WtaButtonSize.Medium
            )
        },
        content = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                Strings.selectedBackupHelp.ifDescriptionsShown()?.let { desc ->
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DataBackupControls(model, state)
            }
        }
    )
}

@Composable
private fun ColumnScope.DataBackupControls(model: BackupImport, state: ImportState?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val backupManager = remember { DataBackupManager(context) }
    val repository = remember { KoinJavaComponent.get<WebAppRepository>(WebAppRepository::class.java) }

    var isExporting by remember { mutableStateOf(false) }
    var progressMessage by remember { mutableStateOf("") }
    var imported by rememberSaveable { mutableStateOf<Int?>(null) }
    var duplicates by rememberSaveable { mutableStateOf(0) }
    var errorThrowable by remember { mutableStateOf<Throwable?>(null) }
    var errorScope by remember { mutableStateOf("") }
    var showRestartDialog by remember { mutableStateOf(false) }
    var showLegacyMissingFilesDialog by remember { mutableStateOf(false) }
    var chooseSigningBackup by remember { mutableStateOf(false) }
    var exportPassword by remember { mutableStateOf<String?>(null) }
    var exportWithKeys by rememberSaveable { mutableStateOf(false) }
    var pendingExportUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var missingSigningKeys by rememberSaveable { mutableStateOf(0) }
    val apps by repository.allWebApps.collectAsState(initial = emptyList())
    val hasSigningProjects = apps.any {
        it.apkExportConfig?.let { config ->
            config.perAppSigningEnabled || config.publishedPerAppSigning != null
        } == true
    }
    val isBusy = isExporting || state != null
    val message = (state as? ImportState.Working)?.message ?: progressMessage

    fun writeBackup(uri: Uri, password: String?) {
        scope.launch {
            imported = null
            isExporting = true
            val result = backupManager.exportAllData(
                repository = repository,
                outputUri = uri,
                signingPassword = password,
                onProgress = { _, _, message -> progressMessage = message }
            )
            isExporting = false
            progressMessage = ""
            result.onSuccess { exportResult ->
                missingSigningKeys = exportResult.missingSigningKeys
                Toast.makeText(
                    context,
                    if (password != null && exportResult.signingKeyCount == 0 && missingSigningKeys == 0) {
                        Strings.signingBackupNoKeys
                    } else {
                        Strings.backupExportSuccess.format(exportResult.appCount, exportResult.resourceCount)
                    },
                    Toast.LENGTH_LONG
                ).show()
            }.onFailure { e ->
                errorScope = "Data backup export"
                errorThrowable = e
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        val password = exportPassword
        val keysRequested = exportWithKeys
        exportPassword = null
        exportWithKeys = false
        if (uri != null) {
            if (keysRequested && password == null) {
                pendingExportUri = uri
            } else {
                writeBackup(uri, password)
            }
        }
    }

    LaunchedEffect(state) {
        if (state is ImportState.Finished) {
            state.result.onSuccess { importResult ->
                if (importResult.selectedProjects) {
                    imported = importResult.importedCount
                    duplicates = importResult.duplicateCount
                } else Toast.makeText(
                    context,
                    if (importResult.legacySourceBundle) {
                        Strings.backupImportLegacySuccess.format(
                            importResult.importedCount,
                            importResult.totalCount
                        )
                    } else if (importResult.duplicateCount > 0) {
                        Strings.backupImportSuccessDupes.format(
                            importResult.importedCount,
                            importResult.totalCount,
                            importResult.duplicateCount
                        )
                    } else {
                        Strings.backupImportSuccess.format(
                            importResult.importedCount,
                            importResult.totalCount
                        )
                    },
                    Toast.LENGTH_LONG
                ).show()
                missingSigningKeys = importResult.missingSigningKeys
                showLegacyMissingFilesDialog = importResult.missingProjectFiles
                showRestartDialog = importResult.localFilesRestored
            }.onFailure { error ->
                errorScope = "Data backup import"
                errorThrowable = error
            }
            model.dismiss()
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            imported = null
            missingSigningKeys = 0
            model.open(uri)
        }
    }

    if (chooseSigningBackup) {
        SigningBackupPasswordDialog(
            exporting = true,
            onConfirm = { password ->
                chooseSigningBackup = false
                exportPassword = password
                exportWithKeys = true
                exportLauncher.launch(backupManager.generateBackupFileName())
            },
            onDismiss = { chooseSigningBackup = false },
            onWithoutKeys = {
                chooseSigningBackup = false
                exportLauncher.launch(backupManager.generateBackupFileName())
            }
        )
    }

    pendingExportUri?.let { uri ->
        SigningBackupPasswordDialog(
            exporting = true,
            onConfirm = { password ->
                pendingExportUri = null
                writeBackup(uri, password)
            },
            onDismiss = { pendingExportUri = null }
        )
    }

    when (state) {
        is ImportState.Reviewing -> BackupReviewDialog(model, state)
        is ImportState.Unlocking -> SigningBackupPasswordDialog(
            exporting = false,
            invalidPassword = state.invalid,
            onConfirm = model::unlock,
            onDismiss = model::dismiss
        )
        else -> Unit
    }

    errorThrowable?.let { err ->
        WtaErrorDialog(
            scope = errorScope,
            message = err.message,
            throwable = err,
            onDismiss = { errorThrowable = null }
        )
    }

    if (showRestartDialog) {
        com.webtoapp.ui.design.WtaAlertDialog(
            onDismissRequest = { showRestartDialog = false },
            icon = Icons.Outlined.RestartAlt,
            title = Strings.backupRestartTitle,
            text = if (missingSigningKeys > 0) {
                Strings.signingBackupMissingKey + "\n\n" + Strings.backupRestartMessage
            } else Strings.backupRestartMessage,
            confirmButton = {
                WtaButton(
                    onClick = {
                        showRestartDialog = false
                        backupManager.scheduleAppRestart()
                    },
                    text = Strings.backupRestartNow,
                    variant = WtaButtonVariant.Primary,
                    size = WtaButtonSize.Medium
                )
            },
            dismissButton = {
                WtaButton(
                    onClick = { showRestartDialog = false },
                    text = Strings.backupRestartLater,
                    variant = WtaButtonVariant.Text,
                    size = WtaButtonSize.Medium
                )
            }
        )
    }

    if (showLegacyMissingFilesDialog) {
        com.webtoapp.ui.design.WtaAlertDialog(
            onDismissRequest = { showLegacyMissingFilesDialog = false },
            icon = Icons.Outlined.Inventory2,
            title = Strings.dataBackupTitle,
            text = Strings.backupImportLegacyMissingFiles,
            confirmButton = {
                WtaButton(
                    onClick = { showLegacyMissingFilesDialog = false },
                    text = Strings.close,
                    variant = WtaButtonVariant.Primary,
                    size = WtaButtonSize.Medium
                )
            }
        )
    }

    AnimatedVisibility(
        visible = isExporting || state is ImportState.Working,
        enter = fadeIn(WtaMotion.enterTween()),
        exit = fadeOut(WtaMotion.exitTween())
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                gapSize = ProgressIndicatorDefaults.LinearIndicatorTrackGapSize
            )
            if (message.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(14.dp))
        }
    }

    Spacer(Modifier.height(12.dp))
    WtaStatusBanner(
        message = Strings.dataBackupUninstallWarning,
        tone = WtaStatusTone.Warning
    )
    Spacer(Modifier.height(12.dp))

    @Composable
    fun buttons(modifier: Modifier) {
        WtaButton(
            onClick = {
                if (hasSigningProjects) {
                    chooseSigningBackup = true
                } else {
                    exportLauncher.launch(backupManager.generateBackupFileName())
                }
            },
            text = Strings.exportData,
            variant = WtaButtonVariant.Outlined,
            enabled = !isBusy,
            leadingIcon = Icons.Outlined.Upload,
            modifier = modifier
        )
        WtaButton(
            onClick = { importLauncher.launch(arrayOf("application/zip")) },
            text = Strings.importData,
            enabled = !isBusy,
            leadingIcon = Icons.Outlined.Download,
            modifier = modifier
        )
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 252.dp * LocalDensity.current.fontScale) {
            Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                buttons(Modifier.fillMaxWidth())
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                buttons(Modifier.weight(1f))
            }
        }
    }

    imported?.let { count ->
        Spacer(Modifier.height(WtaSpacing.ContentGap))
        WtaStatusBanner(
            message = Strings.selectedBackupImported.format(count, duplicates),
            tone = if (count > 0) WtaStatusTone.Success else WtaStatusTone.Info,
            messageMaxLines = Int.MAX_VALUE
        )
    }

    if (missingSigningKeys > 0) {
        Spacer(Modifier.height(12.dp))
        WtaStatusBanner(
            message = Strings.signingBackupMissingKey,
            tone = WtaStatusTone.Warning
        )
    }

    AnimatedVisibility(
        visible = imported == null && !isBusy && LocalShowDescriptions.current,
        enter = fadeIn(WtaMotion.enterTween()),
        exit = fadeOut(WtaMotion.exitTween())
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Spacer(Modifier.height(12.dp))
            WtaStatusBanner(
                message = Strings.backupFullWarning,
                messageMaxLines = Int.MAX_VALUE,
                tone = WtaStatusTone.Info
            )
        }
    }
}

@Composable
internal fun SigningBackupPasswordDialog(
    exporting: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    invalidPassword: Boolean = false,
    onWithoutKeys: (() -> Unit)? = null
) {
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var showInvalidPassword by remember(invalidPassword) { mutableStateOf(invalidPassword) }
    val ready = if (exporting) {
        password.length >= PerAppSigningBackup.MIN_PASSWORD_LENGTH &&
            password.isNotBlank() && confirmation == password
    } else password.isNotBlank()

    WtaAlertDialog(
        onDismissRequest = onDismiss,
        title = if (exporting) Strings.signingBackupTitle else Strings.signingBackupUnlock,
        confirmButton = {
            WtaButton(
                onClick = { onConfirm(password) },
                text = if (exporting) Strings.signingBackupExport else Strings.importData,
                enabled = ready
            )
        },
        dismissButton = {
            WtaButton(
                onClick = onWithoutKeys ?: onDismiss,
                text = if (onWithoutKeys != null) Strings.signingBackupWithoutKeys else Strings.cancel,
                variant = WtaButtonVariant.Text
            )
        },
        content = {
            if (exporting) {
                Text(Strings.signingBackupPasswordHint, style = MaterialTheme.typography.bodyMedium)
            }
            PremiumTextField(
                value = password,
                onValueChange = {
                    password = it
                    showInvalidPassword = false
                },
                label = { Text(Strings.signingBackupPassword) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                isError = showInvalidPassword,
                supportingText = if (showInvalidPassword) {
                    { Text(Strings.signingBackupUnreadable) }
                } else null
            )
            if (exporting) {
                PremiumTextField(
                    value = confirmation,
                    onValueChange = { confirmation = it },
                    label = { Text(Strings.signingBackupConfirmPassword) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    isError = confirmation.isNotEmpty() && confirmation != password
                )
            }
        }
    )
}
