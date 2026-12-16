package com.webtoapp.core.webview

import android.app.Activity
import android.app.Application
import android.app.Service
import android.content.Intent
import android.content.MutableContextWrapper
import android.os.Looper
import android.webkit.WebView
import androidx.webkit.ScriptHandler
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.appcache.AppCacheCleaner
import com.webtoapp.core.background.BackgroundRunService
import com.webtoapp.core.floatingwindow.FloatingWindowManager
import com.webtoapp.data.model.FloatingWindowConfig
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.WebViewConfig
import java.lang.reflect.Proxy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowPowerManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
@LooperMode(LooperMode.Mode.PAUSED)
class RuntimeLifecycleTest {
    private val app = RuntimeEnvironment.getApplication()

    @After
    fun cleanup() {
        WebViewPool.release()
    }

    @Test
    fun releaseCancelsQueuedPrewarm() {
        WebViewPool.prewarm(app)
        WebViewPool.release()
        shadowOf(Looper.getMainLooper()).idle()
        assertThat(WebViewPool.poolSize()).isEqualTo(0)
    }

    @Test
    fun releaseInvalidatesBorrowedViewsAndQueuedReplacement() {
        WebViewPool.prewarm(app)
        shadowOf(Looper.getMainLooper()).idle()
        assertThat(WebViewPool.poolSize()).isEqualTo(1)
        val borrowed = WebViewPool.acquire(app)
        WebViewPool.release()
        WebViewPool.recycle(borrowed)
        shadowOf(Looper.getMainLooper()).idle()
        assertThat(WebViewPool.poolSize()).isEqualTo(0)
    }

    private fun callbacks() = Proxy.newProxyInstance(
            WebViewCallbacks::class.java.classLoader, arrayOf(WebViewCallbacks::class.java)
        ) { _, method, _ -> if (method.returnType == Boolean::class.java) false else null } as WebViewCallbacks

    @Test
    fun `complex backgrounds request rendered color without dropping other edges`() {
        val sample = StatusBarPageColorSampler.decodeSample(
            """{"top":null,"bottom":"#FFFFFF","page":"#FFEEEE","renderTop":true}"""
        )
        assertThat(sample.renderTop).isTrue()
        assertThat(sample.colors).isEqualTo(PageEdgeColors(null, "#FFFFFF", "#FFEEEE"))
        assertThat(StatusBarPageColorSampler.decodeSample("""{"top":"#FFFFFF"}""").renderTop).isFalse()
    }

    @Test
    fun pageAndTabColorsShareOneViewUntilTheirIndividualTrackersDetach() {
        val manager = WebViewManager(app, null)
        val view = WtaWebView(app)
        manager.configureWebView(view, WebViewConfig(), callbacks(), pluginsEnabled = false)
        val source = checkNotNull(view.pageColors)
        val pageScroll = mutableListOf<Int>()
        val tabScroll = mutableListOf<Int>()
        val page = StatusBarPageColorTracker(view, { true }, {}, { pageScroll.add(it) })
        val tab = StatusBarPageColorTracker(view, { true }, {}, { tabScroll.add(it) })
        page.attach()
        page.scheduleSample()
        tab.attach()
        tab.scheduleSample()
        assertThat(page.watchesPage()).isTrue()
        assertThat(tab.watchesPage()).isTrue()
        view.scrollTo(0, 10)
        page.reset()
        assertThat(page.watchesPage()).isFalse()
        page.detach()
        manager.configureWebView(view, WebViewConfig(), callbacks(), pluginsEnabled = false)
        assertThat(view.pageColors).isSameInstanceAs(source)
        view.scrollTo(0, 20)
        assertThat(pageScroll).containsExactly(10)
        assertThat(tabScroll).containsExactly(10, 20).inOrder()
        view.destroy()
        assertThat(tab.watchesPage()).isFalse()
        assertThat(view.pageColors).isNull()
    }

    @Test
    fun staticPackRoutesFollowTheirOwnWebViewLifetime() {
        val routes = ServiceWorkerRequestRouter::class.java.getDeclaredField("handlers").apply {
            isAccessible = true
        }.get(ServiceWorkerRequestRouter) as Collection<*>
        val baseline = routes.size
        val manager = WebViewManager(app, null)
        val first = WtaWebView(app)
        val second = WtaWebView(app)
        val config = WebViewConfig(staticAssetPackEnabled = true)
        repeat(2) { manager.configureWebView(first, config, callbacks(), pluginsEnabled = false) }
        assertThat(routes.size).isEqualTo(baseline + 1)
        manager.configureWebView(second, config, callbacks(), pluginsEnabled = false)
        assertThat(routes.size).isEqualTo(baseline + 2)
        first.destroy()
        assertThat(routes.size).isEqualTo(baseline + 1)
        manager.configureWebView(second, config.copy(staticAssetPackEnabled = false), callbacks(), pluginsEnabled = false)
        assertThat(routes.size).isEqualTo(baseline)
        second.destroy()
    }

