package com.webtoapp.ui.design

import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext

internal class MotionFrameClock(
    private val source: MonotonicFrameClock,
    private val limitStep: () -> Boolean = { true }
) : MonotonicFrameClock {
    private var last = Long.MIN_VALUE
    private var time = 0L

    override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R = source.withFrameNanos { now ->
        if (last == Long.MIN_VALUE) {
            time = now
        } else {
            val elapsed = (now - last).coerceAtLeast(0L)
            time += if (elapsed > 25_000_000L && limitStep()) 25_000_000L else elapsed
        }
        last = now
        onFrame(time)
    }
}

internal suspend fun <T> withMotionFrames(block: suspend CoroutineScope.() -> T): T {
    val source = checkNotNull(currentCoroutineContext()[MonotonicFrameClock])
    return withContext(MotionFrameClock(source), block)
}
