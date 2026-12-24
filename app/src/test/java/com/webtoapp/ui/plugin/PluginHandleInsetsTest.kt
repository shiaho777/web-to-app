package com.webtoapp.ui.plugin

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.union
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.google.common.truth.Truth.assertThat
import com.webtoapp.data.model.KeyboardAdjustMode
import org.junit.Test

class PluginHandleInsetsTest {
    private val density = Density(2.75f)
    private val bars = WindowInsets(left = 32, top = 99, right = 16, bottom = 66)

    @Test
    fun bothModesLeaveTheSameUsableHeightBeforeDuringAndAfterKeyboardAnimation() {
        for (height in listOf(0, 40, 360, 822, 260, 0)) {
            val ime = WindowInsets(bottom = height)
            val safe = bars.union(ime)
            val resize = pluginHandleInsets(KeyboardAdjustMode.RESIZE, safe, ime)
            val overlay = pluginHandleInsets(KeyboardAdjustMode.NOTHING, safe, ime)
            val expected = 1850 - maxOf(height, 66)
            assertThat(1850 - height - resize.getBottom(density)).isEqualTo(expected)
            assertThat(1850 - overlay.getBottom(density)).isEqualTo(expected)
        }
    }

    @Test
    fun resizingOnlyExcludesTheBottomKeyboardInset() {
        val ime = WindowInsets(left = 12, top = 10, right = 8, bottom = 822)
        val insets = pluginHandleInsets(KeyboardAdjustMode.RESIZE, bars.union(ime), ime)
        assertThat(insets.getBottom(density)).isEqualTo(0)
        assertThat(insets.getTop(density)).isEqualTo(99)
        for (direction in LayoutDirection.entries) {
            assertThat(insets.getLeft(density, direction)).isEqualTo(32)
            assertThat(insets.getRight(density, direction)).isEqualTo(16)
        }
    }
}
