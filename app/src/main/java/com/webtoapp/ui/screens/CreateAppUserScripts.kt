package com.webtoapp.ui.screens

import com.webtoapp.ui.design.WtaButton
import com.webtoapp.ui.design.WtaButtonVariant
import com.webtoapp.ui.design.WtaRadius
import com.webtoapp.ui.design.WtaTextField
import com.webtoapp.ui.design.wtaSettingAnchor
import android.net.Uri
import com.webtoapp.ui.design.WtaAlertDialog
import com.webtoapp.ui.design.WtaSwitch
import com.webtoapp.ui.design.WtaSettingCard
import com.webtoapp.ui.design.WtaSettingRow
import com.webtoapp.ui.design.WtaSectionDivider
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.script.UserScriptStorage
import com.webtoapp.data.model.*
import com.webtoapp.ui.components.*
import androidx.compose.ui.graphics.Color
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
            title = Strings.userScripts,
            subtitle = if (scripts.isEmpty()) Strings.userScriptsDesc
            else "${scripts.size} ${Strings.userScriptsDesc}",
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
                modifier = Modifier.size(20.dp)
            )
        }

        if (scripts.isNotEmpty()) {
            scripts.forEachIndexed { index, script ->
                WtaSectionDivider()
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
        title = script.name.ifBlank { Strings.userScripts },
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
    var runAtExpanded by remember { mutableStateOf(false) }

    var nameError by remember { mutableStateOf(false) }
    var codeError by remember { mutableStateOf(false) }
    var showCodeEditor by remember { mutableStateOf(false) }

    val isEdit = script != null
    val scrollState = rememberScrollState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val largeCodeThreshold = 5000
    val isLargeCode = code.length > largeCodeThreshold

    fun openCodeEditor() {
        if (!UserScriptStorage.isFileReference(code)) {
            showCodeEditor = true
            return
        }
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                UserScriptStorage.loadScriptCode(context, code)
            }
            if (loaded.isEmpty()) return@launch
            code = loaded
            showCodeEditor = true
        }
    }

    val jsFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            try {
                val content = context.contentResolver.openInputStream(it)?.bufferedReader()?.use { r -> r.readText() } ?: ""
                if (content.isNotEmpty()) {
                    code = content
                    codeError = false

                    if (name.isBlank()) {
                        val fileName = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: ""
                        if (fileName.isNotBlank()) name = fileName
                    }
                }
            } catch (e: Exception) { android.util.Log.w("CreateApp", "Failed to read script file", e) }
        }
    }

    WtaAlertDialog(
        onDismissRequest = onDismiss,
        title = if (isEdit) Strings.editScript else Strings.addScript,
        content = {
            Column(
                modifier = Modifier
                    .verticalScroll(scrollState)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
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

                ExposedDropdownMenuBox(
                    expanded = runAtExpanded,
                    onExpandedChange = { runAtExpanded = it }
                ) {
                    WtaTextField(
                        value = when (runAt) {
                            ScriptRunTime.DOCUMENT_START -> Strings.runTimeDocStart
                            ScriptRunTime.DOCUMENT_END -> Strings.runTimeDocEnd
                            ScriptRunTime.DOCUMENT_IDLE -> Strings.runTimeDocIdle
                        },
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(Strings.scriptRunAt, modifier = Modifier.wtaSettingAnchor(Strings.scriptRunAt)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = runAtExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor()
                    )

                    ExposedDropdownMenu(
                        expanded = runAtExpanded,
                        onDismissRequest = { runAtExpanded = false }
                    ) {
                        ScriptRunTime.values().forEach { time ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(when (time) {
                                            ScriptRunTime.DOCUMENT_START -> Strings.runTimeDocStart
                                            ScriptRunTime.DOCUMENT_END -> Strings.runTimeDocEnd
                                            ScriptRunTime.DOCUMENT_IDLE -> Strings.runTimeDocIdle
                                        })
                                        Text(
                                            text = when (time) {
                                                ScriptRunTime.DOCUMENT_START -> Strings.runTimeDocStartDesc
                                                ScriptRunTime.DOCUMENT_END -> Strings.runTimeDocEndDesc
                                                ScriptRunTime.DOCUMENT_IDLE -> Strings.runTimeDocIdleDesc
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                onClick = {
                                    runAt = time
                                    runAtExpanded = false
                                },
                                leadingIcon = {
                                    if (time == runAt) {
                                        Icon(
                                            Icons.Default.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(Strings.scriptEnabled, modifier = Modifier.wtaSettingAnchor(Strings.scriptEnabled), style = MaterialTheme.typography.bodyMedium)
                    WtaSwitch(
                        checked = enabled,
                        onCheckedChange = { enabled = it }
                    )
                }

                WtaButton(
                    variant = WtaButtonVariant.Outlined,
                    onClick = {
                        jsFilePickerLauncher.launch(arrayOf(
                            "application/javascript",
                            "application/x-javascript",
                            "text/javascript",
                            "text/plain",
                            "*/*"
                        ))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.Outlined.FileOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(Strings.scriptImportFile)
                }

                if (isLargeCode) {

                    val lineCount = code.count { it == '\n' } + 1
                    val sizeText = if (code.length > 1024) "%.1f KB".format(code.length / 1024f) else "${code.length} B"
                    val preview = code.lineSequence().take(6).joinToString("\n")

                    OutlinedCard(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = Strings.scriptFileLoaded.format(lineCount, sizeText),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                color = if (com.webtoapp.ui.theme.LocalIsDarkTheme.current) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(WtaRadius.SmallBadge),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(WtaRadius.SmallBadge))
                                    .clickable(onClickLabel = Strings.scriptViewCode) { openCodeEditor() }
                            ) {
                                Text(
                                    text = preview + if (lineCount > 6) "\n..." else "",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 8,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                            WtaButton(
                                variant = WtaButtonVariant.Outlined,
                                onClick = { openCodeEditor() },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    Icons.Outlined.Code,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(Strings.scriptViewCode, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            TextButton(
                                onClick = { code = "" },
                                modifier = Modifier.align(Alignment.End),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    Strings.scriptClearCode,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                } else {

                    WtaTextField(
                        value = code,
                        onValueChange = {
                            code = it
                            codeError = false
                        },
                        label = { Text(Strings.scriptCode, modifier = Modifier.wtaSettingAnchor(Strings.scriptCode)) },
                        placeholder = { Text(Strings.scriptCodePlaceholder) },
                        minLines = 6,
                        maxLines = 12,
                        isError = codeError,
                        supportingText = if (codeError) {
                            { Text(Strings.scriptCodeRequired, color = MaterialTheme.colorScheme.error) }
                        } else null,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (code.isNotBlank()) {
                        WtaButton(
                            variant = WtaButtonVariant.Outlined,
                            onClick = { openCodeEditor() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                Icons.Outlined.Code,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(Strings.scriptViewCode, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    nameError = name.isBlank()
                    codeError = code.isBlank()

                    if (!nameError && !codeError) {
                        onSave(UserScript(
                            name = name,
                            code = code,
                            enabled = enabled,
                            runAt = runAt
                        ))
                    }
                }
            ) {
                Text(Strings.btnSave)
            }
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
