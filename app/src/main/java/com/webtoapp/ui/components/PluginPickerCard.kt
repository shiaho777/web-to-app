package com.webtoapp.ui.components

import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.ifDescriptionsShown
import com.webtoapp.core.plugin.PluginHostState
import com.webtoapp.ui.plugin.PluginEntriesSheet
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.plugin.Plugin
import com.webtoapp.core.plugin.PluginStore
import com.webtoapp.core.plugin.localizedDescription
import com.webtoapp.core.plugin.localizedName
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.design.*
import com.webtoapp.ui.plugin.kindLabel
import com.webtoapp.ui.plugin.pluginIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun rememberPluginStore(required: Boolean = true): PluginStore? {
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    return produceState<PluginStore?>(null, context, required) {
        if (required && value == null) {
            value = withContext(Dispatchers.IO) { PluginStore.getInstance(context) }
        }
    }.value
}

@Composable
fun PluginPickerCard(
    enabled: Boolean,
    selectedPluginIds: Set<String>,
    onEnabledChange: (Boolean) -> Unit,
    onPluginIdsChange: (Set<String>) -> Unit,
    hidePluginFloatingButton: Boolean,
    onHidePluginFloatingButtonChange: (Boolean) -> Unit,
    sitesUseOwnConfig: Boolean = false,
) {
    val visible = wtaSettingChildrenVisible(Strings.pluginsTitle, enabled)
    val store = rememberPluginStore(visible)
    val installed = store?.plugins?.collectAsStateWithLifecycle()?.value.orEmpty()
    val builtIns = store?.builtInPlugins?.collectAsStateWithLifecycle()?.value.orEmpty()
    val all = remember(installed, builtIns) { (installed + builtIns).distinctBy { it.id } }
    val byId = remember(all) { all.associateBy { it.id } }
    val selectedPlugins = remember(store, byId, selectedPluginIds) {
        if (store == null) emptyList() else selectedPluginIds
            .map { store.canonicalPluginId(it) }
            .distinct()
            .mapNotNull { byId[it] ?: store.getPlugin(it) }
    }

    var showSelector by remember { mutableStateOf(false) }

    var preview by remember { mutableStateOf(false) }
    val latestSelection by rememberUpdatedState(selectedPluginIds)
    val latestChange by rememberUpdatedState(onPluginIdsChange)
    val toggle: (String) -> Unit = toggle@{ id ->
        if (store == null) return@toggle
        val selected = latestSelection
        val current = selected.filterNot { store.canonicalPluginId(it) == id }.toSet()
        latestChange(if (current.size == selected.size) current + id else current)
    }

    WtaSettingCard {
        WtaToggleRow(
            icon = Icons.Outlined.Extension,
            title = Strings.pluginsTitle,
            subtitle = when {
                !enabled || store == null -> null
                selectedPlugins.isEmpty() -> Strings.pluginAttachEmpty
                else -> Strings.pluginSelectedCount(selectedPlugins.size)
            },
            checked = enabled,
            onCheckedChange = onEnabledChange
        )
        AnimatedVisibility(
            visible = visible,
            enter = CardExpandTransition,
            exit = CardCollapseTransition
        ) {
            if (store == null) {
                WtaLoadingIndicator(modifier = Modifier.padding(WtaSpacing.RowHorizontal), size = 22.dp)
                return@AnimatedVisibility
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal)) {
                if (LocalShowDescriptions.current && selectedPlugins.isEmpty()) {
                    Text(Strings.pluginAttachHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                WtaPagedItems(selectedPlugins, 4, { it.localizedName() + " " + it.id }) { _, plugin ->
                    PluginAttachRow(plugin) {
                        IconButton(onClick = { toggle(plugin.id) }) {
                            Icon(Icons.Filled.Close, Strings.delete, Modifier.size(18.dp))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    if (selectedPlugins.isNotEmpty()) {
                        TextButton(onClick = { preview = true }) { Text(Strings.preview) }
                    }
                    FilledTonalButton(
                        onClick = { showSelector = true },
                        modifier = Modifier.wtaSettingAnchor(Strings.pluginAdd)
                    ) {
                        Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(Strings.pluginAdd)
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = wtaSettingChildrenVisible(Strings.pluginsTitle, enabled || sitesUseOwnConfig),
            enter = CardExpandTransition,
            exit = CardCollapseTransition
        ) {
            WtaToggleRow(
                title = Strings.hidePluginFloatingButton,
                subtitle = Strings.hidePluginFloatingButtonHint.ifDescriptionsShown(),
                checked = hidePluginFloatingButton,
                onCheckedChange = onHidePluginFloatingButtonChange
            )
        }
    }

    if (preview) {
        PluginEntriesSheet(
            entries = selectedPlugins.map {
                PluginHostState.Entry(it.id, it.localizedName(), it.icon, it.kind, matchesCurrentUrl = false, hasPanel = false)
            },
            onDismiss = { preview = false }
        )
    }
    if (showSelector) {
        PluginSelectorDialog(
            all = all,
            selectedIds = selectedPlugins.map { it.id }.toSet(),
            onToggle = toggle,
            onDismiss = { showSelector = false }
        )
    }
}

@Composable
private fun PluginAttachRow(plugin: Plugin, trailing: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            pluginIcon(plugin.icon),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            plugin.localizedName(),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(kindLabel(plugin.kind), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.width(4.dp))
        trailing()
    }
}

@Composable
private fun PluginSelectorDialog(
    all: List<Plugin>,
    selectedIds: Set<String>,
    onToggle: (String) -> Unit,
    onDismiss: () -> Unit
) {
    WtaSelectionSheet(
        title = Strings.pluginSelectTitle,
        searchable = all.size > 4,
        onDismiss = onDismiss,
        summary = Strings.pluginSelectedCount(selectedIds.size),
        confirm = Strings.done
    ) { query ->
        val term = query.trim()
        val filtered = all.filter {
            term.isEmpty() || it.localizedName().contains(term, true) ||
                it.localizedDescription().contains(term, true) || it.id.contains(term, true)
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).padding(horizontal = 8.dp)) {
            if (filtered.isEmpty()) item {
                Text(if (all.isEmpty()) Strings.pluginAttachEmpty else Strings.noSearchResult, Modifier.padding(16.dp))
            }
            items(filtered, key = { it.id }) { plugin ->
                WtaSelectableRow(
                    modifier = Modifier.clip(MaterialTheme.shapes.large),
                    title = plugin.localizedName(),
                    selected = plugin.id in selectedIds,
                    multiple = true,
                    onClick = { onToggle(plugin.id) },
                    subtitle = plugin.localizedDescription().takeIf { it.isNotBlank() }?.ifDescriptionsShown(),
                    leading = { Icon(pluginIcon(plugin.icon), null, Modifier.size(22.dp), MaterialTheme.colorScheme.primary) }
                )
            }
        }
    }
}
