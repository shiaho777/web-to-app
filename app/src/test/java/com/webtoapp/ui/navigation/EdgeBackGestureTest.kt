package com.webtoapp.ui.navigation

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class EdgeBackGestureTest {
    @Test
    fun `leave taps outside the edge to the control under the pointer`() {
        assertThat(canStartEdgeBack(200f, 48f, true, false, false)).isFalse()
        assertThat(canStartEdgeBack(49f, 48f, true, false, false)).isFalse()
        assertThat(canStartEdgeBack(48f, 48f, true, false, false)).isTrue()
        assertThat(canStartEdgeBack(0f, 48f, true, false, false)).isTrue()
    }

    @Test
    fun `a transition the system or the keyboard can own back`() {
        assertThat(canStartEdgeBack(10f, 48f, false, false, false)).isFalse()
        assertThat(canStartEdgeBack(10f, 48f, true, true, false)).isFalse()
        assertThat(canStartEdgeBack(10f, 48f, true, false, true)).isFalse()
    }

    @Test
    fun `slow drag needs distance and a reverse fling cancels even past threshold`() {
        assertThat(shouldCommitEdgeBack(349f, 1000f, 0f, 1200f)).isFalse()
        assertThat(shouldCommitEdgeBack(350f, 1000f, 0f, 1200f)).isTrue()
        assertThat(shouldCommitEdgeBack(90f, 1000f, 1300f, 1200f)).isTrue()
        assertThat(shouldCommitEdgeBack(400f, 1000f, -1300f, 1200f)).isFalse()
        assertThat(shouldCommitEdgeBack(0f, 1000f, 1500f, 1200f)).isFalse()
    }
}
