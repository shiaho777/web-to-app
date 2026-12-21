package com.webtoapp.core.webview

import com.google.common.truth.Truth.assertThat
import com.google.gson.Gson
import com.webtoapp.R
import com.webtoapp.data.model.ControlAccentConfig
import com.webtoapp.data.model.WebViewConfig
import org.junit.Test

class ControlAccentTest {
    @Test
    fun legacyProjectsPreserveTheSystemThemeAndPageStyle() {
        val config = Gson().fromJson("{}", WebViewConfig::class.java).controlAccent
        assertThat(config.enabled).isFalse()
        assertThat(config.selectionScript()).isNull()
        assertThat(config.copy(enabled = true).selectionScript()).isNull()
    }

    @Test
    fun darkOverrideSurvivesFollowingTheLightColorAndHandlesStayOpaque() {
        val config = ControlAccentConfig(enabled = true, lightColor = "#00123456", darkColor = "#abcDEF")
        assertThat(config.accent(true)).isEqualTo(0xff123456.toInt())
        val separate = config.copy(followLight = false)
        assertThat(separate.accent(false)).isEqualTo(0xff123456.toInt())
        assertThat(separate.accent(true)).isEqualTo(0xffabcdef.toInt())
    }

    @Test
    fun backgroundOnlyConvertsAndroidAlphaBeforeInjectingCss() {
        val config = ControlAccentConfig(selectionEnabled = true, selectionColor = "#33123456")
        assertThat(config.enabled).isFalse()
        assertThat(config.selectionScript()).contains("::selection{background-color:rgba(18,52,86,0.2)!important}")
        assertThat(config.copy(selectionColor = "#007788").selectionScript()).contains("rgba(0,119,136,1.0)")
        assertThat(config.copy(selectionColor = "#00000000").selectionScript()).contains("rgba(0,0,0,0.0)")
    }

    @Test
    fun invalidImportedColorsNeverReachThePage() {
        val config = ControlAccentConfig(true, "bad", false, "#zzzzzz", true, "#123456');alert(1)")
        assertThat(config.accent(false)).isEqualTo(0xff6750a4.toInt())
        assertThat(config.accent(true)).isEqualTo(0xffd0bcff.toInt())
        assertThat(config.selectionScript()).isEqualTo(ControlAccentConfig(selectionEnabled = true).selectionScript())
    }

    @Test
    fun legacyDevicesMatchPresetsAndApproximateCustomColors() {
        assertThat(ControlAccentTheme.nearestStyle(0xffe91e63.toInt())).isEqualTo(R.style.WtaControlAccent_RgbE91E63)
        assertThat(ControlAccentTheme.nearestStyle(0xff019687.toInt())).isEqualTo(R.style.WtaControlAccent_Rgb009688)
    }
}
