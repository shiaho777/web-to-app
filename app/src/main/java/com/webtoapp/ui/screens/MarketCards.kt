package com.webtoapp.ui.screens

import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.webtoapp.core.market.BrowserExtensionStore.Category
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.market.*
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.AppAccent
import com.webtoapp.ui.theme.AppAccentPalettes
import com.webtoapp.ui.theme.LocalIsDarkTheme
import com.webtoapp.ui.theme.LocalShowDescriptions

private fun Category.symbol(): ImageVector = when (this) {
    Category.AD_BLOCKING -> Icons.Outlined.Block
    Category.PRIVACY -> Icons.Outlined.Shield
    Category.PRODUCTIVITY -> Icons.Outlined.Bolt
    Category.DEVELOPER -> Icons.Outlined.Code
    Category.STYLING -> Icons.Outlined.Palette
    Category.YOUTUBE -> Icons.Outlined.SmartDisplay
    Category.FEATURED -> Icons.Outlined.Extension
}

@Composable
private fun Category.colors(): Pair<Color, Color> {
    val semantic = WtaColors.semantic
    val accent = AppAccentPalettes.scheme(AppAccent.PERIWINKLE_MINT, LocalIsDarkTheme.current)
    val theme = MaterialTheme.colorScheme
    return when (this) {
        Category.AD_BLOCKING -> semantic.infoContainer to semantic.info
        Category.PRIVACY -> semantic.successContainer to semantic.success
        Category.PRODUCTIVITY -> semantic.warningContainer to semantic.warning
        Category.DEVELOPER -> accent.primaryContainer to accent.onPrimaryContainer
        Category.STYLING -> theme.tertiaryContainer to theme.onTertiaryContainer
        Category.YOUTUBE -> semantic.errorContainer to semantic.error
        Category.FEATURED -> theme.primaryContainer to theme.onPrimaryContainer
    }
}

