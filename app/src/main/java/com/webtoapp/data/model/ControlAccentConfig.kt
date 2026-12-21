package com.webtoapp.data.model

data class ControlAccentConfig(
    val enabled: Boolean = false,
    val lightColor: String = DEFAULT_LIGHT,
    val followLight: Boolean = true,
    val darkColor: String = DEFAULT_DARK,
    val selectionEnabled: Boolean = false,
    val selectionColor: String = DEFAULT_SELECTION
) {
    fun accent(dark: Boolean): Int {
        val separate = dark && !followLight
        val color = if (separate) darkColor else lightColor
        return parse(color, if (separate) DEFAULT_DARK else DEFAULT_LIGHT) or 0xff000000.toInt()
    }

    fun selection(): Int = parse(selectionColor, DEFAULT_SELECTION)

    fun selectionScript(): String? {
        if (!selectionEnabled) return null
        val color = selection()
        val rgba = "rgba(${color ushr 16 and 255},${color ushr 8 and 255},${color and 255},${(color ushr 24) / 255.0})"
        return """
            (function(){
                function apply(){
                    if (!document.documentElement || document.getElementById('wta-selection-color')) return;
                    var style = document.createElement('style');
                    style.id = 'wta-selection-color';
                    style.textContent = '::selection{background-color:$rgba!important}';
                    (document.head || document.documentElement).appendChild(style);
                }
                if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', apply, {once:true});
                else apply();
            })();
        """.trimIndent()
    }

    companion object {
        const val DEFAULT_LIGHT = "#6750A4"
        const val DEFAULT_DARK = "#D0BCFF"
        const val DEFAULT_SELECTION = "#406750A4"
        private val hex = Regex("#(?:[0-9a-fA-F]{2})?[0-9a-fA-F]{6}")

        private fun parse(input: String?, fallback: String): Int {
            val value = input?.takeIf(hex::matches) ?: fallback
            val rgb = value.substring(1).toLong(16).toInt()
            return if (value.length == 7) rgb or 0xff000000.toInt() else rgb
        }
    }
}
