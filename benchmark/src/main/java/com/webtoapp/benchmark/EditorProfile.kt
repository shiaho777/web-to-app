package com.webtoapp.benchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class EditorProfile {
    @get:Rule
    val profile = BaselineProfileRule()

    @Before
    fun requireCollectionTarget() {
        assumeTrue(Build.VERSION.SDK_INT >= 33)
        assumeTrue(InstrumentationRegistry.getArguments().getString("collectUiProfile") == "true")
    }

    @Test
    fun launchEditAndSearch() = profile.collect(
        packageName = HOST,
        maxIterations = 5,
        stableIterations = 2,
        filterPredicate = { rule -> rule.substringBefore("->").contains("Lcom/webtoapp/") }
    ) {
        pressHome()
        startActivityAndWait()
        val journey = EditorJourney(device)
        journey.openSheet()
        journey.enterEditor()
        journey.verifyDraft { device.pressBack() }
        journey.verifyHome()
        journey.openSheet()
        journey.enterEditor()
        journey.searchExport()
        device.pressBack()
        journey.verifyHome()
    }
}
