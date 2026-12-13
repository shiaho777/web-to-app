package com.webtoapp.ui.screens

import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.apkbuilder.BuildResult
import com.webtoapp.data.model.WebApp
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeApkShareViewModelTest {
    private val app = WebApp(name = "Sample", url = "https://example.org")
    private val success = BuildResult.Success(File("sample.apk"))

    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `build starts without a timer and opens the chooser only once`() = runTest {
        val model = HomeApkShareViewModel()
        val release = CompletableDeferred<Unit>()
        var builds = 0
        var launches = 0
        repeat(2) {
            model.start(app) { progress ->
                builds++
                progress(20, "")
                progress(18, "")
                release.await()
                success
            }
        }
        runCurrent()
        assertThat(builds).isEqualTo(1)
        assertThat(model.state.value).isEqualTo(HomeShareState.Building(app.name, 20))
        release.complete(Unit)
        runCurrent()
        val ready = model.state.value as HomeShareState.Ready
        assertThat(ready.apk).isSameInstanceAs(success)
        assertThat(model.deliver(ready) { launches++ }).isTrue()
        assertThat(model.deliver(ready) { launches++ }).isFalse()
        assertThat(launches).isEqualTo(1)
        assertThat(model.state.value).isNull()
    }

    @Test
    fun `cancelled progress cannot replace a later share`() = runTest {
        val model = HomeApkShareViewModel()
        lateinit var stale: (Int, String) -> Unit
        model.start(app) { progress ->
            stale = progress
            awaitCancellation()
        }
        runCurrent()
        model.dismiss()
        val next = app.copy(name = "Next")
        model.start(next) { progress ->
            progress(42, "")
            awaitCancellation()
        }
        runCurrent()
        stale(99, "")
        assertThat(model.state.value).isEqualTo(HomeShareState.Building(next.name, 42))
        model.dismiss()
        runCurrent()
        assertThat(model.state.value).isNull()
    }

    @Test
    fun `build error retains diagnostics and allows retry after dismissal`() = runTest {
        val model = HomeApkShareViewModel()
        model.start(app) { BuildResult.Error("missing asset") }
        runCurrent()
        val failed = model.state.value as HomeShareState.Failed
        assertThat(failed.report.summary).contains("missing asset")
        assertThat(failed.report.publicDetails).contains("action=BUILD_APK_FOR_SHARE")
        model.dismiss()
        model.start(app) { success }
        runCurrent()
        val ready = model.state.value as HomeShareState.Ready
        model.dismiss()
        assertThat(model.deliver(ready) { error("stale chooser") }).isFalse()
        assertThat(model.state.value).isNull()
    }
}
