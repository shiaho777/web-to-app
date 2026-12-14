package com.webtoapp.ui.screens

import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.download.DependencyDownloadEngine
import com.webtoapp.core.download.DependencyDownloadEngine.State
import com.webtoapp.core.i18n.Strings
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
class TaskProgressTest {
    private val file = State.Downloading(
        url = "https://example.org/asset",
        displayName = "Node.js",
        fileName = "asset",
        bytesDownloaded = 512,
        totalBytes = 2048,
        progress = 0f,
        speedBytesPerSec = 256,
        etaSeconds = 6,
        startTimeMillis = 42,
        isPaused = false
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @After
    fun tearDown() {
        DependencyDownloadEngine.reset()
        Dispatchers.resetMain()
    }

    @Test
    fun buildProgressDoesNotRegressOrDeclareSuccess() {
        val percentages = listOf(-1, 0, 10, 20, 18, 70, 85, 90, 100, 104)
            .runningFold<Int, Int?>(null, ::nextBuildPercent)
        assertThat(percentages).containsExactly(null, null, null, 10, 20, 20, 70, 85, 90, 99, 99).inOrder()
        assertThat(buildPhase(null)).isEqualTo(Strings.preparing)
        assertThat(buildPhase(69)).isEqualTo(Strings.shareApkBuilding)
        assertThat(buildPhase(70)).isEqualTo(Strings.signingApk)
        assertThat(buildPhase(85)).isEqualTo(Strings.updateVerifying)
        assertThat(buildPhase(90)).isEqualTo(Strings.apkAnalysisTitle)
    }

    @Test
    fun transferUsesActualBytesAndOneSpeedUnit() {
        val progress = checkNotNull(file.runtimeProgress())
        assertThat(progress.fraction).isEqualTo(0.25f)
        assertThat(progress.details).isEqualTo("512 B / 2 KB · 256 B/s")
        assertThat(progress.transferStart).isEqualTo(42L)
        assertThat(file.copy(bytesDownloaded = 4096).runtimeProgress()?.fraction).isEqualTo(1f)
        assertThat(file.copy(bytesDownloaded = 0).runtimeProgress()?.fraction).isEqualTo(0f)
    }

    @Test
    fun unknownSizeAndPausedTransfersDoNotInventPercentagesOrSpeed() {
        for (total in listOf(-1L, 0L)) {
            val downloading = checkNotNull(file.copy(totalBytes = total).runtimeProgress())
            assertThat(downloading.fraction).isNull()
            assertThat(downloading.details).isEqualTo("512 B · 256 B/s")
            val paused = checkNotNull(State.Paused(file.url, file.displayName, file.fileName, 512, total, 1f, 42).runtimeProgress())
            assertThat(paused.paused).isTrue()
            assertThat(paused.fraction).isNull()
            assertThat(paused.details).isEqualTo("512 B")
        }
        assertThat(file.copy(isPaused = true).runtimeProgress()?.fraction).isEqualTo(0.25f)
    }

    @Test
    fun processingAndTerminalStatesDropThePreviousTransfer() {
        val verifying = checkNotNull(State.Verifying("Go").runtimeProgress())
        val extracting = checkNotNull(State.Extracting("Go").runtimeProgress())
        assertThat(verifying.label).contains("Go")
        assertThat(extracting.label).contains("Go")
        assertThat(verifying.label).isNotEqualTo(extracting.label)
        for (state in listOf(verifying, extracting)) {
            assertThat(state.fraction).isNull()
            assertThat(state.transferStart).isNull()
            assertThat(state.details).isNull()
        }
        for (state in listOf(State.Complete, State.Idle, State.Error("failed"))) {
            assertThat(state.runtimeProgress()).isNull()
        }
    }

    @Test
    fun intermediateCompletionDoesNotUnlockBatchOrEraseFailure() = runTest {
        val session = RuntimeInstallSession()
        val release = CompletableDeferred<Unit>()
        val calls = mutableListOf<RuntimeKind>()
        session.start(listOf(RuntimeKind.WORDPRESS, RuntimeKind.NODE), "ok") { kind ->
            calls.add(kind)
            if (kind == RuntimeKind.WORDPRESS) error("file unavailable")
            DependencyDownloadEngine.publishState(State.Complete)
            release.await()
            true
        }
        runCurrent()
        session.start(listOf(RuntimeKind.GO), "duplicate") { calls.add(it) }
        assertThat(session.active).isEqualTo(RuntimeKind.NODE)
        release.complete(Unit)
        runCurrent()
        assertThat(calls).containsExactly(RuntimeKind.WORDPRESS, RuntimeKind.NODE).inOrder()
        assertThat(session.active).isNull()
        assertThat(session.message).isEqualTo("file unavailable")
    }

    @Test
    fun cancellingPausedBatchStopsRemainingInstallsAndAllowsRetry() = runTest {
        val session = RuntimeInstallSession()
        val calls = mutableListOf<RuntimeKind>()
        session.start(listOf(RuntimeKind.GO, RuntimeKind.NODE), "ok") {
            calls.add(it)
            DependencyDownloadEngine.publishState(State.Paused(file.url, file.displayName, file.fileName, 512, 2048, .25f, 42))
            awaitCancellation()
        }
        runCurrent()
        session.cancel()
        runCurrent()
        assertThat(calls).containsExactly(RuntimeKind.GO)
        assertThat(DependencyDownloadEngine.state.value).isEqualTo(State.Idle)
        assertThat(session.active).isNull()
        assertThat(session.message).isEqualTo(Strings.downloadCanceled)
        session.start(listOf(RuntimeKind.NODE), "ok") { true }
        runCurrent()
        assertThat(session.message).isEqualTo("ok")
    }
}
