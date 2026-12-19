package com.webtoapp.core.stats

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Test

class LivePreviewServerSessionTest {
    @Test
    fun cancellationWhileStartingReleasesRuntimeWithoutCapturing() = runTest {
        val started = CompletableDeferred<Unit>()
        var stops = 0
        val job = launch {
            LivePreviewServerLauncher.ServerSession().run(1000, start = {
                onStop = { stops++ }
                started.complete(Unit)
                awaitCancellation()
            }) { error("Unexpected capture") }
        }
        started.await()
        job.cancelAndJoin()
        assertThat(stops).isEqualTo(1)
    }

    @Test
    fun cancellationDuringCaptureStopsServerOnce() = runTest {
        val capturing = CompletableDeferred<Unit>()
        var stops = 0
        val job = launch {
            LivePreviewServerLauncher.ServerSession().run(1000, start = {
                onStop = { stops++ }
                "http://localhost/"
            }) {
                capturing.complete(Unit)
                awaitCancellation()
            }
        }
        capturing.await()
        job.cancelAndJoin()
        assertThat(stops).isEqualTo(1)
    }

    @Test
    fun startupTimeoutAlsoStopsServer() = runTest {
        var stops = 0
        val completed = LivePreviewServerLauncher.ServerSession().run(1000, start = {
            onStop = { stops++ }
            awaitCancellation()
        }) { error("Unexpected capture") }
        assertThat(completed).isFalse()
        assertThat(stops).isEqualTo(1)
    }
}
