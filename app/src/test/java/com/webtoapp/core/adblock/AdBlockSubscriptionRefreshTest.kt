package com.webtoapp.core.adblock

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class AdBlockSubscriptionRefreshTest {

    private lateinit var context: Context
    private val url = "https://filters.example.test/refreshable.txt"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        AdBlockFilterCache.clearCache(context)
    }

    @Test
    fun `expires header parses into a clamped refresh interval`() {
        assertThat(AdBlocker.expiresIntervalMs("! Title: X\n! Expires: 5 days\n||a.example^"))
            .isEqualTo(5 * 24 * 60 * 60 * 1000L)
        assertThat(AdBlocker.expiresIntervalMs("! Expires: 12 hours\n||a.example^"))
            .isEqualTo(12 * 60 * 60 * 1000L)
        assertThat(AdBlocker.expiresIntervalMs("! Expires: 1 hours\n||a.example^"))
            .isEqualTo(AdBlocker.MIN_REFRESH_INTERVAL_MS)
        assertThat(AdBlocker.expiresIntervalMs("! Expires: 30 days\n||a.example^"))
            .isEqualTo(AdBlocker.MAX_REFRESH_INTERVAL_MS)
        assertThat(AdBlocker.expiresIntervalMs("! Title: X\n||a.example^"))
            .isEqualTo(AdBlocker.DEFAULT_REFRESH_INTERVAL_MS)
    }

    @Test
    fun `due source re-downloads and rebuilds the engine`() = runBlocking {
        val v1 = "! Expires: 1 days\n||ads.example.test^"
        AdBlockFilterCache.cacheUrlContent(context, url, v1)
        val importer = AdBlocker()
        assertThat(importer.importHostsFromUrl(url, context).isSuccess).isTrue()
        importer.saveHostsRules(context)

        val registry = File(context.filesDir, "adblock_hosts_sources.txt")
        registry.writeText("$url\t1\t1\t\t${System.currentTimeMillis() - 2 * 86400000L}\t86400000")

        val fresh = AdBlocker()
        fresh.loadHostsRules(context)
        fresh.setEnabled(true)
        assertThat(fresh.shouldBlock("https://ads.example.test/banner.js", resourceType = "script")).isTrue()

        val v2 = "! Expires: 1 days\n||newads.example.test^"
        AdBlockFilterCache.cacheUrlContent(context, url, v2)

        val changed = fresh.refreshDueSources(context, listOf(url), forceNetwork = false)

        assertThat(changed).isTrue()
        assertThat(fresh.shouldBlock("https://newads.example.test/banner.js", resourceType = "script")).isTrue()
        assertThat(fresh.shouldBlock("https://ads.example.test/banner.js", resourceType = "script")).isFalse()
    }

    @Test
    fun `not-due source keeps its ingested content`() = runBlocking {
        val v1 = "! Expires: 1 days\n||ads.example.test^"
        AdBlockFilterCache.cacheUrlContent(context, url, v1)
        val importer = AdBlocker()
        importer.importHostsFromUrl(url, context)
        importer.saveHostsRules(context)

        val fresh = AdBlocker()
        fresh.loadHostsRules(context)
        fresh.setEnabled(true)

        AdBlockFilterCache.cacheUrlContent(context, url, "! Expires: 1 days\n||newads.example.test^")

        val changed = fresh.refreshDueSources(context, listOf(url), forceNetwork = false)

        assertThat(changed).isFalse()
        assertThat(fresh.shouldBlock("https://ads.example.test/banner.js", resourceType = "script")).isTrue()
        assertThat(fresh.shouldBlock("https://newads.example.test/banner.js", resourceType = "script")).isFalse()
    }

    @Test
    fun `failed download backs off and keeps previous content`() = runBlocking {
        val v1 = "! Expires: 1 days\n||ads.example.test^"
        AdBlockFilterCache.cacheUrlContent(context, url, v1)
        val importer = AdBlocker()
        importer.importHostsFromUrl(url, context)
        importer.saveHostsRules(context)

        val registry = File(context.filesDir, "adblock_hosts_sources.txt")
        registry.writeText("$url\t1\t1\t\t${System.currentTimeMillis() - 2 * 86400000L}\t86400000")

        val fresh = AdBlocker()
        fresh.loadHostsRules(context)
        fresh.setEnabled(true)

        val changed = fresh.refreshDueSources(context, listOf(url), forceNetwork = true)

        assertThat(changed).isFalse()
        assertThat(fresh.shouldBlock("https://ads.example.test/banner.js", resourceType = "script")).isTrue()

        assertThat(fresh.refreshDueSources(context, listOf(url), forceNetwork = true)).isFalse()
    }

    @Test
    fun coldRefreshHonorsSavedSubscriptionExpiry() = runBlocking {
        val url = UBlockFilterSources.QUICK_FIXES
        val current = "||current.example.test^"
        AdBlockFilterCache.saveSourceContent(context, url, current)
        AdBlockFilterCache.cacheUrlContent(context, url, "||new.example.test^")
        File(context.filesDir, "adblock_hosts_sources.txt")
            .writeText("$url\t1\t1\t\t${System.currentTimeMillis()}\t43200000")

        assertThat(AdBlocker().refreshDueSources(context, listOf(url), forceNetwork = false)).isFalse()
        assertThat(AdBlockFilterCache.getSourceContent(context, url)).isEqualTo(current)
    }
}
