package com.webtoapp.ui.viewmodel

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class EditControls(
    val changed: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false
)

internal class EditorHistory(initial: EditState = EditState()) {
    private enum class Field { NAME, URL }

    var baseline = initial.withRuntimePermissionsSyncedFromFeatures()
        private set
    private val current = MutableStateFlow(baseline)
    val state = current.asStateFlow()
    private val status = MutableStateFlow(EditControls())
    val controls = status.asStateFlow()
    private val undo = ArrayDeque<EditState>()
    private val redo = ArrayDeque<EditState>()
    private var lastField: Field? = null
    private var lastEdit = 0L

    fun reset(saved: EditState) {
        baseline = saved.withRuntimePermissionsSyncedFromFeatures()
        undo.clear()
        redo.clear()
        lastField = null
        publish(baseline)
    }

    fun update(next: EditState, now: Long) {
        val before = current.value
        val after = next.withRuntimePermissionsSyncedFromFeatures()
        if (after == before) return
        val field = when {
            before.name != after.name && before.copy(name = after.name) == after -> Field.NAME
            before.url != after.url && before.copy(url = after.url) == after -> Field.URL
            else -> null
        }
        if (field == null || lastField != field || now - lastEdit !in 0L..800L) {
            rememberUndo(before)
        }
        val reverted = undo.lastOrNull() == after
        if (reverted) undo.removeLast()
        redo.clear()
        lastField = field.takeUnless { reverted || after == baseline }
        lastEdit = now
        publish(after)
    }

    fun revertToSaved(restore: (EditState.(EditState) -> EditState)?) {
        val before = current.value
        val after = restore?.invoke(before, baseline)?.withRuntimePermissionsSyncedFromFeatures() ?: baseline
        if (after == before) return
        rememberUndo(before)
        redo.clear()
        lastField = null
        publish(after)
    }

    private fun rememberUndo(before: EditState) {
        if (undo.size == 30) undo.removeFirst()
        undo.addLast(before)
    }

    fun undo() = restore(undo, redo)

    fun redo() = restore(redo, undo)

    private fun restore(from: ArrayDeque<EditState>, to: ArrayDeque<EditState>) {
        val previous = from.removeLastOrNull() ?: return
        to.addLast(current.value)
        lastField = null
        publish(previous)
    }

    private fun publish(value: EditState) {
        current.value = value
        status.value = EditControls(value != baseline, undo.isNotEmpty(), redo.isNotEmpty())
    }
}
