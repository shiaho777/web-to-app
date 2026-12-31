package com.webtoapp.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.components.WorkspaceDialog
import com.webtoapp.ui.design.*
import kotlinx.coroutines.delay

internal data class DependencyGroup(val label: String, val packages: List<Pair<String, String>>)

@Composable
internal fun ProjectDependencies(title: String, vararg entries: DependencyGroup) {
    val groups = entries.filter { it.packages.isNotEmpty() }
    if (groups.isEmpty()) return
    var open by rememberSaveable { mutableStateOf(false) }
    val total = groups.sumOf { it.packages.size }
    val colors = MaterialTheme.colorScheme
    WtaSettingCard {
        WtaChoiceRow(title, total.toString(), icon = Icons.Outlined.Inventory2) { open = true }
        Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal).padding(bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (group in groups) {
                if (groups.size > 1 || group.label != title) Text(
                    "${group.label} · ${group.packages.size}", color = colors.primary,
                    style = MaterialTheme.typography.labelLarge
                )
                group.packages.take(if (groups.size > 1) 2 else 4).forEach { (name, version) ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (version.isNotBlank()) Text(version, Modifier.widthIn(max = 110.dp),
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                            fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            TextButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.Search, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(Strings.search)
            }
        }
    }
    if (!open) return
    WorkspaceDialog(onDismissRequest = { open = false }) {
        var query by rememberSaveable { mutableStateOf("") }
        var selected by rememberSaveable(groups.size) { mutableIntStateOf(0) }
        val term = query.trim()
        val list = rememberLazyListState()
        val results = remember(groups, selected, term) {
            groups.mapIndexedNotNull { index, group ->
                if (selected > 0 && selected != index + 1) return@mapIndexedNotNull null
                val packages = group.packages.filter { (name, version) ->
                    name.contains(term, true) || version.contains(term, true)
                }
                if (packages.isEmpty()) null else DependencyGroup(group.label, packages)
            }
        }
        LaunchedEffect(selected, term) { list.scrollToItem(0) }
        val count = results.sumOf { it.packages.size }
        Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                WtaReading("$count / $total", color = colors.primary, style = MaterialTheme.typography.labelLarge)
                WtaIconButton({ open = false }, Icons.Outlined.Close, Strings.close)
            }
            WtaSearchField(query, { query = it }, Modifier.fillMaxWidth())
            LazyColumn(Modifier.weight(1f).fillMaxWidth().wtaPageChange(selected, selected), state = list,
                verticalArrangement = Arrangement.spacedBy(4.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                if (groups.size > 1) item {
                    WtaAdaptiveChoices(listOf(Strings.all) + groups.map { it.label }, selected, true) { selected = it }
                }
                if (results.isEmpty()) item {
                    Text(Strings.noSearchResult, Modifier.padding(12.dp), color = colors.onSurfaceVariant)
                }
                results.forEach { group ->
                    if (groups.size > 1 || group.label != title) item {
                        Text(group.label, Modifier.padding(vertical = 6.dp), style = MaterialTheme.typography.labelLarge,
                            color = colors.primary)
                    }
                    items(group.packages.size) { index ->
                        val (name, version) = group.packages[index]
                        key(group.label, name, version) { PackageDetails(name, version) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PackageDetails(name: String, version: String) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1500)
            copied = false
        }
    }
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr)
    Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainerLow) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            SelectionContainer(Modifier.weight(1f)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(name, style = style)
                    if (version.isNotBlank()) Text(version, style = style, color = colors.onSurfaceVariant)
                }
            }
            WtaIconButton({
                clipboard.setText(AnnotatedString(listOf(name, version).filter { it.isNotBlank() }.joinToString(" ")))
                copied = true
            }, if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                if (copied) Strings.copied else Strings.copy)
        }
    }
}
