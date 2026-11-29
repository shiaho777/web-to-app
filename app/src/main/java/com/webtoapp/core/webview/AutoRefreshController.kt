package com.webtoapp.core.webview

import android.os.SystemClock
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive

internal class AutoRefreshController(
    private val intervalSec: Int,
    private val onReload: () -> Unit,
    private val elapsedRealtime: () -> Long = SystemClock::elapsedRealtime
) {

    private val intervalMs = intervalSec * 1000L
    private var deadlineMs = 0L

    private val _remainingSeconds = MutableStateFlow(0)
    val remainingSeconds: StateFlow<Int> = _remainingSeconds.asStateFlow()

    suspend fun runInForeground() {
        if (intervalSec <= 0) return
        if (deadlineMs == 0L) deadlineMs = elapsedRealtime() + intervalMs
        while (currentCoroutineContext().isActive) {
            var remainingMs = deadlineMs - elapsedRealtime()
            if (remainingMs <= 0L) {
                onReload()
                deadlineMs = elapsedRealtime() + intervalMs
                remainingMs = intervalMs
            }
            _remainingSeconds.value = secondsRemaining(remainingMs)
            delay((remainingMs - 1L) % 1000L + 1L)
        }
    }

    fun pauseBriefly(seconds: Int = 10) {
        if (deadlineMs == 0L) return
        val now = elapsedRealtime()
        val pauseMs = maxOf(intervalMs, (seconds.toLong() + 1L) * 1000L)
        val newDeadline = now + pauseMs
        if (deadlineMs >= newDeadline) return
        deadlineMs = newDeadline
        _remainingSeconds.value = secondsRemaining(pauseMs)
    }

    private fun secondsRemaining(remainingMs: Long): Int =
        ((remainingMs + 999L) / 1000L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
}
