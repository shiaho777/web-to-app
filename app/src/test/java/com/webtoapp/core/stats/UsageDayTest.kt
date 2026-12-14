package com.webtoapp.core.stats

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

class UsageDayTest {
    private val zone = TimeZone.getTimeZone("America/New_York")

    private fun midnight(day: Int) = GregorianCalendar(zone).apply {
        clear()
        set(2026, Calendar.MARCH, day, 0, 0)
    }.timeInMillis

    @Test
    fun preservesLegacyTotalsAndSplitsMidnightWithoutCountingAnotherLaunch() {
        val at = midnight(8)
        val stats = AppUsageStats(appId = 1, launchCount = 5, totalUsageMs = 120000)
            .record(at - 1000, 0, 0, zone)
            .record(at + 2000, 3000, 3000, zone)
        assertThat(stats.launchCount).isEqualTo(6)
        assertThat(stats.totalUsageMs).isEqualTo(123000L)
        val converter = UsageDayConverter()
        assertThat(converter.decode(converter.encode(stats.daily))).containsExactly(
            UsageDay(20260307, 1, 1000, at - 1),
            UsageDay(20260308, 0, 2000, at + 2000)
        ).inOrder()
        val next = stats.record(midnight(15), 0, 0, zone)
        assertThat(next.daily!!.map { it.date }).containsExactly(20260315)
        assertThat(next.totalUsageMs).isEqualTo(123000L)
    }

    @Test
    fun localDayCanBeShorterThan24Hours() {
        val week = usageWeek(midnight(9), zone)
        assertThat(week.last().start - week[5].start).isEqualTo(23 * 3600000L)
    }

    @Test
    fun excludesBackgroundIntervalsAndRepeatedPauses() {
        val session = ForegroundSession(10)
        session.resume(15)
        assertThat(session.pause(30)).isEqualTo(20L)
        assertThat(session.pause(80)).isEqualTo(0L)
        session.resume(100)
        assertThat(session.pause(110)).isEqualTo(10L)
        assertThat(session.pause(150)).isEqualTo(0L)
        assertThat(session.elapsed).isEqualTo(30L)
    }
}
