package com.webtoapp.core.stats

internal class AutomaticHealthChecks(
    private val latest: suspend () -> List<AppHealthRecord>,
    private val check: suspend (Map<Long, String>) -> Unit,
    private val now: () -> Long = System::currentTimeMillis
) {
    private val active = mutableSetOf<Pair<Long, String>>()

    suspend fun run(urls: Map<Long, String>): Long {
        if (urls.isEmpty()) return INTERVAL_MS
        val claimed = synchronized(active) {
            urls.filter { (id, url) -> active.add(id to url) }
        }
        if (claimed.isEmpty()) return RETRY_MS
        try {
            val records = latest().associateBy { it.appId }
            val started = now()
            var next = if (claimed.size == urls.size) Long.MAX_VALUE else started + RETRY_MS
            val pending = claimed.filter { (id, url) ->
                val record = records[id]
                if (record != null && record.url == url && started - record.checkedAt in 0 until INTERVAL_MS) {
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
                claimed.forEach { (id, url) -> active.remove(id to url) }
            }
        }
    }

    companion object {
        const val INTERVAL_MS = 30 * 60 * 1000L
        private const val RETRY_MS = 60_000L
    }
}
