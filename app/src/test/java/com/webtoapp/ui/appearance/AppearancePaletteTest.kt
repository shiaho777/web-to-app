package com.webtoapp.ui.appearance

import android.app.Application
import android.os.Build
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.theme.ThemeManager
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 31], application = Application::class)
class AppearancePaletteTest {
    @Test
    fun systemSwatchLeadsThePickerOnlyOnSupportedDevices() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            val activity = controller.get()
            val view = ComposeView(activity)
            val state = AppearanceState(AppearanceStore(activity.applicationContext))
            val prefs = Appearance(resolvePaletteKey(null), Tint.STANDARD, "#E3ECFF", UiFont.SYSTEM,
                null, null, ThemeManager.DarkModeSettings.SYSTEM)
            view.setContent {
                CompositionLocalProvider(LocalAppearance provides state, LocalPreferences provides prefs) {
                    MaterialTheme { AppearancePalette() }
                }
            }
            activity.setContentView(view)
            shadowOf(Looper.getMainLooper()).idle()
            val width = View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY)
            val height = View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY)
            view.measure(width, height)
            view.layout(0, 0, 1080, 2400)
            val root = (view.getChildAt(0) as ViewRootForTest).semanticsOwner.rootSemanticsNode
            val options = root.descendants().first { SemanticsProperties.SelectableGroup in it.config }.children
            val labels = options.map { it.config[SemanticsProperties.Text].single().text }
            val expected = buildList {
                if (Build.VERSION.SDK_INT >= 31) add(Strings.accentDynamic)
                addAll(Palette.entries.map { it.title })
                add(Strings.customOption)
                add(Strings.more)
            }
            assertThat(labels).containsExactlyElementsIn(expected).inOrder()
            val selected = options.single { it.config.getOrNull(SemanticsProperties.Selected) == true }
            assertThat(selected.config[SemanticsProperties.Text].single().text).isEqualTo(
                if (Build.VERSION.SDK_INT >= 31) Strings.accentDynamic else Strings.colorLightBlue
            )
            assertThat(selected.config[SemanticsProperties.Role]).isEqualTo(Role.RadioButton)
            assertThat(options.takeLast(2).map { it.config[SemanticsProperties.Role] })
                .containsExactly(Role.Button, Role.Button)
        } finally {
            controller.pause().stop().destroy()
        }
    }

    private fun SemanticsNode.descendants(): List<SemanticsNode> = children.flatMap { listOf(it) + it.descendants() }
}
