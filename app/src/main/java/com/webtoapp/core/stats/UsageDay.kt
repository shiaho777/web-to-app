package com.webtoapp.core.stats

import androidx.room.TypeConverter
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

data class UsageDay(
    @SerializedName("date") val date: Int,
    @SerializedName("launches") val launches: Int = 0,
    @SerializedName("durationMs") val durationMs: Long = 0,
    @SerializedName("lastUsedAt") val lastUsedAt: Long = 0
)

class UsageDayConverter {
    private val gson = Gson()

    @TypeConverter
    fun encode(days: List<UsageDay>?): String? = days?.let { gson.toJson(it) }

    @TypeConverter
    fun decode(value: String?): List<UsageDay>? = value?.let { gson.fromJson(it, Array<UsageDay>::class.java).toList() }
}

internal data class LocalDay(val key: Int, val start: Long)

internal fun usageWeek(now: Long, zone: TimeZone = TimeZone.getDefault()): List<LocalDay> {
    val calendar = Calendar.getInstance(zone, Locale.ROOT).apply {
        timeInMillis = now
        add(Calendar.DAY_OF_MONTH, -6)
    }
    return List(7) {
        val key = calendar.get(Calendar.YEAR) * 10000 + (calendar.get(Calendar.MONTH) + 1) * 100 + calendar.get(Calendar.DAY_OF_MONTH)
        val midnight = (calendar.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        calendar.add(Calendar.DAY_OF_MONTH, 1)
        LocalDay(key, midnight.timeInMillis)
    }
}

internal fun AppUsageStats.record(
    timestamp: Long,
    durationMs: Long,
    sessionMs: Long,
    zone: TimeZone
): AppUsageStats {
    val launching = durationMs == 0L
    val week = usageWeek(maxOf(timestamp, lastUsedAt), zone)
    val days = daily.orEmpty().associateBy { it.date }
    val updated = week.mapIndexedNotNull { index, day ->
        val end = week.getOrNull(index + 1)?.start ?: Long.MAX_VALUE
        val opened = launching && timestamp in day.start until end
        val stop = minOf(timestamp, end)
        val elapsed = (stop - maxOf(day.start, timestamp - durationMs)).coerceAtLeast(0)
        if (!opened && elapsed == 0L) return@mapIndexedNotNull days[day.key]
        val previous = days[day.key] ?: UsageDay(day.key)
        previous.copy(
            launches = previous.launches + if (opened) 1 else 0,
            durationMs = previous.durationMs + elapsed,
            lastUsedAt = maxOf(previous.lastUsedAt, minOf(stop, end - 1))
        )
    }
    return copy(
        launchCount = launchCount + if (launching) 1 else 0,
        totalUsageMs = totalUsageMs + durationMs,
        lastSessionDurationMs = if (timestamp >= lastUsedAt) sessionMs else lastSessionDurationMs,
        lastUsedAt = maxOf(timestamp, lastUsedAt),
        daily = updated
    )
}
