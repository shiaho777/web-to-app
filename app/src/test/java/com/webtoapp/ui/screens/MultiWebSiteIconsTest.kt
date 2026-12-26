package com.webtoapp.ui.screens

import com.google.common.truth.Truth.assertThat
import com.webtoapp.data.model.MultiWebPicture
import com.webtoapp.data.model.MultiWebSite
import com.webtoapp.data.model.MultiWebSiteArtwork
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Test

class MultiWebSiteIconsTest {
    private val site = MultiWebSite(id = "site", url = "https://example.org/path")
    private val image = MultiWebPicture(pickedUri = "file:///cache/icon.png", fetched = true)

    @Test
    fun preservesSiteEditsAndRejectsStaleOrUserAssignedIcons() {
        val edited = site.copy(name = "new", artwork = MultiWebSiteArtwork(accent = "#888888"))
        val result = edited.withFetchedIcon(site, image)
        assertThat(result.artwork?.accent).isEqualTo("#888888")
        assertThat(result.name).isEqualTo("new")
        assertThat(result.artwork?.icon).isEqualTo(image)
        listOf(
            site.copy(id = "other"),
            site.copy(enabled = false),
            site.copy(url = "https://other.org"),
            site.copy(artwork = MultiWebSiteArtwork(icon = MultiWebPicture(pickedUri = "content://custom"))),
            site.copy(faviconUrl = "https://example.org/custom"),
            site.copy(iconEmoji = "star"),
            site.copy(appType = "HTML"),
            site.copy(url = "file:///local")
        ).forEach { assertThat(it.withFetchedIcon(site, image)).isSameInstanceAs(it) }
    }

    @Test
    fun batchesLimitConcurrencyReuseSuccessfulIconsAndCancelOldJobs() = runTest {
        var active = 0
        var peak = 0
        val loads = mutableListOf<String>()
        val updates = mutableListOf<MultiWebSite>()
        val requests = SiteIconRequests(this, { url ->
            loads += url
            peak = maxOf(peak, ++active)
            try {
                delay(20)
                image
            } finally {
                active--
            }
        }) { current, _ -> updates += current }
        requests.request(site)
        requests.request(site.copy(id = "duplicate"))
        for (n in 1..7) requests.request(site.copy(id = "$n", url = "${site.url}/$n"))
        delay(5)
        requests.cancel("1")
        requests.request(site.copy(id = "1", url = "https://new.example.org/"))
        delay(100)
        assertThat(requests.remaining).isEqualTo(0)
        assertThat(loads.count { it == site.url }).isEqualTo(1)
        assertThat(peak).isEqualTo(3)
        assertThat(updates).hasSize(9)
        assertThat(updates.single { it.id == "1" }.url).isEqualTo("https://new.example.org/")
    }

    @Test
    fun failedRequestsCanRetryAndStoppingDoesNotApplyPendingResults() = runTest {
        var attempt = 0
        var applied = 0
        val requests = SiteIconRequests(this, {
            delay(10)
            if (++attempt == 1) null else image
        }) { _, _ -> applied++ }
        requests.request(site)
        delay(15)
        assertThat(requests.failed(site)).isTrue()
        requests.request(site)
        delay(15)
        assertThat(requests.failed(site)).isFalse()
        requests.request(site.copy(url = "https://other.org"))
        requests.stop()
        delay(15)
        assertThat(requests.remaining).isEqualTo(0)
        assertThat(applied).isEqualTo(1)
    }
}
