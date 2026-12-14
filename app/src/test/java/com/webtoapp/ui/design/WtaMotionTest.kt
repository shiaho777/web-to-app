package com.webtoapp.ui.design

import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.material3.MotionScheme
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class WtaMotionTest {
    @Test
    fun `normal speed preserves expressive motion`() {
        val scheme = motionSchemeFor(1f)
        assertThat(scheme.defaultSpatialSpec<Float>()).isEqualTo(MotionScheme.expressive().defaultSpatialSpec<Float>())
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
    fun `instant mode removes all motion and delay`() {
        val scheme = motionSchemeFor(0f)
        val specs = listOf(
            scheme.fastSpatialSpec<Float>(), scheme.defaultSpatialSpec<Float>(), scheme.slowSpatialSpec<Float>(),
            scheme.fastEffectsSpec<Float>(), scheme.defaultEffectsSpec<Float>(), scheme.slowEffectsSpec<Float>()
        )
        specs.forEach { assertThat(it).isEqualTo(SnapSpec<Float>()) }
    }
}
