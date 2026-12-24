package com.webtoapp.ui.shell

import android.app.Application
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.google.common.truth.Truth.assertThat
import java.io.File
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MultiWebMaterialTest {
    @Test
    fun adaptiveTabLabelsAndIndicatorsFollowTheHeaderWithReadableInactiveText() {
        val blue = Color(0xFF5E72E3)
        for (dark in listOf(true, false)) {
            val tone = headerTabTone(blue, dark)
            assertThat(tone.ink).isEqualTo(if (dark) Color.Black else Color.White)
            assertThat((tone.resting.luminance() < blue.luminance())).isEqualTo(dark)
            val resting = tone.resting.luminance() + 0.05f
            val background = blue.luminance() + 0.05f
            assertThat(maxOf(resting, background) / minOf(resting, background)).isAtLeast(3f)
            assertThat(tone.panel.luminance() > blue.luminance()).isEqualTo(dark)
        }
    }

    @Test
    fun resumedSiteIsHighlightedBeforePagerSideEffectsRun() {
        val pager = TopTabPagerController(2f)
        try {
            val restored = pager.position.toInt()
            assertThat(sitePageIndex(restored, 4, true)).isEqualTo(2)
            assertThat(sitePageIndex(restored, 4, false)).isEqualTo(2)
            assertThat(sitePageIndex(-1, 4, true)).isEqualTo(3)
            assertThat(sitePageIndex(4, 4, true)).isEqualTo(0)
            assertThat(sitePageIndex(4, 4, false)).isEqualTo(3)
            assertThat(sitePageIndex(restored, 1, true)).isEqualTo(0)
        } finally {
            pager.close()
        }
    }

    @Test
    fun legacyIconsAndNamedIconsUseMaterialVectors() {
        val examples = listOf(
            Triple(0x1F3D4, "landscape", Icons.Outlined.Landscape),
            Triple(0x1F3DB, "architecture", Icons.Outlined.AccountBalance),
            Triple(0x1F33F, "leaf", Icons.Outlined.Spa),
            Triple(0x1F3A8, "palette", Icons.Outlined.Palette)
        )
        for ((code, name, vector) in examples) {
            val value = String(Character.toChars(code))
            assertThat(siteVector(value, "WEB")).isEqualTo(vector)
            assertThat(siteVector(value + "\uFE0F", "WEB")).isEqualTo(vector)
            assertThat(siteVector(name, "WEB")).isEqualTo(vector)
        }
        assertThat(siteVector("", "WEB")).isEqualTo(Icons.Outlined.Language)
        assertThat(siteVector("unknown", "VIDEO")).isEqualTo(Icons.Outlined.PlayCircle)
        assertThat(siteVector("", "HTML")).isEqualTo(Icons.Outlined.Web)
        assertThat(siteVector("", "GALLERY")).isEqualTo(Icons.Outlined.Image)
    }

    @Test
    fun foregroundRemainsLegibleOnPageAndSelectionColors() {
        val surfaces = listOf(Color.White, Color.Black, Color(0xFF23272F), Color(0xFF777777), Color(0xFFEEEEEE))
        val seeds = listOf(Color.White, Color.Black, Color.Red, Color.Yellow, Color(0xFFD6E8FF), Color(0xFFC7EBDC))
        for (surface in surfaces) for (seed in seeds) {
            val tone = resolveSiteTone(seed, surface)
            assertThat(tone.panel).isNotEqualTo(surface)
            for (background in listOf(tone.panel, surface)) {
                val ink = tone.ink.luminance() + .05f
                val base = background.luminance() + .05f
                assertThat(maxOf(ink, base) / minOf(ink, base)).isAtLeast(4.5f)
            }
        }
    }

    @Test
    fun legacyIconDataIsNeverDisplayedAsText() {
        val root = listOf("app/src/main/java", "src/main/java").map(::File).first { it.exists() }
        val runtime = File(root, "com/webtoapp/ui/shell").listFiles()!!.filter { it.name.startsWith("MultiWeb") }
        val code = runtime.joinToString("\n") { it.readText() }
        assertThat(code).doesNotContain("siteEmoji")
        assertThat(code).doesNotContain("emojiSize")
        assertThat(code.lines().filter { it.contains("iconEmoji") }.all { "siteVector(" in it }).isTrue()
        assertThat(code).contains("siteVector(site.iconEmoji, site.appType)")
    }
}
