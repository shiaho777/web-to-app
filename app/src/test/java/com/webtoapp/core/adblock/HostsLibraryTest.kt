package com.webtoapp.core.adblock

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.ui.screens.validHostsAddress
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class HostsLibraryTest {
    @Test fun subscriptionValidation() {
        assertThat(validHostsAddress(" https://example.test/list?type=hosts ")).isTrue()
        assertThat(validHostsAddress("http://localhost:8080/rules")).isTrue()
        listOf("https://", "file:///hosts", "https://example.test:99999", "http://a b", "https://user:pwd@host.test")
            .forEach { assertThat(validHostsAddress(it)).isFalse() }
    }

    @Test fun updatingOneListReplacesStaleMatchesAndPreservesOthers() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Context>()
        AdBlockFilterCache.clearCache(app)
        val first = "https://example.test/hosts"
        val second = "https://example.test/filters"
        val blocker = AdBlocker()
        AdBlockFilterCache.cacheUrlContent(app, first, "0.0.0.0 old.example.test")
        AdBlockFilterCache.cacheUrlContent(app, second, "||tracker.example.test^")
        blocker.importHostsFromUrl(first, app).getOrThrow()
        blocker.importHostsFromUrl(second, app).getOrThrow()
        AdBlockFilterCache.cacheUrlContent(app, first, "0.0.0.0 new.example.test")
        blocker.importHostsFromUrl(first, app).getOrThrow()
        blocker.saveHostsRules(app, rebuildSources = true).getOrThrow()
        val probe = AdBlocker()
        probe.loadHostsRules(app).getOrThrow()
        probe.setEnabled(true)
        assertThat(probe.getSourceLastRefresh(first)).isNotNull()
        assertThat(probe.shouldBlock("https://old.example.test/a.js", resourceType = "script")).isFalse()
        assertThat(probe.shouldBlock("https://new.example.test/a.js", resourceType = "script")).isTrue()
        assertThat(probe.shouldBlock("https://tracker.example.test/a.js", resourceType = "script")).isTrue()
        probe.removeHostsSource(app, first).getOrThrow()
        assertThat(probe.getSourceLastRefresh(first)).isNull()
    }
}
