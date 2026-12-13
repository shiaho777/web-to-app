package com.webtoapp.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.dao.WebAppSummary
import com.webtoapp.data.home.ProjectNames
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.viewmodel.ProjectNameEditor
import com.webtoapp.util.toFileSizeString

@Composable
internal fun HomeProjectNameDialog(
    editor: ProjectNameEditor,
    apps: List<WebAppSummary>,
    snackbar: SnackbarHostState,
    onEdit: suspend (Long) -> Unit
) {
    val edit by editor.state.collectAsStateWithLifecycle()
    val saved by editor.saved.collectAsStateWithLifecycle()
    LaunchedEffect(saved) {
        val result = saved ?: return@LaunchedEffect
        val message = if (result.duplicate) Strings.projectCopied else Strings.projectRenamed
        val action = snackbar.showSnackbar(
            message.format(result.name),
            actionLabel = if (result.duplicate) Strings.btnEdit else null,
            duration = if (result.duplicate) SnackbarDuration.Long else SnackbarDuration.Short
        )
        if (action == SnackbarResult.ActionPerformed) onEdit(result.id)
        editor.consume(result)
    }
    val request = edit ?: return
    val app = request.app
    val focus = LocalFocusManager.current
    val names = remember(apps, app.id, request.duplicate) {
        ProjectNames(apps.filter { request.duplicate || it.id != app.id }.map { it.name })
    }
    val name = request.name.trim()
    val error = when {
        name.isBlank() -> Strings.pleaseEnterAppName
        names.conflicts(name) -> Strings.projectNameConflict
        else -> request.error
    }
    val allowed = !request.saving && name.isNotEmpty() && !names.conflicts(name) && name != app.name
    fun submit() {
        if (!allowed) return
        focus.clearFocus()
        editor.submit()
    }
    WtaAlertDialog(
        title = if (request.duplicate) Strings.duplicateProject else Strings.renameProject,
        icon = if (request.duplicate) Icons.Outlined.FileCopy else Icons.Outlined.DriveFileRenameOutline,
        onDismissRequest = { if (!request.saving) editor.dismiss() },
        content = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
            ) {
                if (request.saving) {
                    Text(name, style = MaterialTheme.typography.titleSmall)
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(
                        if (request.duplicate) "${Strings.copyingProjectFiles} · ${request.bytes.toFileSizeString()}"
                        else Strings.saving,
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    Text(app.name, style = MaterialTheme.typography.titleSmall)
                    WtaTextField(
                        value = request.name,
                        onValueChange = editor::changeName,
                        label = Strings.labelAppName,
                        modifier = Modifier.fillMaxWidth(),
                        isError = error != null,
                        supportingText = error,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                        trailingIcon = if (request.name.isEmpty()) null else {
                            { WtaIconButton(onClick = { editor.changeName("") }, icon = Icons.Outlined.Close, contentDescription = Strings.clearText) }
                        }
                    )
                    if (request.duplicate && LocalShowDescriptions.current) {
                        Text(Strings.projectCopyHint, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            if (!request.saving) {
                WtaButton(
                    text = if (request.duplicate) Strings.duplicateProject else Strings.btnSave,
                    size = WtaButtonSize.Small,
                    enabled = allowed,
                    onClick = ::submit
                )
            }
        },
        dismissButton = {
            if (!request.saving || request.duplicate) {
                TextButton(onClick = editor::dismiss) { Text(Strings.btnCancel) }
            }
        }
    )
}