@Composable
internal fun DiscoveryCategories(select: (Category) -> Unit) {
    val categories = listOf(Category.AD_BLOCKING, Category.PRIVACY, Category.PRODUCTIVITY,
        Category.YOUTUBE, Category.DEVELOPER, Category.STYLING)
    Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
        categories.chunked(3).forEach { group ->
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                group.forEach { category ->
                    val (background, foreground) = category.colors()
                    Surface(
                        onClick = { select(category) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Row(Modifier.padding(horizontal = WtaSpacing.Small, vertical = WtaSpacing.Medium),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                            WtaIconPlate(Modifier.size(30.dp), containerColor = background) {
                                Icon(category.symbol(), null, Modifier.size(19.dp), tint = foreground)
                            }
                            Text(category.label(), style = MaterialTheme.typography.labelLarge, maxLines = 2,
                                overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

private fun MarketModuleView.symbol(category: Category): ImageVector = when (entry.icon) {
    "night" -> Icons.Outlined.DarkMode
    "filter" -> Icons.Outlined.FilterAlt
    "defense" -> Icons.Outlined.Security
    "blocked" -> Icons.Outlined.Block
    "stop" -> Icons.Outlined.DoNotDisturbOn
    "private" -> Icons.Outlined.Shield
    "exclude" -> Icons.Outlined.VisibilityOff
    "dislike" -> Icons.Outlined.ThumbDown
    "segments" -> Icons.Outlined.SkipNext
    "playback" -> Icons.Outlined.Tune
    "speed" -> Icons.Outlined.Speed
    "translate" -> Icons.Outlined.Translate
    "spellcheck" -> Icons.Outlined.Spellcheck
    "reader" -> Icons.AutoMirrored.Outlined.MenuBook
    "json" -> Icons.Outlined.DataObject
    "stack" -> Icons.Outlined.Layers
    "picker" -> Icons.Outlined.Colorize
    "css" -> Icons.Outlined.Palette
    "script" -> Icons.Outlined.Code
    "writing" -> Icons.Outlined.EditNote
    else -> category.symbol()
}

@Composable
private fun MarketIcon(view: MarketModuleView, url: String?, size: Dp) {
    val context = LocalContext.current
    val request = remember(url, context) {
        url?.takeIf { it.isNotBlank() }?.let {
            ImageRequest.Builder(context).data(it).size(144).crossfade(true).build()
        }
    }
    val painter = rememberAsyncImagePainter(request)
    val category = when {
        view.script != null -> Category.DEVELOPER
        else -> Category.entries.firstOrNull { it.label() in view.entry.tags } ?: Category.FEATURED
    }
    val (container, foreground) = category.colors()
    val loaded = painter.state is AsyncImagePainter.State.Success
    WtaIconPlate(Modifier.size(size), containerColor = if (loaded) MaterialTheme.colorScheme.surfaceContainerLow else container) {
        if (loaded) Image(painter, null, Modifier.fillMaxSize().padding(4.dp))
        else Icon(view.symbol(category), null, Modifier.size(size * 0.55f), tint = foreground)
    }
}

@Composable
internal fun MarketCard(
    view: MarketModuleView, saved: Boolean, progress: InstallProgress?, open: () -> Unit, modifier: Modifier
) {
    val entry = view.entry
    val context = LocalContext.current
    val url = remember(entry, context) { ModuleMarketRepository.getInstance(context).resolveIconUrl(entry) }
    WtaCard(open, modifier.fillMaxWidth(), contentPadding = PaddingValues(WtaSpacing.Medium)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
            MarketIcon(view, url, 46.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(entry.name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleSmallEmphasized,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (saved) Icon(Icons.Filled.Bookmark, Strings.marketSaved,
                        Modifier.padding(start = 4.dp).size(16.dp), tint = MaterialTheme.colorScheme.primary)
                }
                if (LocalShowDescriptions.current && entry.description.isNotBlank()) {
                    Text(entry.description, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                MarketStats(view)
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, Strings.pluginLibraryDetails,
                Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AnimatedVisibility(progress != null, enter = WtaExpandIn, exit = WtaShrinkOut) {
            val current = progress ?: return@AnimatedVisibility
            MarketProgress(current)
        }
    }
}

@Composable
private fun MarketStats(view: MarketModuleView, details: Boolean = false) {
    val entry = view.entry
    val author = entry.author?.name?.takeIf { it.isNotBlank() } ?: view.submission?.submitter?.login.orEmpty()
    val stats = MaterialTheme.typography.labelMedium
    Row(horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small), verticalAlignment = Alignment.CenterVertically) {
        when (view.state) {
            MarketInstallState.UpToDate -> WtaBadge(Strings.installed, compact = true,
                containerColor = WtaColors.semantic.successContainer, contentColor = WtaColors.semantic.success)
            MarketInstallState.UpdateAvailable -> WtaBadge(Strings.moduleMarketUpdate, compact = true)
            MarketInstallState.NotInstalled -> Unit
        }
        if (view.ratingLabel.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Icon(Icons.Filled.Star, null, Modifier.size(14.dp), tint = WtaColors.semantic.warning)
                val count = view.ratingCountLabel.takeIf { details && it.isNotBlank() }
                Text(if (count == null) view.ratingLabel else "${view.ratingLabel} ($count)", style = stats)
            }
        }
        if (view.userCountLabel.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Icon(if (view.script != null) Icons.Outlined.Download else Icons.Outlined.PeopleOutline,
                    null, Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(view.userCountLabel, style = stats)
            }
        }
        val byline = listOf(entry.version, if (details) "" else author).filter { it.isNotBlank() }.joinToString(" · ")
        if (byline.isNotBlank()) Text(byline, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = stats, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MarketProgress(progress: InstallProgress) {
    val context = LocalContext.current
    Column(Modifier.padding(top = WtaSpacing.Small), verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
        Text(progress.label, style = MaterialTheme.typography.labelLarge)
        if (progress.hasByteProgress) {
            LinearProgressIndicator({ progress.byteFraction.coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
            val bytes = Formatter.formatShortFileSize(context, progress.downloadedBytes)
            val total = Formatter.formatShortFileSize(context, progress.totalBytes)
            val speed = if (progress.speedBytesPerSec > 0) " · ${Formatter.formatShortFileSize(context, progress.speedBytesPerSec)}/s" else ""
            Text("$bytes / $total$speed", style = MaterialTheme.typography.labelSmall)
        } else LinearProgressIndicator(Modifier.fillMaxWidth())
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MarketDetails(
    view: MarketModuleView, saved: Boolean, progress: InstallProgress?, loading: Boolean,
    dismiss: () -> Unit, toggleSaved: () -> Unit, install: () -> Unit,
    openSource: () -> Unit, copyLink: () -> Unit, iconUrl: String?
) {
    val entry = view.entry
    val script = view.script
    val source = when {
        script != null -> Strings.greasyForkTab
        entry.storeId != null -> "Chrome Web Store"
        else -> Strings.marketCommunity
    }
    val canInstall = script == null || script.codeUrl.isNotBlank()
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = WtaSpacing.Large)
            .padding(bottom = WtaSpacing.Large), verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
            WtaSettingRow(entry.name, subtitle = listOf(source, entry.author?.name.orEmpty()).filter { it.isNotBlank() }.joinToString(" · "),
                iconContent = { MarketIcon(view, iconUrl, 54.dp) }, showIconPlate = false,
                titleStyle = MaterialTheme.typography.titleMedium, contentPadding = PaddingValues(0.dp)) {
                WtaIconButton(toggleSaved, if (saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    if (saved) Strings.marketUnsave else Strings.marketBookmark, tonal = saved)
            }
            if (LocalShowDescriptions.current && entry.description.isNotBlank()) Text(entry.description, style = MaterialTheme.typography.bodyMedium)
            MarketStats(view, details = true)
            WtaCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(WtaSpacing.Medium)) {
                Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                    if (entry.tags.isNotEmpty()) Text(entry.tags.joinToString(" · "), style = MaterialTheme.typography.labelLarge)
                    if (entry.storeId != null) MarketValue("ID", entry.storeId)
                    if (view.installedVersion != null) MarketValue(Strings.installed, view.installedVersion)
                    if (script != null) {
                        MarketValue(Strings.gfSortDaily, script.dailyInstalls.toString())
                        MarketValue(Strings.gfSortTotal, script.totalInstalls.toString())
                        MarketValue(Strings.modifierUpdatedAt, script.codeUpdatedAt.substringBefore('T'))
                        MarketValue(Strings.marketLicense, script.license)
                        if (script.codeSize > 0) MarketValue(Strings.mediaFileSize, Formatter.formatShortFileSize(LocalContext.current, script.codeSize))
                    } else if (entry.storeId == null) {
                        MarketValue("ID", entry.id)
                        MarketValue(Strings.pluginFieldPermissions, entry.permissions.joinToString(" · "))
                        MarketValue(Strings.moduleMarketUrlMatches, entry.urlMatches.filterNot { it.exclude }.joinToString("\n") { it.pattern })
                        MarketValue(Strings.pluginExcludeMatches, entry.urlMatches.filter { it.exclude }.joinToString("\n") { it.pattern })
                    }
                    if (entry.storeId != null && LocalShowDescriptions.current) {
                        if (view.catalogStats) Text(Strings.marketCatalogStats, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(Strings.marketCompatibility, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (progress != null) MarketProgress(progress)
            else if (!canInstall) Text(Strings.marketNoDownload, color = MaterialTheme.colorScheme.error)
            else if (view.state != MarketInstallState.UpToDate) {
                Text(Strings.marketSourceHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small),
                verticalAlignment = Alignment.CenterVertically) {
                if (script == null || script.pageUrl.isNotBlank()) {
                    WtaIconButton(copyLink, Icons.Outlined.Link, Strings.longPressMenuCopyLink, tonal = true)
                    WtaButton(openSource, Strings.source, Modifier.weight(1f), WtaButtonVariant.Tonal, leadingIcon = Icons.AutoMirrored.Outlined.OpenInNew)
                }
                if (view.state != MarketInstallState.UpToDate && progress == null && canInstall) {
                    WtaButton(install, if (view.state == MarketInstallState.UpdateAvailable) Strings.moduleMarketUpdate else Strings.moduleMarketInstall,
                        Modifier.weight(1f), enabled = !loading, leadingIcon = Icons.Outlined.Download)
                }
            }
        }
    }
}

@Composable
private fun MarketValue(title: String, value: String) {
    if (value.isBlank()) return
    Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    SelectionContainer { Text(value, style = MaterialTheme.typography.bodyMedium) }
}
