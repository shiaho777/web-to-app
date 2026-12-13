package com.webtoapp.ui.screens.files

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webtoapp.core.host.files.*
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.components.formatFileSize
import com.webtoapp.ui.design.WtaChip
import com.webtoapp.ui.design.WtaIconButton
import com.webtoapp.ui.design.WtaSize
import com.webtoapp.ui.design.WtaSpacing
import java.io.File
import java.text.DateFormat
import java.util.Date

private val LibrarySort.label get() = when (this) {
    LibrarySort.NEWEST -> Strings.fileManagerSortNewest
    LibrarySort.NAME -> Strings.fileManagerSortName
    LibrarySort.LARGEST -> Strings.fileManagerSortLargest
}

@Composable
internal fun FileAction(label: String, icon: ImageVector, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(label) }, leadingIcon = { Icon(icon, null) }, onClick = onClick)
}

@Composable
internal fun ToolbarIcon(label: String, icon: ImageVector, enabled: Boolean = true, action: () -> Unit) {
    WtaIconButton(onClick = action, icon = icon, contentDescription = label, enabled = enabled)
}

private val locations = listOf(null, LibraryArea.APK, LibraryArea.LOGS, LibraryArea.PERSONAL,
    LibraryArea.PROJECTS, LibraryArea.AAB, LibraryArea.CLONES, LibraryArea.UPDATES)

@Composable
internal fun LibraryLocationBar(
    area: LibraryArea?, folder: File?, ancestors: List<File>, folderArea: LibraryArea?,
    entries: List<LibraryEntry>?, sort: LibrarySort, enabled: Boolean,
    onLocation: (LibraryArea?, File?) -> Unit, onSort: (LibrarySort) -> Unit
) {
    var choosing by remember { mutableStateOf(false) }
    var sorting by remember { mutableStateOf(false) }
    if (folder == null) {
        val filters = rememberLazyListState()
        LaunchedEffect(area) {
            val index = locations.indexOf(area)
            val layout = filters.layoutInfo
            val item = layout.visibleItemsInfo.find { it.index == index }
            if (item == null || item.offset < 0 || item.offset + item.size > layout.viewportEndOffset) {
                filters.scrollToItem(index)
            }
        }
        LazyRow(
            state = filters,
            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small),
            contentPadding = PaddingValues(horizontal = WtaSpacing.ScreenHorizontal, vertical = WtaSpacing.Tiny)
        ) {
            items(locations, key = { it?.name ?: "all" }) { location ->
                WtaChip(
                    selected = area == location,
                    onClick = { onLocation(location, null) },
                    label = location.label,
                    enabled = enabled,
                    showSelectedCheck = false
                )
            }
        }
    } else {
        Box(Modifier.padding(horizontal = WtaSpacing.Small)) {
            TextButton(onClick = { choosing = true }, enabled = enabled) {
                Icon(Icons.Outlined.FolderOpen, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(folder.name, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Outlined.ArrowDropDown, null, Modifier.size(20.dp))
            }
            DropdownMenu(choosing, { choosing = false }) {
                ancestors.forEach { ancestor ->
                    FileAction(ancestor.name, Icons.Outlined.Folder) { choosing = false; onLocation(area, ancestor) }
                }
                if (ancestors.isNotEmpty()) HorizontalDivider()
                locations.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.label) },
                        trailingIcon = { if (folderArea == option) Icon(Icons.Outlined.Check, null) },
                        onClick = { choosing = false; onLocation(option, null) }
                    )
                }
            }
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(start = WtaSpacing.ScreenHorizontal, end = WtaSpacing.Tiny),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val total = remember(entries) { entries?.knownBytes() }
        Text(
            entries?.let {
                buildList {
                    add(Strings.fileLibraryItemCount(it.size))
                    if (total != null && it.isNotEmpty()) add(formatFileSize(total))
                }.joinToString(" · ")
            }.orEmpty(),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Box {
            TextButton(onClick = { sorting = true }, enabled = enabled) {
                Icon(Icons.AutoMirrored.Outlined.Sort, Strings.fileManagerSort, Modifier.size(18.dp))
                Spacer(Modifier.width(WtaSpacing.Small))
                Text(sort.label, style = MaterialTheme.typography.labelMedium)
            }
            DropdownMenu(sorting, { sorting = false }) {
                LibrarySort.entries.forEach { option ->
                    DropdownMenuItem(text = { Text(option.label) },
                        trailingIcon = { if (sort == option) Icon(Icons.Outlined.Check, null) },
                        onClick = { sorting = false; onSort(option) })
                }
            }
        }
    }
}

