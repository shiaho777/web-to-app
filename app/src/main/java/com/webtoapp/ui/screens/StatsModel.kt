package com.webtoapp.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.stats.*
import com.webtoapp.data.dao.WebAppSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal enum class UsagePeriod { ALL, WEEK, TODAY }
internal enum class UsageSort { LAUNCHES, TIME, RECENT }

internal data class UsageRow(val app: WebAppSummary, val stats: AppUsageStats, val value: UsageDay)
internal data class UsageReport(val rows: List<UsageRow>, val trend: List<UsageDay>) {
    val launches = rows.sumOf { it.value.launches }
    val duration = rows.sumOf { it.value.durationMs }
}

internal fun usageReport(
    apps: List<WebAppSummary>,
    stats: List<AppUsageStats>,
    week: List<LocalDay>,
    period: UsagePeriod,
    selectedDay: Int?
): UsageReport {
    val projects = apps.associateBy { it.id }
    val days = week.associate { it.key to UsageDay(it.key) }.toMutableMap()
    val date = selectedDay ?: week.last().key.takeIf { period == UsagePeriod.TODAY }
    val rows = stats.mapNotNull { entry ->
        val app = projects[entry.appId] ?: return@mapNotNull null
        var value = UsageDay(date ?: 0)
        for (day in entry.daily.orEmpty()) {
            val total = days[day.date] ?: continue
            days[day.date] = total.plusUsage(day)
            if (date == null || date == day.date) value = value.plusUsage(day)
        }
        if (date == null && period == UsagePeriod.ALL) {
            value = UsageDay(0, entry.launchCount, entry.totalUsageMs, entry.lastUsedAt)
        }
        if (value.launches <= 0 && value.durationMs <= 0) null else UsageRow(app, entry, value)
    }
    return UsageReport(rows, days.values.toList())
}

private fun UsageDay.plusUsage(next: UsageDay) = copy(
    launches = launches + next.launches,
    durationMs = durationMs + next.durationMs,
    lastUsedAt = maxOf(lastUsedAt, next.lastUsedAt)
)

internal fun WebAppSummary.matchesStats(query: String) =
    query.isBlank() || name.contains(query.trim(), true) || url.contains(query.trim(), true)

internal data class CheckProgress(val total: Int, val pending: Set<HealthKey>)

internal class StatsModel(
    private val repository: AppStatsRepository,
    private val monitor: AppHealthMonitor
) : ViewModel() {
    val stats = repository.allStats
    val sites = monitor.sites
    val checking = MutableStateFlow<CheckProgress?>(null)
    val clearing = MutableStateFlow(false)
    val message = MutableStateFlow<String?>(null)

    fun history(key: HealthKey, since: Long) = repository.getHealthHistory(key, since)

    fun check(sites: List<HealthSite>) {
        if (checking.value != null || sites.isEmpty()) return
        val urls = sites.associate { it.key to it.target }
        checking.value = CheckProgress(urls.size, urls.keys)
        viewModelScope.launch {
            try {
                monitor.checkUrls(urls) { id, _ ->
                    checking.update { it?.copy(pending = it.pending - id) }
                }
                message.value = Strings.usageCheckDone
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                message.value = Strings.usageCheckFailed
            } finally {
                checking.value = null
            }
        }
    }

    fun clear(appId: Long?) {
        if (clearing.value) return
        clearing.value = true
        viewModelScope.launch {
            try {
                if (appId == null) repository.clearAllStats() else repository.clearStatsForApp(appId)
                message.value = Strings.statsCleared
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                message.value = Strings.deleteFailed
            } finally {
                clearing.value = false
            }
        }
    }
}