    @Test
    fun unsupportedAndFailedRegistrationRemainRetryable() {
        val view = WtaWebView(app)
        var supported = false
        var attempts = 0
        var removed = 0
        val scripts = DocumentStartScripts({ supported }) { _, _ ->
            if (++attempts == 1) error("failed")
            ScriptHandler { removed++ }
        }
        val kind = DocumentScript.NOTIFICATIONS
        scripts.install(view, kind) { error("unsupported feature must skip script construction") }
        assertThat(attempts).isEqualTo(0)
        supported = true
        scripts.install(view, kind) { "script" }
        assertThat(scripts.contains(view, kind)).isFalse()
        repeat(2) { scripts.install(view, kind) { "script" } }
        assertThat(scripts.contains(view, kind)).isTrue()
        assertThat(attempts).isEqualTo(2)
        scripts.clear()
        assertThat(removed).isEqualTo(1)
        view.destroy()
    }

    @Test
    fun scriptRegistrationRetainsFramePolicyAndOrder() {
        val view = WtaWebView(app)
        val registered = mutableListOf<String>()
        val scripts = DocumentStartScripts({ true }) { _, body ->
            registered.add(body)
            ScriptHandler {}
        }
        for (kind in DocumentScript.entries) {
            scripts.install(view, kind) { kind.name }
        }
        val raw = setOf(DocumentScript.KERNEL_FLAVOR, DocumentScript.IMAGE_REPAIR, DocumentScript.DEVICE_DISGUISE)
        assertThat(registered).containsExactlyElementsIn(DocumentScript.entries.map {
            if (it in raw) it.name else CloudflareCompat.exemptChallengeFrames(it.name)
        }).inOrder()
        scripts.clear()
        view.destroy()
    }

    @Test
    fun conservativeCompatibilityRetainsOrientationAndSkipsOptionalPolyfills() {
        val config = WebViewConfig(
            enableNotificationPolyfill = true, enableClipboardPolyfill = true,
            enableOrientationPolyfill = true, enableZoomPolyfill = true,
            popupBlockerEnabled = true, hideUrlPreview = true
        )
        val full = BrowserCompatibilityScripts.build(config, false, null) { error("no adblocker") }
        val safe = BrowserCompatibilityScripts.build(config, true, null) { error("no adblocker") }
        for (marker in listOf("__webtoapp_zoom_polyfill__", "__webtoapp_notification_polyfill__",
            "__webtoapp_clipboard_polyfill__", "__wtaLinkPreviewHidden", "__webtoapp_popup_blocker_enabled__")) {
            assertThat(full).contains(marker)
            assertThat(safe).doesNotContain(marker)
        }
        assertThat(safe).contains("__webtoapp_orientation_polyfill__")
        assertThat(full.indexOf("__webtoapp_zoom_polyfill__")).isLessThan(full.indexOf("__webtoapp_notification_polyfill__"))
    }

    @Test
    fun safeAreaListenerLivesOnlyWhileViewsRemain() {
        val listeners = SafeAreaInsetsBridge::class.java.getDeclaredField("listeners").apply {
            isAccessible = true
        }.get(SafeAreaInsetsBridge) as Collection<*>
        val baseline = listeners.size
        val manager = WebViewManager(app, null)
        val callbacks = callbacks()
        fun open() = WtaWebView(app).also {
            manager.configureWebView(it, WebViewConfig(), callbacks, pluginsEnabled = false)
        }
        val first = open()
        val second = open()
        assertThat(listeners.size).isEqualTo(baseline + 1)
        manager.destroyRetiredWebView(first)
        assertThat(listeners.size).isEqualTo(baseline + 1)
        manager.discardWebView(second)
        second.destroy()
        assertThat(listeners.size).isEqualTo(baseline)
        open().destroy()
        assertThat(listeners.size).isEqualTo(baseline)
        manager.destroyWebView(open())
        assertThat(listeners.size).isEqualTo(baseline)
    }

    @Test
    fun discardingOneViewRemovesOnlyItsScriptsEvenIfAnEngineRemovalFails() {
        val first = WtaWebView(app)
        val second = WtaWebView(app)
        var removed = 0
        var otherRemoved = 0
        val scripts = DocumentStartScripts(supported = { true }) { view, _ ->
            ScriptHandler {
                if (view === first) {
                    removed++
                    if (removed == 1) error("renderer exited")
                } else {
                    otherRemoved++
                }
            }
        }
        DocumentScript.entries.forEach { kind ->
            scripts.install(first, kind) { "first" }
            scripts.install(second, kind) { "second" }
        }
        scripts.remove(first)
        scripts.remove(first)
        assertThat(removed).isEqualTo(DocumentScript.entries.size)
        assertThat(otherRemoved).isEqualTo(0)
        scripts.clear()
        assertThat(otherRemoved).isEqualTo(DocumentScript.entries.size)
        first.destroy()
        second.destroy()
    }

    @Test
    fun dismissingWindowDuringItsFirstFrameDetachesAndDestroysBrowser() {
        val window = FloatingWindowManager(app)
        var dismissed = 0
        window.onDismiss = { dismissed++ }
        window.show(FloatingWindowConfig(enabled = true))
        val browser = checkNotNull(window.getWebView())
        window.dismiss()
        window.dismiss()
        assertThat(window.isShowing()).isFalse()
        assertThat(window.getWebView()).isNull()
        assertThat(browser.parent).isNull()
        assertThat(WebViewStreamRoutes.page(browser, "https://example.org")).isNull()
        assertThat(dismissed).isEqualTo(1)
    }

