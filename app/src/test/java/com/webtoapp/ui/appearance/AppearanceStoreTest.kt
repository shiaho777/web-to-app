package com.webtoapp.ui.appearance

import android.app.Application
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.datastore.preferences.core.emptyPreferences
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.sample.SampleProjectExtractor
import com.webtoapp.ui.design.primaryActionColors
import com.webtoapp.ui.theme.AppAccent
import com.webtoapp.ui.theme.themeDataStore
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class, qualifiers = "notnight")
class AppearanceStoreTest {
    private fun contrast(first: Color, second: Color): Float {
        val a = first.luminance()
        val b = second.luminance()
        return (maxOf(a, b) + .05f) / (minOf(a, b) + .05f)
    }

    @Test
    fun `balanced blue uses distinct page card input selection and action colors`() {
        val colors = RuntimeEnvironment.getApplication().appearanceColors(Palette.BLUE.name, Tint.STANDARD)
        val light = colors.light
        val dark = colors.dark
        assertThat(light.surface.hex()).isEqualTo("#F0F4FA")
        assertThat(light.surfaceContainerLow.hex()).isEqualTo("#F6F8FC")
        assertThat(light.primaryContainer.hex()).isEqualTo("#D3E3FF")
        assertThat(colors.lightAction.hex()).isEqualTo("#C4DAFF")
        assertThat(light.outlineVariant.hex()).isEqualTo("#97A5BA")
        assertThat(dark.surface.hex()).isEqualTo("#292B2F")
        assertThat(dark.surfaceContainerLow.hex()).isEqualTo("#25272A")
        assertThat(dark.primaryContainer.hex()).isEqualTo("#21447F")
        assertThat(colors.darkAction.hex()).isEqualTo("#245197")
        assertThat(dark.outlineVariant.hex()).isEqualTo("#66738B")
    }

    @Test
    fun `tints preserve neutral pages and distinct legible controls for all accent sources`() {
        val context = RuntimeEnvironment.getApplication()
        val keys = Palette.entries.map { it.name } + AppAccent.entries.map { it.name } +
            listOf("#AC3388", "#00FF99", "#000000", "#FFFFFF", "#FFFF00", "#FF0000", "#E3ECFF")
        for (key in keys) {
            val tints = Tint.entries.map { context.appearanceColors(key, it) }
            assertThat(tints.map { it.light.surface }).containsNoDuplicates()
            assertThat(tints.map { it.dark.surface }).containsNoDuplicates()
            for (appearance in tints) {
                assertThat(appearance.light.background).isEqualTo(Color.White)
                assertThat(appearance.dark.background.hex()).isEqualTo("#191919")
                for ((scheme, action) in listOf(appearance.light to appearance.lightAction, appearance.dark to appearance.darkAction)) {
                    val page = scheme.background
                    val selected = scheme.primaryContainer
                    assertThat(contrast(page, selected)).isGreaterThan(contrast(page, scheme.surface))
                    assertThat(contrast(page, action)).isGreaterThan(contrast(page, selected))
                    assertThat(contrast(scheme.onPrimaryContainer, selected)).isAtLeast(4.5f)
                    assertThat(contrast(scheme.onSurfaceVariant, scheme.surface)).isAtLeast(4.5f)
                    assertThat(contrast(scheme.onSurfaceVariant, scheme.surfaceContainerLow)).isAtLeast(4.5f)
                    val button = scheme.primaryActionColors(action)
                    assertThat(button.containerColor).isEqualTo(action)
                    assertThat(button.contentColor).isEqualTo(scheme.onPrimaryContainer)
                    assertThat(contrast(button.containerColor, button.contentColor)).isAtLeast(4.5f)
                    val startup = scheme.primaryActionColors(action, keepVisibleWhenDisabled = true)
                    assertThat(startup.disabledContainerColor).isEqualTo(button.containerColor)
                    assertThat(startup.disabledContentColor).isEqualTo(button.contentColor)
                }
            }
        }
    }

    @Test
    fun `extended colors use the same soft tones as their custom seeds`() {
        val context = RuntimeEnvironment.getApplication()
        for (accent in AppAccent.entries.filterNot { it == AppAccent.DYNAMIC }) {
            for (tint in Tint.entries) {
                val preset = context.appearanceColors(accent.name, tint)
                val custom = context.appearanceColors(accent.swatchPrimary.hex(), tint)
                assertThat(preset.light.background).isEqualTo(custom.light.background)
                assertThat(preset.dark.background).isEqualTo(custom.dark.background)
                assertThat(preset.light.primaryContainer).isEqualTo(custom.light.primaryContainer)
                assertThat(preset.dark.primaryContainer).isEqualTo(custom.dark.primaryContainer)
            }
        }
    }

    @Test
    fun `fresh and restored appearances use light blue while explicit selections persist`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val preferences = context.themeDataStore
        val previous = preferences.data.first()
        try {
            preferences.updateData { emptyPreferences() }
            val store = AppearanceStore(context)
            val initial = store.settings.first()
            assertThat(initial.key).isEqualTo(Palette.BLUE.name)
            assertThat(initial.tint).isEqualTo(Tint.STANDARD)
            assertThat(initial.custom).isEqualTo("#E3ECFF")
            assertThat(context.appearanceColors("unknown", initial.tint).light.primary).isEqualTo(Palette.BLUE.deep)

            suspend fun weather(): String {
                val project = SampleProjectExtractor.extractSampleProject(context, "vite-vanilla").getOrThrow()
                return File(project, "dist/index.html").readText()
            }

            val theme = context.appearanceColors(initial.key, initial.tint).light
            assertThat(theme.background).isNotEqualTo(theme.primaryContainer)
            val firstPage = weather()
            assertThat(firstPage).contains("--paper:${theme.background.hex()};")
            assertThat(firstPage).contains("--container:#D3E3FF;")
            assertThat(firstPage).contains("--on-container:#12357F;")
            store.chooseColor(Palette.IVORY.name)
            val reopened = AppearanceStore(context)
            assertThat(reopened.settings.first().key).isEqualTo(Palette.IVORY.name)
            assertThat(weather()).contains("--container:${context.appearanceColors(Palette.IVORY.name, Tint.STANDARD).light.primaryContainer.hex()};")
            reopened.setTint(Tint.SOFT)
            for (accent in AppAccent.entries) {
                reopened.chooseColor(accent.name)
                val saved = AppearanceStore(context).settings.first()
                assertThat(saved.key).isEqualTo(accent.name)
                assertThat(saved.tint).isEqualTo(Tint.SOFT)
                val palette = context.appearanceColors(accent.name, Tint.SOFT).light
                val page = weather()
                assertThat(page).contains("--paper:${palette.background.hex()};")
                assertThat(page).contains("--container:${palette.primaryContainer.hex()};")
                assertThat(page).contains("--on-container:${palette.onPrimaryContainer.hex()};")
            }
            reopened.restoreDefaultColor()
            val restored = reopened.settings.first()
            assertThat(restored.key).isEqualTo(Palette.BLUE.name)
            assertThat(restored.tint).isEqualTo(Tint.STANDARD)
            assertThat(weather()).contains("--primary:#12357F;")
        } finally {
            preferences.updateData { previous }
        }
    }
}
