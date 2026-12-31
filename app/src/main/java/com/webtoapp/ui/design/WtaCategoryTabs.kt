package com.webtoapp.ui.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

@Composable
internal fun WtaCategoryTabs(
    labels: List<String>,
    index: Int,
    embedded: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit
) {
    if (labels.isEmpty()) return
    val active = index.coerceIn(labels.indices)
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.labelLargeEmphasized
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val widths = remember(labels, style, measurer, density) {
        labels.map { with(density) { measurer.measure(it, style, softWrap = false).size.width.toDp() } }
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
                if (enabled) Box(
                    Modifier.tabIndicatorOffset(active, matchContentSize = false)
                        .fillMaxHeight().padding(horizontal = 1.dp, vertical = if (embedded) 2.dp else 5.dp)
                        .background(if (embedded) colors.primaryContainer else colors.primary, CircleShape)
                )
            }
        ) {
            labels.forEachIndexed { position, label ->
                Tab(
                    selected = position == active && enabled,
                    enabled = enabled,
                    onClick = rememberHapticClick { onSelect(position) },
                    selectedContentColor = if (embedded) colors.onPrimaryContainer else colors.onPrimary,
                    unselectedContentColor = colors.onSurfaceVariant,
                    modifier = Modifier.zIndex(1f).heightIn(min = WtaSize.TouchTarget).clip(CircleShape)
                        .then(if (embedded) Modifier.wtaSettingAnchor(label) else Modifier)
                ) {
                    Text(
                        label, style = style, maxLines = 1, softWrap = false,
                        modifier = Modifier.padding(horizontal = padding, vertical = 10.dp)
                    )
                }
            }
        }
    }
}
