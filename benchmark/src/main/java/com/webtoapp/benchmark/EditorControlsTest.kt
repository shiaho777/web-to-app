package com.webtoapp.benchmark

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.Test

class EditorControlsTest {
    @Test
    fun toggleRowSharesStateAndPreservesInput() {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val journey = EditorJourney(device)
        journey.openSheet()
        journey.enterEditor()
        journey.verifyControls()
        journey.verifyHome()
    }
}
