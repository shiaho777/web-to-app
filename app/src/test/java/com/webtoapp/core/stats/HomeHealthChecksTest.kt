package com.webtoapp.core.stats

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class HomeHealthChecksTest {
    private val now = 4_000_000L
    private val url = "https://example.org"
    private val targets = mapOf(1L to url, 2L to url, 3L to url)

    @Test
    fun skipFreshChecksOnlyForSameAppAndUrl() {
        val records = listOf(
            AppHealthRecord(appId = 1L, url = url, checkedAt = now - 1),
            AppHealthRecord(appId = 2L, url = "https://other.example", checkedAt = now)
        )
        assertThat(AppHealthMonitor.pendingHomeChecks(targets, records, now)).containsExactly(2L, url, 3L, url)
    }

    @Test
    fun refreshAfterIntervalOrClockChange() {
        val records = listOf(
            AppHealthRecord(appId = 1L, url = url, checkedAt = now - 1_800_000),
            AppHealthRecord(appId = 2L, url = url, checkedAt = now + 1),
            AppHealthRecord(appId = 3L, url = url, checkedAt = now - 1_799_999)
        )
        assertThat(AppHealthMonitor.pendingHomeChecks(targets, records, now)).containsExactly(1L, url, 2L, url)
    }
}
