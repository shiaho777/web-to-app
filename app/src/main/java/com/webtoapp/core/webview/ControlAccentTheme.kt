package com.webtoapp.core.webview

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.view.ContextThemeWrapper
import com.google.android.material.color.ColorResourcesOverride
import com.webtoapp.R
import com.webtoapp.data.model.ControlAccentConfig

internal object ControlAccentTheme {
    private val presets = mapOf(
        0x6750A4 to R.style.WtaControlAccent_Rgb6750A4,
        0xD0BCFF to R.style.WtaControlAccent_RgbD0BCFF,
        0xF44336 to R.style.WtaControlAccent_RgbF44336,
        0xE91E63 to R.style.WtaControlAccent_RgbE91E63,
        0x9C27B0 to R.style.WtaControlAccent_Rgb9C27B0,
        0x673AB7 to R.style.WtaControlAccent_Rgb673AB7,
        0x3F51B5 to R.style.WtaControlAccent_Rgb3F51B5,
        0x2196F3 to R.style.WtaControlAccent_Rgb2196F3,
        0x03A9F4 to R.style.WtaControlAccent_Rgb03A9F4,
        0x00BCD4 to R.style.WtaControlAccent_Rgb00BCD4,
        0x009688 to R.style.WtaControlAccent_Rgb009688,
        0x4CAF50 to R.style.WtaControlAccent_Rgb4CAF50,
        0x8BC34A to R.style.WtaControlAccent_Rgb8BC34A,
        0xCDDC39 to R.style.WtaControlAccent_RgbCDDC39,
        0xFFEB3B to R.style.WtaControlAccent_RgbFFEB3B,
        0xFFC107 to R.style.WtaControlAccent_RgbFFC107,
        0xFF9800 to R.style.WtaControlAccent_RgbFF9800,
        0xFF5722 to R.style.WtaControlAccent_RgbFF5722,
        0x795548 to R.style.WtaControlAccent_Rgb795548,
        0x9E9E9E to R.style.WtaControlAccent_Rgb9E9E9E,
        0x607D8B to R.style.WtaControlAccent_Rgb607D8B,
        0x000000 to R.style.WtaControlAccent_Rgb000000,
        0xFFFFFF to R.style.WtaControlAccent_RgbFFFFFF,
        0x1C1B1F to R.style.WtaControlAccent_Rgb1C1B1F,
        0xFFFBFE to R.style.WtaControlAccent_RgbFFFBFE
    )

    internal fun nearestStyle(color: Int): Int = presets.minBy { (rgb, _) ->
        fun delta(shift: Int): Int {
            val diff = (color shr shift and 255) - (rgb shr shift and 255)
            return diff * diff
        }
        3 * delta(16) + 6 * delta(8) + delta(0)
    }.value

    @SuppressLint("RestrictedApi")
    fun wrap(context: Context, config: ControlAccentConfig): Context {
        if (!config.enabled) return context
        val day = config.accent(false)
        val night = config.accent(true)
        val base = if (Build.VERSION.SDK_INT >= 30) {
            ColorResourcesOverride.getInstance()?.wrapContextIfPossible(
                context, mapOf(R.color.wta_control_day to day, R.color.wta_control_night to night)
            ) ?: context
        } else context
        val dayStyle = if (base === context) nearestStyle(day) else R.style.WtaControlAccent_Day
        val nightStyle = if (base === context) nearestStyle(night) else R.style.WtaControlAccent_Night
        return object : ContextThemeWrapper(base, dayStyle) {
            private val light by lazy { themed(dayStyle) }
            private val dark by lazy { themed(nightStyle) }

            private fun themed(style: Int) = resources.newTheme().apply {
                setTo(context.theme)
                applyStyle(style, true)
            }

            override fun getTheme(): Resources.Theme {
                val mode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                return if (mode == Configuration.UI_MODE_NIGHT_YES) dark else light
            }
        }
    }
}
