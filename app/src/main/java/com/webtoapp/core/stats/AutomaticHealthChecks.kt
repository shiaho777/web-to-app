package com.webtoapp.core.stats

internal class AutomaticHealthChecks(
    private val latest: suspend () -> List<AppHealthRecord>,
    private val check: suspend (Map<HealthKey, HealthTarget>) -> Unit,
    private val now: () -> Long = System::currentTimeMillis,
    private val hostUpdatedAt: Long = 0L
) {
    private val active = mutableSetOf<Pair<HealthKey, HealthTarget>>()

    suspend fun run(urls: Map<HealthKey, HealthTarget>): Long {
        if (urls.isEmpty()) return INTERVAL_MS
        val claimed = synchronized(active) {
            urls.filter { (id, target) -> active.add(id to target) }
        }
        if (claimed.isEmpty()) return RETRY_MS
        try {
            val records = latest().associateBy { it.key }
            val started = now()
            var next = if (claimed.size == urls.size) Long.MAX_VALUE else started + RETRY_MS
            val pending = claimed.filter { (id, target) ->
                val record = records[id] ?: return@filter true
                if (hostUpdatedAt <= started && record.checkedAt < hostUpdatedAt &&
                    record.status == HealthStatus.OFFLINE && record.httpStatusCode in RECHECK_AFTER_UPDATE
                ) return@filter true
                if (record.url == target.url &&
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
        private val RECHECK_AFTER_UPDATE = setOf(401, 403, 404)
        private const val RETRY_MS = 60_000L
    }
}
