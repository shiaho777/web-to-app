package com.webtoapp.ui.plugin

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.google.common.truth.Truth.assertThat
import kotlin.math.abs
import org.junit.Test

class PluginFanLayoutTest {

    @Test
    fun hiddenToolbarRespectsProjectChoiceEvenWhenAPluginRequestsFloating() {
        for (requested in listOf(false, true)) {
            assertThat(shouldShowPluginHandle(toolbarVisible = false, hidePluginFloatingButton = false, floatingRequested = requested)).isTrue()
            assertThat(shouldShowPluginHandle(toolbarVisible = false, hidePluginFloatingButton = true, floatingRequested = requested)).isFalse()
        }
    }

    @Test
    fun visibleToolbarPreservesPluginEntryPreference() {
        for (hidden in listOf(false, true)) {
            assertThat(shouldShowPluginHandle(toolbarVisible = true, hidePluginFloatingButton = hidden, floatingRequested = false)).isFalse()
            assertThat(shouldShowPluginHandle(toolbarVisible = true, hidePluginFloatingButton = hidden, floatingRequested = true)).isTrue()
        }
    }

    @Test
    fun `one plugin activates directly and many fan out`() {
        assertThat(pluginHandleClickAction(0)).isEqualTo(PluginHandleClick.OPEN_SHEET)
        assertThat(pluginHandleClickAction(1)).isEqualTo(PluginHandleClick.ACTIVATE_ONLY)
        assertThat(pluginHandleClickAction(2)).isEqualTo(PluginHandleClick.FAN_OUT)
        assertThat(pluginHandleClickAction(9)).isEqualTo(PluginHandleClick.FAN_OUT)
    }

    @Test
    fun `repeated drags stop at each edge and reversing moves immediately`() {
        val bounds = PluginDragBounds(IntSize(348, 648), IntSize(48, 48))
        var fraction = Offset(0.5f, 0.5f)
        repeat(10) { fraction = bounds.drag(fraction, Offset(-1000f, 700f)) }
        assertThat(bounds.position(fraction)).isEqualTo(IntOffset(0, 600))
        fraction = bounds.drag(fraction, Offset(1f, -1f))
        assertThat(bounds.position(fraction)).isEqualTo(IntOffset(1, 599))
        repeat(10) { fraction = bounds.drag(fraction, Offset(1000f, -1000f)) }
        assertThat(bounds.position(fraction)).isEqualTo(IntOffset(300, 0))
    }

    @Test
    fun `panel follows rotation and resizing even when one axis has no travel`() {
        val portrait = PluginDragBounds(IntSize(360, 780), IntSize(330, 480))
        val landscape = PluginDragBounds(IntSize(780, 360), IntSize(560, 320))
        val fraction = portrait.drag(Offset(0.5f, 0.5f), Offset(60f, 75f))
        assertThat(portrait.position(fraction)).isEqualTo(IntOffset(30, 225))
        assertThat(landscape.position(fraction)).isEqualTo(IntOffset(220, 30))
        val small = PluginDragBounds(IntSize(330, 200), IntSize(330, 230))
        assertThat(small.position(fraction)).isEqualTo(IntOffset.Zero)
        assertThat(small.drag(fraction, Offset(-4f, 7f))).isEqualTo(fraction)
    }

    @Test
    fun `menus fit all corners and edges in portrait landscape and split screen`() {
        for (area in listOf(IntSize(344, 720), IntSize(720, 344), IntSize(286, 356))) {
            val right = area.width - 48
            val bottom = area.height - 48
            for (x in listOf(0, right / 2, right)) {
                for (y in listOf(0, bottom / 2, bottom)) {
                    val hub = IntOffset(x, y)
                    for (count in listOf(2, 4, 7, 10)) {
                        val targets = requireNotNull(pluginFanPositions(count, area, hub, 48)) {
                            "Missing targets for $area at $hub with $count entries"
                        }
                        assertThat(targets).hasSize(count)
                        val placed = mutableListOf(hub)
                        for (point in targets) {
                            assertThat(point.x).isIn(0..right)
                            assertThat(point.y).isIn(0..bottom)
                            assertThat(placed.none { abs(it.x - point.x) < 48 && abs(it.y - point.y) < 48 }).isTrue()
                            placed.add(point)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `the sheet replaces the entire fan when there is no room`() {
        assertThat(pluginFanPositions(0, IntSize.Zero, IntOffset.Zero, 48)).isEmpty()
        assertThat(pluginFanPositions(2, IntSize(90, 90), IntOffset.Zero, 48)).isNull()
        assertThat(pluginFanPositions(100, IntSize(300, 500), IntOffset(200, 90), 48)).isNull()
    }
}
