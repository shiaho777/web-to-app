package com.webtoapp.ui.shell

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MultiWebTabRetentionTest {
    @Test
    fun `a chain of visits keeps the three most recently selected tabs`() {
        val tabs = MultiWebTabRetention(liveTabLimit = 3)
        val evicted = mutableListOf<String>()
        for (id in listOf("a", "b", "c", "a", "d", "e")) {
            tabs.update(id, setOf(id), { true }) { evicted.add(it) }
        }
        assertThat(tabs.liveSites).containsExactly("a", "d", "e").inOrder()
        assertThat(evicted).containsExactly("b", "c").inOrder()
    }

    @Test
    fun `keeps protected pages and both pages in the visible swipe range`() {
        val tabs = MultiWebTabRetention(liveTabLimit = 2)
        val canEvict: (String) -> Boolean = { it != "editor" }
        val evicted = mutableListOf<String>()
        for (id in listOf("editor", "a", "b")) {
            tabs.update(id, setOf(id), canEvict) { evicted.add(it) }
        }
        tabs.update("b", setOf("b", "c"), canEvict) { evicted.add(it) }
        tabs.trim(setOf("b", "c"), 1, canEvict) { evicted.add(it) }
        assertThat(tabs.liveSites).containsExactly("editor", "b", "c").inOrder()
        assertThat(evicted).containsExactly("a")
    }

    @Test
    fun `a tab stays live if saving is temporarily unavailable`() {
        val tabs = MultiWebTabRetention(liveTabLimit = 1)
        tabs.update("a", setOf("a"), { true }) { false }
        tabs.update("b", setOf("b"), { true }) { false }
        assertThat(tabs.liveSites).containsExactly("a", "b")
        tabs.update("b", setOf("b"), { true }) { true }
        assertThat(tabs.liveSites).containsExactly("b")
    }
}
