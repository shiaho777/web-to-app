package com.webtoapp.ui.screens.files

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webtoapp.core.host.files.*
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.components.formatFileSize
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
    IconButton(onClick = action, enabled = enabled) { Icon(icon, label) }
}

@Composable
internal fun LibraryLocationBar(
    area: LibraryArea?, folder: File?, ancestors: List<File>, folderArea: LibraryArea?,
    count: Int?, sort: LibrarySort, onLocation: (LibraryArea?, File?) -> Unit, onSort: (LibrarySort) -> Unit
) {
    var choosing by remember { mutableStateOf(false) }
    var sorting by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            TextButton(onClick = { choosing = true }) {
                Icon(if (folder != null) Icons.Outlined.FolderOpen else Icons.Outlined.Folder, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(folder?.name ?: area.label, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Outlined.ArrowDropDown, null, Modifier.size(20.dp))
            }
            DropdownMenu(choosing, { choosing = false }) {
                if (ancestors.isNotEmpty()) {
                    ancestors.forEach { ancestor ->
                        FileAction(ancestor.name, Icons.Outlined.Folder) { choosing = false; onLocation(area, ancestor) }
                    }
                    HorizontalDivider()
                }
                (listOf(null) + LibraryArea.entries).forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.label) },
                        trailingIcon = { if ((folderArea ?: area) == option) Icon(Icons.Outlined.Check, null) },
                        onClick = { choosing = false; onLocation(option, null) }
                    )
                }
            }
        }
        count?.let { Text(Strings.fileLibraryItemCount(it), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Box {
            ToolbarIcon(Strings.fileManagerSort, Icons.AutoMirrored.Outlined.Sort) { sorting = true }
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
    val date = remember(entry.modified, Strings.lang) { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(entry.modified)) }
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
        if (!entry.directory) add(formatFileSize(entry.bytes))
        add(date)
    }.joinToString(" · ")
    Surface(color = if (isSelected) colors.secondaryContainer else colors.surface) {
        Row(Modifier.fillMaxWidth().semantics { if (selecting) selected = isSelected }
            .combinedClickable(enabled = enabled, onClickLabel = when {
                    selecting -> Strings.fileManagerSelect
                    apk -> Strings.install
                    else -> Strings.fileManagerOpen
                }, onLongClickLabel = Strings.fileManagerSelect, onLongClick = onSelect,
                onClick = if (selecting) onSelect else onOpen)
            .heightIn(min = 68.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = when {
                    isSelected -> colors.primary
                    entry.directory -> colors.secondaryContainer
                    apk -> colors.primaryContainer
                    else -> colors.surfaceContainerHigh
                },
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(22.dp)) }
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(entry.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                Text(metadata, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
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
}
