package com.webtoapp.ui.screens.files

import com.webtoapp.ui.screens.toolAccentSurface
import com.webtoapp.ui.screens.ToolIconButton
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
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
import com.webtoapp.ui.design.*
import java.io.File
import java.text.DateFormat
import java.util.Date

private val LibrarySort.label get() = when (this) {
    LibrarySort.OLDEST -> Strings.fileLibraryOldest
    LibrarySort.NAME_DESC -> Strings.fileLibraryReversedName
    LibrarySort.SMALLEST -> Strings.fileLibrarySmallest
    LibrarySort.NEWEST -> Strings.fileManagerSortNewest
    LibrarySort.NAME -> Strings.fileManagerSortName
    LibrarySort.LARGEST -> Strings.fileManagerSortLargest
}

@Composable
internal fun FileAction(label: String, icon: ImageVector, onClick: () -> Unit) {
    WtaDropdownMenuItem(text = label, leadingIcon = icon, onClick = onClick, destructive = icon == Icons.Outlined.DeleteOutline)
}

@Composable
internal fun ToolbarIcon(label: String, icon: ImageVector, enabled: Boolean = true, action: () -> Unit) {
    ToolIconButton(onClick = action, icon = icon, contentDescription = label, enabled = enabled)
}

private val locations = listOf(null, LibraryArea.APK, LibraryArea.LOGS, LibraryArea.PERSONAL,
    LibraryArea.PROJECTS, LibraryArea.AAB, LibraryArea.CLONES, LibraryArea.UPDATES)

@Composable
internal fun LibraryLocationBar(
    area: LibraryArea?, folder: File?, ancestors: List<File>, folderArea: LibraryArea?,
    entries: List<LibraryEntry>?, sort: LibrarySort, enabled: Boolean,
    onLocation: (LibraryArea?, File?) -> Unit, onSort: (LibrarySort) -> Unit
) {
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
        val trail = rememberScrollState()
        LaunchedEffect(folder, trail.maxValue) { trail.scrollTo(trail.maxValue) }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(trail).padding(horizontal = WtaSpacing.Small),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton({ onLocation(folderArea, null) }, enabled = enabled) {
                Icon(folderArea.symbol, null, Modifier.size(WtaSize.IconSmall))
                Spacer(Modifier.width(WtaSpacing.Small))
                Text(folderArea.label)
            }
            ancestors.forEach { ancestor ->
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(WtaSize.IconSmall))
                TextButton({ onLocation(area, ancestor) }, enabled = enabled) {
                    Text(ancestor.name, Modifier.widthIn(max = 160.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(WtaSize.IconSmall))
            Text(folder.name, Modifier.widthIn(max = 200.dp).padding(horizontal = WtaSpacing.Small),
                style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                    if (total != null && it.isNotEmpty()) add(librarySize(total))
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
            WtaDropdownMenu(sorting, { sorting = false }) {
                LibrarySort.entries.forEach { option ->
                    DropdownMenuItem(text = { Text(option.label) },
                        trailingIcon = { if (sort == option) Icon(Icons.Outlined.Check, null) },
                        onClick = { sorting = false; onSort(option) })
                }
            }
        }
    }
}

private fun projectType(root: String) = when (root) {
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
}

internal fun ManagedFileLibrary.displayFolder(entry: LibraryEntry): String {
    val parent = relativePath(entry).substringBeforeLast('/').split('/')
    val label = if (entry.area == LibraryArea.PROJECTS) projectType(parent.first()) else entry.area.label
    return (listOf(label) + parent.drop(1)).joinToString(" / ")
}

private val archiveExtensions = setOf("zip", "rar", "7z", "gz", "tar")

@Composable
internal fun LibraryFileRow(
    entry: LibraryEntry, showArea: Boolean, selecting: Boolean, isSelected: Boolean, enabled: Boolean,
    onOpen: () -> Unit, onSelect: () -> Unit, modifier: Modifier, location: String?,
    menu: @Composable (close: () -> Unit) -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val apk = !entry.directory && entry.file.extension.equals("apk", true)
    val fileIcon = remember(entry) {
        val mime = if (entry.directory) "" else entry.file.mime()
        when {
            entry.directory -> Icons.Outlined.Folder
            apk -> Icons.Outlined.Android
            entry.file.extension.equals("aab", true) -> Icons.Outlined.Inventory2
            entry.area == LibraryArea.LOGS -> Icons.AutoMirrored.Outlined.ReceiptLong
            entry.file.extension.lowercase() in archiveExtensions -> Icons.Outlined.FolderZip
            mime.startsWith("image/") -> Icons.Outlined.Image
            mime.startsWith("video/") -> Icons.Outlined.Movie
            mime.startsWith("audio/") -> Icons.Outlined.MusicNote
            else -> Icons.AutoMirrored.Outlined.Article
        }
    }
    val date = remember(entry.modified, Strings.lang) {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(entry.modified))
    }
    val metadata = buildList {
        if (location == null && showArea) {
            add(if (entry.directory && entry.area == LibraryArea.PROJECTS) projectType(entry.file.parentFile!!.name)
                else entry.area.label)
        }
        entry.containedFiles?.let { add(Strings.fileLibraryFileCount(it)) }
        if (!entry.directory || entry.containedFiles != null) add(librarySize(entry.bytes))
        add(date)
    }.joinToString(" · ")
    val container by animateColorAsState(if (isSelected) colors.toolAccentSurface else colors.surface,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec())
    val tint = entry.area.accent()
    Row(modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
        .background(container)
        .semantics { if (selecting) selected = isSelected }
        .combinedClickable(interactionSource = null, indication = wtaControlIndication(), enabled = enabled, onClickLabel = when {
                selecting -> Strings.fileManagerSelect
                apk -> Strings.install
                else -> Strings.fileManagerOpen
            }, onLongClickLabel = Strings.fileManagerSelect, onLongClick = onSelect,
            onClick = if (selecting) onSelect else onOpen)
        .heightIn(min = 68.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        WtaIconPlate(Modifier.size(WtaSize.IconPlate),
            containerColor = if (isSelected) colors.primary else tint.copy(alpha = .13f)) {
            Icon(fileIcon, null, Modifier.size(WtaSize.Icon), tint = if (isSelected) colors.onPrimary else tint)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(entry.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
            if (location != null) {
                Text(location, maxLines = 1, overflow = TextOverflow.StartEllipsis, style = MaterialTheme.typography.bodySmall,
                    color = colors.primary)
            }
            Text(metadata, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant)
        }
        if (selecting) {
            Checkbox(checked = isSelected, onCheckedChange = null, modifier = Modifier.padding(end = 14.dp))
        } else {
            Box {
                ToolbarIcon("${Strings.moreOptions} · ${entry.name}", Icons.Outlined.MoreHoriz, enabled) { menuOpen = true }
                WtaDropdownMenu(menuOpen, { menuOpen = false }) { menu { menuOpen = false } }
            }
        }
    }
}
