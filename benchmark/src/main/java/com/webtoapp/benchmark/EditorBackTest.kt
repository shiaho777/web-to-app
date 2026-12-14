package com.webtoapp.benchmark

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.Test

class EditorBackTest {
    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private val journey = EditorJourney(device)

    @Test
    fun continueEditingAfterEdgeBack() = verifyReturn(journey::edgeBack)

    @Test
    fun continueEditingAfterBackKey() = verifyReturn { device.pressBack() }

    @Test
    fun searchAndInvalidSaveKeepTheDraft() {
        journey.openSheet()
        journey.enterEditor()
        journey.verifySearchAndInvalidSave()
        journey.verifyHome()
    }

    @Test
    fun cancelledDragLeavesEditorReadyForAnotherBack() {
        journey.openSheet()
        journey.enterEditor()
        journey.reverseEdgeDrag()
        journey.edgeBack()
        journey.verifyHome()
    }

    private fun verifyReturn(back: () -> Unit) {
        journey.openSheet()
        journey.enterEditor()
        journey.verifyDraft(back)
        journey.verifyHome()
    }
}
