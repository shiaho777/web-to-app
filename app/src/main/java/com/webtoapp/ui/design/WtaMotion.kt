package com.webtoapp.ui.design

import ui.feice.mochi.anim.MochiSprings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

private class ScaledMotionScheme(private val scale: Float) : MotionScheme {
    private val base = MotionScheme.expressive()

    private fun <T> FiniteAnimationSpec<T>.scaled(): FiniteAnimationSpec<T> = when {
        scale == 1f -> this
        scale == 0f -> snap()
        this is SpringSpec -> spring(dampingRatio, stiffness / (scale * scale), visibilityThreshold)
        else -> this
    }

    private val standard = MochiSprings.crisp<Any>(390).scaled()
    private val fast = MochiSprings.snappy<Any>(285).scaled()
    private val slow = MochiSprings.smooth<Any>(490).scaled()
    private val standardEffects = base.defaultEffectsSpec<Any>().scaled()
    private val fastEffects = base.fastEffectsSpec<Any>().scaled()
    private val slowEffects = base.slowEffectsSpec<Any>().scaled()

    @Suppress("UNCHECKED_CAST")
    private fun <T> FiniteAnimationSpec<Any>.typed() = this as FiniteAnimationSpec<T>

    override fun <T> defaultSpatialSpec() = standard.typed<T>()
    override fun <T> fastSpatialSpec() = fast.typed<T>()
    override fun <T> slowSpatialSpec() = slow.typed<T>()
    override fun <T> defaultEffectsSpec() = standardEffects.typed<T>()
    override fun <T> fastEffectsSpec() = fastEffects.typed<T>()
    override fun <T> slowEffectsSpec() = slowEffects.typed<T>()
}

internal fun motionSchemeFor(scale: Float): MotionScheme =
    ScaledMotionScheme(scale)

object WtaMotion {
    val StandardEasing: Easing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)
    val EnterEasing: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
    val ExitEasing: Easing = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)
    val EmphasizedEasing: Easing = StandardEasing

    const val DurationQuick: Int = 100
    const val DurationMedium: Int = 200
    const val DurationSlow: Int = 300
    const val DurationDeliberate: Int = 400

    private data class Preferences(val scale: Float, val scheme: MotionScheme)

    private var preferences by mutableStateOf(Preferences(1f, motionSchemeFor(1f)))
    val durationScale: Float get() = preferences.scale
    val motionEnabled: Boolean get() = durationScale > 0f
    private val scheme: MotionScheme get() = preferences.scheme

    internal fun applyScheme(scale: Float, motionScheme: MotionScheme) {
        preferences = Preferences(scale, motionScheme)
    }

    fun <T> enterEffect(): FiniteAnimationSpec<T> = scheme.defaultEffectsSpec()
    fun <T> exitEffect(): FiniteAnimationSpec<T> = scheme.fastEffectsSpec()
    fun <T> pressSpring(): FiniteAnimationSpec<T> = scheme.fastSpatialSpec()
    fun <T> settleSpring(): FiniteAnimationSpec<T> = scheme.defaultSpatialSpec()
    fun <T> snapSpring(): FiniteAnimationSpec<T> = scheme.fastEffectsSpec()
    fun <T> bouncySpring(): FiniteAnimationSpec<T> = scheme.fastSpatialSpec()

    private fun <T> timed(duration: Int, delay: Int, easing: Easing): TweenSpec<T> =
        tween((duration * durationScale).toInt(), (delay * durationScale).toInt(), easing)

    fun <T> standardTween(durationMillis: Int = DurationMedium, delayMillis: Int = 0): TweenSpec<T> =
        timed(durationMillis, delayMillis, StandardEasing)

    fun <T> enterTween(durationMillis: Int = DurationMedium, delayMillis: Int = 0): TweenSpec<T> =
        timed(durationMillis, delayMillis, EnterEasing)

    fun <T> exitTween(durationMillis: Int = DurationQuick, delayMillis: Int = 0): TweenSpec<T> =
        timed(durationMillis, delayMillis, ExitEasing)
}
