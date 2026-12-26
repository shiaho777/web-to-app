package com.webtoapp.ui.shared

import androidx.compose.runtime.mutableStateMapOf

object TopTabChrome {
    const val LIGHT_BG = "#FFFBFE"
    const val DARK_BG = "#1C1B1F"

    fun textIsLightOn(backgroundHex: String): Boolean = !isLight(backgroundHex)

    fun isLight(hex: String): Boolean {
        val rgb = parseRgb(hex) ?: return true
        val luminance = (0.299 * rgb[0] + 0.587 * rgb[1] + 0.114 * rgb[2]) / 255.0
        return luminance > 0.5
    }

    internal fun normalizeHex(hex: String?): String? =
        parseRgb(hex)?.joinToString(separator = "", prefix = "#") {
            it.toString(16).padStart(2, '0').uppercase()
        }

    private fun parseRgb(hex: String?): IntArray? {
        if (hex.isNullOrBlank() || !hex.trim().startsWith("#")) return null
        val body = hex.trim().removePrefix("#")
        val expanded = when (body.length) {
            3, 4 -> body.take(3).asSequence().joinToString("") { "$it$it" }
            6, 8 -> body.take(6)
            else -> return null
        }
        if (expanded.any { it !in '0'..'9' && it !in 'a'..'f' && it !in 'A'..'F' }) return null
        return intArrayOf(
            expanded.substring(0, 2).toInt(16),
            expanded.substring(2, 4).toInt(16),
            expanded.substring(4, 6).toInt(16)
        )
    }
}

data class TopTabAppearance(val background: String, val darkContent: Boolean? = null)

internal class TopTabColors {
    private val samples = mutableStateMapOf<String, TopTabAppearance>()
    private var lastDisplayedColor: String? = null

    fun recordSample(siteId: String, color: String?, foreground: String? = null) {
        val background = TopTabChrome.normalizeHex(color)
        if (background == null) {
            val previous = samples[siteId] ?: return
            if (previous.darkContent != null) samples[siteId] = previous.copy(darkContent = null)
            return
        }
        val darkContent = foreground?.let { readableHeaderIsDark(android.graphics.Color.parseColor(background), it) }
        samples[siteId] = TopTabAppearance(background, darkContent)
    }

    fun siteAppearance(siteId: String?, themeColor: String?): TopTabAppearance? =
        siteId?.let(samples::get) ?: TopTabChrome.normalizeHex(themeColor)?.let { TopTabAppearance(it) }

    fun displayed(site: TopTabAppearance?, isDark: Boolean): TopTabAppearance =
        site ?: TopTabAppearance(lastDisplayedColor ?: if (isDark) TopTabChrome.DARK_BG else TopTabChrome.LIGHT_BG)

    fun rememberDisplayedColor(site: TopTabAppearance?) {
        if (site != null) lastDisplayedColor = site.background
    }
}
