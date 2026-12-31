@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.webtoapp.ui.components

import com.webtoapp.ui.design.WtaSheet
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import coil.compose.AsyncImage
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.webview.LongPressHandler.LongPressResult
import com.webtoapp.data.model.LongPressMenuStyle
import kotlin.math.roundToInt

private data class PressAction(val label: String, val icon: ImageVector, val run: () -> Unit)

private fun pressActions(
    result: LongPressResult,
    simple: Boolean,
    copy: (String) -> Unit,
    save: (String) -> Unit,
    download: (String) -> Unit,
    open: (String) -> Unit
) = buildList {
    val image = when (result) {
        is LongPressResult.Image -> result.url
        is LongPressResult.ImageLink -> result.imageUrl
        else -> null
    }
    if (image != null) {
        add(PressAction(Strings.longPressMenuSaveImage, Icons.Outlined.Download) { save(image) })
        add(PressAction(Strings.longPressMenuCopyImageLink, Icons.Outlined.Image) { copy(image) })
    }
    if (result is LongPressResult.Video) {
        if (!simple) add(PressAction(Strings.longPressMenuDownloadVideo, Icons.Outlined.Download) { download(result.url) })
        add(PressAction(Strings.longPressMenuCopyVideoLink, Icons.Outlined.ContentCopy) { copy(result.url) })
    }
    val link = when (result) {
        is LongPressResult.Link -> result.url
        is LongPressResult.ImageLink -> result.linkUrl
        else -> null
    }
    if (link != null) {
        add(PressAction(Strings.longPressMenuCopyLink, Icons.Outlined.Link) { copy(link) })
        if (!simple) add(PressAction(Strings.longPressMenuOpenInBrowser, Icons.Outlined.OpenInBrowser) { open(link) })
    }
}

