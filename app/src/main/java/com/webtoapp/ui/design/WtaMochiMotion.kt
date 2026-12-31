package com.webtoapp.ui.design

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.webtoapp.ui.theme.LocalAnimationSettings
import ui.feice.mochi.anim.MochiMotionTokens
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults

internal fun FiniteAnimationSpec<Float>.atSpeed(scale: Float): FiniteAnimationSpec<Float> = when {
    scale <= 0f -> snap()
    scale == 1f -> this
    this is SpringSpec -> spring(dampingRatio, stiffness / (scale * scale), visibilityThreshold)
    this is TweenSpec -> tween((durationMillis * scale).toInt(), (delay * scale).toInt(), easing)
    else -> this
}

internal fun FiniteAnimationSpec<Float>.forPixels(): FiniteAnimationSpec<Float> =
    if (this is SpringSpec) spring(dampingRatio, stiffness, .5f) else this

internal class MochiSpecs(scale: Float) {
    val page = MochiMotionTokens.Page.atSpeed(scale)
    val settle = MochiMotionTokens.Settle.atSpeed(scale)
    val control = MochiMotionTokens.Control.atSpeed(scale)
    val present = MochiMotionTokens.Present.atSpeed(scale)
    val fadeIn = MochiMotionTokens.Fade.atSpeed(scale)
    val fadeOut = MochiMotionTokens.FadeOut.atSpeed(scale)
}

private val normalSpecs = MochiSpecs(1f)
private val instantSpecs = MochiSpecs(0f)

@Composable
internal fun mochiSpecs(): MochiSpecs {
    val scale = if (progressMotionEnabled()) LocalAnimationSettings.current.speed else 0f
    return when (scale) {
        1f -> normalSpecs
        0f -> instantSpecs
        else -> remember(scale) { MochiSpecs(scale) }
    }
}

@Composable
internal fun wtaFlingBehavior(): FlingBehavior =
    if (progressMotionEnabled()) MochiScrollDefaults.flingBehavior() else ScrollableDefaults.flingBehavior()
