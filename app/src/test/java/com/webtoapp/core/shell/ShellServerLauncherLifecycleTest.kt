package com.webtoapp.core.shell

import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.shell.ShellServerLauncher.LaunchResult
import com.webtoapp.core.shell.ShellServerLauncher.RuntimeStopper
import com.webtoapp.core.shell.ShellServerLauncher.launchOwnedRuntime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Test

class ShellServerLauncherLifecycleTest {
    @Test
    fun successfulStartupTransfersAnIdempotentStopper() = runBlocking {
        var stops = 0
        val result = launchOwnedRuntime {
            register { stops++ }
            LaunchResult("ready", this)
        }
        assertThat(stops).isEqualTo(0)
        result.stopper.stop()
        result.stopper.stop()
        assertThat(stops).isEqualTo(1)
    }

    @Test
    fun failedStartupReleasesPartialRuntime() = runBlocking {
        var stops = 0
        val result = launchOwnedRuntime {
            register { stops++ }
            LaunchResult("fallback", RuntimeStopper {}, error = "failed")
        }
        assertThat(result.error).isEqualTo("failed")
        assertThat(stops).isEqualTo(1)
    }

    @Test
    fun cancellationWhileStartingStopsRuntimeAndPropagates() = runBlocking {
        val registered = CompletableDeferred<Unit>()
        var stops = 0
        val job = launch {
            launchOwnedRuntime {
                register { stops++ }
                registered.complete(Unit)
                awaitCancellation()
            }
        }
        registered.await()
        job.cancelAndJoin()
        assertThat(job.isCancelled).isTrue()
        assertThat(stops).isEqualTo(1)
    }

    @Test
    fun cancellationBetweenStartupAndDeliveryDoesNotLoseStopper() = runBlocking {
        var stops = 0
        var delivered = false
        val job = launch {
            val caller = coroutineContext.job
            launchOwnedRuntime {
                register { stops++ }
                caller.cancel(CancellationException("dismissed"))
                LaunchResult("ready", this)
            }
            delivered = true
        }
        job.join()
        assertThat(delivered).isFalse()
        assertThat(stops).isEqualTo(1)
    }
}