@Composable
private fun PressTarget(result: LongPressResult, large: Boolean, sample: Boolean) {
    val (url, type, icon) = when (result) {
        is LongPressResult.Image -> Triple(result.url, Strings.longPressMenuImage, Icons.Outlined.Image)
        is LongPressResult.ImageLink -> Triple(result.linkUrl, Strings.longPressMenuImage, Icons.Outlined.Image)
        is LongPressResult.Video -> Triple(result.url, Strings.longPressMenuVideo, Icons.Outlined.VideoFile)
        is LongPressResult.Link -> Triple(result.url, result.title?.takeIf { it.isNotBlank() } ?: Strings.longPressMenuLink, Icons.Outlined.Link)
        else -> return
    }
    val image = when (result) {
        is LongPressResult.Image -> result.url
        is LongPressResult.ImageLink -> result.imageUrl
        else -> null
    }
    val colors = MaterialTheme.colorScheme
    val host = remember(url) { Uri.parse(url.take(1024)).host }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(if (large) 52.dp else 40.dp).clip(RoundedCornerShape(14.dp))
            .background(colors.primaryContainer), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = colors.onPrimaryContainer)
            if (!sample && image != null && !image.startsWith("blob:")) {
                AsyncImage(image, Strings.longPressMenuImagePreview, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(type, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(if (large) url.take(250) else host ?: url.take(120), style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant, maxLines = if (large) 2 else 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PressList(items: List<PressAction>, ios: Boolean, compact: Boolean, dismiss: () -> Unit, highlightFirst: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    items.forEachIndexed { index, item ->
        val prominent = index == 0 && highlightFirst
        val glyph: @Composable () -> Unit = {
            Icon(item.icon, null, Modifier.size(21.dp), tint = if (prominent) colors.onPrimaryContainer else colors.primary)
        }
        ListItem(
            onClick = { dismiss(); item.run() },
            modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large),
            colors = ListItemDefaults.colors(
                containerColor = if (prominent) colors.primaryContainer else Color.Transparent
            ),
            leadingContent = if (ios) null else glyph,
            trailingContent = if (ios) glyph else null
        ) {
            Text(item.label, color = if (prominent) colors.onPrimaryContainer else colors.onSurface,
                style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
                fontWeight = if (prominent) FontWeight.SemiBold else FontWeight.Normal)
        }
    }
}

@Composable
private fun PressBubble(items: List<PressAction>, dismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    HorizontalFloatingToolbar(expanded = true, modifier = Modifier.padding(8.dp),
        colors = FloatingToolbarDefaults.standardFloatingToolbarColors(
            toolbarContainerColor = colors.surfaceContainer, toolbarContentColor = colors.primary
        )) {
        items.forEach { action ->
            TooltipBox(positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                tooltip = { PlainTooltip { Text(action.label) } }, state = rememberTooltipState()) {
                IconButton(onClick = { dismiss(); action.run() }, shapes = IconButtonDefaults.shapes()) {
                    Icon(action.icon, action.label)
                }
            }
        }
    }
}

@Composable
internal fun PressMenu(
    style: LongPressMenuStyle, result: LongPressResult, dismiss: () -> Unit,
    copy: (String) -> Unit, save: (String) -> Unit, download: (String) -> Unit, open: (String) -> Unit,
    x: Float = 0f, y: Float = 0f, sample: Boolean = false
) {
    val simple = style == LongPressMenuStyle.SIMPLE
    val items = pressActions(result, simple, copy, save, download, open)
    if (items.isEmpty() || style == LongPressMenuStyle.DISABLED) {
        LaunchedEffect(Unit) { dismiss() }
        return
    }
    val colors = MaterialTheme.colorScheme
    when (style) {
        LongPressMenuStyle.FULL, LongPressMenuStyle.SIMPLE -> WtaSheet(onDismiss = dismiss) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 20.dp)) {
                PressTarget(result, !simple, sample)
                Spacer(Modifier.height(8.dp))
                PressList(items, false, simple, dismiss, highlightFirst = !simple)
            }
        }
        LongPressMenuStyle.IOS -> Dialog(onDismissRequest = dismiss) {
            Column(Modifier.widthIn(max = 340.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Surface(shape = RoundedCornerShape(23.dp), color = colors.surface.copy(alpha = .97f)) {
                    Column(Modifier.padding(8.dp)) {
                        PressTarget(result, false, sample)
                        PressList(items, true, false, dismiss)
                    }
                }
                Surface(onClick = dismiss, shape = RoundedCornerShape(20.dp), color = colors.surface) {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        Text(Strings.btnCancel, color = colors.primary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        else -> {
            val bubble = style == LongPressMenuStyle.FLOATING
            val provider = remember(x,y,sample,bubble) {
                object : PopupPositionProvider {
                    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection,
                        popupContentSize: IntSize): IntOffset {
                        val w = popupContentSize.width
                        val h = popupContentSize.height
                        if (sample) return IntOffset((windowSize.width-w)/2, (windowSize.height-h)/2)
                        val left = anchorBounds.left + x.roundToInt() - if (bubble) w/2 else 0
                        val top = anchorBounds.top + y.roundToInt()
                        val above = bubble && top > h + 32 || top + h + 24 > windowSize.height
                        return IntOffset(left.coerceIn(12, (windowSize.width-w-12).coerceAtLeast(12)),
                            (if (above) top-h-24 else top+16).coerceIn(12, (windowSize.height-h-12).coerceAtLeast(12)))
                    }
                }
            }
            Popup(popupPositionProvider = provider, onDismissRequest = dismiss, properties = PopupProperties(focusable = true)) {
                if (bubble) PressBubble(items, dismiss)
                else Surface(shape = MaterialTheme.shapes.large, shadowElevation = 6.dp, color = colors.surface) {
                    Column(Modifier.width(260.dp).verticalScroll(rememberScrollState()).padding(6.dp)) {
                        PressList(items, false, true, dismiss)
                    }
                }
            }
        }
    }
}

@Composable
fun LongPressMenuSheet(
    result: LongPressResult,
    onDismiss: () -> Unit,
    onCopyLink: (String) -> Unit,
    onSaveImage: (String) -> Unit,
    onDownloadVideo: (String) -> Unit,
    onOpenInBrowser: (String) -> Unit
) = PressMenu(LongPressMenuStyle.FULL, result, onDismiss, onCopyLink, onSaveImage, onDownloadVideo, onOpenInBrowser)

@Composable
fun SimpleLongPressMenuSheet(
    result: LongPressResult,
    onDismiss: () -> Unit,
    onCopyLink: (String) -> Unit,
    onSaveImage: (String) -> Unit
) = PressMenu(LongPressMenuStyle.SIMPLE, result, onDismiss, onCopyLink, onSaveImage, {}, {})

@Composable
fun IosStyleLongPressMenu(
    result: LongPressResult,
    onDismiss: () -> Unit,
    onCopyLink: (String) -> Unit,
    onSaveImage: (String) -> Unit,
    onDownloadVideo: (String) -> Unit,
    onOpenInBrowser: (String) -> Unit
) = PressMenu(LongPressMenuStyle.IOS, result, onDismiss, onCopyLink, onSaveImage, onDownloadVideo, onOpenInBrowser)

@Composable
fun FloatingBubbleLongPressMenu(
    result: LongPressResult,
    touchX: Float,
    touchY: Float,
    onDismiss: () -> Unit,
    onCopyLink: (String) -> Unit,
    onSaveImage: (String) -> Unit,
    onDownloadVideo: (String) -> Unit,
    onOpenInBrowser: (String) -> Unit
) = PressMenu(LongPressMenuStyle.FLOATING, result, onDismiss, onCopyLink, onSaveImage, onDownloadVideo, onOpenInBrowser, touchX, touchY)

@Composable
fun ContextMenuLongPressMenu(
    result: LongPressResult,
    touchX: Float,
    touchY: Float,
    onDismiss: () -> Unit,
    onCopyLink: (String) -> Unit,
    onSaveImage: (String) -> Unit,
    onDownloadVideo: (String) -> Unit,
    onOpenInBrowser: (String) -> Unit
) = PressMenu(LongPressMenuStyle.CONTEXT, result, onDismiss, onCopyLink, onSaveImage, onDownloadVideo, onOpenInBrowser, touchX, touchY)
