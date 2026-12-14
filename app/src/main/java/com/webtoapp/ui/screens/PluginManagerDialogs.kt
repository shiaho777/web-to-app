package com.webtoapp.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.plugin.*
import com.webtoapp.ui.design.*
import com.webtoapp.ui.plugin.kindLabel
import com.webtoapp.ui.theme.LocalShowDescriptions
import org.json.JSONObject

private val PluginEntryStyle.title: String
    get() = when (this) {
        PluginEntryStyle.TOOLBAR -> Strings.entryStyleToolbar
        PluginEntryStyle.FLOATING_HANDLE -> Strings.entryStyleFloating
        PluginEntryStyle.MENU -> Strings.entryStyleMenu
    }

private val PluginPanelStyle.title: String
    get() = when (this) {
        PluginPanelStyle.BOTTOM_SHEET -> Strings.panelStyleSheet
        PluginPanelStyle.FLOATING_WINDOW -> Strings.panelStyleWindow
        PluginPanelStyle.FULLSCREEN -> Strings.panelStyleFullscreen
    }

@Composable
private fun PluginIdentity(plugin: Plugin) {
    val context = LocalContext.current
    val id = plugin.chromeExtId.ifBlank { plugin.id }
    WtaSettingRow(
        title = plugin.localizedName(),
        subtitle = listOf(kindLabel(plugin.kind), plugin.versionName, plugin.authorName)
            .filter(String::isNotBlank).joinToString(" · "),
        iconContent = { PluginLibraryIcon(plugin) },
        titleStyle = MaterialTheme.typography.titleMedium,
        showIconPlate = false,
        contentPadding = PaddingValues(0.dp)
    ) {
        if (id.isNotEmpty()) WtaIconButton({ context.copyToClipboard("ID", id) }, Icons.Outlined.ContentCopy, Strings.copy)
    }
    if (LocalShowDescriptions.current && plugin.localizedDescription().isNotBlank()) {
        Text(plugin.localizedDescription(), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun PluginValue(label: String, value: String) {
    if (value.isBlank()) return
    Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        SelectionContainer {
            Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun PluginMetadata(plugin: Plugin, review: PluginImportReview? = null) {
    PluginValue("ID", plugin.chromeExtId.ifBlank { plugin.id })
    PluginValue("URL", plugin.homepage)
    fun PluginMatchRule.label() = when {
        isRegex -> "/$pattern/"
        pattern == "*" || pattern == "<all_urls>" -> Strings.pluginLibraryAllUrls
        else -> pattern
    }
    val included = plugin.matches.filterNot { it.exclude }.map { it.label() }
        .ifEmpty { if (plugin.isScriptPlugin) listOf(Strings.pluginLibraryAllUrls) else emptyList() }
    val excluded = plugin.matches.filter { it.exclude }.map { it.label() }
    PluginValue(Strings.matchRules, included.joinToString("\n"))
    PluginValue(Strings.pluginExcludeMatches, excluded.joinToString("\n"))
    if (plugin.isScriptPlugin) {
        PluginValue(Strings.pluginFieldRunAt, when (plugin.runAt) {
            PluginRunAt.DOCUMENT_START -> Strings.runAtStart
            PluginRunAt.DOCUMENT_END -> Strings.runAtEnd
            PluginRunAt.DOCUMENT_IDLE -> Strings.runAtIdle
        })
    }
    val declared = remember(plugin.manifestJson) {
        if (plugin.manifestJson.isBlank()) emptyList()
        else {
            val manifest = runCatching { JSONObject(plugin.manifestJson) }.getOrNull() ?: return@remember emptyList<String>()
            listOf("permissions", "host_permissions", "optional_permissions", "optional_host_permissions").flatMap { key ->
                val values = manifest.optJSONArray(key) ?: return@flatMap emptyList()
                List(values.length()) { index -> values.optString(index) }
            }
        }
    }
    val permissions = plugin.permissions.map { pluginPermissionLabel(it) } + plugin.gmGrants + declared
    PluginValue(Strings.pluginFieldPermissions, permissions.distinct().joinToString(" · "))
    review?.chrome?.let {
        PluginValue(Strings.contentScripts, it.modules.size.toString())
        if (it.unsupportedPermissions.isNotEmpty()) {
            Text("${Strings.unsupportedApis} · ${it.unsupportedPermissions.joinToString()}", color = MaterialTheme.colorScheme.error)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PluginDetailsSheet(
    plugin: Plugin, links: PluginLinks?, dismiss: () -> Unit, onStyle: () -> Unit,
    onEdit: () -> Unit, onRestore: (() -> Unit)?
) {
    val projects = remember(plugin.id, links) { links?.projects(plugin.id).orEmpty() }
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(
            Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = WtaSpacing.Large, vertical = WtaSpacing.Medium),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
                    PluginIdentity(plugin)
                    if (onRestore != null) {
                        WtaButton(onRestore, Strings.pluginLibraryRestore, Modifier.fillMaxWidth(), leadingIcon = Icons.Outlined.Restore)
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                            WtaButton(onStyle, Strings.pluginHostStyle, Modifier.weight(1f), WtaButtonVariant.Tonal,
                                leadingIcon = Icons.Outlined.Tune)
                            if (plugin.isScriptPlugin) WtaButton(onEdit, Strings.edit, Modifier.weight(1f), leadingIcon = Icons.Outlined.Edit)
                        }
                    }
                    WtaCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(WtaSpacing.Medium)) {
                        Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
                            PluginMetadata(plugin)
                            PluginValue(Strings.pluginHostStyle, "${plugin.entryStyle.title} · ${plugin.panelStyle.title}")
                        }
                    }
                }
            }
            if (onRestore == null) {
                item {
                    Text(if (projects.isEmpty()) Strings.pluginLibraryProjects else "${Strings.pluginLibraryProjects} · ${projects.size}",
                        style = MaterialTheme.typography.titleSmall)
                }
                if (links == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                else if (projects.isEmpty()) item { Text(Strings.pluginLibraryNoProjects, style = MaterialTheme.typography.bodyMedium) }
                else items(projects, key = { it.id }) { project ->
                    WtaSettingRow(project.name, icon = Icons.Outlined.Apps, contentPadding = PaddingValues(0.dp)) {
                        WtaBadge(if (project.pluginIds.all(String::isBlank)) Strings.pluginLibraryAuto else Strings.pluginLibraryExplicit)
                    }
                }
                item {
                    if (LocalShowDescriptions.current) Text(Strings.pluginLibraryScope,
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
internal fun PluginStyleDialog(
    plugin: Plugin, dismiss: () -> Unit, save: (PluginEntryStyle, PluginPanelStyle) -> Unit
) {
    var entry by rememberSaveable(plugin.id) { mutableStateOf(plugin.entryStyle) }
    var panel by rememberSaveable(plugin.id) { mutableStateOf(plugin.panelStyle) }
    WtaAlertDialog(
        onDismissRequest = dismiss, title = Strings.pluginHostStyle, icon = Icons.Outlined.Tune,
        content = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
                Text(plugin.localizedName(), style = MaterialTheme.typography.titleSmall)
                Text(Strings.pluginEntryStyle, style = MaterialTheme.typography.labelLarge)
                WtaSegmentedRow(PluginEntryStyle.entries.map { it.title }, entry.ordinal, { entry = PluginEntryStyle.entries[it] }) { i, _ ->
                    Icon(when (PluginEntryStyle.entries[i]) {
                        PluginEntryStyle.TOOLBAR -> Icons.Outlined.WebAsset
                        PluginEntryStyle.FLOATING_HANDLE -> Icons.Outlined.TouchApp
                        PluginEntryStyle.MENU -> Icons.Outlined.MoreVert
                    }, null)
                }
                Text(Strings.pluginPanelStyleLabel, style = MaterialTheme.typography.labelLarge)
                WtaSegmentedRow(PluginPanelStyle.entries.map { it.title }, panel.ordinal, { panel = PluginPanelStyle.entries[it] }) { i, _ ->
                    Icon(when (PluginPanelStyle.entries[i]) {
                        PluginPanelStyle.BOTTOM_SHEET -> Icons.Outlined.VerticalAlignBottom
                        PluginPanelStyle.FLOATING_WINDOW -> Icons.Outlined.PictureInPicture
                        PluginPanelStyle.FULLSCREEN -> Icons.Outlined.Fullscreen
                    }, null)
                }
            }
        },
        confirmButton = { TextButton({ save(entry, panel) }, enabled = entry != plugin.entryStyle || panel != plugin.panelStyle) { Text(Strings.save) } },
        dismissButton = { TextButton(dismiss) { Text(Strings.btnCancel) } }
    )
}

@Composable
internal fun PluginRemoveDialog(plugin: Plugin, links: PluginLinks?, dismiss: () -> Unit, confirm: () -> Unit) {
    val projects = links?.projects(plugin.id)
    WtaAlertDialog(
        onDismissRequest = dismiss,
        title = if (plugin.builtIn) Strings.pluginHideBuiltInConfirmTitle else Strings.pluginDeleteConfirmTitle,
        icon = if (plugin.builtIn) Icons.Outlined.VisibilityOff else Icons.Outlined.DeleteOutline,
        content = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
                Text(plugin.localizedName(), style = MaterialTheme.typography.titleSmall)
                if (projects == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                else if (projects.isEmpty()) Text(Strings.pluginLibraryNoProjects)
                else {
                    Text(Strings.pluginLibraryImpact)
                    PluginValue("${Strings.pluginLibraryProjects} · ${projects.size}", projects.joinToString("\n") { it.name })
                }
            }
        },
        confirmButton = {
            TextButton(confirm, enabled = links != null) {
                if (plugin.builtIn) Text(Strings.pluginHideBuiltIn)
                else Text(Strings.delete, color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(dismiss) { Text(Strings.btnCancel) } }
    )
}

@Composable
internal fun PluginImportDialog(
    review: PluginImportReview, existing: Plugin?, enabled: Boolean, dismiss: () -> Unit, install: () -> Unit
) {
    WtaAlertDialog(
        onDismissRequest = dismiss, title = Strings.pluginImport, icon = Icons.Outlined.FileOpen,
        content = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
                PluginIdentity(review.plugin)
                if (existing != null) {
                    Text("${Strings.pluginLibraryOverwrite}\n${existing.localizedName()} · ${existing.versionName}",
                        color = MaterialTheme.colorScheme.error)
                }
                Text(Strings.pluginLibraryImportHint, style = MaterialTheme.typography.bodySmall)
                PluginMetadata(review.plugin, review)
            }
        },
        confirmButton = { TextButton(install, enabled = enabled) { Text(if (enabled) Strings.install else Strings.importing) } },
        dismissButton = { TextButton(dismiss, enabled = enabled) { Text(Strings.btnCancel) } }
    )
}
