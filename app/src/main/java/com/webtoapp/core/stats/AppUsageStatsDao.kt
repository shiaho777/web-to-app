package com.webtoapp.core.stats

import androidx.room.*
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.WebViewConfig
import kotlinx.coroutines.flow.Flow

data class HealthSettings(val apkExportConfig: ApkExportConfig?, val webViewConfig: WebViewConfig)

private const val CURRENT_PROJECT = "id = :appId AND url = :url AND updatedAt = :updatedAt"

private const val HEALTH_CHECK_NOT_IN_FUTURE =
    "checkedAt <= strftime('%s', 'now') * 1000 + CAST(substr(strftime('%f', 'now'), 4) AS INTEGER)"

private const val LATEST_APP_HEALTH =
    "SELECT * FROM app_health_records WHERE appId = :appId AND siteId = :siteId AND $HEALTH_CHECK_NOT_IN_FUTURE ORDER BY checkedAt DESC, id DESC LIMIT 1"

@Dao
interface AppUsageStatsDao {

    @Query("SELECT * FROM app_usage_stats WHERE appId = :appId")
    suspend fun getStatsByAppId(appId: Long): AppUsageStats?

    @Query("SELECT * FROM app_usage_stats WHERE appId = :appId")
    fun getStatsByAppIdFlow(appId: Long): Flow<AppUsageStats?>

    @Query("SELECT * FROM app_usage_stats ORDER BY lastUsedAt DESC")
    fun getAllStats(): Flow<List<AppUsageStats>>

    @Query("SELECT * FROM app_usage_stats ORDER BY launchCount DESC LIMIT :limit")
    fun getMostUsedApps(limit: Int = 10): Flow<List<AppUsageStats>>

    @Query("SELECT * FROM app_usage_stats ORDER BY totalUsageMs DESC LIMIT :limit")
    fun getMostTimeSpentApps(limit: Int = 10): Flow<List<AppUsageStats>>

    @Query("SELECT * FROM app_usage_stats WHERE lastUsedAt > :since ORDER BY lastUsedAt DESC")
    fun getRecentlyUsedApps(since: Long): Flow<List<AppUsageStats>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(stats: AppUsageStats): Long

    @Update
    suspend fun update(stats: AppUsageStats)

    @Query("DELETE FROM app_usage_stats WHERE appId = :appId")
    suspend fun deleteByAppId(appId: Long)

    @Query("DELETE FROM app_usage_stats")
    suspend fun deleteAllStats()

    @Transaction
    suspend fun recordUsage(appId: Long, timestamp: Long, durationMs: Long, sessionMs: Long, zone: java.util.TimeZone) {
        val current = getStatsByAppId(appId)
        val next = (current ?: AppUsageStats(appId = appId, createdAt = timestamp))
            .record(timestamp, durationMs, sessionMs, zone)
        if (current == null) insert(next) else update(next)
    }

    @Query("SELECT COALESCE(SUM(launchCount), 0) FROM app_usage_stats")
    suspend fun getTotalLaunchCount(): Int

    @Query("SELECT COALESCE(SUM(totalUsageMs), 0) FROM app_usage_stats")
    suspend fun getTotalUsageMs(): Long

    @Query("SELECT COUNT(*) FROM app_usage_stats WHERE launchCount > 0")
    suspend fun getActiveAppCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHealthRecord(record: AppHealthRecord): Long

    @Query("SELECT apkExportConfig, webViewConfig FROM web_apps WHERE $CURRENT_PROJECT")
    suspend fun getHealthSettings(appId: Long, url: String, updatedAt: Long): HealthSettings?

    @Query("SELECT EXISTS(SELECT 1 FROM web_apps WHERE $CURRENT_PROJECT)")
    suspend fun isCurrentProject(appId: Long, url: String, updatedAt: Long): Boolean

    @Transaction
    suspend fun saveHealthIfCurrent(record: AppHealthRecord, projectUrl: String, updatedAt: Long): Boolean {
        if (!isCurrentProject(record.appId, projectUrl, updatedAt)) return false
        insertHealthRecord(record)
        return true
    }

    @Query(LATEST_APP_HEALTH)
    suspend fun getLatestHealthRecord(appId: Long, siteId: String = ""): AppHealthRecord?

    @Query(LATEST_APP_HEALTH)
    fun getLatestHealthRecordFlow(appId: Long, siteId: String = ""): Flow<AppHealthRecord?>

    @Query("SELECT * FROM app_health_records WHERE appId = :appId AND siteId = :siteId AND checkedAt > :since ORDER BY checkedAt ASC")
    fun getHealthHistory(appId: Long, since: Long, siteId: String = ""): Flow<List<AppHealthRecord>>

    @Query("SELECT * FROM app_health_records WHERE appId = :appId ORDER BY checkedAt DESC LIMIT :limit")
    suspend fun getRecentHealthRecords(appId: Long, limit: Int = 50): List<AppHealthRecord>

    @Query("SELECT * FROM app_health_records ORDER BY checkedAt DESC")
    suspend fun getAllHealthRecords(): List<AppHealthRecord>

    @Query("""
        SELECT h.* FROM (SELECT DISTINCT appId, siteId FROM app_health_records) keys
        JOIN app_health_records h ON h.id = (
            SELECT id FROM app_health_records
            WHERE appId = keys.appId AND siteId = keys.siteId AND $HEALTH_CHECK_NOT_IN_FUTURE
            ORDER BY checkedAt DESC, id DESC LIMIT 1
        )
    """)
    fun getAllLatestHealthRecords(): Flow<List<AppHealthRecord>>

    @Query("DELETE FROM app_health_records WHERE checkedAt < :before")
    suspend fun cleanupOldRecords(before: Long)

    @Query("""
        SELECT CAST(
            SUM(CASE WHEN status = 'ONLINE' OR status = 'SLOW' THEN 1 ELSE 0 END) AS FLOAT
        ) / COUNT(*)
        FROM app_health_records
        WHERE appId = :appId AND siteId = :siteId AND checkedAt > :since AND $HEALTH_CHECK_NOT_IN_FUTURE
    """)
    suspend fun getUptimePercent(appId: Long, since: Long, siteId: String = ""): Float?
}
