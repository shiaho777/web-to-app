package com.webtoapp.ui.screens

import com.webtoapp.ui.theme.ifDescriptionsShown
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.design.WtaPagedItems
import com.webtoapp.ui.design.WtaTextField
import com.webtoapp.ui.design.wtaSettingAnchor
import android.net.Uri
import com.webtoapp.ui.design.WtaAlertDialog
import com.webtoapp.ui.design.WtaSwitch
import com.webtoapp.ui.design.WtaSettingCard
import com.webtoapp.ui.design.WtaSettingRow
import com.webtoapp.ui.design.WtaLabeledChoices
import com.webtoapp.ui.design.WtaToggleRow
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.script.UserScriptStorage
import com.webtoapp.data.model.*
import com.webtoapp.ui.components.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun UserScriptsSection(
    scripts: List<UserScript>,
    onScriptsChange: (List<UserScript>) -> Unit,
    useCard: Boolean = true
) {
    var showEditorDialog by remember { mutableStateOf(false) }
    var editingScript by remember { mutableStateOf<UserScript?>(null) }
    var editingIndex by remember { mutableIntStateOf(-1) }

    val listContent: @Composable ColumnScope.() -> Unit = {
        WtaSettingRow(
            title = Strings.agentKindUserScript,
            modifier = Modifier.wtaSettingAnchor(Strings.userScripts),
            subtitle = if (scripts.isEmpty()) Strings.userScriptsDesc.ifDescriptionsShown()
                else Strings.scriptEnabled + " · " + scripts.count { it.enabled } + " / " + scripts.size,
            icon = Icons.Outlined.Code,
            onClick = {
                editingScript = null
                editingIndex = -1
                showEditorDialog = true
            }
        ) {
            Icon(
                Icons.Default.Add,
                Strings.addScript,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp).wtaSettingAnchor(Strings.addScript)
            )
        }

        if (scripts.isNotEmpty()) {
            WtaPagedItems(scripts, 4, { it.name }) { index, script ->
                UserScriptItem(
                    script = script,
                    onEdit = {
                        editingScript = script
                        editingIndex = index
                        showEditorDialog = true
                    },
                    onDelete = {
                        onScriptsChange(scripts.filterIndexed { i, _ -> i != index })
                    },
                    onToggle = { enabled ->
                        onScriptsChange(scripts.mapIndexed { i, s ->
                            if (i == index) s.copy(enabled = enabled) else s
                        })
                    }
                )
            }
        }
    }

    if (useCard) {
        WtaSettingCard(content = listContent)
    } else {
        Column(modifier = Modifier.fillMaxWidth(), content = listContent)
    }

    if (showEditorDialog) {
        UserScriptEditorDialog(
            script = editingScript,
            onDismiss = { showEditorDialog = false },
            onSave = { script ->
                if (editingIndex >= 0) {
                    onScriptsChange(scripts.mapIndexed { i, s ->
                        if (i == editingIndex) script else s
                    })
                } else {
                    onScriptsChange(scripts + script)
                }
                showEditorDialog = false
            }
        )
    }
}

