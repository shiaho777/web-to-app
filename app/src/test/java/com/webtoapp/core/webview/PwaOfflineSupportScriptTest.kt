package com.webtoapp.core.webview

import com.google.common.truth.Truth.assertThat
import android.app.Application
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PwaOfflineSupportScriptTest {

    @Test
    fun packagedRegistrationUpgradesOnlyTheInjectedOfflineWorker() {
        val packaged = PwaOfflineSupport.generateRegistrationScript(true, "updated")
        assertThat(packaged).contains("__wta_offline_sw__.js?policy=updated")
        assertThat(packaged).contains("if (true && controller && controller.scriptURL.indexOf('__wta_offline_sw__') !== -1")
        assertThat(packaged).contains("if (siteWorker)")
        assertThat(packaged).contains("controller.scriptURL !== scriptUrl")
        assertThat(PwaOfflineSupport.generateRegistrationScript()).contains("if (false && controller")
    }

    private val script = PwaOfflineSupport.generateSwScriptBody(
        PwaOfflineSupport.OfflineConfig(enabled = true)
    )

    @Test
    fun `navigation responses are cacheable and served offline in the default strategy`() {
        assertThat(script).contains("request.mode === 'navigate' || request.destination === 'document'")
        assertThat(script).contains("if (isNavigation(request)) return true;")
        assertThat(script).contains("event.respondWith(networkFirst(request))")
        assertThat(script).contains("STRATEGY = 'network-first'")
        assertThat(script).doesNotContain("if (!isCacheable(request.url) && !request.url.endsWith('/')) return;")
    }

    @Test
    fun `same origin extensionless assets are cached through request destination`() {
        assertThat(script).contains("destination === 'script'")
        assertThat(script).contains("destination === 'style'")
        assertThat(script).contains("if (!mayBeCacheable(request)) return false;")
        assertThat(script).contains("new URL(request.url).origin !== self.location.origin")
        assertThat(script).contains("!shouldCache(request)) return;")
        assertThat(script).doesNotContain("request.url.endsWith('/')")
    }

    @Test
    fun `activation only removes caches owned by this worker`() {
        val prefix = script.lineSequence().first { it.startsWith("const CACHE_PREFIX") }
        assertThat(prefix).contains("'wta-offline-")
        val other = PwaOfflineSupport.generateSwScriptBody(PwaOfflineSupport.OfflineConfig(owner = "second"))
        assertThat(other).doesNotContain(prefix)
        assertThat(script).contains("name.startsWith(CACHE_PREFIX) && name !== CACHE_NAME")
        assertThat(script).doesNotContain("names.filter(n => n !== CACHE_NAME)")
    }

    @Test
    fun `offline fallback tries the cached document before returning 503`() {
        assertThat(script).contains("await cache.match(request)")
        assertThat(script).doesNotContain("ignoreSearch")
        assertThat(script).contains("return await freshCached(request) || new Response('Offline', {status:503})")
    }

    @Test
    fun `registration skips a site that already owns a service worker`() {
        val registration = PwaOfflineSupport.generateRegistrationScript()
        assertThat(registration).contains("r.active || r.installing || r.waiting")
        assertThat(registration).contains("script.indexOf('__wta_offline_sw__') === -1")
        assertThat(registration).contains("skipping injected offline worker")
        assertThat(registration).doesNotContain("{ scope: '/' }")
        assertThat(registration).contains("new URL('./', location.href).pathname")
    }

    @Test
    fun `strategy selection is wired into the generated worker`() {
        val cacheFirst = PwaOfflineSupport.generateSwScriptBody(
            PwaOfflineSupport.OfflineConfig(
                strategy = PwaOfflineSupport.CacheStrategy.CACHE_FIRST
            )
        )
        assertThat(cacheFirst).contains("STRATEGY = 'cache-first'")
        val stale = PwaOfflineSupport.generateSwScriptBody(
            PwaOfflineSupport.OfflineConfig(
                strategy = PwaOfflineSupport.CacheStrategy.STALE_WHILE_REVALIDATE
            )
        )
        assertThat(stale).contains("STRATEGY = 'stale-while-revalidate'")
    }
}
