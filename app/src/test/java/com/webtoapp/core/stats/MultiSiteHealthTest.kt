package com.webtoapp.core.stats

import com.google.common.truth.Truth.assertThat
import com.webtoapp.data.dao.WebAppStartupCandidate
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.MultiWebConfig
import com.webtoapp.data.model.MultiWebSite
import kotlinx.coroutines.test.runTest
import org.junit.Test

class MultiSiteHealthTest {
    private val first = MultiWebSite(id = "a", name = "First", url = "https://example.org")
    private val second = first.copy(id = "b", name = "Second", sourceAppId = 12)
    private val a = HealthKey(4, "a")
    private val b = HealthKey(4, "b")

    private fun targets(vararg sites: MultiWebSite) = listOf(
        WebAppStartupCandidate(4, "Group", "", 10, AppType.MULTI_WEB, MultiWebConfig(sites.toList()))
    ).healthTargets()

    private fun sample(key: HealthKey, status: HealthStatus) = AppHealthRecord(
        appId = key.appId, siteId = key.siteId, url = first.url, checkedAt = 20, status = status
    )

    @Test
    fun enabledWebsitesAreIndependentEvenWithAnEmptyParentUrlOrDuplicateAddresses() {
        val targets = targets(
            first, second, first.copy(id = "c", enabled = false),
            first.copy(id = "d", appType = "NODEJS_APP"),
            first.copy(id = "e", type = "INLINE_HTML"),
            first.copy(id = "f", type = "EXISTING", localFilePath = "index.html"),
            first.copy(id = "g", url = "file:///index.html"),
            first.copy(id = "h", url = "https://"),
            first.copy(id = "i", appType = "MULTI_WEB")
        )
        assertThat(targets.keys).containsExactly(a, b)
        assertThat(targets.getValue(b).name).isEqualTo("Second")
        assertThat(targets(first.copy(id = ""), first.copy(id = ""), second, second)).hasSize(4)
    }

    @Test
    fun partialOfflineAndSlowAreDistinctAndMissingResultsStayUnknown() {
        fun aggregate(vararg results: HealthStatus) = healthSites(targets(first, second),
            results.mapIndexed { index, value -> sample(if (index == 0) a else b, value) }).projectHealth()
        assertThat(aggregate(HealthStatus.ONLINE)).isEqualTo(HealthStatus.UNKNOWN)
        assertThat(aggregate(HealthStatus.ONLINE, HealthStatus.ONLINE)).isEqualTo(HealthStatus.ONLINE)
        assertThat(aggregate(HealthStatus.ONLINE, HealthStatus.SLOW)).isEqualTo(HealthStatus.SLOW)
        assertThat(aggregate(HealthStatus.SLOW, HealthStatus.OFFLINE)).isEqualTo(HealthStatus.PARTIAL)
        assertThat(aggregate(HealthStatus.OFFLINE, HealthStatus.OFFLINE)).isEqualTo(HealthStatus.OFFLINE)
    }

    @Test
    fun reorderingPreservesIdentityAndChangingAnAddressInvalidatesOnlyTheMatchingSample() = runTest {
        val records = listOf(sample(a, HealthStatus.ONLINE), sample(b, HealthStatus.OFFLINE))
        val reordered = targets(second, first)
        assertThat(healthSites(reordered, records).map { it.status })
            .containsExactly(HealthStatus.OFFLINE, HealthStatus.ONLINE).inOrder()
        val edited = targets(second, first.copy(url = "http://other.example"))
        val checked = mutableListOf<HealthKey>()
        val scheduler = AutomaticHealthChecks({ records }, { checked.addAll(it.keys) }, { 25 })
        scheduler.run(reordered)
        assertThat(checked).isEmpty()
        scheduler.run(edited)
        assertThat(checked).containsExactly(a)
        assertThat(healthSites(edited, records).last().record).isNull()
        assertThat(healthSites(targets(first), records).projectHealth()).isEqualTo(HealthStatus.ONLINE)
    }
}
