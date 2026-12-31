package com.webtoapp.ui.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.abs
import ui.feice.mochi.anim.MochiSpringState

@Composable
internal fun rememberTabPosition(index: Int): State<Float> {
    val spring = remember { MochiSpringState(index.toFloat()) }
    val settle = mochiSpecs().settle
    LaunchedEffect(spring, index, settle) {
        if (spring.value != index.toFloat() || spring.velocity != 0f) {
            withMotionFrames { spring.animateTo(index.toFloat(), settle) }
        }
    }
    return remember(spring) { derivedStateOf { spring.value } }
}

@Composable
internal fun WtaCategoryTabs(
    labels: List<String>,
    index: Int,
    embedded: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    position: (() -> Float)? = null,
    counts: List<Int?>? = null,
    onSelect: (Int) -> Unit
) {
    if (labels.isEmpty()) return
    val active = index.coerceIn(labels.indices)
    val readPosition = position ?: run {
        val slide = rememberTabPosition(active)
        remember(slide) { { slide.value } }
    }
    val colors = MaterialTheme.colorScheme
    val selectedInk = if (embedded) colors.onPrimaryContainer else colors.onPrimary
    val idleInk = colors.onSurfaceVariant
    val style = MaterialTheme.typography.labelLargeEmphasized
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val widths = remember(labels, counts, style, measurer, density) {
        labels.mapIndexed { tab, label ->
            val count = counts?.getOrNull(tab)
            val text = if (count == null) label else "$label · $count"
            with(density) { measurer.measure(text, style, softWrap = false).size.width.toDp() }
        }
    }
    BoxWithConstraints(
        if (embedded) modifier.fillMaxWidth().clip(CircleShape).background(colors.surfaceContainerLowest)
        else modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(bottom = WtaSpacing.Small)
    ) {
        val edge = if (embedded) 0.dp else WtaSpacing.Medium
        val space = maxWidth - edge * 2
        val padding = (18 downTo if (embedded) 5 else 9).firstOrNull { pad ->
            widths.fold(0.dp) { total, width -> total + maxOf(WtaSize.TouchTarget, width + pad.dp * 2) } <= space
        }?.dp ?: 14.dp
        PrimaryScrollableTabRow(
            selectedTabIndex = active,
            containerColor = Color.Transparent,
            minTabWidth = WtaSize.TouchTarget,
            edgePadding = edge,
            divider = {},
            indicator = {
                val indicator = Modifier.tabIndicatorLayout { measurable, constraints, tabs ->
                    val page = readPosition().coerceIn(0f, tabs.lastIndex.toFloat())
                    val index = page.toInt()
                    val from = tabs[index]
                    val to = tabs.getOrElse(index + 1) { from }
                    val fraction = page - index
                    val start = (from.left + (to.left - from.left) * fraction).roundToPx()
                    val width = (from.width + (to.width - from.width) * fraction).roundToPx()
                    val child = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                    layout(width, child.height) { child.placeRelative(start, 0) }
                }
                if (enabled) Box(
                    indicator
                        .fillMaxHeight().padding(horizontal = 1.dp, vertical = if (embedded) 2.dp else 5.dp)
                        .background(if (embedded) colors.primaryContainer else colors.primary, CircleShape)
                )
            }
        ) {
            labels.forEachIndexed { tab, label ->
                val count = counts?.getOrNull(tab)
                val ink = remember(readPosition, enabled, tab, idleInk, selectedInk) {
                    ColorProducer {
                        val match = if (enabled) (1f - abs(readPosition() - tab)).coerceIn(0f, 1f) else 0f
                        lerp(idleInk, selectedInk, match)
                    }
                }
                Tab(
                    selected = tab == active && enabled,
                    enabled = enabled,
                    onClick = rememberHapticClick { onSelect(tab) },
                    selectedContentColor = if (count == null) idleInk else selectedInk,
                    unselectedContentColor = idleInk,
                    modifier = Modifier.zIndex(1f).heightIn(min = WtaSize.TouchTarget).clip(CircleShape)
                        .then(if (embedded) Modifier.wtaSettingAnchor(label) else Modifier)
                ) {
                    val inset = Modifier.padding(horizontal = padding, vertical = 10.dp)
                    if (count != null) {
                        Row(inset, verticalAlignment = Alignment.CenterVertically) {
                            BasicText(label + " · ", style = style, color = ink, maxLines = 1, softWrap = false)
                            WtaReading(count.toString(), style = style)
                        }
                    } else BasicText(label, inset, style = style, color = ink, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
