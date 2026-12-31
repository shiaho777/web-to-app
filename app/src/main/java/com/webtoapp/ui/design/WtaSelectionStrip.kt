package com.webtoapp.ui.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.webtoapp.ui.theme.LocalAnimationSettings
import kotlin.math.roundToInt
import ui.feice.mochi.anim.MochiSpringState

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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun connectedShapes(index: Int, count: Int): ToggleButtonShapes = when {
    count <= 1 -> ToggleButtonDefaults.shapes()
    index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
    index == count - 1 -> ButtonGroupDefaults.connectedTrailingButtonShapes()
    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
}

private class StripDrag {
    var position by mutableStateOf<Float?>(null)
    var releasedAt by mutableStateOf<Float?>(null)

    var releaseCount by mutableIntStateOf(0)
    val compensation by lazy(LazyThreadSafetyMode.NONE) { MochiSpringState(0f) }

    fun finish(): Float? {
        val last = position ?: return null
        releasedAt = last
        releaseCount++
        position = null
        return last
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun WtaSelectionStrip(
    count: Int,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    role: Role = Role.RadioButton,
    pagerPosition: (() -> Float)? = null,
    prominent: Boolean = false,
    content: @Composable ColumnScope.(Int, Boolean) -> Unit
) {
    if (count == 0) return
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val view = LocalView.current
    val haptics by rememberUpdatedState(LocalAnimationSettings.current.hapticsEnabled)
    val choose by rememberUpdatedState(onSelect)
    val current by rememberUpdatedState(selectedIndex)
    val drag = remember(count, rtl, enabled) { StripDrag() }
    val pager by rememberUpdatedState(pagerPosition)
    val active by remember(drag) {
        derivedStateOf {
            (drag.position ?: pager?.invoke()?.plus(drag.compensation.value))?.roundToInt()?.coerceIn(0, count - 1) ?: current
        }
    }
    val gesture = if (!enabled || count < 2) Modifier else Modifier.pointerInput(drag) {
        fun move(x: Float) {
            val next = stripPosition(x, size.width, count, rtl)
            if (haptics && next.roundToInt() != (drag.position?.roundToInt() ?: current)) performHaptic(view)
            drag.releasedAt = null
            drag.position = next
        }
        try {
            detectHorizontalDragGestures(
                onDragStart = { move(it.x) },
                onHorizontalDrag = { change, _ ->
                    change.consume()
                    move(change.position.x)
                },
                onDragCancel = { drag.finish() },
                onDragEnd = {
                    val target = drag.finish()?.roundToInt()
                    if (target != null && target != current) choose(target)
                }
            )
        } finally {
            drag.finish()
        }
    }
    if (LocalTonalControls.current) {
        val target = selectedIndex.coerceIn(0, count - 1)
        val trackingPager = pagerPosition != null
        val thumb = if (trackingPager) drag.compensation else remember(drag) { MochiSpringState(target.toFloat()) }
        val specs = mochiSpecs()
        val motion = MaterialTheme.motionScheme
        val animate = progressMotionEnabled()
        val dragging by remember(drag) { derivedStateOf { drag.position != null } }
        val lift by animateFloatAsState(
            if (dragging && animate) 1f else 0f,
            specs.control, label = "selectionPress"
        )
        val goal = if (trackingPager) 0f else target.toFloat()
        LaunchedEffect(thumb, dragging, goal, animate, specs, drag.releaseCount) {
            if (dragging) return@LaunchedEffect
            val released = drag.releasedAt
            if (!animate) {
                thumb.snapTo(goal)
            } else if (released != null) {
                thumb.snapTo(released - (pager?.invoke() ?: 0f))
            }
            drag.releasedAt = null
            if (thumb.value != goal || thumb.velocity != 0f) {
                withMotionFrames { thumb.animateTo(goal, specs.settle) }
            }
        }
        val palette = MaterialTheme.colorScheme
        val tab = role == Role.Tab || prominent
        val fill = if (tab) palette.primary else palette.primaryContainer
        val selectedInk = if (tab) palette.onPrimary else palette.onPrimaryContainer
        val shape = if (prominent) MaterialTheme.shapes.large else MaterialTheme.shapes.extraLarge
        Row(
            modifier.fillMaxWidth().selectableGroup().then(gesture).height(IntrinsicSize.Min)
                .clip(shape).drawBehind {
                    if (!tab) drawRect(palette.surfaceContainerLowest)
                    if (selectedIndex !in 0 until count && !dragging) return@drawBehind
                    val width = size.width / count
                    val position = drag.position ?: drag.releasedAt ?: ((pager?.invoke() ?: 0f) + thumb.value)
                    val offset = stripOffset(position, count, rtl)
                    val dx = (2.dp.toPx() + lift * 2.dp.toPx()).coerceIn(0f, width / 2f)
                    val dy = (if (tab) 4.dp else 2.dp).toPx() + lift * 2.dp.toPx()
                    drawRoundRect(
                        color = fill, alpha = if (enabled) 1f else WtaAlpha.Disabled,
                        topLeft = Offset(offset * width + dx, dy),
                        size = Size(width - dx * 2, (size.height - dy * 2).coerceAtLeast(0f)),
                        cornerRadius = CornerRadius(if (prominent) 16.dp.toPx() else size.height / 2)
                    )
                },
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(count) { index ->
                val checked = active == index
                val ink = animateColorAsState(
                    if (!enabled) palette.onSurface.copy(alpha = WtaAlpha.Disabled)
                    else if (checked) selectedInk else palette.onSurfaceVariant,
                    motion.fastEffectsSpec(), label = "selectionInk"
                )
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = WtaSize.TouchTarget)
                        .clip(shape).selectable(selectedIndex == index, enabled = enabled, role = role) {
                            if (index != current) {
                                if (haptics) performHaptic(view)
                                choose(index)
                            }
                        }.padding(horizontal = 5.dp, vertical = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    SelectionLabel(ink, checked) { content(index, checked) }
                }
            }
        }
        return
    }
    Row(
        modifier.fillMaxWidth().selectableGroup().then(gesture).height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(count) { index ->
            val checked = active == index
            ToggleButton(
                checked = checked,
                onCheckedChange = {
                    if (index != current) {
                        if (haptics) performHaptic(view)
                        choose(index)
                    }
                },
                enabled = enabled,
                shapes = connectedShapes(index, count),
                colors = when {
                    prominent -> ToggleButtonDefaults.toggleButtonColors()
                    else -> ToggleButtonDefaults.tonalToggleButtonColors()
                },
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = WtaSize.TouchTarget)
                    .semantics {
                        this.role = role
                        selected = index == selectedIndex
                    }
            ) {
                ProvideTextStyle(
                    if (checked) MaterialTheme.typography.labelLargeEmphasized else MaterialTheme.typography.labelLarge
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        content(index, checked)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SelectionLabel(ink: State<Color>, checked: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalContentColor provides ink.value) {
        ProvideTextStyle(
            if (checked) MaterialTheme.typography.labelLargeEmphasized else MaterialTheme.typography.labelLarge,
            content
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun tonalChoiceColors() = with(MaterialTheme.colorScheme) {
    ToggleButtonDefaults.tonalToggleButtonColors(
        containerColor = Color.Transparent,
        contentColor = onSurfaceVariant,
        checkedContainerColor = primaryContainer,
        checkedContentColor = onPrimaryContainer
    )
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
    val check = showChoiceCheck(options.size)
    WtaSelectionStrip(options.size, selectedIndex, onSelect, modifier, enabled) { index, active ->
        preview?.invoke(this, index, active)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            WtaInline(active && check) {
                Icon(Icons.Filled.Check, null, Modifier.size(WtaSize.IconSmall))
                Spacer(Modifier.width(4.dp))
            }
            Text(options[index], textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun showChoiceCheck(count: Int) = !LocalTonalControls.current && count <= 3 && LocalDensity.current.fontScale <= 1.15f

@Composable
internal fun WtaAdaptiveChoices(
    options: List<String>,
    selectedIndex: Int,
    enabled: Boolean,
    optionEnabled: (Int) -> Boolean = { true },
    onSelect: (Int) -> Unit
) {
    if (options.isEmpty()) return
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val typography = MaterialTheme.typography
    val mark = if (showChoiceCheck(options.size)) WtaSize.IconSmall + 4.dp else 0.dp
    fun widest(style: TextStyle) = with(density) {
        options.maxOf { measurer.measure(it, style, softWrap = false).size.width }.toDp()
    }
    val segment = remember(options, typography, measurer, density, mark) {
        maxOf(WtaSize.TouchTarget, maxOf(widest(typography.labelLarge), widest(typography.labelLargeEmphasized) + mark) + 12.dp)
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (segment * options.size + WtaSpacing.Tiny * 2 <= maxWidth && options.indices.all(optionEnabled)) {
            WtaSegmentedRow(options, selectedIndex, onSelect, enabled = enabled)
        } else {
            val slot = remember(options, typography, measurer, density) {
                widest(typography.bodyMedium) + 24.dp + 8.dp + WtaSize.Icon
            }
            val columns = if (options.size == 4 && slot * 2 + WtaSpacing.Small <= maxWidth) 2 else 1
            Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)) {
                options.indices.chunked(columns).forEach { indices ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                        indices.forEach { index ->
                            WtaSelectableRow(
                                title = options[index],
                                selected = selectedIndex == index,
                                modifier = Modifier.weight(1f),
                                enabled = enabled && optionEnabled(index),
                                onClick = { if (selectedIndex != index) onSelect(index) }
                            )
                        }
                    }
                }
            }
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
    if (LocalTonalControls.current) {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val style = MaterialTheme.typography.labelLargeEmphasized
        val titleStyle = MaterialTheme.typography.titleSmall
        val titleWidth = with(density) { measurer.measure(title, titleStyle, softWrap = false).size.width.toDp() }
        val slot = with(density) { labels.maxOfOrNull { measurer.measure(it, style, softWrap = false).size.width }?.toDp() ?: 0.dp }
        val required = maxOf(WtaSize.TouchTarget, slot + 12.dp) * labels.size + 3.dp * (labels.size - 1)
        BoxWithConstraints(modifier.fillMaxWidth().wtaSettingAnchor(title)) {
            val room = maxWidth - titleWidth - WtaSpacing.ContentGap
            val stripWidth = minOf(room, maxOf(required, maxWidth * .68f))
            if (room >= required) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = titleStyle, modifier = Modifier.weight(1f))
                    WtaSegmentedRow(labels, selected, onSelect, Modifier.width(stripWidth), enabled)
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)) {
                    Text(title, style = titleStyle)
                    WtaAdaptiveChoices(labels, selected, enabled, onSelect = onSelect)
                }
            }
        }
        return
    }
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
