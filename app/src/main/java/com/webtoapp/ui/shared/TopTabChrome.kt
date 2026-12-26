package com.webtoapp.ui.shared

import androidx.compose.runtime.mutableStateMapOf

object TopTabChrome {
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

data class TabBarAppearance(val background: String, val darkContent: Boolean? = null)

data class VisibleTabs(val top: TabBarAppearance? = null, val bottom: TabBarAppearance? = null)

internal fun visibleTabs(bar: TabBarAppearance?, top: Boolean, hidden: Boolean): VisibleTabs = when {
    hidden || bar == null -> VisibleTabs()
    top -> VisibleTabs(top = bar)
    else -> VisibleTabs(bottom = bar)
}

internal class TopTabColors {
    private val samples = mutableStateMapOf<String, TabBarAppearance>()
    private var lastDisplayedColor: String? = null

    fun recordSample(siteId: String, color: String?, foreground: String? = null) {
        val background = TopTabChrome.normalizeHex(color)
        if (background == null) {
            val previous = samples[siteId] ?: return
            if (previous.darkContent != null) samples[siteId] = previous.copy(darkContent = null)
            return
        }
        val darkContent = foreground?.let { readableHeaderIsDark(android.graphics.Color.parseColor(background), it) }
        samples[siteId] = TabBarAppearance(background, darkContent)
    }

    fun siteAppearance(siteId: String?, themeColor: String?): TabBarAppearance? =
        siteId?.let(samples::get) ?: TopTabChrome.normalizeHex(themeColor)?.let { TabBarAppearance(it) }

    fun displayed(site: TabBarAppearance?, isDark: Boolean): TabBarAppearance =
        site ?: TabBarAppearance(lastDisplayedColor ?: PageEdgeChrome.themeHex(isDark))

    fun rememberDisplayedColor(site: TabBarAppearance?) {
        if (site != null) lastDisplayedColor = site.background
    }
}
