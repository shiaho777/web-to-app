package com.webtoapp.ui.design

import androidx.compose.animation.core.SpringSpec
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.MonotonicFrameClock
import com.google.common.truth.Truth.assertThat
import com.webtoapp.ui.animation.drawerOpacity
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Test
import ui.feice.mochi.anim.MochiMotionTokens

class MotionInterruptionTest {
    @Test
    fun longFramesDoNotSkipTheSpringAndNormalFramesKeepTheirCadence() = runBlocking {
        val frames = listOf(10L, 18L, 26L, 146L, 146L, 162L).iterator()
        val clock = MotionFrameClock(object : MonotonicFrameClock {
            override suspend fun <R> withFrameNanos(onFrame: (Long) -> R) = onFrame(frames.next() * 1_000_000L)
        })
        val times = List(6) { clock.withFrameNanos { it / 1_000_000L } }
        assertThat(times).containsExactly(10L, 18L, 26L, 51L, 51L, 67L).inOrder()
    }

    @Test
    fun navigationClockLeavesOtherIntervalsAloneWithoutACatchUpFrame() = runBlocking {
        var transitioning = false
        var timestamp = 0L
        val clock = MotionFrameClock(object : MonotonicFrameClock {
            override suspend fun <R> withFrameNanos(onFrame: (Long) -> R) = onFrame(timestamp)
        }) { transitioning }
        suspend fun next(millis: Long): Long {
            timestamp += millis * 1_000_000L
            return clock.withFrameNanos { it / 1_000_000L }
        }
        assertThat(next(500L)).isEqualTo(500L)
        assertThat(next(120L)).isEqualTo(620L)
        transitioning = true
        assertThat(next(120L)).isEqualTo(645L)
        transitioning = false
        assertThat(next(8L)).isEqualTo(653L)
        assertThat(next(500L)).isEqualTo(1153L)
    }

    @Test
    fun repeatedReversalsResumeAtTheLastDrawnOffsetAndSettle() {
        val clock = BroadcastFrameClock()
        runBlocking(clock) {
            val motion = PageMotion(1)
            val spring = MochiMotionTokens.Page as SpringSpec
            var now = 0L
            suspend fun advance(ms: Long) {
                now += ms * 1_000_000L
                clock.sendFrame(now)
                yield()
            }
            for (direction in listOf(1, -1, 1, -1)) {
                val start = motion.x.value
                val job = launch { motion.enter(direction, spring) }
                yield()
                yield()
                advance(16L)
                assertThat(motion.x.value).isWithin(.001f).of(start)
                advance(120L)
                assertThat(motion.x.value).isWithin(.45f).of(start)
                assertThat(motion.y.value).isEqualTo(0f)
                repeat(4) { advance(16L) }
                assertThat(motion.x.value * direction).isGreaterThan(0f)
                job.cancelAndJoin()
                assertThat(motion.settled).isFalse()
            }
            val last = launch { motion.enter(0, spring) }
            repeat(100) { advance(16L) }
            assertThat(last.isCompleted).isTrue()
            assertThat(motion.settled).isTrue()
            assertThat(motion.x.value).isEqualTo(0f)
            assertThat(motion.y.value).isEqualTo(0f)
        }
    }

    @Test
    fun disclosureHandlesSeveralTapsBeforeCompositionAndExpiresRejectedChanges() {
        val clicks = DisclosureClicks(false)
        assertThat(clicks.toggle(1000L)).isTrue()
        assertThat(clicks.toggle(1020L)).isFalse()
        clicks.sync(false)
        assertThat(clicks.toggle(1030L)).isTrue()
        clicks.sync(true)
        assertThat(clicks.toggle(1040L)).isFalse()
        assertThat(clicks.toggle(1200L)).isFalse()
    }

    @Test
    fun drawerReopeningAfterFadeOutStartsAtItsRemainingHeight() {
        assertThat(drawerOpacity(true, 0f, .45f)).isEqualTo(.45f)
        assertThat(drawerOpacity(false, 0f, .45f)).isEqualTo(0f)
        assertThat(drawerOpacity(true, .2f, .45f)).isEqualTo(.2f)
        assertThat(drawerOpacity(true, 0f, 1.01f)).isEqualTo(1f)
    }
}
