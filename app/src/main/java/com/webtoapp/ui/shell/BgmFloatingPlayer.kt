package com.webtoapp.ui.shell

import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import com.webtoapp.ui.shared.PlaybackButton
import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Slider
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.clip
import coil.compose.AsyncImage
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.webtoapp.core.bgm.bgmAnchoredX
import com.webtoapp.core.bgm.bgmClampY
import com.webtoapp.core.i18n.Strings
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private const val IDLE_COLLAPSE_MS = 6500L

private class BallSpot {
    var x = 0f
    var y = 0f
    var downX = 0f
    var downY = 0f
    var lastX = 0f
    var lastY = 0f
    var moved = false
}

@Composable
fun BoxScope.BgmFloatingPlayer(
    title: String,
    playing: Boolean,
    elapsed: Long,
    duration: Long,
    cover: Any?,
    onSeek: (Long) -> Unit,
    onToggle: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit
) {
    val density = LocalDensity.current
    val marginPx = with(density) { 12.dp.toPx() }
    val slopPx = with(density) { 8.dp.toPx() }
    var parent by remember { mutableStateOf(IntSize.Zero) }
    var chip by remember { mutableStateOf(IntSize.Zero) }
    val spot = remember { BallSpot() }
    var x by remember { mutableFloatStateOf(marginPx) }
    var y by remember { mutableFloatStateOf(marginPx) }
    var anchorRight by remember { mutableStateOf(true) }
    var placed by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var scrubbing by remember { mutableStateOf(false) }
    var idleTick by remember { mutableIntStateOf(0) }

    fun publish(nx: Float, ny: Float) {
        spot.x = nx
        spot.y = ny
        x = nx
        y = ny
    }

    LaunchedEffect(expanded, idleTick, dragging, scrubbing) {
        if (!expanded || dragging || scrubbing) return@LaunchedEffect
        delay(IDLE_COLLAPSE_MS)
        expanded = false
    }

    LaunchedEffect(parent.width, parent.height, chip.width, chip.height, anchorRight, dragging) {
        if (dragging || parent.width <= 0 || chip.width <= 0) return@LaunchedEffect
        val targetX = bgmAnchoredX(anchorRight, chip.width.toFloat(), parent.width.toFloat(), marginPx)
        val targetY = if (!placed) {
            bgmClampY(marginPx * 6f, chip.height.toFloat(), parent.height.toFloat(), marginPx)
        } else {
            bgmClampY(spot.y, chip.height.toFloat(), parent.height.toFloat(), marginPx)
        }
        placed = true
        publish(targetX, targetY)
    }

    val moveBy = rememberUpdatedState<(Float, Float) -> Unit> { dx, dy ->
        val maxX = (parent.width - chip.width).toFloat().coerceAtLeast(0f)
        val maxY = (parent.height - chip.height).toFloat().coerceAtLeast(0f)
        val nx = if (parent.width > 0) (spot.x + dx).coerceIn(0f, maxX) else spot.x + dx
        val ny = if (parent.height > 0) (spot.y + dy).coerceIn(0f, maxY) else spot.y + dy
        publish(nx, ny)
    }
    val finishDrag = rememberUpdatedState<(Boolean) -> Unit> { moved ->
        dragging = false
        if (!moved) {
            expanded = !expanded
            idleTick++
            return@rememberUpdatedState
        }
        val parentWidth = parent.width.toFloat()
        anchorRight = parentWidth <= 0f || spot.x + chip.width / 2f >= parentWidth / 2f
    }

    Box(
        modifier = Modifier
            .matchParentSize()
            .onSizeChanged { parent = it }
    )
    Popup(
        alignment = Alignment.TopStart,
        offset = IntOffset(x.roundToInt(), y.roundToInt()),
        properties = PopupProperties(
            focusable = false,
            clippingEnabled = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        val handle = Modifier
                        .pointerInteropFilter { event ->
                            when (event.actionMasked) {
                                MotionEvent.ACTION_DOWN -> {
                                    dragging = true
                                    spot.moved = false
                                    spot.downX = event.rawX
                                    spot.downY = event.rawY
                                    spot.lastX = event.rawX
                                    spot.lastY = event.rawY
                                    true
                                }
                                MotionEvent.ACTION_MOVE -> {
                                    val dx = event.rawX - spot.lastX
                                    val dy = event.rawY - spot.lastY
                                    spot.lastX = event.rawX
                                    spot.lastY = event.rawY
                                    if (abs(event.rawX - spot.downX) + abs(event.rawY - spot.downY) > slopPx) {
                                        spot.moved = true
                                    }
                                    moveBy.value(dx, dy)
                                    true
                                }
                                MotionEvent.ACTION_UP -> {
                                    val moved = spot.moved
                                    spot.moved = false
                                    finishDrag.value(moved)
                                    true
                                }
                                MotionEvent.ACTION_CANCEL -> {
                                    spot.moved = false
                                    finishDrag.value(true)
                                    true
                                }
                                else -> false
                            }
                        }

        val size = Modifier.onSizeChanged { chip = it }
        if (expanded) {
            MusicPanel(title, playing, elapsed, duration, cover,
                onSeek = { idleTick++; onSeek(it) },
                onToggle = { idleTick++; onToggle() },
                onPrevious = { idleTick++; onPrevious() },
                onNext = { idleTick++; onNext() },
                onClose = { expanded = false; onClose() },
                modifier = size.width(with(density) { (parent.width - marginPx * 2).coerceAtLeast(1f).toDp().coerceAtMost(344.dp) }),
                handle = handle,
                onScrub = { scrubbing = it }
            )
        } else {
            Surface(modifier = size.then(handle), shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, shadowElevation = 6.dp) {
                TrackArtwork(cover, playing, Modifier.size(48.dp))
            }
        }
    }
}

@Composable
private fun TrackArtwork(cover: Any?, playing: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.background(if (playing) colors.primary else colors.primaryContainer), contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.MusicNote, Strings.bgmFloatingPlayer, tint = if (playing) colors.onPrimary else colors.onPrimaryContainer)
        if (cover != null) AsyncImage(cover, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
    }
}

