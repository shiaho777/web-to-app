package com.webtoapp.ui.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import ui.feice.mochi.anim.MochiSpringState

data class WtaTab(
    val label: String,
    val count: Int? = null
)

internal class PagerTabMotion(private val pager: PagerState) {
    private var requestId = 0L
    private var scroll: Job? = null
    private var compensation: Job? = null
    private val gap = MochiSpringState(0f)
    private val page get() = pager.currentPage + pager.currentPageOffsetFraction
    val position get() = page + gap.value
    var requested by mutableStateOf<Int?>(null)
        private set

    fun select(scope: CoroutineScope, target: Int, spec: FiniteAnimationSpec<Float>) {
        if (target !in 0 until pager.pageCount || requested == target) return
        val id = ++requestId
        scroll?.cancel()
        requested = target
        scroll = scope.launch {
            try {
                if (spec !is SpringSpec) {
                    compensation?.cancel()
                    gap.snapTo(0f)
                    pager.scrollToPage(target)
                    return@launch
                }
                val before = position
                val distance = target - before
                if (abs(distance) > 2f) {
                    pager.scrollToPage(target - distance.sign.toInt())
                    compensation?.cancel()
                    gap.snapTo(before - page)
                    compensation = scope.launch { withMotionFrames { gap.animateTo(0f, spec) } }
                }
                withMotionFrames { pager.animateScrollToPage(target, animationSpec = spec) }
            } finally {
                if (requestId == id) requested = null
            }
        }
    }
}

@Composable
internal fun WtaTabRow(
    tabs: List<WtaTab>,
    pagerState: PagerState,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val motion = remember(pagerState) { PagerTabMotion(pagerState) }
    val spec = mochiSpecs().settle
    WtaTabRow(
        tabs = tabs,
        selectedIndex = motion.requested ?: pagerState.currentPage,
        onTabSelected = { motion.select(scope, it, spec) },
        indicatorPosition = { motion.position },
        modifier = modifier
    )
}

@Composable
fun WtaTabRow(
    tabs: List<WtaTab>,
    selectedIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    indicatorPosition: (() -> Float)? = null
) {
    if (tabs.isEmpty()) return
    if (LocalTonalControls.current) {
        val density = LocalDensity.current
        val measure = rememberTextMeasurer()
        val style = MaterialTheme.typography.labelLargeEmphasized
        val slot = remember(tabs, style, measure, density) {
            val width = tabs.maxOf {
                val label = if ((it.count ?: 0) > 0) "${it.label} · ${it.count}" else it.label
                measure.measure(label, style, softWrap = false).size.width
            }
            with(density) { width.toDp() + 24.dp }
        }
        BoxWithConstraints(modifier.fillMaxWidth()) {
            if (maxOf(slot, WtaSize.TouchTarget) * tabs.size > maxWidth) {
                WtaCategoryTabs(
                    tabs.map { it.label }, selectedIndex, position = indicatorPosition,
                    counts = tabs.map { it.count?.takeIf { count -> count > 0 } }, onSelect = onTabSelected
                )
            } else {
                TabStrip(tabs, selectedIndex, onTabSelected, Modifier, indicatorPosition)
            }
        }
    } else {
        TabStrip(tabs, selectedIndex, onTabSelected, modifier, indicatorPosition)
    }
}

@Composable
private fun TabStrip(
    tabs: List<WtaTab>,
    selectedIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier,
    indicatorPosition: (() -> Float)?
) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    WtaSelectionStrip(
        count = tabs.size,
        selectedIndex = selectedIndex,
        onSelect = onTabSelected,
        modifier = modifier,
        role = Role.Tab,
        pagerPosition = indicatorPosition
    ) { index, selected ->
        val tab = tabs[index]
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Text(
                tab.label, modifier = Modifier.weight(1f, fill = false),
                maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis
            )
            WtaInline((tab.count ?: 0) > 0) {
                val badge by animateColorAsState(
                    if (selected) colors.onPrimaryContainer.copy(alpha = .10f) else colors.surfaceContainerHigh,
                    motion.fastEffectsSpec(), label = "tabBadge"
                )
                Spacer(Modifier.width(6.dp))
                WtaBadge(
                    text = (tab.count ?: 0).toString(), compact = true,
                    containerColor = badge, contentColor = LocalContentColor.current
                )
            }
        }
    }
}
