package com.webtoapp.ui.design

import ui.feice.mochi.anim.MochiSprings
import ui.feice.mochi.anim.MochiMotionTokens
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.material3.MotionScheme
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class WtaMotionTest {
    @Test
    fun `default motion uses original Mochi specs without reinterpreting the curves`() {
        val specs = MochiSpecs(1f)
        assertThat(specs.page).isSameInstanceAs(MochiMotionTokens.Page)
        assertThat(specs.present).isSameInstanceAs(MochiMotionTokens.Present)
        assertThat(specs.settle).isSameInstanceAs(MochiMotionTokens.Settle)
        assertThat(specs.control).isSameInstanceAs(MochiMotionTokens.Control)
        assertThat(specs.fadeIn).isSameInstanceAs(MochiMotionTokens.Fade)
        assertThat(specs.fadeOut).isSameInstanceAs(MochiMotionTokens.FadeOut)
    }

    @Test
    fun `scaled motion preserves spring damping and converts only height thresholds to pixels`() {
        val base = MochiMotionTokens.Settle as SpringSpec
        val slow = MochiSpecs(1.5f)
        val settle = slow.settle as SpringSpec
        val height = settle.forPixels() as SpringSpec
        assertThat(settle.dampingRatio).isEqualTo(base.dampingRatio)
        assertThat(settle.stiffness).isWithin(.01f).of(base.stiffness / 2.25f)
        assertThat(settle.visibilityThreshold).isEqualTo(base.visibilityThreshold)
        assertThat(height.visibilityThreshold).isEqualTo(.5f)
        assertThat(height.stiffness).isEqualTo(settle.stiffness)
        assertThat((slow.fadeIn as TweenSpec).durationMillis).isEqualTo(225)
        assertThat((slow.fadeOut as TweenSpec).durationMillis).isEqualTo(180)
        with(MochiSpecs(0f)) {
            listOf(page, present, control, this.settle, fadeIn, fadeOut).forEach {
                assertThat(it).isInstanceOf(SnapSpec::class.java)
            }
        }
    }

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
