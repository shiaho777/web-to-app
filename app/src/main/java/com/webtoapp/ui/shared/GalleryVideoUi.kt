package com.webtoapp.ui.shared

import com.webtoapp.ui.design.WtaDefaults
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.animation.animateColorAsState
import com.webtoapp.ui.design.WtaDropdownMenu
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.AnimatedContent
import androidx.compose.material3.*
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.*
import android.media.MediaPlayer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger

private val gallerySpeeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

internal fun MediaPlayer.applyGalleryPlaybackSpeed(speed: Float) {
    runCatching {
        val params = playbackParams
        if (params.speed != speed) playbackParams = params.setSpeed(speed)
    }.onFailure { AppLogger.w("Gallery", "Unable to change video speed", it) }
}

@Composable
internal fun BoxScope.GalleryVideoTitle(name: String) {
    if (name.isNotBlank()) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 6.dp, vertical = 4.dp)
        )
    }
}

@Composable
internal fun GalleryPlaybackSpeedMenu(
    speed: Float,
    onSelect: (Float) -> Unit,
    onExpandedChange: (Boolean) -> Unit = {}
) {
    var expanded by remember { mutableStateOf(false) }
    val onMenuChange by rememberUpdatedState(onExpandedChange)
    val label = Strings.mediaPlaybackSpeed
    val setExpanded: (Boolean) -> Unit = { open -> expanded = open; onMenuChange(open) }
    DisposableEffect(Unit) {
        onDispose { if (expanded) onMenuChange(false) }
    }
    Box {
        FilledTonalButton(
            onClick = { setExpanded(true) },
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.semantics { contentDescription = label }
        ) { Text("${speed}×") }
        WtaDropdownMenu(expanded = expanded, onDismissRequest = { setExpanded(false) }) {
            gallerySpeeds.forEach { value ->
                DropdownMenuItem(
                    text = { Text("${value}×") },
                    trailingIcon = { if (value == speed) Icon(Icons.Filled.Check, null) },
                    onClick = { onSelect(value); setExpanded(false) }
                )
            }
        }
    }
}


@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PlaybackButton(playing: Boolean, onToggle: () -> Unit, size: Dp = 56.dp) {
    val colors = MaterialTheme.colorScheme
    FilledIconToggleButton(
        checked = playing,
        onCheckedChange = { onToggle() },
        modifier = Modifier.size(size),
        shapes = IconButtonDefaults.toggleableShapes(),
        colors = IconButtonDefaults.filledIconToggleButtonColors(
            containerColor = colors.primary,
            contentColor = colors.onPrimary,
            checkedContainerColor = colors.primaryContainer,
            checkedContentColor = colors.onPrimaryContainer
        )
    ) {
        AnimatedContent(playing, label = "playback") { active ->
            Icon(if (active) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                if (active) Strings.pause else Strings.play, Modifier.size(size * .54f))
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun GalleryInfoBar(name: String, video: Boolean, index: Int, total: Int, onBack: () -> Unit) {
    Surface(
        modifier = Modifier.statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)
            .widthIn(max = 640.dp).fillMaxWidth(),
        color = WtaDefaults.floatingContainer, shape = MaterialTheme.shapes.extraLarge, shadowElevation = 3.dp
    ) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FilledTonalIconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, Strings.back)
            }
            Column(Modifier.weight(1f)) {
                Text(name.ifBlank { "${index + 1} / $total" }, style = MaterialTheme.typography.titleMediumEmphasized,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (name.isNotBlank()) Text("${index + 1} / $total",
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(if (video) Icons.Outlined.Videocam else Icons.Outlined.Image, null,
                Modifier.padding(end = 8.dp), tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun GalleryVideoControls(
    currentPosition: Long,
    duration: Long,
    isPlaying: Boolean,
    playbackSpeed: Float,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onSpeedMenuOpenChange: (Boolean) -> Unit
) {
    val end = duration.coerceAtLeast(0)
    var scrub by remember(end) { mutableStateOf<Float?>(null) }
    val interaction by rememberUpdatedState(onSpeedMenuOpenChange)
    DisposableEffect(end) {
        onDispose { if (scrub != null) interaction(false) }
    }
    val position = scrub?.let { (it * end).toLong() } ?: currentPosition.coerceIn(0, end)
    val colors = MaterialTheme.colorScheme
    val clockStyle = MaterialTheme.typography.labelMedium.copy(
        fontFeatureSettings = "tnum", textDirection = TextDirection.Ltr
    )
    val timeColor by animateColorAsState(
        if (scrub != null) colors.primary else colors.onSurface,
        MaterialTheme.motionScheme.fastEffectsSpec(), label = "scrubTime"
    )
    Surface(
        Modifier.windowInsetsPadding(WindowInsets.navigationBars.exclude(WindowInsets.ime))
            .padding(horizontal = 12.dp, vertical = 6.dp).widthIn(max = 620.dp).fillMaxWidth(),
        color = WtaDefaults.floatingContainer, shape = MaterialTheme.shapes.extraLarge, shadowElevation = 3.dp
    ) {
        Column(Modifier.padding(horizontal = 12.dp).padding(bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(mediaClock(position), style = clockStyle, color = timeColor)
                Slider(
                    value = scrub ?: (position.toFloat() / end.coerceAtLeast(1)),
                    onValueChange = { if (scrub == null) interaction(true); scrub = it },
                    onValueChangeFinished = { scrub?.let { onSeek((it * end).toLong().coerceIn(0, end)) }; scrub = null; interaction(false) },
                    modifier = Modifier.weight(1f),
                    enabled = end > 0
                )
                Text(mediaClock(end), style = clockStyle, color = colors.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(onClick = { onSeek((position - 10000).coerceAtLeast(0)) }, enabled = end > 0,
                    shapes = IconButtonDefaults.shapes()) { Icon(Icons.Filled.Replay10, Strings.cdSeekBack) }
                PlaybackButton(isPlaying, onPlayPause)
                FilledTonalIconButton(onClick = { onSeek((position + 10000).coerceAtMost(end)) }, enabled = end > 0,
                    shapes = IconButtonDefaults.shapes()) { Icon(Icons.Filled.Forward10, Strings.cdSeekForward) }
                GalleryPlaybackSpeedMenu(playbackSpeed, onSpeedChange, onSpeedMenuOpenChange)
            }
        }
    }
}

internal fun mediaClock(ms: Long): String {
    val seconds = ms / 1000
    val hours = seconds / 3600
    fun pair(n: Long) = n.toString().padStart(2, '0')
    return (if (hours > 0) "$hours:" else "") + pair(seconds / 60 % 60) + ":" + pair(seconds % 60)
}

@Composable
internal fun BoxScope.GallerySelectionMark() {
    Surface(Modifier.align(Alignment.TopEnd).padding(3.dp), shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
        Icon(Icons.Filled.Check, null, Modifier.size(21.dp).padding(3.dp))
    }
}
