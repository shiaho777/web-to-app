package com.webtoapp.core.shell

import com.webtoapp.core.apkbuilder.toApkConfig
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.WebApp
import org.junit.Assert.*
import org.junit.Test

class AndroidTvCompatibilityTest {
    private val cursor = EmbeddedShellPlugin(id = "wta-tv-dpad-cursor")
    private val plugin = EmbeddedShellPlugin(id = "custom")
    private val web = WebViewShellConfig(
        javaScriptEnabled = false,
        fullscreenEnabled = false,
        browserToolbarEnabled = true,
        showFloatingBackButton = true,
        swipeRefreshEnabled = true,
        longPressMenuEnabled = true,
        floatingWindowConfig = FloatingWindowShellConfig(enabled = true),
        dnsConfig = DnsShellConfig(echEnabled = true, customDohUrl = "https://dns.example/dns-query"),
        proxyMode = "MANUAL"
    )
    private val config = ShellConfig(
        androidTvMode = true, tvCursor = cursor, webViewConfig = web, engineType = "GECKOVIEW",
        pluginsEnabled = true, embeddedPlugins = listOf(plugin), pluginIds = listOf(plugin.id),
        adBlockEnabled = true
    )

    @Test fun phoneKeepsConfiguredSettingsAndPlugins() {
        assertEquals(config.copy(androidTvMode = false, tvCursor = null), config.forDevice(false))
        val mobileOnly = config.copy(androidTvMode = false, tvCursor = null)
        assertSame(mobileOnly, mobileOnly.forDevice(true))
    }

    @Test fun nativePlayersSkipTvCompatibilityEvenWithASavedPreference() {
        val project = WebApp(name = "test", url = "", apkExportConfig = ApkExportConfig(androidTvMode = true))
        for (type in listOf(AppType.IMAGE, AppType.VIDEO, AppType.GALLERY)) {
            assertFalse(project.copy(appType = type).toApkConfig("org.example.test").meta.androidTvMode)
        }
    }

    @Test fun tvUsesTheRemoteAndKeepsOtherRulesAndPlugins() {
        val tv = config.forDevice(true)
        assertTrue(tv.androidTvMode)
        assertTrue(tv.adBlockEnabled)
        assertEquals("SYSTEM_WEBVIEW", tv.engineType)
        assertEquals(listOf(plugin, cursor), tv.embeddedPlugins)
        assertEquals(listOf(plugin.id, cursor.id), tv.pluginIds)
        with(tv.webViewConfig) {
            assertTrue(javaScriptEnabled)
            assertTrue(fullscreenEnabled)
            assertEquals("LANDSCAPE", orientationMode)
            assertFalse(browserToolbarEnabled)
            assertFalse(showFloatingBackButton)
            assertFalse(swipeRefreshEnabled)
            assertFalse(longPressMenuEnabled)
            assertFalse(floatingWindowConfig.enabled)
            assertEquals(web.dnsConfig.copy(echEnabled = false), dnsConfig)
            assertEquals(web.proxyMode, proxyMode)
        }
    }

    @Test fun manuallyEnabledCursorIsPreservedOnceOnEitherDevice() {
        val selected = config.copy(pluginIds = listOf(cursor.id), embeddedPlugins = listOf(cursor))
        for (tv in listOf(false, true)) {
            assertEquals(listOf(cursor), selected.forDevice(tv).embeddedPlugins)
            assertEquals(listOf(cursor.id), selected.forDevice(tv).pluginIds)
        }
    }
}
