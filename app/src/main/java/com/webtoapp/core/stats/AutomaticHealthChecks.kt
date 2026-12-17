package com.webtoapp.core.stats

import com.webtoapp.data.dao.WebAppSummary

internal data class HealthTarget(val url: String, val updatedAt: Long)

internal fun List<WebAppSummary>.healthTargets(): Map<Long, HealthTarget> =
    filter { AppHealthMonitor.canMonitor(it.appType, it.url) }
        .associate { it.id to HealthTarget(it.url, it.updatedAt) }

internal class AutomaticHealthChecks(
    private val latest: suspend () -> List<AppHealthRecord>,
    private val check: suspend (Map<Long, HealthTarget>) -> Unit,
    private val now: () -> Long = System::currentTimeMillis
) {
    private val active = mutableSetOf<Pair<Long, HealthTarget>>()

    suspend fun run(urls: Map<Long, HealthTarget>): Long {
        if (urls.isEmpty()) return INTERVAL_MS
        val claimed = synchronized(active) {
            urls.filter { (id, target) -> active.add(id to target) }
        }
        if (claimed.isEmpty()) return RETRY_MS
        try {
            val records = latest().associateBy { it.appId }
            val started = now()
            var next = if (claimed.size == urls.size) Long.MAX_VALUE else started + RETRY_MS
            val pending = claimed.filter { (id, target) ->
                val record = records[id]
                if (record != null && record.url == target.url &&
                    (target.updatedAt > started || record.checkedAt >= target.updatedAt) &&
                    started - record.checkedAt in 0 until INTERVAL_MS
                ) {
                    next = minOf(next, record.checkedAt + INTERVAL_MS)
                    false
                } else {
                    true
                }
            }
            if (pending.isNotEmpty()) check(pending)
            return (next - now()).coerceIn(RETRY_MS, INTERVAL_MS)
        } finally {
            synchronized(active) {
                claimed.forEach { (id, target) -> active.remove(id to target) }
            }
        }
    }

    companion object {
        const val INTERVAL_MS = 30 * 60 * 1000L
        private const val RETRY_MS = 60_000L
    }
}
