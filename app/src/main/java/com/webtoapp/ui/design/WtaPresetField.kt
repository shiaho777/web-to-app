package com.webtoapp.ui.design

import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.*
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.outlined.Close
import com.webtoapp.core.i18n.Strings

internal data class WtaPreset(
    val title: String,
    val detail: String? = null,
    val keywords: String = "",
    val symbol: ImageVector? = null
)

@Composable
internal fun WtaPresetField(
    title: String,
    value: WtaPreset,
    icon: ImageVector,
    options: List<WtaPreset>,
    selected: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    searchable: Boolean = false,
    onSelect: (Int) -> Unit
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = rememberHapticClick { open = true },
        enabled = enabled && options.isNotEmpty(),
        modifier = modifier.fillMaxWidth().wtaSettingAnchor(title),
        shape = RoundedCornerShape(WtaRadius.Control),
        color = colors.surfaceContainerLow
    ) {
        Row(
            Modifier.heightIn(min = 60.dp).padding(WtaSpacing.ContentGap),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
        ) {
            Surface(shape = MaterialTheme.shapes.medium, color = colors.primaryContainer) {
                WtaChangingIcon(value.symbol ?: icon, title, 23.dp, colors.onPrimaryContainer, Modifier.padding(10.dp))
            }
            Column(Modifier.weight(1f).animateContentSize(MaterialTheme.motionScheme.fastSpatialSpec()).wtaPageChange(selected, selected)) {
                Text(value.title, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                value.detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
            }
            Icon(Icons.Outlined.KeyboardArrowDown, null, Modifier.size(20.dp), colors.onSurfaceVariant)
        }
    }
    if (!open || !enabled) return
    WtaSelectionSheet(title, searchable, onDismiss = { open = false }) { query ->
        val list = rememberLazyListState(initialFirstVisibleItemIndex = (selected - 1).coerceAtLeast(0))
        val rows = remember(options, query) {
            val term = query.trim()
            options.indices.filter { index ->
                val item = options[index]
                item.title.contains(term, true) || item.detail?.contains(term, true) == true ||
                    item.keywords.contains(term, true)
            }
        }
        LaunchedEffect(query) {
            list.scrollToItem(if (query.isBlank()) (selected - 1).coerceAtLeast(0) else 0)
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).weight(1f, fill = false).selectableGroup(),
            state = list, verticalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)
        ) {
            if (rows.isEmpty()) item {
                Text(Strings.noSearchResult, Modifier.padding(WtaSpacing.RowHorizontal), color = colors.onSurfaceVariant)
            }
            items(rows, key = { it }) { index ->
                val item = options[index]
                WtaSelectableRow(
                    modifier = Modifier.animateItem().clip(MaterialTheme.shapes.large),
                    title = item.title, subtitle = item.detail, selected = selected == index,
                    leading = item.symbol?.let { symbol ->
                        { Icon(symbol, null, Modifier.size(22.dp)) }
                    },
                    onClick = {
                        open = false
                        onSelect(index)
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WtaSelectionSheet(
    title: String,
    searchable: Boolean,
    onDismiss: () -> Unit,
    summary: String? = null,
    confirm: String? = null,
    content: @Composable ColumnScope.(String) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var query by rememberSaveable { mutableStateOf("") }
    WtaSheet(onDismiss = onDismiss) { closeWith ->
        Column(
            Modifier.fillMaxWidth().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleLarge)
                    if (summary != null) Text(summary, color = colors.primary, style = MaterialTheme.typography.labelMedium)
                }
                if (confirm != null) {
                    Button(onClick = { closeWith(onDismiss) }) { Text(confirm) }
                } else {
                    IconButton(onClick = { closeWith(onDismiss) }) { Icon(Icons.Outlined.Close, Strings.cancel) }
                }
            }
            if (searchable) {
                WtaSearchField(query, { query = it }, Modifier.padding(horizontal = 16.dp))
            }
            content(if (searchable) query else "")
        }
    }
}

@Composable
internal fun WtaEditorPanels(titles: List<String>, targets: List<List<String>>, content: @Composable (Int) -> Unit) {
    val reveal = LocalWtaSettingReveal.current
    var page by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(reveal) {
        if (reveal != null) {
            val requested = targets.mapIndexed { index, names ->
                (names + titles[index]).maxOf { reveal.rank(it, false) }
            }
            if (requested.any { it >= 0 }) page = requested.indexOf(requested.max())
        }
    }
    if (titles.isEmpty()) return
    val active = page.coerceIn(titles.indices)
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap)
            .wtaSettingAnchor(titles[active])) {
            WtaAdaptiveChoices(titles, active, true) { page = it }
        }
        val state = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
        val motion = MaterialTheme.motionScheme
        Column(Modifier.fillMaxWidth().animateContentSize(motion.fastSpatialSpec()).wtaPageChange(active, active)) {
            state.SaveableStateProvider(active) { content(active) }
        }
    }
}

@Composable
internal fun <T> WtaPagedItems(
    items: List<T>,
    pageSize: Int,
    searchText: (T) -> String,
    itemSpacing: Dp = 0.dp,
    group: Any? = null,
    content: @Composable (Int, T) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var page by remember(group) { mutableIntStateOf(0) }
    val filtering = items.size > pageSize
    val term = if (filtering) query.trim() else ""
    val matches = remember(items, term) {
        if (term.isEmpty()) items.indices.toList()
        else items.indices.filter { searchText(items[it]).contains(term, ignoreCase = true) }
    }
    val pages = (matches.size + pageSize - 1) / pageSize
    val current = page.coerceAtMost((pages - 1).coerceAtLeast(0))
    LaunchedEffect(current, filtering) {
        if (!filtering) query = ""
        page = current
    }
    if (filtering) {
        WtaSearchField(query, { query = it; page = 0 })
    }
    if (matches.isEmpty() && term.isNotEmpty()) {
        Text(Strings.noSearchResult, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (matches.isNotEmpty()) Column(
        Modifier.fillMaxWidth().animateContentSize(MaterialTheme.motionScheme.fastSpatialSpec()).wtaPageChange(group to current, current),
        verticalArrangement = Arrangement.spacedBy(itemSpacing)
    ) {
        for (position in current * pageSize until minOf(matches.size, (current + 1) * pageSize)) {
            val index = matches[position]
            key(index, items[index]) { content(index, items[index]) }
        }
    }
    if (pages > 1) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            IconButton(onClick = { page = current - 1 }, enabled = current > 0) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, Strings.goBack)
            }
            WtaReading((current + 1).toString() + " / " + pages, style = MaterialTheme.typography.labelLarge)
            IconButton(onClick = { page = current + 1 }, enabled = current + 1 < pages) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, Strings.goForward)
            }
        }
    }
}
