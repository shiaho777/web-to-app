package com.webtoapp.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.LibraryAddCheck
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.data.repository.ConfigTemplateStore
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

private fun relativeCreatedAt(createdAt: Long): String =
    android.text.format.DateUtils.getRelativeTimeSpanString(
        createdAt,
        System.currentTimeMillis(),
        TimeUnit.MINUTES.toMillis(1)
    ).toString()

@Composable
fun ConfigTemplateMenuButton(
    config: WebViewConfig,
    snackbarHostState: SnackbarHostState,
    onApplyConfig: (WebViewConfig) -> Unit
) {
    val context = LocalContext.current
    var templates by remember { mutableStateOf(emptyList<ConfigTemplateStore.ConfigTemplate>()) }
    var pending by remember { mutableStateOf(false) }

    var menuOpen by remember { mutableStateOf(false) }
    var saveDialogOpen by remember { mutableStateOf(false) }
    var manageOpen by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<ConfigTemplateStore.ConfigTemplate?>(null) }
    var renameText by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    var pendingExport by remember { mutableStateOf<ConfigTemplateStore.ConfigTemplate?>(null) }

    fun <T> accessTemplates(action: () -> T, complete: (T) -> Unit) {
        if (pending) return
        pending = true
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) { action() }
                complete(result)
            } finally {
                pending = false
            }
        }
    }

    fun notify(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val template = pendingExport
        pendingExport = null
        if (uri == null || template == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(
                            ConfigTemplateStore.encode(template).toByteArray(Charsets.UTF_8)
                        )
                    } ?: error("no stream")
                }.isSuccess
            }
            notify(if (ok) Strings.templateExported else Strings.templateExportFailed)
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        accessTemplates({
            runCatching {
                val text = context.contentResolver.openInputStream(uri)
                    ?.use { it.readBytes() }
                    ?.toString(Charsets.UTF_8)
                    ?: return@runCatching null
                ConfigTemplateStore.importJson(context, text)
            }.getOrNull()
        }) { imported ->
            if (imported == null) {
                notify(Strings.templateImportFailed)
            } else {
                onApplyConfig(imported.webViewConfig)
                notify(Strings.templateImported(imported.name))
            }
        }
    }

    fun exportTemplate(template: ConfigTemplateStore.ConfigTemplate) {
        pendingExport = template
        val safe = template.name.replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { "config" }
        exportLauncher.launch("$safe.wta-config.json")
    }

    Box {
        IconButton(enabled = !pending, onClick = {
            accessTemplates({ ConfigTemplateStore.list(context) }) { loaded ->
                templates = loaded
                menuOpen = true
            }
        }) {
            Icon(
                Icons.Outlined.LibraryAddCheck,
                contentDescription = Strings.configTemplates
            )
        }
        WtaDropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false }
        ) {
            WtaDropdownMenuItem(
                text = Strings.templateSaveAs,
                leadingIcon = Icons.Outlined.Save,
                onClick = {
                    menuOpen = false
                    saveDialogOpen = true
                }
            )
            WtaDropdownMenuItem(
                text = Strings.templateExportCurrent,
                leadingIcon = Icons.Outlined.FileDownload,
                onClick = {
                    menuOpen = false
                    exportTemplate(
                        ConfigTemplateStore.ConfigTemplate(
                            name = "Current",
                            createdAt = System.currentTimeMillis(),
                            webViewConfig = config
                        )
                    )
                }
            )
            WtaDropdownMenuItem(
                text = Strings.templateImport,
                leadingIcon = Icons.Outlined.FileUpload,
                onClick = {
                    menuOpen = false
                    importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                }
            )
            if (templates.isNotEmpty()) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                if (LocalShowDescriptions.current) {
                    Text(
                        Strings.templateApplyHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                    )
                }
                templates.forEach { template ->
                    WtaDropdownMenuItem(
                        text = template.name,
                        leadingIcon = Icons.Outlined.LibraryAddCheck,
                        onClick = {
                            menuOpen = false
                            onApplyConfig(template.webViewConfig)
                            notify(Strings.templateApplied(template.name))
                        }
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                WtaDropdownMenuItem(
                    text = Strings.templateManage,
                    leadingIcon = Icons.Outlined.Tune,
                    onClick = {
                        menuOpen = false
                        manageOpen = true
                    }
                )
            }
        }
    }

    if (saveDialogOpen) {
        var name by remember { mutableStateOf("") }
        var saveFailed by remember { mutableStateOf(false) }
        val trimmed = name.trim()
        val nameExists = trimmed.isNotEmpty() && templates.any {
            it.name.equals(trimmed, ignoreCase = true)
        }
        WtaAlertDialog(
            onDismissRequest = { if (!pending) saveDialogOpen = false },
            icon = Icons.Outlined.LibraryAddCheck,
            title = Strings.templateSaveAs,
            content = {
                Column {
                    if (LocalShowDescriptions.current) {
                        Text(
                            Strings.configTemplatesDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                    WtaTextField(
                        value = name,
                        readOnly = pending,
                        isError = saveFailed,
                        onValueChange = {
                            if (it.length <= 40) name = it
                            saveFailed = false
                        },
                        label = { Text(Strings.templateNameLabel) },
                        singleLine = true,
                        supportingText = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    when {
                                        saveFailed -> Strings.saveFailed
                                        nameExists -> Strings.templateOverwriteHint
                                        else -> ""
                                    },
                                    color = if (saveFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary
                                )
                                Text(
                                    "${name.length}/40",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = trimmed.isNotEmpty() && !pending,
                    onClick = {
                        accessTemplates({ ConfigTemplateStore.save(context, trimmed, config) }) { saved ->
                            if (saved) {
                                saveDialogOpen = false
                                notify(Strings.templateSaved(trimmed))
                            } else {
                                saveFailed = true
                            }
                        }
                    }
                ) { Text(Strings.btnSave) }
            },
            dismissButton = {
                TextButton(enabled = !pending, onClick = { saveDialogOpen = false }) { Text(Strings.cancel) }
            }
        )
    }

    if (manageOpen) {
        Dialog(
            onDismissRequest = { manageOpen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            WtaCard(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .fillMaxHeight(0.6f),
                tone = WtaCardTone.Surface,
                contentPadding = PaddingValues(0.dp),
                shape = RoundedCornerShape(WtaRadius.Card)
            ) {
                Column {
                    TopAppBar(
                        title = { Text(Strings.templateManage) },
                        navigationIcon = {
                            IconButton(onClick = { manageOpen = false }) {
                                Icon(Icons.Outlined.Close, Strings.close)
                            }
                        }
                    )

                    if (templates.isEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Outlined.LibraryAddCheck,
                                null,
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.outline
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                Strings.templateEmpty,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        val motion = MaterialTheme.motionScheme
                        val fade = motion.fastEffectsSpec<Float>()
                        val placement = motion.defaultSpatialSpec<IntOffset>()
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(templates, key = { it.name }) { template ->
                                WtaCard(
                                    modifier = Modifier.animateItem(fade, placement, fade),
                                    enabled = !pending,
                                    onClick = {
                                        manageOpen = false
                                        onApplyConfig(template.webViewConfig)
                                        notify(Strings.templateApplied(template.name))
                                    },
                                    tone = WtaCardTone.Surface
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = MaterialTheme.shapes.small,
                                            color = MaterialTheme.colorScheme.primaryContainer
                                        ) {
                                            Icon(
                                                Icons.Outlined.LibraryAddCheck,
                                                null,
                                                modifier = Modifier.padding(8.dp).size(20.dp),
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                template.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                relativeCreatedAt(template.createdAt),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(enabled = !pending, onClick = { exportTemplate(template) }) {
                                            Icon(
                                                Icons.Outlined.FileDownload,
                                                contentDescription = Strings.templateExport,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(enabled = !pending, onClick = {
                                            renameTarget = template
                                            renameText = template.name
                                        }) {
                                            Icon(
                                                Icons.Outlined.DriveFileRenameOutline,
                                                contentDescription = Strings.templateRename,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(enabled = !pending, onClick = {
                                            accessTemplates({
                                                val deleted = ConfigTemplateStore.delete(context, template.name)
                                                deleted to ConfigTemplateStore.list(context)
                                            }) { (deleted, updated) ->
                                                templates = updated
                                                if (!deleted) notify(Strings.deleteFailed)
                                            }
                                        }) {
                                            Icon(
                                                Icons.Outlined.Delete,
                                                contentDescription = Strings.delete,
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    renameTarget?.let { target ->
        var renameError by remember(target) { mutableStateOf<String?>(null) }
        WtaAlertDialog(
            onDismissRequest = { if (!pending) renameTarget = null },
            title = Strings.templateRename,
            content = {
                WtaTextField(
                    value = renameText,
                    readOnly = pending,
                    onValueChange = {
                        if (it.length <= 40) renameText = it
                        renameError = null
                    },
                    label = { Text(Strings.templateNameLabel) },
                    singleLine = true,
                    isError = renameError != null,
                    supportingText = {
                        renameError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    }
                )
            },
            confirmButton = {
                TextButton(
                    enabled = renameText.isNotBlank() && !pending,
                    onClick = {
                        val newName = renameText.trim()
                        accessTemplates({
                            val renamed = ConfigTemplateStore.rename(context, target.name, newName)
                            renamed to ConfigTemplateStore.list(context)
                        }) { (renamed, updated) ->
                            templates = updated
                            when {
                                renamed -> renameTarget = null
                                updated.any { it.name != target.name && it.name.equals(newName, ignoreCase = true) } ->
                                    renameError = Strings.templateOverwriteHint
                                else -> renameError = Strings.saveFailed
                            }
                        }
                    }
                ) { Text(Strings.btnSave) }
            },
            dismissButton = {
                TextButton(enabled = !pending, onClick = { renameTarget = null }) { Text(Strings.cancel) }
            }
        )
    }
}
