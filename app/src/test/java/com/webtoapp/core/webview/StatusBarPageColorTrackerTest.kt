package com.webtoapp.core.webview

import com.google.common.truth.Truth.assertThat
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StatusBarPageColorTrackerTest {

    @Test
    fun `rendered edge color uses the dominant opaque background over foreground pixels`() {
        val background = 0xFF121212.toInt()
        val pixels = intArrayOf(background, background, background, 0xFFECECEC.toInt(), 0)

        assertThat(representativeRenderedPageColor(pixels)).isEqualTo("#121212")
    }

    @Test
    fun `rendered edge without a dominant opaque color leaves the page sample in control`() {
        val pixels = intArrayOf(0xFF222222.toInt(), 0xFF555555.toInt(), 0xFF888888.toInt(), 0, 0)

        assertThat(representativeRenderedPageColor(pixels)).isNull()
    }

    @Test
    fun `a settled sample retries after the first paint`() {
        assertThat(statusBarSampleDelays(48L, settle = false).toList()).containsExactly(48L)
        assertThat(statusBarSampleDelays(48L, settle = true).toList())
            .containsExactly(48L, 398L, 1248L)
            .inOrder()
        assertThat(statusBarSampleDelays(-10L, settle = true).toList())
            .containsExactly(0L, 350L, 1200L)
            .inOrder()
    }

    @Test
    fun `a slower early sample cannot overwrite a newer one`() {
        val gate = PageColorSampleGate()
        val burst = gate.begin()
        val first = checkNotNull(gate.open(burst))
        val second = checkNotNull(gate.open(burst))
        assertThat(gate.accept(burst, second)).isTrue()
        assertThat(gate.accept(burst, first)).isFalse()
        assertThat(gate.accept(burst, second)).isFalse()
    }

    @Test
    fun `a new burst drops samples still in flight`() {
        val gate = PageColorSampleGate()
        val firstBurst = gate.begin()
        val stale = checkNotNull(gate.open(firstBurst))
        val secondBurst = gate.begin()
        assertThat(gate.open(firstBurst)).isNull()
        val fresh = checkNotNull(gate.open(secondBurst))
        assertThat(gate.accept(firstBurst, stale)).isFalse()
        assertThat(gate.accept(secondBurst, fresh)).isTrue()
    }

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun `dynamic page sampling coalesces changes and follows visibility and overlay paint`() {
        val node = System.getenv("NODE_BINARY")?.takeIf { it.isNotBlank() }
            ?: System.getenv("PATH").orEmpty().split(File.pathSeparator)
                .map { File(it, "node") }.firstOrNull { it.isFile && it.canExecute() }?.absolutePath
        assumeTrue("Node.js is required to execute the page color scripts", node != null)
        fun script(name: String, source: String) = tmp.newFile(name).apply { writeText(source) }.absolutePath
        val cases = checkNotNull(javaClass.getResourceAsStream("/page-edge-colors.cjs"))
            .bufferedReader().use { it.readText() }
        val output = tmp.newFile("output")
        val process = ProcessBuilder(
            node!!,
            script("cases.cjs", cases),
            script("install.js", PageColorObservation.installScript),
            script("stop.js", PageColorObservation.stopScript),
            script("sample.js", StatusBarPageColorSampler.sampleScript)
        ).redirectErrorStream(true).redirectOutput(output).start()
        try {
            assertThat(process.waitFor(20, TimeUnit.SECONDS)).isTrue()
            com.google.common.truth.Truth.assertWithMessage(output.readText()).that(process.exitValue()).isEqualTo(0)
        } finally {
            if (process.isAlive) process.destroyForcibly()
        }
    }

    @Test
    fun `gradient sampling requires an opaque majority before using median channels`() {
        val gradient = intArrayOf(0xFF1248CD.toInt(), 0xFF2248BB.toInt(), 0xFF3248AA.toInt(), 0)
        assertThat(representativeRenderedPageColor(gradient, useMedian = true)).isEqualTo("#2248BB")
        assertThat(representativeRenderedPageColor(intArrayOf(0, 0, -1), useMedian = true)).isNull()
    }
}
