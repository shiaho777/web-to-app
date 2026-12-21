package com.webtoapp.ui.screens

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MultiWebSelectionTest {
    @Test
    fun visibleSelectionIgnoresAddedSitesAndPreservesHiddenSelections() {
        val visible = listOf(1L, 2L, 3L)
        val added = setOf(1L)
        val partiallySelected = MultiWebSelection(visible, added, setOf(2L, 4L, 5L))
        assertThat(partiallySelected.allSelected).isFalse()
        val result = partiallySelected.toggleAll()
        assertThat(result).containsExactly(2L, 3L, 4L, 5L)
        val all = MultiWebSelection(visible, added, result)
        assertThat(all.allSelected).isTrue()
        assertThat(all.toggleAll()).containsExactly(4L, 5L)
    }

    @Test
    fun noEligibleSitesDisablesSelectAll() {
        val empty = MultiWebSelection(listOf(1L), setOf(1L), setOf(2L))
        assertThat(empty.hasChoices).isFalse()
        assertThat(empty.allSelected).isFalse()
        assertThat(empty.toggleAll()).containsExactly(2L)
    }
}
