package com.webtoapp.core.port

internal object ServerStartupRetry {
    const val EARLY_ATTEMPTS = 5

    fun delayMs(attempt: Int, intervalMs: Long): Long =
        if (attempt < EARLY_ATTEMPTS) minOf(intervalMs, 25L shl attempt) else intervalMs
}
