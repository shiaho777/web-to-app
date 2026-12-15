package com.webtoapp.core.stats

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Test

class HomeHealthChecksTest {
    private val now = 4_000_000L
    private val url = "https://example.org"
    private val targets = mapOf(1L to url, 2L to url, 3L to url)
    private val checked = mutableListOf<Map<Long, String>>()

    private fun scheduler(records: List<AppHealthRecord>) = AutomaticHealthChecks(
        latest = { records },
        check = { checked.add(it) },
        now = { now }
    )

    @Test
    fun skipFreshChecksOnlyForSameAppAndUrl() = runTest {
        val checks = scheduler(listOf(
            AppHealthRecord(appId = 1L, url = url, checkedAt = now - 1),
            AppHealthRecord(appId = 2L, url = "https://other.example", checkedAt = now)
        ))
        assertThat(checks.run(targets)).isEqualTo(1_799_999L)
        assertThat(checked.single()).containsExactly(2L, url, 3L, url)
    }

    @Test
    fun refreshAfterIntervalOrClockChange() = runTest {
        val checks = scheduler(listOf(
            AppHealthRecord(appId = 1L, url = url, checkedAt = now - 1_800_000),
            AppHealthRecord(appId = 2L, url = url, checkedAt = now + 1),
            AppHealthRecord(appId = 3L, url = url, checkedAt = now - 1_799_999)
        ))
        assertThat(checks.run(targets)).isEqualTo(60_000L)
        assertThat(checked.single()).containsExactly(1L, url, 2L, url)
    }

    @Test
    fun coldStartWaitsOnlyUntilTheFirstFreshResultExpires() = runTest {
        val checks = scheduler(targets.map { (id, address) ->
            AppHealthRecord(appId = id, url = address, checkedAt = now - id * 300_000)
        })
        assertThat(checks.run(targets)).isEqualTo(900_000L)
        assertThat(checked).isEmpty()
    }

    @Test
    fun overlappingRequestsShareOnlyMatchingTargetsAndReleaseOnCancellation() = runTest {
        val entered = CompletableDeferred<Unit>()
        val wait = CompletableDeferred<Unit>()
        val checks = AutomaticHealthChecks(
            latest = { emptyList() },
            check = {
                checked.add(it)
                if (checked.size == 1) {
                    entered.complete(Unit)
                    wait.await()
                }
            },
            now = { now }
        )
        val monitor = launch { checks.run(targets) }
        entered.await()
        val changed = "https://changed.example"
        checks.run(mapOf(1L to url, 2L to changed, 4L to url))
        assertThat(checked.last()).containsExactly(2L, changed, 4L, url)
        monitor.cancelAndJoin()
        assertThat(checks.run(targets)).isEqualTo(1_800_000L)
        assertThat(checked).containsExactly(targets, mapOf(2L to changed, 4L to url), targets).inOrder()
    }
}
