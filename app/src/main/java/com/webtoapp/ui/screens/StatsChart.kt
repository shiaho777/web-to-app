package com.webtoapp.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.webtoapp.ui.design.rememberHapticClick

internal data class StatsPoint(
    val value: Long,
    val caption: String,
    val description: String,
    val color: Color
)

@Composable
internal fun StatsChart(
    points: List<StatsPoint>,
    selection: Int,
    onPick: (Int) -> Unit,
    onPreview: (Int?) -> Unit
) {
    if (points.isEmpty()) return
    val peak = points.maxOf { it.value }.coerceAtLeast(1)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val currentSelection by rememberUpdatedState(selection)
    val pick by rememberUpdatedState(onPick)
    val preview by rememberUpdatedState(onPreview)
    val tick by rememberUpdatedState(rememberHapticClick {})
    val colors = MaterialTheme.colorScheme
    var drag by remember(points.size) { mutableIntStateOf(-1) }
    val motion = MaterialTheme.motionScheme
    Row(Modifier.fillMaxWidth().pointerInput(points.size, rtl) {
        fun move(x: Float) {
            val physical = (x / size.width.coerceAtLeast(1) * points.size).toInt().coerceIn(points.indices)
            val index = if (rtl) points.lastIndex - physical else physical
            if (index != drag) {
                drag = index
                preview(index)
                tick()
            }
        }
        try {
            detectHorizontalDragGestures(
                onDragStart = { move(it.x) },
                onDragCancel = { drag = -1; preview(null) },
                onDragEnd = {
                    val next = drag
                    drag = -1
                    preview(null)
                    if (next >= 0 && next != currentSelection) pick(next)
                }
            ) { change, _ -> move(change.position.x) }
        } finally {
            drag = -1
            preview(null)
        }
    }) {
        points.forEachIndexed { index, point ->
            val active = index == if (drag >= 0) drag else selection
            val ratio by animateFloatAsState((point.value.toFloat() / peak).coerceIn(0f, 1f),
                motion.defaultSpatialSpec(), label = "barHeight")
            val background by animateColorAsState(if (active) colors.primaryContainer else Color.Transparent,
                motion.fastEffectsSpec(), label = "pointSelection")
            val ink by animateColorAsState(if (active) colors.onPrimaryContainer else point.color,
                motion.fastEffectsSpec(), label = "pointInk")
            Column(
                Modifier.weight(1f).clip(MaterialTheme.shapes.medium).background(background)
                    .clickable(onClick = rememberHapticClick { onPick(index) })
                    .semantics { selected = active; contentDescription = point.description }
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(Modifier.height(68.dp).fillMaxWidth(.5f).widthIn(max = 28.dp),
                    contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth().height(if (point.value > 0) (68.dp * ratio).coerceIn(5.dp, 68.dp) else 4.dp)
                        .clip(CircleShape).background(if (point.value > 0 || active) ink else point.color.copy(alpha = .45f)))
                }
                if (point.caption.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(point.caption, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, color = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant)
                }
            }
        }
    }
}
