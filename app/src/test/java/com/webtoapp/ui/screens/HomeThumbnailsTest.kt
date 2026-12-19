package com.webtoapp.ui.screens

import android.app.Application
import android.os.Looper
import android.webkit.WebView
import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composition
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.stats.WebsiteScreenshotService
import com.webtoapp.data.dao.WebAppSummary
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.WebApp
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowWebView

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, shadows = [HomeThumbnailsTest.CaptureView::class])
class HomeThumbnailsTest {
    @Implements(WebView::class)
    class CaptureView : ShadowWebView() {
        companion object {
            val loads = mutableListOf<CaptureView>()
        }

        @Implementation
        override fun loadUrl(url: String) {
            loads += this
        }
    }

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val clock = BroadcastFrameClock()
    private val dispatcher = Dispatchers.Main.immediate + clock
    private val recomposer = Recomposer(dispatcher)
    private val composition = Composition(object : AbstractApplier<Unit>(Unit) {
        override fun insertTopDown(index: Int, instance: Unit) = Unit
        override fun insertBottomUp(index: Int, instance: Unit) = Unit
        override fun remove(index: Int, count: Int) = Unit
        override fun move(from: Int, to: Int, count: Int) = Unit
        override fun onClear() = Unit
    }, recomposer)
    private val enabled = mutableStateOf(false)
    private val reads = AtomicInteger()
    private var cachedFile: File? = null
    private val row = WebAppSummary(
        id = 11L, name = "Demo", url = "https://example.org", iconPath = null,
        appType = AppType.WEB, updatedAt = 1L, categoryId = null, activationEnabled = false,
        adBlockEnabled = false, announcementEnabled = false, createdAt = 1L, homeSortIndex = 0
    )
    private val states = mutableMapOf<Long, HomeThumbnailState?>()
    private val load: suspend (Long) -> WebApp? = { id ->
        reads.incrementAndGet()
        WebApp(id = id, name = row.name, url = row.url)
    }

    private fun render(vararg rows: WebAppSummary) {
        CoroutineScope(dispatcher).launch { recomposer.runRecomposeAndApplyChanges() }
        composition.setContent {
            val thumbnails = rememberHomeThumbnails(enabled.value, context, load)
            for (app in rows) states[app.id] = thumbnails?.thumbnail(app)
        }
        await { states.size == rows.size }
    }

    private fun await(condition: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8)
        do {
            Snapshot.sendApplyNotifications()
            clock.sendFrame(System.nanoTime())
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(5)
        } while (System.nanoTime() < deadline)
        error("Timed out with ${reads.get()} project reads, ${CaptureView.loads.size} loads and states $states")
    }

    @After
    fun tearDown() {
        composition.dispose()
        recomposer.cancel()
        shadowOf(Looper.getMainLooper()).idle()
        cachedFile?.delete()
        CaptureView.loads.clear()
    }

    @Test
    fun disabledSkipsAllProjectLookupsAndCacheAccess() {
        render(*AppType.entries.mapIndexed { index, type ->
            row.copy(id = index.toLong(), appType = type)
        }.toTypedArray())
        assertThat(states.values.all { it == null }).isTrue()
        assertThat(reads.get()).isEqualTo(0)
        assertThat(File(context.filesDir, "screenshots").exists()).isFalse()
        assertThat(CaptureView.loads).isEmpty()
    }

    @Test
    fun enablingAgainReusesExistingScreenshotWithoutLoadingThePage() {
        val service = WebsiteScreenshotService.getInstance(context)
        val file = File(service.getScreenshotPath(row.id))
        cachedFile = file
        file.parentFile!!.mkdirs()
        file.writeText("cached")
        enabled.value = true
        render(row)
        await { states[row.id]?.path == file.absolutePath }
        enabled.value = false
        await { states[row.id] == null }
        assertThat(file.readText()).isEqualTo("cached")
        enabled.value = true
        await { states[row.id]?.path == file.absolutePath }
        assertThat(reads.get()).isEqualTo(0)
        assertThat(CaptureView.loads).isEmpty()
    }

    @Test
    fun disablingCancelsActiveAndQueuedCapturesAndAllowsRetry() {
        enabled.value = true
        render(row.copy(id = 12L), row.copy(id = 13L))
        await { reads.get() == 2 && CaptureView.loads.size == 1 }
        val first = CaptureView.loads.single()
        enabled.value = false
        await { states.values.all { it == null } && first.wasDestroyCalled() }
        assertThat(CaptureView.loads).hasSize(1)
        enabled.value = true
        await { reads.get() == 4 && CaptureView.loads.size == 2 }
        assertThat(CaptureView.loads.last().wasDestroyCalled()).isFalse()
    }
}
