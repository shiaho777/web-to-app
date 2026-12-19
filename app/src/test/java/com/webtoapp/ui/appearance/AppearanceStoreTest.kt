package com.webtoapp.ui.appearance

import android.app.Application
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
    @Test
    fun `primary actions use the themed container and legible content in both modes`() {
        val context = RuntimeEnvironment.getApplication()
        val keys = Palette.entries.map { it.name } + AppAccent.entries.map { it.name } +
            listOf("#AC3388", "#00FF99", "#000000", "#FFFFFF", "#FFFF00", "#FF0000")
        for (key in keys) {
            for (tint in Tint.entries) {
                val appearance = context.appearanceColors(key, tint)
                val light = appearance.light
                val dark = appearance.dark
                val pale = light.primaryContainer
                assertThat(pale.luminance()).isAtLeast(.72f)
                val peak = maxOf(pale.red, pale.green, pale.blue)
                val saturation = (peak - minOf(pale.red, pale.green, pale.blue)) / peak
                assertThat(saturation).isAtMost(.15f)
                assertThat(dark.primaryContainer.luminance()).isAtMost(.08f)
                assertThat(light.primaryContainer).isEqualTo(dark.onPrimaryContainer)
                assertThat(dark.primaryContainer).isEqualTo(light.onPrimaryContainer)
                if (tint == Tint.STANDARD) {
                    assertThat(light.surface.luminance()).isGreaterThan(light.background.luminance())
                    assertThat(light.background.luminance()).isGreaterThan(light.primaryContainer.luminance())
                }
                for (scheme in listOf(light, dark)) {
                    val button = scheme.primaryActionColors()
                    assertThat(button.containerColor).isEqualTo(scheme.primaryContainer)
                    assertThat(button.contentColor).isEqualTo(scheme.onPrimaryContainer)
                    val fill = button.containerColor.luminance()
                    val text = button.contentColor.luminance()
                    assertThat((maxOf(fill, text) + .05f) / (minOf(fill, text) + .05f)).isAtLeast(4.5f)
                    val startup = scheme.primaryActionColors(keepVisibleWhenDisabled = true)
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
            assertThat(firstPage).contains("--container:#E3ECFF;")
            assertThat(firstPage).contains("--on-container:#12357F;")
            store.chooseColor(Palette.IVORY.name)
            val reopened = AppearanceStore(context)
            assertThat(reopened.settings.first().key).isEqualTo(Palette.IVORY.name)
            assertThat(weather()).contains("--container:#ECEDE7;")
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
