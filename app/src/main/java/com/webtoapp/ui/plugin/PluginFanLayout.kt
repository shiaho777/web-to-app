package com.webtoapp.ui.plugin

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

internal enum class PluginHandleClick {
    OPEN_SHEET,
    ACTIVATE_ONLY,
    FAN_OUT
}

internal fun pluginHandleClickAction(entryCount: Int): PluginHandleClick = when {
    entryCount <= 0 -> PluginHandleClick.OPEN_SHEET
    entryCount == 1 -> PluginHandleClick.ACTIVATE_ONLY
    else -> PluginHandleClick.FAN_OUT
}

internal class PluginDragBounds(area: IntSize, item: IntSize) {
    val travel = IntOffset(
        (area.width - item.width).coerceAtLeast(0),
        (area.height - item.height).coerceAtLeast(0)
    )

    fun position(fraction: Offset): IntOffset = IntOffset(
        (travel.x * fraction.x.coerceIn(0f, 1f)).roundToInt(),
        (travel.y * fraction.y.coerceIn(0f, 1f)).roundToInt()
    )

    fun drag(fraction: Offset, delta: Offset): Offset = Offset(
        if (travel.x == 0) fraction.x else (fraction.x + delta.x / travel.x).coerceIn(0f, 1f),
        if (travel.y == 0) fraction.y else (fraction.y + delta.y / travel.y).coerceIn(0f, 1f)
    )
}

internal fun pluginFanPositions(
    count: Int,
    area: IntSize,
    hub: IntOffset,
    diameter: Int
): List<IntOffset>? {
    if (count <= 0) return emptyList()
    if (diameter <= 0) return null
    val right = area.width - diameter
    val bottom = area.height - diameter
    if (right < 0 || bottom < 0) return null
    val horizontal = if (hub.x <= right / 2) 1 else -1
    val vertical = if (hub.y <= bottom / 2) 1 else -1
    val step = diameter * 1.75
    val farthest = hypot(maxOf(hub.x, right - hub.x).toDouble(), maxOf(hub.y, bottom - hub.y).toDouble())
    val result = mutableListOf<IntOffset>()
    var ring = 1
    while (ring * step <= farthest + 1) {
        val slots = minOf(8 * ring, 32)
        val radius = step * ring
        val candidates = (-slots / 2 until slots / 2).mapNotNull { index ->
            val angle = Math.PI / 4 + index * 2 * Math.PI / slots
            val x = hub.x + (horizontal * radius * cos(angle)).roundToInt()
            val y = hub.y + (vertical * radius * sin(angle)).roundToInt()
            if (x in 0..right && y in 0..bottom) index to IntOffset(x, y) else null
        }
        result += candidates.sortedBy { abs(it.first) }
            .take(count - result.size)
            .sortedBy { it.first }
            .map { it.second }
        if (result.size == count) return result
        ring++
    }
    return null
}
