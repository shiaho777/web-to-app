package com.webtoapp.core.webview

import android.app.Application
import android.content.Context
import android.util.TypedValue
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.data.model.ControlAccentConfig
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = Application::class)
class ControlAccentThemeTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val config = ControlAccentConfig(true, "#E91E63", false, "#009688")

    private fun accent(context: Context): Int {
        val attribute = TypedValue()
        assertThat(context.theme.resolveAttribute(android.R.attr.colorAccent, attribute, true)).isTrue()
        return attribute.data
    }

    @Test
    fun webViewsUseIndependentThemesAndLeaveTheHostAlone() {
        val before = accent(app)
        val selectionOnly = ControlAccentConfig(selectionEnabled = true)
        assertThat(ControlAccentTheme.wrap(app, selectionOnly)).isSameInstanceAs(app)
        val pink = ControlAccentTheme.wrap(app, config)
        val blue = ControlAccentTheme.wrap(app, config.copy(lightColor = "#2196F3"))
        assertThat(accent(blue)).isEqualTo(0xff2196f3.toInt())
        assertThat(accent(pink)).isEqualTo(0xffe91e63.toInt())
        assertThat(accent(app)).isEqualTo(before)
    }

    @Test
    fun materialDialogsResolveAccentAndTextWithoutCircularReferences() {
        val host = android.view.ContextThemeWrapper(app, com.webtoapp.R.style.Theme_WebToApp_Shell)
        val context = ControlAccentTheme.wrap(host, config)
        val dialog = android.app.DatePickerDialog(context, null, 2026, 11, 10)
        assertThat(accent(dialog.context)).isEqualTo(0xffe91e63.toInt())
        val text = TypedValue()
        assertThat(dialog.context.theme.resolveAttribute(android.R.attr.textColorLink, text, true)).isTrue()
        assertThat(text.type).isNotEqualTo(TypedValue.TYPE_ATTRIBUTE)
    }

    @Test
    @Config(qualifiers = "night")
    fun nightModeUsesTheOverrideOnlyWhenRequested() {
        assertThat(accent(ControlAccentTheme.wrap(app, config))).isEqualTo(0xff009688.toInt())
        assertThat(accent(ControlAccentTheme.wrap(app, config.copy(followLight = true)))).isEqualTo(0xffe91e63.toInt())
    }
}