@Composable
fun UserScriptItem(
    script: UserScript,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onToggle: (Boolean) -> Unit
) {
    WtaSettingRow(
        title = script.name.ifBlank { Strings.agentKindUserScript },
        subtitle = when (script.runAt) {
            ScriptRunTime.DOCUMENT_START -> Strings.runTimeDocStart
            ScriptRunTime.DOCUMENT_END -> Strings.runTimeDocEnd
            ScriptRunTime.DOCUMENT_IDLE -> Strings.runTimeDocIdle
        },
        onClick = onEdit
    ) {
        WtaSwitch(
            checked = script.enabled,
            onCheckedChange = onToggle
        )
        IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
            Icon(
                Icons.Outlined.Delete,
                Strings.btnDelete,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserScriptEditorDialog(
    script: UserScript?,
    onDismiss: () -> Unit,
    onSave: (UserScript) -> Unit
) {
    var name by remember { mutableStateOf(script?.name ?: "") }
    var code by remember { mutableStateOf(script?.code ?: "") }
    var runAt by remember { mutableStateOf(script?.runAt ?: ScriptRunTime.DOCUMENT_END) }
    var enabled by remember { mutableStateOf(script?.enabled ?: true) }

    var nameError by remember { mutableStateOf(false) }
    var codeError by remember { mutableStateOf(false) }
    var showCodeEditor by remember { mutableStateOf(false) }

    val isEdit = script != null
    val scrollState = rememberScrollState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val linked = UserScriptStorage.isFileReference(code)
    val isLargeCode = code.length > 5000
    var reading by remember { mutableStateOf(false) }
    var readError by remember { mutableStateOf(false) }

    fun openCodeEditor() {
        if (!UserScriptStorage.isFileReference(code)) {
            showCodeEditor = true
            return
        }
        if (reading) return
        reading = true
        readError = false
        scope.launch {
            val loaded = withContext(Dispatchers.IO) { UserScriptStorage.loadScriptCode(context, code) }
            reading = false
            readError = loaded.isEmpty()
            if (!readError) {
                code = loaded
                showCodeEditor = true
            }
        }
    }

    val jsFilePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null || reading) return@rememberLauncherForActivityResult
        reading = true
        readError = false
        scope.launch {
            try {
                val content = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }
                if (content.isNullOrBlank()) {
                    readError = true
                } else {
                    code = content
                    codeError = false
                    if (name.isBlank()) name = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.').orEmpty()
                }
            } catch (e: java.io.IOException) {
                readError = true
            } catch (e: SecurityException) {
                readError = true
            } finally {
                reading = false
            }
        }
    }

    WtaAlertDialog(
        onDismissRequest = onDismiss,
        title = if (isEdit) Strings.editScript else Strings.addScript,
        icon = Icons.Outlined.Code,
        content = {
            Column(
                modifier = Modifier
                    .verticalScroll(scrollState)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {

                WtaTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        nameError = false
                    },
                    label = { Text(Strings.scriptName, modifier = Modifier.wtaSettingAnchor(Strings.scriptName)) },
                    placeholder = { Text(Strings.scriptNamePlaceholder) },
                    singleLine = true,
                    isError = nameError,
                    supportingText = if (nameError) {
                        { Text(Strings.scriptNameRequired, color = MaterialTheme.colorScheme.error) }
                    } else null,
                    modifier = Modifier.fillMaxWidth()
                )

                val phases = listOf(ScriptRunTime.DOCUMENT_START, ScriptRunTime.DOCUMENT_END, ScriptRunTime.DOCUMENT_IDLE)
                Column(Modifier.wtaSettingAnchor(Strings.scriptRunAt), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    WtaLabeledChoices(Strings.editorScriptTime,
                        listOf(Strings.runTimeDocStart, Strings.runTimeDocEnd, Strings.runTimeDocIdle),
                        phases.indexOf(runAt)) { runAt = phases[it] }
                    if (LocalShowDescriptions.current) Text(when (runAt) {
                        ScriptRunTime.DOCUMENT_START -> Strings.runTimeDocStartDesc
                        ScriptRunTime.DOCUMENT_END -> Strings.runTimeDocEndDesc
                        ScriptRunTime.DOCUMENT_IDLE -> Strings.runTimeDocIdleDesc
                    }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                WtaToggleRow(title = Strings.scriptEnabled, checked = enabled, onCheckedChange = { enabled = it })
                Row(Modifier.fillMaxWidth().wtaSettingAnchor(Strings.scriptCode),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("JavaScript", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    IconButton(onClick = { openCodeEditor() }, enabled = !reading) {
                        Icon(Icons.Outlined.OpenInFull, Strings.scriptViewCode)
                    }
                    TextButton(enabled = !reading, onClick = {
                        jsFilePickerLauncher.launch(arrayOf("application/javascript", "application/x-javascript",
                            "text/javascript", "text/plain", "*/*"))
                    }) {
                        Icon(Icons.Outlined.FileOpen, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(Strings.scriptImportFile)
                    }
                }
                if (reading) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (readError) Text(Strings.loadFailed, color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall)
                if (linked || isLargeCode) {
                    Surface(
                        onClick = { openCodeEditor() }, enabled = !reading,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!linked) {
                                val preview = remember(code) { code.take(600).lineSequence().take(5).joinToString("\n") }
                                Text(preview, fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.bodySmall, maxLines = 5, overflow = TextOverflow.Ellipsis)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val info = if (linked) Strings.scriptViewCode else {
                                    val stats = remember(code) { (code.count { it == '\n' } + 1) to code.toByteArray().size }
                                    Strings.scriptFileLoaded.format(stats.first, android.text.format.Formatter.formatShortFileSize(
                                        context, stats.second.toLong()))
                                }
                                Text(info, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary)
                                IconButton(enabled = !reading, onClick = { code = ""; readError = false }) {
                                    Icon(Icons.Outlined.Delete, Strings.scriptClearCode)
                                }
                            }
                        }
                    }
                } else {
                    WtaTextField(
                        value = code, onValueChange = { code = it; codeError = false; readError = false },
                        placeholder = Strings.scriptCodePlaceholder,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        minLines = 4, maxLines = 9, isError = codeError, enabled = !reading,
                        supportingText = if (codeError) Strings.scriptCodeRequired else null,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(enabled = !reading, onClick = {
                nameError = name.isBlank()
                codeError = code.isBlank()
                if (!nameError && !codeError) {
                    onSave(UserScript(name = name, code = code, enabled = enabled, runAt = runAt))
                }
            }) { Text(Strings.btnSave) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(Strings.btnCancel)
            }
        }
    )

    if (showCodeEditor) {
        WtaCodeEditorDialog(
            language = "JavaScript",
            initialContent = code,
            placeholder = Strings.scriptCodePlaceholder,
            onSave = { edited ->
                code = edited
                codeError = false
                showCodeEditor = false
            },
            onDismiss = { showCodeEditor = false }
        )
    }
}
