package com.webtoapp.core.stats

import com.webtoapp.core.logging.AppLogger
import kotlinx.coroutines.flow.Flow
import java.util.TimeZone

class AppStatsRepository(private val dao: AppUsageStatsDao) {

    companion object {
        private const val TAG = "AppStatsRepository"
    }

    val allStats: Flow<List<AppUsageStats>> = dao.getAllStats()

    fun getStatsByAppId(appId: Long): Flow<AppUsageStats?> = dao.getStatsByAppIdFlow(appId)

    fun getMostUsedApps(limit: Int = 10): Flow<List<AppUsageStats>> = dao.getMostUsedApps(limit)

    fun getMostTimeSpentApps(limit: Int = 10): Flow<List<AppUsageStats>> = dao.getMostTimeSpentApps(limit)

    fun getRecentlyUsedApps(since: Long): Flow<List<AppUsageStats>> = dao.getRecentlyUsedApps(since)

    suspend fun recordLaunch(appId: Long, timestamp: Long = System.currentTimeMillis(), zone: TimeZone = TimeZone.getDefault()) {
        dao.recordUsage(appId, timestamp, 0, 0, zone)
    }

    suspend fun recordUsageDuration(
        appId: Long,
        durationMs: Long,
        timestamp: Long = System.currentTimeMillis(),
        sessionMs: Long = durationMs,
        zone: TimeZone = TimeZone.getDefault()
    ) {
        if (durationMs > 0) dao.recordUsage(appId, timestamp, durationMs, sessionMs, zone)
    }

    suspend fun getOverallStats(): OverallStats {
        return try {
            val launches = dao.getTotalLaunchCount()
            val usage = dao.getTotalUsageMs()
            val active = dao.getActiveAppCount()
            val avg = if (launches > 0) usage / launches else 0L
            OverallStats(
                totalLaunchCount = launches,
                totalUsageMs = usage,
                activeAppCount = active,
                avgSessionMs = avg
            )
        } catch (e: Exception) {
            AppLogger.e(TAG, "获取汇总统计失败: ${e.message}")
            OverallStats()
        }
    }

    suspend fun clearAllStats() = dao.deleteAllStats()

    suspend fun clearStatsForApp(appId: Long) = dao.deleteByAppId(appId)

    fun getAllLatestHealthRecords(): Flow<List<AppHealthRecord>> = dao.getAllLatestHealthRecords()

    fun getLatestHealthRecord(appId: Long, siteId: String = "") = dao.getLatestHealthRecordFlow(appId, siteId)

    internal fun getHealthHistory(key: HealthKey, since: Long) = dao.getHealthHistory(key.appId, since, key.siteId)

    internal suspend fun healthSettings(appId: Long, target: HealthTarget): HealthSettings? =
        dao.getHealthSettings(appId, target.projectUrl, target.updatedAt)

    internal suspend fun saveHealthRecord(record: AppHealthRecord, target: HealthTarget): Boolean =
        dao.saveHealthIfCurrent(record, target.projectUrl, target.updatedAt)

    suspend fun getRecentHealthRecords(appId: Long, limit: Int = 50): List<AppHealthRecord> {
        return try {
            dao.getRecentHealthRecords(appId, limit)
        } catch (e: Exception) {
            AppLogger.e(TAG, "获取健康记录失败: ${e.message}")
            emptyList()
        }
    }

    suspend fun getUptimePercent(appId: Long, siteId: String = ""): Float {
        val since = System.currentTimeMillis() - 24 * 60 * 60 * 1000
        return dao.getUptimePercent(appId, since, siteId) ?: 0f
    }

    suspend fun cleanupOldHealthRecords() {
        val sevenDaysAgo = System.currentTimeMillis() - 7 * 24 * 60 * 60 * 1000L
        dao.cleanupOldRecords(sevenDaysAgo)
    }
}

data class OverallStats(
    val totalLaunchCount: Int = 0,
    val totalUsageMs: Long = 0,
    val activeAppCount: Int = 0,
    val avgSessionMs: Long = 0
) {
    val formattedTotalUsage: String
        get() = StatsFormat.formatDuration(totalUsageMs)

    val formattedAvgSession: String
        get() = StatsFormat.formatDuration(avgSessionMs)
}

object StatsFormat {
    fun formatDuration(durationMs: Long): String {
        if (durationMs <= 0L) return com.webtoapp.core.i18n.Strings.statsDurationUnderOneMinute
        val totalSeconds = durationMs / 1000
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        return when {
            hours > 0 -> String.format(
                com.webtoapp.core.i18n.Strings.statsDurationHoursMinutes,
                hours,
                minutes
            )
            minutes > 0 -> String.format(
                com.webtoapp.core.i18n.Strings.statsDurationMinutes,
                minutes
            )
            else -> com.webtoapp.core.i18n.Strings.statsDurationUnderOneMinute
        }
    }

    fun formatRelative(timestamp: Long): String {
        if (timestamp <= 0L) return com.webtoapp.core.i18n.Strings.statsNeverUsed
        val diff = System.currentTimeMillis() - timestamp
        val minutes = diff / 60_000
        val hours = minutes / 60
        val days = hours / 24
        return when {
            minutes < 1 -> com.webtoapp.core.i18n.Strings.statsJustNow
            minutes < 60 -> String.format(com.webtoapp.core.i18n.Strings.statsMinutesAgo, minutes)
            hours < 24 -> String.format(com.webtoapp.core.i18n.Strings.statsHoursAgo, hours)
            days < 30 -> String.format(com.webtoapp.core.i18n.Strings.statsDaysAgo, days)
            else -> String.format(com.webtoapp.core.i18n.Strings.statsMonthsAgo, (days / 30).coerceAtLeast(1))
        }
    }
}
