package com.webtoapp.benchmark

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test

class EditorBenchmark {
    @get:Rule
    val benchmark = MacrobenchmarkRule()

    private val arguments = InstrumentationRegistry.getArguments()
    private val blur = arguments.getString("blurOverlays", "false").toBooleanStrict()
    private val compilation = when (arguments.getString("uiCompilation", "none")) {
        "none" -> CompilationMode.None()
        "profile" -> CompilationMode.Partial(BaselineProfileMode.Require)
        else -> error("Expected uiCompilation=none or profile")
    }

    private fun MacrobenchmarkScope.launchHost() {
        startActivityAndWait { it.putExtra("com.webtoapp.debug.blurOverlays", blur) }
    }

    @Test
    fun coldStartup() = benchmark.measureRepeated(
        packageName = HOST,
        metrics = listOf(StartupTimingMetric()),
        compilationMode = compilation,
        startupMode = StartupMode.COLD,
        iterations = 10,
        setupBlock = { pressHome() }
    ) {
        launchHost()
        EditorJourney(device).verifyHome()
    }

    @Test
    fun creationSheet() = benchmark.measureRepeated(
        packageName = HOST,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = compilation,
        iterations = 10,
        setupBlock = {
            launchHost()
            EditorJourney(device).verifyHome()
        }
    ) {
        val journey = EditorJourney(device)
        journey.openSheet()
        device.waitForIdle()
        journey.closeSheet()
    }

    @Test
    fun openAndReturn() = benchmark.measureRepeated(
        packageName = HOST,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = compilation,
        iterations = 10,
        setupBlock = {
            launchHost()
            EditorJourney(device).openSheet()
        }
    ) {
        val journey = EditorJourney(device)
        journey.enterEditor()
        device.pressBack()
        journey.verifyHome()
    }

    @Test
    fun searchAndExpand() = benchmark.measureRepeated(
        packageName = HOST,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = compilation,
        iterations = 10,
        setupBlock = {
            launchHost()
            val journey = EditorJourney(device)
            journey.openSheet()
            journey.enterEditor()
        }
    ) {
        val journey = EditorJourney(device)
        journey.searchExport()
        device.pressBack()
        journey.verifyHome()
    }
}
