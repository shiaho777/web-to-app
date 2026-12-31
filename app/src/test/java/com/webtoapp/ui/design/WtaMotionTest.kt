package com.webtoapp.ui.design

import ui.feice.mochi.anim.MochiSprings
import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.material3.MotionScheme
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class WtaMotionTest {
    @Test
    fun `readings compare numeric fields before units and page totals`() {
        assertThat(readingDirection("9 MB", "10 MB")).isEqualTo(1)
        assertThat(readingDirection("10 / 12", "9 / 12")).isEqualTo(-1)
        assertThat(readingDirection("01:59", "02:00")).isEqualTo(1)
        assertThat(readingDirection("1.25 GB", "1.20 GB")).isEqualTo(-1)
        assertThat(readingDirection("—", "9")).isEqualTo(0)
    }

    @Test
    fun `normal speed uses Mochi springs and expressive effects`() {
        val scheme = motionSchemeFor(1f)
        assertThat(scheme.defaultSpatialSpec<Float>()).isEqualTo(MochiSprings.crisp<Float>(390))
        assertThat(scheme.fastSpatialSpec<Float>()).isEqualTo(MochiSprings.snappy<Float>(285))
        assertThat(scheme.slowSpatialSpec<Float>()).isEqualTo(MochiSprings.smooth<Float>(490))
        assertThat(scheme.fastEffectsSpec<Float>()).isEqualTo(MotionScheme.expressive().fastEffectsSpec<Float>())
    }

    @Test
    fun `speed affects duration without changing damping`() {
        val normal = motionSchemeFor(1f).defaultSpatialSpec<Float>() as SpringSpec
        val slow = motionSchemeFor(1.5f).defaultSpatialSpec<Float>() as SpringSpec
        val fast = motionSchemeFor(0.7f).defaultSpatialSpec<Float>() as SpringSpec
        assertThat(slow.dampingRatio).isEqualTo(normal.dampingRatio)
        assertThat(fast.dampingRatio).isEqualTo(normal.dampingRatio)
        assertThat(slow.stiffness).isWithin(0.01f).of(normal.stiffness / 2.25f)
        assertThat(fast.stiffness).isWithin(0.01f).of(normal.stiffness / 0.49f)
    }

    @Test
    fun `motion specs are reused for controls on the same speed setting`() {
        for (scale in listOf(0f, 0.7f, 1f, 1.5f)) {
            val scheme = motionSchemeFor(scale)
            assertThat(scheme.defaultSpatialSpec<Float>()).isSameInstanceAs(scheme.defaultSpatialSpec<Int>())
            assertThat(scheme.fastSpatialSpec<Float>()).isSameInstanceAs(scheme.fastSpatialSpec<Int>())
            assertThat(scheme.fastEffectsSpec<Float>()).isSameInstanceAs(scheme.fastEffectsSpec<Int>())
        }
    }

    @Test
    fun `instant mode removes all motion and delay`() {
        val scheme = motionSchemeFor(0f)
        val specs = listOf(
            scheme.fastSpatialSpec<Float>(), scheme.defaultSpatialSpec<Float>(), scheme.slowSpatialSpec<Float>(),
            scheme.fastEffectsSpec<Float>(), scheme.defaultEffectsSpec<Float>(), scheme.slowEffectsSpec<Float>()
        )
        specs.forEach { assertThat(it).isEqualTo(SnapSpec<Float>()) }
    }
}
