@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.webtoapp.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.GalleryItem
import com.webtoapp.data.model.GalleryItemType
import com.webtoapp.ui.components.WorkspaceDialog
import com.webtoapp.ui.design.*
import com.webtoapp.ui.gallery.GalleryImageViewer
import com.webtoapp.ui.gallery.GalleryVideoPlayer
import com.webtoapp.ui.shared.GalleryThumbnailStrip
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs

@Composable
internal fun GalleryDraftPreview(
    items: List<GalleryItem>,
    initial: Int,
    enableAudio: Boolean,
    onDismiss: (Int) -> Unit,
    onDelete: (GalleryItem) -> Unit
) {
    val pager = rememberPagerState(initialPage = initial) { items.size }
    val current = items[pager.currentPage.coerceIn(items.indices)]
    var speed by rememberSaveable { mutableFloatStateOf(1f) }
    var sound by rememberSaveable { mutableStateOf(enableAudio) }
    var playing by remember(current.id) { mutableStateOf(false) }
    var controls by remember(current.id) { mutableStateOf(true) }
    var deleting by remember { mutableStateOf<GalleryItem?>(null) }
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val pause by rememberUpdatedState({ playing = false; controls = true })
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) pause()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val dismiss = { onDismiss(pager.currentPage) }
    WorkspaceDialog(onDismissRequest = dismiss) {
        val colors = MaterialTheme.colorScheme
        val animate = progressMotionEnabled()
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val compact = maxHeight < 440.dp
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    WtaIconButton(dismiss, Icons.Outlined.Close, Strings.close)
                    AnimatedContent(pager.currentPage, modifier = Modifier.weight(1f), label = "previewFile") { page ->
                        val file = items[page]
                        Column {
                            Text(file.name, style = MaterialTheme.typography.titleSmall, maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                            val details = listOfNotNull(
                                "${page + 1} / ${items.size}",
                                file.formattedFileSize.takeIf { file.fileSize > 0 },
                                file.formattedDuration.takeIf { file.duration > 0 }
                            )
                            Text(details.joinToString("  ·  "), style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (current.type == GalleryItemType.VIDEO) {
                        IconToggleButton(checked = sound, onCheckedChange = { sound = it }) {
                            Icon(if (sound) Icons.Outlined.VolumeUp else Icons.Outlined.VolumeOff, Strings.enableAudio)
                        }
                    }
                    WtaIconButton({ pause(); deleting = current }, Icons.Outlined.Delete, Strings.delete,
                        enabled = !pager.isScrollInProgress)
                }
                HorizontalPager(
                    state = pager,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    key = { items[it].id },
                    pageSpacing = 8.dp
                ) { page ->
                    val item = items[page]
                    val frame = Modifier.fillMaxSize().graphicsLayer {
                        val distance = abs(pager.currentPage - page + pager.currentPageOffsetFraction).coerceIn(0f, 1f)
                        scaleX = if (animate && item.type == GalleryItemType.IMAGE) 1f - .05f * distance else 1f
                        scaleY = scaleX
                    }.clip(MaterialTheme.shapes.large).background(colors.surfaceContainerLow)
                    when {
                        item.type == GalleryItemType.IMAGE -> GalleryImageViewer(item, frame)
                        page == pager.settledPage -> GalleryVideoPlayer(
                            item = item, resume = null, isCurrentPage = page == pager.currentPage,
                            isPlaying = playing && !pager.isScrollInProgress, enableAudio = sound,
                            showControls = controls || !playing, onPlayStateChange = { playing = it; controls = true },
                            onVideoEnded = { pause() }, onToggleControls = { controls = !controls },
                            playbackSpeed = speed, onSpeedChange = { speed = it }, modifier = frame
                        )
                        else -> AsyncImage(item.thumbnailPath?.let { File(it) }, item.name, frame, contentScale = ContentScale.Fit)
                    }
                }
                if (items.size > 1 && !compact) GalleryThumbnailStrip(
                    count = items.size, currentIndex = pager.currentPage,
                    position = { pager.currentPage + pager.currentPageOffsetFraction },
                    isVideo = { items[it].type == GalleryItemType.VIDEO },
                    onScroll = {},
                    onItemClick = { target ->
                        scope.launch {
                            if (animate) pager.animateScrollToPage(target) else pager.scrollToPage(target)
                        }
                    }
                ) { index ->
                    val item = items[index]
                    AsyncImage(File(item.thumbnailPath ?: item.path), item.name, Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop)
                }
            }
        }
    }
    deleting?.let { item ->
        GalleryRemoveDialog(listOf(item), { deleting = null }) { onDelete(item) }
    }
}

@Composable
internal fun GalleryRemoveDialog(items: List<GalleryItem>, cancel: () -> Unit, remove: () -> Unit) {
    WtaAlertDialog(
        title = Strings.deleteConfirmTitle,
        icon = Icons.Outlined.Delete,
        onDismissRequest = cancel,
        content = {
            Text(if (items.size == 1) items.first().name else "${items.size} ${Strings.galleryItemCount}",
                style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (items.size > 1) items.take(3).forEach { item ->
                Text(item.name, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        dismissButton = { TextButton(onClick = cancel) { Text(Strings.cancel) } },
        confirmButton = {
            Button(onClick = remove, colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError
            )) { Text(Strings.delete) }
        }
    )
}
