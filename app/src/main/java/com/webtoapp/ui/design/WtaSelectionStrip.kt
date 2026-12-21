package com.webtoapp.ui.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.webtoapp.ui.theme.LocalAnimationSettings
import kotlin.math.roundToInt

internal fun stripPosition(x: Float, width: Int, count: Int, rtl: Boolean): Float {
    if (width <= 0 || count <= 1) return 0f
    val start = if (rtl) width - x else x
    return (start / width * count - .5f).coerceIn(0f, count - 1f)
}

internal fun stripOffset(position: Float, count: Int, rtl: Boolean): Float {
    if (count <= 1) return 0f
    val slot = position.coerceIn(0f, count - 1f)
    return if (rtl) count - 1 - slot else slot
}

@Composable
internal fun WtaSelectionStrip(
    count: Int,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    role: Role = Role.RadioButton,
    pagerPosition: (() -> Float)? = null,
    showMark: Boolean = true,
    content: @Composable ColumnScope.(Int, Boolean) -> Unit
) {
    if (count == 0) return
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val view = LocalView.current
    val haptics by rememberUpdatedState(LocalAnimationSettings.current.hapticsEnabled)
    val choose by rememberUpdatedState(onSelect)
    val current by rememberUpdatedState(selectedIndex)
    var drag by remember(count, rtl, enabled) { mutableStateOf<Float?>(null) }
    val active = drag?.roundToInt() ?: selectedIndex
    val position by animateFloatAsState(
        drag ?: selectedIndex.coerceIn(0, count - 1).toFloat(),
        if (drag == null) motion.fastSpatialSpec() else snap(),
        label = "selectionPosition"
    )
    val indicator = if (enabled) colors.primaryContainer else colors.onSurface.copy(alpha = .08f)
    val gesture = if (!enabled || count < 2) Modifier else Modifier.pointerInput(count, rtl) {
        fun move(x: Float) {
            val next = stripPosition(x, size.width, count, rtl)
            if (haptics && next.roundToInt() != (drag?.roundToInt() ?: current)) performHaptic(view)
            drag = next
        }
        try {
            detectHorizontalDragGestures(
                onDragStart = { move(it.x) },
                onHorizontalDrag = { change, _ ->
                    change.consume()
                    move(change.position.x)
                },
                onDragCancel = { drag = null },
                onDragEnd = {
                    val target = drag?.roundToInt()
                    drag = null
                    if (target != null && target != current) choose(target)
                }
            )
        } finally {
            drag = null
        }
    }
    val trackShape = MaterialTheme.shapes.extraLarge
    val slotShape = MaterialTheme.shapes.large
    Row(
        modifier.fillMaxWidth()
            .clip(trackShape)
            .background(colors.surfaceContainerLow)
            .border(colors.choiceBorder(enabled = enabled), trackShape)
            .padding(WtaSpacing.Tiny)
            .selectableGroup()
            .then(gesture)
            .drawBehind {
                if (active !in 0 until count) return@drawBehind
                val slot = size.width / count
                val start = stripOffset(drag ?: pagerPosition?.invoke() ?: position, count, rtl)
                val bounds = Size(slot, size.height)
                val radius = minOf(bounds.minDimension / 2, slotShape.topStart.toPx(bounds, this))
                drawRoundRect(indicator, Offset(slot * start, 0f), bounds, CornerRadius(radius))
                if (showMark) {
                    val width = minOf(slot * .4f, 24.dp.toPx())
                    drawRoundRect(
                        colors.onPrimaryContainer.copy(alpha = if (enabled) 1f else WtaAlpha.Disabled),
                        Offset(slot * (start + .5f) - width / 2, size.height - 5.dp.toPx()),
                        Size(width, 2.dp.toPx()), CornerRadius(1.dp.toPx())
                    )
                }
            }.height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(count) { index ->
            val checked = active == index
            val foreground by animateColorAsState(
                when {
                    !enabled -> colors.onSurface.copy(alpha = WtaAlpha.Disabled)
                    checked -> colors.onPrimaryContainer
                    else -> colors.onSurfaceVariant
                }, motion.fastEffectsSpec(), label = "selectionLabel"
            )
            Column(
                Modifier.weight(1f).fillMaxHeight().heightIn(min = WtaSize.TouchTarget)
                    .clip(slotShape)
                    .selectable(
                        selected = index == selectedIndex,
                        enabled = enabled,
                        role = role,
                        interactionSource = null,
                        indication = wtaControlIndication(leadingMark = false),
                        onClick = {
                            if (index != current) {
                                if (haptics) performHaptic(view)
                                choose(index)
                            }
                        }
                    ).padding(horizontal = 4.dp, vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                val column = this
                CompositionLocalProvider(LocalContentColor provides foreground) {
                    ProvideTextStyle(
                        if (checked) MaterialTheme.typography.labelLargeEmphasized
                        else MaterialTheme.typography.labelLarge
                    ) { column.content(index, checked) }
                }
            }
        }
    }
}

@Composable
fun WtaSegmentedRow(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    preview: (@Composable ColumnScope.(Int, Boolean) -> Unit)? = null
) {
    val check = options.size <= 3 && LocalDensity.current.fontScale <= 1.15f
    WtaSelectionStrip(options.size, selectedIndex, onSelect, modifier, enabled, showMark = !check) { index, active ->
        preview?.invoke(this, index, active)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (active && check) {
                Icon(Icons.Filled.Check, null, Modifier.size(WtaSize.IconSmall))
                Spacer(Modifier.width(4.dp))
            }
            Text(options[index], textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun WtaLabeledChoices(
    title: String,
    labels: List<String>,
    selected: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onSelect: (Int) -> Unit
) {
    val stacked = LocalDensity.current.fontScale > 1.1f || labels.any { it.length > 6 } || title.length > 5
    val titleStyle = MaterialTheme.typography.titleSmallEmphasized
    val anchored = modifier.fillMaxWidth().wtaSettingAnchor(title)
    if (stacked) {
        Column(anchored) {
            Text(title, style = titleStyle, modifier = Modifier.padding(vertical = 8.dp))
            WtaSegmentedRow(labels, selected, onSelect, enabled = enabled)
        }
    } else {
        Row(anchored, verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = titleStyle, modifier = Modifier.weight(1f))
            WtaSegmentedRow(labels, selected, onSelect, Modifier.fillMaxWidth(.72f), enabled)
        }
    }
}
