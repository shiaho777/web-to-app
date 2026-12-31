package com.webtoapp.ui.agent.components

import com.webtoapp.ui.gallery.galleryZoom
import androidx.compose.ui.geometry.isSpecified
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import com.webtoapp.core.agent.session.UserAttachment
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.components.WorkspaceDialog
import com.webtoapp.ui.design.*
import com.webtoapp.ui.shared.ZoomableState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun AgentAttachments(
    attachments: List<UserAttachment>,
    resolve: (UserAttachment) -> Any?,
    onRemove: ((String) -> Unit)? = null
) {
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val state = rememberLazyListState()
    val motion = progressMotionEnabled()
    var previousCount by remember { mutableIntStateOf(attachments.size) }
    LaunchedEffect(attachments.size) {
        val grew = attachments.size > previousCount
        previousCount = attachments.size
        if (grew && onRemove != null && !state.isScrollInProgress) {
            if (motion) state.animateScrollToItem(attachments.lastIndex) else state.scrollToItem(attachments.lastIndex)
        }
    }
    val colors = MaterialTheme.colorScheme
    LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 4.dp)) {
        items(attachments, key = { it.path }) { item ->
            val image by produceState<Any?>(null, item, resolve) {
                if (item.isImage) value = withContext(Dispatchers.IO) { resolve(item) }
            }
            Surface(
                modifier = if (motion) Modifier.animateItem() else Modifier,
                color = colors.surfaceContainerHigh, shape = MaterialTheme.shapes.large
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(onClick = { selected = item.path }, color = colors.surfaceContainerHigh,
                        shape = MaterialTheme.shapes.large) {
                        Row(Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(44.dp).clip(MaterialTheme.shapes.medium)
                                .background(colors.primaryContainer), contentAlignment = Alignment.Center) {
                                if (image != null) {
                                    AsyncImage(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                } else {
                                    Icon(when {
                                        item.isImage -> Icons.Outlined.Image
                                        item.path.endsWith("/") -> Icons.Outlined.Folder
                                        else -> Icons.Outlined.AttachFile
                                    }, null, tint = colors.onPrimaryContainer)
                                }
                            }
                            Column(Modifier.widthIn(max = 136.dp).padding(end = 6.dp)) {
                                Text(item.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelLarge)
                                Text(Formatter.formatShortFileSize(LocalContext.current, item.sizeBytes),
                                    style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                            }
                        }
                    }
                    if (onRemove != null) WtaIconButton({ onRemove(item.path) }, Icons.Outlined.Close,
                        "${Strings.remove} ${item.displayName}")
                }
            }
        }
    }
    attachments.firstOrNull { it.path == selected }?.let { item ->
        if (item.isImage) {
            AttachmentImage(item, resolve) { selected = null }
        } else {
            WtaSheet(onDismiss = { selected = null }) { close ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(item.displayName, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    WtaIconButton({ close { selected = null } }, Icons.Outlined.Close, Strings.close)
                }
                SelectionContainer {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(item.path, style = MaterialTheme.typography.bodyMedium)
                        Text(listOf(item.mimeType, Formatter.formatFileSize(LocalContext.current, item.sizeBytes))
                            .filter(String::isNotBlank).joinToString(" · "),
                            style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachmentImage(item: UserAttachment, resolve: (UserAttachment) -> Any?, close: () -> Unit) {
    val zoom = remember(item.path) { ZoomableState() }
    var viewport by remember { mutableStateOf(Size.Zero) }
    var intrinsic by remember(item.path) { mutableStateOf<Size?>(null) }
    var failed by remember { mutableStateOf(false) }
    val image by produceState<Any?>(null, item, resolve) {
        value = withContext(Dispatchers.IO) { resolve(item) }
        failed = value == null
    }
    LaunchedEffect(viewport, intrinsic) {
        val dimensions = intrinsic ?: return@LaunchedEffect
        val fitted = if (dimensions.isSpecified && dimensions.width > 0 && dimensions.height > 0) {
            ZoomableState.fittedContentSize(dimensions.width.toInt(), dimensions.height.toInt(), viewport)
        } else viewport
        zoom.setLayout(viewport, fitted)
    }
    WorkspaceDialog(onDismissRequest = close) {
        Column(Modifier.fillMaxSize().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(item.displayName, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium)
                WtaIconButton({ zoom.reset() }, Icons.Outlined.RestartAlt, Strings.btnReset, enabled = zoom.scale > 1f)
                WtaIconButton(close, Icons.Outlined.Close, Strings.close)
            }
            Box(Modifier.weight(1f).fillMaxWidth().clip(MaterialTheme.shapes.extraLarge)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .onSizeChanged { viewport = Size(it.width.toFloat(), it.height.toFloat()) },
                contentAlignment = Alignment.Center) {
                if (image != null) AsyncImage(
                    model = image,
                    contentDescription = item.displayName,
                    contentScale = ContentScale.Fit,
                    onState = { state ->
                        if (state is AsyncImagePainter.State.Error) failed = true
                        if (state is AsyncImagePainter.State.Success) {
                            intrinsic = state.painter.intrinsicSize
                            failed = false
                        }
                    },
                    modifier = Modifier.fillMaxSize().galleryZoom(zoom)
                )
                if (failed) Text(Strings.cannotOpenImage, color = MaterialTheme.colorScheme.error)
                else if (intrinsic == null) WtaLoadingIndicator()
            }
        }
    }
}
