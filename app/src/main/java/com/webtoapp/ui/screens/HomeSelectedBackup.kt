package com.webtoapp.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.dao.WebAppSummary
import com.webtoapp.ui.components.SigningBackupPasswordDialog
import com.webtoapp.ui.components.WtaErrorDialog
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.viewmodel.BackupState
import com.webtoapp.ui.viewmodel.SelectedProjectBackup
import kotlinx.coroutines.CancellationException

@Composable
internal fun HomeSelectedBackup(
    model: SelectedProjectBackup,
    ids: Set<Long>,
    apps: List<WebAppSummary>,
    onDismiss: () -> Unit
) {
    val state by model.state.collectAsStateWithLifecycle()
    var signing by rememberSaveable { mutableStateOf(false) }
    var keyRequested by rememberSaveable { mutableStateOf(false) }
    var password by remember { mutableStateOf<String?>(null) }
    var pending by rememberSaveable { mutableStateOf<Uri?>(null) }
    var pickerError by remember { mutableStateOf<Exception?>(null) }
    val needsKeys by produceState<Boolean?>(null, ids) {
        try {
            value = model.hasSigningProjects(ids)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            pickerError = e
        }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val secret = password
        password = null
        if (uri != null) {
            if (keyRequested && secret == null) {
                pending = uri
                signing = true
            } else model.write(ids, uri, secret)
        }
    }
    fun chooseFile(secret: String?) {
        signing = false
        val target = pending
        pending = null
        if (target != null) {
            model.write(ids, target, secret)
            return
        }
        keyRequested = secret != null
        password = secret
        try {
            launcher.launch(model.filename())
        } catch (e: Exception) {
            password = null
            pickerError = e
        }
    }
    if (signing) {
        SigningBackupPasswordDialog(
            exporting = true,
            onConfirm = ::chooseFile,
            onDismiss = {
                signing = false
                pending = null
            },
            onWithoutKeys = if (pending == null) ({ chooseFile(null) }) else null
        )
        return
    }
    val current = state
    val failure = (current as? BackupState.Failed)?.reason ?: pickerError
    if (failure != null) {
        WtaErrorDialog(Strings.selectedBackupTitle, failure.message, failure) {
            pickerError = null
            model.dismiss()
        }
        return
    }
    fun close() {
        if (current != null) model.dismiss()
        if (current !is BackupState.Writing) onDismiss()
    }
    val selected = remember(ids, apps) { apps.filter { it.id in ids } }
    WtaAlertDialog(
        onDismissRequest = { if (current !is BackupState.Writing) close() },
        icon = if (current is BackupState.Saved) Icons.Outlined.CheckCircle else Icons.Outlined.Archive,
        title = Strings.selectedBackupTitle,
        confirmButton = {
            when (current) {
                null -> WtaButton(
                    onClick = { if (needsKeys == true) signing = true else chooseFile(null) },
                    text = Strings.exportData,
                    enabled = needsKeys != null && selected.size == ids.size && ids.isNotEmpty(),
                    size = WtaButtonSize.Small
                )
                is BackupState.Writing -> TextButton(onClick = ::close) { Text(Strings.btnCancel) }
                else -> WtaButton(onClick = ::close, text = Strings.done, size = WtaButtonSize.Small)
            }
        },
        dismissButton = {
            if (current == null) TextButton(onClick = ::close) { Text(Strings.btnCancel) }
        },
        content = {
            when (current) {
                is BackupState.Writing -> {
                    LinearProgressIndicator(progress = { current.percent / 100f }, modifier = Modifier.fillMaxWidth())
                    Text("${current.percent}% · ${current.message}", style = MaterialTheme.typography.bodyMedium)
                }
                is BackupState.Saved -> {
                    val result = current.result
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
                        Text(Strings.backupExportSuccess.format(result.appCount, result.resourceCount))
                        if (result.missingSigningKeys > 0) {
                            WtaStatusBanner(Strings.signingBackupMissingKey, tone = WtaStatusTone.Warning)
                        } else if (current.requestedKeys && result.signingKeyCount == 0) {
                            WtaStatusBanner(Strings.signingBackupNoKeys, tone = WtaStatusTone.Warning)
                        }
                    }
                }
                else -> {
                    val descriptions = LocalShowDescriptions.current
                    LazyColumn(
                        Modifier.fillMaxWidth().heightIn(max = 400.dp),
                        verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
                    ) {
                        if (descriptions) item {
                            Text(Strings.selectedBackupScope, style = MaterialTheme.typography.bodyMedium)
                        }
                        item { WtaStatusBanner(Strings.selectedBackupPrivacy, tone = WtaStatusTone.Warning, messageMaxLines = Int.MAX_VALUE) }
                        item {
                            Text(Strings.selectedCount2.format(ids.size), style = MaterialTheme.typography.titleSmall)
                            if (selected.size != ids.size) Text(Strings.appNotFound, color = MaterialTheme.colorScheme.error)
                        }
                        items(selected, key = { it.id }) { app ->
                            Text("${app.name} · ${app.appType.homeTypePresentation().second}", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    )
}