private fun clock(ms: Long) = "${ms / 60000}:${(ms / 1000 % 60).toString().padStart(2, '0')}"

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MusicPanel(
    title: String, playing: Boolean, elapsed: Long, duration: Long, cover: Any?,
    onSeek: (Long) -> Unit, onToggle: () -> Unit, onPrevious: () -> Unit,
    onNext: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier,
    handle: Modifier = Modifier, onScrub: (Boolean) -> Unit = {}
) {
    var scrub by remember(title, duration) { mutableStateOf<Float?>(null) }
    androidx.compose.runtime.DisposableEffect(title, duration) { onDispose { onScrub(false) } }
    val progress = scrub ?: (elapsed.toFloat() / duration.coerceAtLeast(1L)).coerceIn(0f, 1f)
    val colors = MaterialTheme.colorScheme
    val paper = colors.surfaceContainerLowest
    val ink = colors.onSurface
    val secondary = colors.onSurfaceVariant
    Surface(modifier, MaterialTheme.shapes.extraLarge, paper, ink, shadowElevation = 3.dp) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(handle.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TrackArtwork(cover, playing, Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)))
                    Column {
                        Text(Strings.bgmTitle, color = colors.primary, style = MaterialTheme.typography.labelMedium)
                        Text(title.ifBlank { Strings.bgmFloatingPlayer }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                }
                IconButton(onClick = onClose, shapes = IconButtonDefaults.shapes()) { Icon(Icons.Filled.Close, Strings.close, tint = secondary) }
            }
            Slider(value = progress, onValueChange = { scrub = it; onScrub(true) },
                onValueChangeFinished = { scrub?.let { onSeek((it * duration).toLong()) }; scrub = null; onScrub(false) },
                enabled = duration > 0)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(clock(scrub?.let { (it * duration).toLong() } ?: elapsed), color = secondary, style = MaterialTheme.typography.labelMedium)
                FilledTonalIconButton(onClick = onPrevious, shapes = IconButtonDefaults.shapes()) { Icon(Icons.Filled.SkipPrevious, Strings.bgmPrevious) }
                PlaybackButton(playing, onToggle, 52.dp)
                FilledTonalIconButton(onClick = onNext, shapes = IconButtonDefaults.shapes()) { Icon(Icons.Filled.SkipNext, Strings.bgmNext) }
                Text(clock(duration), style = MaterialTheme.typography.labelMedium, color = secondary)
            }
        }
    }
}
