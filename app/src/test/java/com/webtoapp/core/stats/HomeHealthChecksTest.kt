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
    private val target = HealthTarget(url, now - 2_000_000)
    private val targets = mapOf(HealthKey(1L) to target, HealthKey(2L) to target, HealthKey(3L) to target)
    private val checked = mutableListOf<Map<HealthKey, HealthTarget>>()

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
        assertThat(checked.single()).containsExactly(HealthKey(2L), target, HealthKey(3L), target)
    }

    @Test
    fun upgradeRechecksAffectedOfflineSitesOnlyOnce() = runTest {
        val previous = AppHealthRecord(
            appId = 1L, url = url, status = HealthStatus.OFFLINE, httpStatusCode = 401, checkedAt = now - 20
        )
        val records = mutableListOf(
            previous,
            previous.copy(appId = 2L, httpStatusCode = 403),
            previous.copy(appId = 3L, status = HealthStatus.ONLINE),
            previous.copy(appId = 4L, httpStatusCode = 503),
            previous.copy(siteId = "panel", httpStatusCode = 404)
        )
        var clock = now - 15
        val checks = AutomaticHealthChecks(
            latest = { records },
            check = { checked.add(it) },
            now = { clock },
            hostUpdatedAt = now - 10
        )
        val panel = HealthKey(1L, "panel")
        checks.run(records.associate { it.key to target })
        assertThat(checked).isEmpty()
        clock = now
        records.add(previous.copy(siteId = "new", httpStatusCode = 404, checkedAt = now - 10))
        val sites = records.associate { it.key to target }
        checks.run(sites)
        records.replaceAll { it.copy(checkedAt = now) }
        checks.run(sites)
        assertThat(checked).containsExactly(mapOf(HealthKey(1L) to target, HealthKey(2L) to target, panel to target))
    }

    @Test
    fun savingOneProjectInvalidatesOnlyItsOwnFreshResult() = runTest {
        val checks = scheduler(targets.keys.map { AppHealthRecord(appId = it.appId, url = url, checkedAt = now - 10) })
        val saved = target.copy(updatedAt = now)
        checks.run(targets + (HealthKey(1L) to saved))
        assertThat(checked.single()).containsExactly(HealthKey(1L), saved)
    }

    @Test
    fun refreshAfterIntervalOrClockChange() = runTest {
        val checks = scheduler(listOf(
            AppHealthRecord(appId = 1L, url = url, checkedAt = now - 1_800_000),
            AppHealthRecord(appId = 2L, url = url, checkedAt = now + 1),
            AppHealthRecord(appId = 3L, url = url, checkedAt = now - 1_799_999)
        ))
        assertThat(checks.run(targets)).isEqualTo(60_000L)
        assertThat(checked.single()).containsExactly(HealthKey(1L), target, HealthKey(2L), target)
    }

    @Test
    fun coldStartWaitsOnlyUntilTheFirstFreshResultExpires() = runTest {
        val checks = scheduler(targets.map { (id, address) ->
            AppHealthRecord(appId = id.appId, url = address.url, checkedAt = now - id.appId * 300_000)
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
        val changed = target.copy(updatedAt = now)
        checks.run(mapOf(HealthKey(1L) to target, HealthKey(2L) to changed, HealthKey(4L) to target))
        assertThat(checked.last()).containsExactly(HealthKey(2L), changed, HealthKey(4L), target)
        monitor.cancelAndJoin()
        assertThat(checks.run(targets)).isEqualTo(1_800_000L)
        assertThat(checked).containsExactly(targets, mapOf(HealthKey(2L) to changed, HealthKey(4L) to target), targets).inOrder()
    }
}
