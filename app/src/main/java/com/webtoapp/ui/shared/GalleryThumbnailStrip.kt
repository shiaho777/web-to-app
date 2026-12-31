package com.webtoapp.ui.shared

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.webtoapp.ui.design.WtaDefaults
import com.webtoapp.ui.design.WtaPopIn
import com.webtoapp.ui.design.WtaPopOut
import com.webtoapp.ui.design.progressMotionEnabled
import kotlin.math.abs

@Composable
internal fun GalleryThumbnailStrip(
    count: Int,
    currentIndex: Int,
    position: () -> Float,
    isVideo: (Int) -> Boolean,
    onScroll: (Boolean) -> Unit,
    onItemClick: (Int) -> Unit,
    thumbnail: @Composable BoxScope.(Int) -> Unit
) {
    if (count == 0) return
    val state = rememberLazyListState(initialFirstVisibleItemIndex = currentIndex.coerceIn(0, count - 1))
    val animate = progressMotionEnabled()
    val interaction by rememberUpdatedState(onScroll)
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress }.collect { interaction(it) }
    }
    DisposableEffect(state) { onDispose { interaction(false) } }
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars.exclude(WindowInsets.ime))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.widthIn(max = minOf(620.dp, (count.coerceAtMost(9) * 68 + 12).dp)),
            shape = MaterialTheme.shapes.extraLarge, color = WtaDefaults.floatingContainer, shadowElevation = 3.dp
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val side = 64.dp
                val edge = if (maxWidth >= (count.coerceAtMost(10) * 68 + 12).dp) 8.dp
                    else ((maxWidth - side) / 2).coerceAtLeast(0.dp)
                LaunchedEffect(currentIndex, count, edge) {
                    if (currentIndex !in 0 until count) return@LaunchedEffect
                    if (animate) state.animateScrollToItem(currentIndex) else state.scrollToItem(currentIndex)
                }
                LazyRow(
                    state = state,
                    modifier = Modifier.fillMaxWidth().selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(horizontal = edge, vertical = 8.dp)
                ) {
                    items(count) { index ->
                        val selected = index == currentIndex
                        Box(
                            Modifier.size(side).graphicsLayer {
                                val distance = if (animate) abs(position() - index).coerceIn(0f, 1f)
                                    else if (selected) 0f else 1f
                                scaleX = 1f - .15f * distance
                                scaleY = scaleX
                                alpha = 1f - .22f * distance
                            }.clip(MaterialTheme.shapes.medium)
                                .background(colors.surfaceContainerHighest)
                                .selectable(selected = selected, role = Role.Tab, onClick = { onItemClick(index) })
                        ) {
                            thumbnail(index)
                            if (isVideo(index)) {
                                Icon(Icons.Filled.PlayArrow, null, Modifier.align(Alignment.Center)
                                    .size(22.dp).background(colors.inverseSurface, CircleShape).padding(3.dp),
                                    tint = colors.inverseOnSurface)
                            }
                            androidx.compose.animation.AnimatedVisibility(
                                visible = selected, modifier = Modifier.align(Alignment.TopEnd),
                                enter = WtaPopIn, exit = WtaPopOut
                            ) {
                                Box { GallerySelectionMark() }
                            }
                        }
                    }
                }
            }
        }
    }
}
