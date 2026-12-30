package com.webtoapp.data.model

import kotlin.math.ceil

enum class LottieScale { CENTER, FIT, CROP }

data class LottieSplashOptions(
    val background: Int = -1,
    val scale: LottieScale = LottieScale.FIT,
    val speed: Float = 1f,
    val plays: Int = 1
) {
    val cycles: Int get() = plays.coerceIn(1, 10)

    fun cycleMillis(sourceMillis: Float): Long {
        val rate = if (speed.isFinite()) speed.coerceIn(0.25f, 3f) else 1f
        return ceil(sourceMillis.toDouble() / rate).toLong().coerceAtLeast(1)
    }

    fun totalMillis(sourceMillis: Float): Long = cycleMillis(sourceMillis) * cycles
}