    @Test
    fun recyclingDropsTheActivityAndRejectsDuplicateReturns() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup()
        try {
            val view = WebViewPool.acquire(activity.get())
            val wrapper = view.context as MutableContextWrapper
            assertThat(wrapper.baseContext).isSameInstanceAs(activity.get())
            WebViewPool.recycle(view)
            WebViewPool.recycle(view)
            assertThat(wrapper.baseContext).isSameInstanceAs(app)
            assertThat(WebViewPool.poolSize()).isEqualTo(1)
        } finally {
            activity.pause().stop().destroy()
        }
    }

    @Test
    fun failedWindowConfigurationReleasesThePartiallyCreatedView() {
        val window = FloatingWindowManager(app)
        var browser: WebView? = null
        window.onWebViewConfigure = {
            browser = it
            error("configuration failed")
        }
        window.show(FloatingWindowConfig(enabled = true))
        assertThat(window.isShowing()).isFalse()
        assertThat(window.getWebView()).isNull()
        assertThat(window.onWebViewConfigure).isNull()
        assertThat(WebViewStreamRoutes.page(checkNotNull(browser), "https://example.org")).isNull()
    }

    @Test
    fun cacheCleanupFromWorkerReturnsWebViewToMainThreadPool() = runBlocking {
        val project = WebApp(id = 1, name = "site", url = "https://example.org/")
        val request = async(Dispatchers.IO) { AppCacheCleaner.clearForApp(app, project) }
        withTimeout(10_000) {
            while (!request.isCompleted) {
                shadowOf(Looper.getMainLooper()).idle()
                delay(5)
            }
        }
        assertThat(request.await().originsCleared).isEqualTo(1)
        assertThat(WebViewPool.poolSize()).isEqualTo(1)
    }

    @Test
    fun defaultNotificationSettingsRestoreWithoutTakingObsoleteWakeLock() {
        shadowOf(app).grantPermissions(android.Manifest.permission.WAKE_LOCK)
        val controller = Robolectric.buildService(BackgroundRunService::class.java).create()
        val service = controller.get()
        try {
            service.onStartCommand(startIntent(false), 0, 1)
            val stale = startIntent(true).setAction("com.webtoapp.action.RESTART_BACKGROUND_RUN")
            assertThat(service.onStartCommand(stale, 0, 2)).isEqualTo(Service.START_STICKY)
            assertThat(service.onStartCommand(null, 0, 3)).isEqualTo(Service.START_STICKY)
            assertThat(ShadowPowerManager.getLatestWakeLock()?.isHeld == true).isFalse()
        } finally {
            controller.destroy()
        }
    }

    private fun startIntent(awake: Boolean) = Intent(app, BackgroundRunService::class.java)
        .putExtra("keep_cpu_awake", awake)

    @Test
    fun disablingKeepAwakeReleasesThePreviousLock() {
        shadowOf(app).grantPermissions(android.Manifest.permission.WAKE_LOCK)
        val controller = Robolectric.buildService(BackgroundRunService::class.java).create()
        val service = controller.get()
        try {
            assertThat(service.onStartCommand(startIntent(true), 0, 1)).isEqualTo(Service.START_STICKY)
            val lock = ShadowPowerManager.getLatestWakeLock()
            assertThat(lock.isHeld).isTrue()
            service.onStartCommand(startIntent(false), 0, 2)
            assertThat(lock.isHeld).isFalse()
            shadowOf(Looper.getMainLooper()).idleFor(4, java.util.concurrent.TimeUnit.HOURS)
            assertThat(ShadowPowerManager.getLatestWakeLock().isHeld).isFalse()
            service.onStartCommand(startIntent(true), 0, 3)
            val renewed = ShadowPowerManager.getLatestWakeLock()
            assertThat(renewed.isHeld).isTrue()
            service.onStartCommand(Intent("com.webtoapp.action.STOP_BACKGROUND_RUN"), 0, 4)
            assertThat(renewed.isHeld).isFalse()
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun stoppedServiceRejectsDelayedRestarts() {
        val controller = Robolectric.buildService(BackgroundRunService::class.java).create()
        val service = controller.get()
        try {
            service.onStartCommand(startIntent(false), 0, 1)
            service.onStartCommand(Intent("com.webtoapp.action.STOP_BACKGROUND_RUN"), 0, 2)
            val stale = startIntent(true).setAction("com.webtoapp.action.RESTART_BACKGROUND_RUN")
            assertThat(service.onStartCommand(stale, 0, 3)).isEqualTo(Service.START_NOT_STICKY)
            assertThat(service.onStartCommand(null, 0, 4)).isEqualTo(Service.START_NOT_STICKY)
            assertThat(BackgroundRunService.isServiceRunning()).isFalse()
        } finally {
            controller.destroy()
        }
    }
}
