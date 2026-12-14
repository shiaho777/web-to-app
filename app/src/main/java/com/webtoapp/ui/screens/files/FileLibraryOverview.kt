package com.webtoapp.ui.screens.files

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webtoapp.core.host.files.*
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions

internal val LibraryArea?.symbol get() = when (this) {
    LibraryArea.PERSONAL -> Icons.Outlined.Folder
    LibraryArea.PROJECTS -> Icons.Outlined.FolderSpecial
    LibraryArea.APK -> Icons.Outlined.Android
    LibraryArea.AAB -> Icons.Outlined.Inventory2
    LibraryArea.LOGS -> Icons.AutoMirrored.Outlined.ReceiptLong
    LibraryArea.CLONES -> Icons.Outlined.ContentCopy
    LibraryArea.UPDATES -> Icons.Outlined.SystemUpdate
    null -> Icons.Outlined.FolderOpen
}

@Composable
internal fun LibraryArea?.accent(): Color {
    val colors = MaterialTheme.colorScheme
    val palette = WtaColors.semantic
    return when (this) {
        LibraryArea.APK -> palette.success
        LibraryArea.PERSONAL -> palette.warning
        LibraryArea.PROJECTS -> palette.info
        LibraryArea.AAB -> colors.tertiary
        LibraryArea.LOGS -> colors.secondary
        LibraryArea.CLONES -> lerp(palette.success, palette.info, .5f)
        LibraryArea.UPDATES -> lerp(palette.info, colors.tertiary, .5f)
        null -> colors.primary
    }
}

@Composable
internal fun librarySize(bytes: Long): String {
    val context = LocalContext.current
    return remember(context, bytes, Strings.lang) { Formatter.formatShortFileSize(context, bytes) }
}

@Composable
internal fun LibraryOverview(
    entries: List<LibraryEntry>,
    usage: LibraryRead<List<LibraryUsage>>,
    enabled: Boolean,
    onStorage: () -> Unit,
    onArea: (LibraryArea?) -> Unit,
    onImport: () -> Unit,
    onCreate: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val counts = remember(entries) { entries.groupingBy { it.area }.eachCount() }
    WtaCard(onClick = onStorage, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Storage, null, Modifier.size(WtaSize.Icon), tint = colors.primary)
            Spacer(Modifier.width(WtaSpacing.Small))
            Text(Strings.fileLibraryUsage, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Text(Strings.details, style = MaterialTheme.typography.labelLarge, color = colors.primary)
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = colors.primary)
        }
        Spacer(Modifier.height(WtaSpacing.ContentGap))
        when {
            usage.error != null -> Text(usage.error, color = colors.error)
            usage.value == null -> {
                Text(Strings.loading, style = MaterialTheme.typography.headlineMedium, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(WtaSpacing.Medium))
                LinearProgressIndicator(Modifier.fillMaxWidth().height(9.dp))
            }
            else -> {
                val total = usage.value.sumOf { it.bytes }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(librarySize(total), Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold)
                    Text(Strings.fileLibraryFileCount(usage.value.sumOf { it.files }),
                        style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
                Spacer(Modifier.height(WtaSpacing.Medium))
                Row(Modifier.fillMaxWidth().height(9.dp).clip(CircleShape).background(colors.surfaceContainerHighest)) {
                    usage.value.filter { it.bytes > 0 }.forEach { section ->
                        Box(Modifier.weight(section.bytes.toFloat() / total).fillMaxHeight().background(section.area.accent()))
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(WtaSpacing.CardGap))
    WtaCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = WtaSpacing.Medium)) {
        val areas = listOf(LibraryArea.PERSONAL, LibraryArea.PROJECTS, LibraryArea.APK, LibraryArea.LOGS,
            LibraryArea.AAB, LibraryArea.CLONES, LibraryArea.UPDATES, null)
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.Small)) {
            val columns = if (maxWidth < 316.dp || LocalDensity.current.fontScale > 1.3f) 2 else 4
            Column {
                areas.chunked(columns).forEach { group ->
                    Row(Modifier.fillMaxWidth()) {
                        group.forEach { area ->
                            val tint = area.accent()
                            Column(
                                Modifier.weight(1f).clip(MaterialTheme.shapes.medium)
                                    .clickable(interactionSource = null, indication = wtaControlIndication(false),
                                        enabled = enabled, onClick = rememberHapticClick { onArea(area) })
                                    .padding(vertical = WtaSpacing.Small, horizontal = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                WtaIconPlate(Modifier.size(WtaSize.IconPlate), containerColor = tint.copy(alpha = .13f)) {
                                    Icon(area.symbol, null, Modifier.size(WtaSize.Icon), tint = tint)
                                }
                                Spacer(Modifier.height(WtaSpacing.Tiny))
                                Text(area?.label ?: Strings.fileLibraryAll, style = MaterialTheme.typography.labelLarge,
                                    textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(Strings.fileLibraryItemCount(if (area == null) entries.size else counts[area] ?: 0),
                                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(WtaSpacing.Small))
        WtaSectionDivider()
        LibraryPersonalActions(enabled, true, onImport, onCreate)
    }
}

@Composable
internal fun LibraryPersonalActions(enabled: Boolean, showTarget: Boolean, onImport: () -> Unit, onCreate: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal).padding(top = WtaSpacing.Medium)) {
        if (showTarget && LocalShowDescriptions.current) {
            Text(Strings.fileLibraryPersonalTarget, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(WtaSpacing.Small))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
            WtaButton(onImport, Strings.fileLibraryImport, Modifier.weight(1f), enabled = enabled,
                leadingIcon = Icons.Outlined.FileUpload, contentPadding = PaddingValues(WtaSpacing.Small))
            WtaButton(onCreate, Strings.galleryNewFolder, Modifier.weight(1f), variant = WtaButtonVariant.Tonal,
                enabled = enabled, leadingIcon = Icons.Outlined.CreateNewFolder, contentPadding = PaddingValues(WtaSpacing.Small))
        }
    }
}
