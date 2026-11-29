package com.webtoapp.core.webview

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AutoRefreshControllerTest {
    @Test
    fun reloadsAtEachForegroundDeadline() = runTest {
        val reloadTimes = mutableListOf<Long>()
        val controller = AutoRefreshController(15, { reloadTimes += currentTime }) { currentTime }
        val ticker = launch { controller.runInForeground() }

        advanceTimeBy(14_999)
        assertThat(controller.remainingSeconds.value).isEqualTo(1)
        assertThat(reloadTimes).isEmpty()

        advanceTimeBy(1)
        runCurrent()
        assertThat(controller.remainingSeconds.value).isEqualTo(15)
        assertThat(reloadTimes).containsExactly(15_000L)

        advanceTimeBy(15_000)
        runCurrent()
        assertThat(reloadTimes).containsExactly(15_000L, 30_000L).inOrder()
        ticker.cancelAndJoin()
    }

    @Test
    fun earlyResumeUsesTheExistingDeadline() = runTest {
        var reloads = 0
        val controller = AutoRefreshController(15, { reloads++ }) { currentTime }
        val foreground = launch { controller.runInForeground() }
        advanceTimeBy(4_000)
        foreground.cancelAndJoin()

        advanceTimeBy(6_500)
        assertThat(reloads).isEqualTo(0)
        val resumed = launch { controller.runInForeground() }
        runCurrent()
        assertThat(controller.remainingSeconds.value).isEqualTo(5)
        assertThat(reloads).isEqualTo(0)

        advanceTimeBy(4_500)
        runCurrent()
        assertThat(reloads).isEqualTo(1)
        resumed.cancelAndJoin()
    }

    @Test
    fun overdueResumeReloadsOnceAndStartsANewInterval() = runTest {
        val reloadTimes = mutableListOf<Long>()
        val controller = AutoRefreshController(15, { reloadTimes += currentTime }) { currentTime }
        val foreground = launch { controller.runInForeground() }
        advanceTimeBy(4_000)
        foreground.cancelAndJoin()

        advanceTimeBy(46_000)
        assertThat(reloadTimes).isEmpty()
        val resumed = launch { controller.runInForeground() }
        runCurrent()
        assertThat(reloadTimes).containsExactly(50_000L)
        assertThat(controller.remainingSeconds.value).isEqualTo(15)

        advanceTimeBy(15_000)
        runCurrent()
        assertThat(reloadTimes).containsExactly(50_000L, 65_000L).inOrder()
        resumed.cancelAndJoin()
    }

    @Test
    fun pauseExtendsTheDeadlineAcrossAResume() = runTest {
        var reloads = 0
        val controller = AutoRefreshController(5, { reloads++ }) { currentTime }
        val foreground = launch { controller.runInForeground() }
        advanceTimeBy(3_000)
        controller.pauseBriefly()
        assertThat(controller.remainingSeconds.value).isEqualTo(11)
        foreground.cancelAndJoin()

        advanceTimeBy(4_000)
        val resumed = launch { controller.runInForeground() }
        runCurrent()
        assertThat(controller.remainingSeconds.value).isEqualTo(7)
        assertThat(reloads).isEqualTo(0)

        advanceTimeBy(7_000)
        runCurrent()
        assertThat(reloads).isEqualTo(1)
        resumed.cancelAndJoin()
    }
}
