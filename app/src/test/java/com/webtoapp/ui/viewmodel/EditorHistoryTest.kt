package com.webtoapp.ui.viewmodel

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class EditorHistoryTest {
    private val history = EditorHistory()
    private val current get() = history.state.value

    @Test
    fun typingGroupsByFieldAndPauses() {
        history.update(current.copy(name = "A"), 0)
        history.update(current.copy(name = "App"), 120)
        history.update(current.copy(url = "site"), 200)
        history.update(current.copy(url = "site.org"), 1100)
        history.undo()
        assertThat(current.url).isEqualTo("site")
        history.undo()
        assertThat(current.url).isEmpty()
        assertThat(current.name).isEqualTo("App")
        history.undo()
        assertThat(current.name).isEmpty()
        assertThat(history.controls.value).isEqualTo(EditControls(canRedo = true))
        history.redo()
        assertThat(current.name).isEqualTo("App")
    }

    @Test
    fun restoringOriginalValuesClearsDirtyFlagAndNewBranchClearsRedo() {
        history.update(current, 0)
        assertThat(history.controls.value).isEqualTo(EditControls())
        history.update(current.copy(adBlockEnabled = true), 50)
        history.undo()
        history.update(current.copy(name = "A"), 80)
        assertThat(history.controls.value.canRedo).isFalse()
        history.update(current.copy(name = ""), 100)
        assertThat(history.controls.value).isEqualTo(EditControls())
        history.update(current.copy(adBlockEnabled = true), 300)
        history.update(current.copy(adBlockEnabled = false), 400)
        assertThat(history.controls.value.changed).isFalse()
        history.undo()
        assertThat(current.adBlockEnabled).isTrue()
    }

    @Test
    fun saveStartsNewHistoryAndUndoIsBounded() {
        repeat(50) { history.update(current.copy(name = it.toString()), it * 1000L) }
        repeat(50) { history.undo() }
        assertThat(current.name).isEqualTo("19")
        history.reset(current)
        assertThat(history.controls.value).isEqualTo(EditControls())
        history.redo()
        assertThat(current.name).isEqualTo("19")
    }
}