@Composable
internal fun LibraryFileRow(
    entry: LibraryEntry, showArea: Boolean, selecting: Boolean, isSelected: Boolean, enabled: Boolean,
    onOpen: () -> Unit, onSelect: () -> Unit, menu: @Composable (close: () -> Unit) -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val apk = !entry.directory && entry.file.extension.equals("apk", true)
    val icon = when {
        isSelected -> Icons.Outlined.Check
        entry.directory -> Icons.Outlined.Folder
        apk -> Icons.Outlined.Android
        entry.file.extension.equals("aab", true) -> Icons.Outlined.Inventory2
        else -> Icons.AutoMirrored.Outlined.Article
    }
    val date = remember(entry.modified, Strings.lang) {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(entry.modified))
    }
    val metadata = buildList {
        if (entry.directory && entry.area == LibraryArea.PROJECTS && showArea) add(when (entry.file.parentFile!!.name) {
            "html_projects" -> Strings.appTypeHtml
            "frontend_builds" -> Strings.appTypeFrontend
            "nodejs_projects" -> Strings.appTypeNodeJs
            "php_projects" -> Strings.appTypePhp
            "python_projects" -> Strings.appTypePython
            "go_projects" -> Strings.appTypeGo
            "wordpress_projects" -> Strings.appTypeWordPress
            "docs_projects" -> Strings.depDocsProjects
            "sample_projects" -> Strings.sampleProjects
            else -> Strings.depSectionProjects
        })
        else if (showArea) add(entry.area.label)
        entry.containedFiles?.let { add(Strings.fileLibraryFileCount(it)) }
        if (!entry.directory || entry.containedFiles != null) add(formatFileSize(entry.bytes))
        add(date)
    }.joinToString(" · ")
    Row(Modifier.fillMaxWidth()
        .background(if (isSelected) colors.primary.copy(alpha = 0.12f) else colors.background)
        .semantics { if (selecting) selected = isSelected }
        .combinedClickable(enabled = enabled, onClickLabel = when {
                selecting -> Strings.fileManagerSelect
                apk -> Strings.install
                else -> Strings.fileManagerOpen
            }, onLongClickLabel = Strings.fileManagerSelect, onLongClick = onSelect,
            onClick = if (selecting) onSelect else onOpen)
        .heightIn(min = 68.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier.size(WtaSize.IconPlate)
                .clip(MaterialTheme.shapes.medium)
                .background(when {
                    isSelected -> colors.primary
                    entry.directory -> colors.tertiaryContainer
                    apk -> colors.primaryContainer
                    else -> colors.surfaceContainerHigh
                }),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, Modifier.size(WtaSize.Icon), tint = when {
                isSelected -> colors.onPrimary
                entry.directory -> colors.onTertiaryContainer
                apk -> colors.onPrimaryContainer
                else -> colors.onSurfaceVariant
            })
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(entry.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
            Text(metadata, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant)
        }
        if (selecting) {
            Checkbox(checked = isSelected, onCheckedChange = null, modifier = Modifier.padding(end = 14.dp))
        } else {
            Box {
                ToolbarIcon("${Strings.moreOptions} · ${entry.name}", Icons.Outlined.MoreVert, enabled) { menuOpen = true }
                DropdownMenu(menuOpen, { menuOpen = false }) { menu { menuOpen = false } }
            }
        }
    }
}
