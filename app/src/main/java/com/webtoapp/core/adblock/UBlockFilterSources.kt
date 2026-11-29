package com.webtoapp.core.adblock

internal object UBlockFilterSources {
    const val ADS = "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/filters.txt"
    const val PRIVACY = "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/privacy.txt"

    private const val CDN = "https://ublockorigin.github.io/uAssetsCDN/filters/"
    const val BADWARE = CDN + "badware.min.txt"
    const val UNBREAK = CDN + "unbreak.min.txt"
    const val QUICK_FIXES = CDN + "quick-fixes.min.txt"

    private val expandedFeeds = mapOf(
        ADS to CDN + "filters.min.txt",
        PRIVACY to CDN + "privacy.min.txt"
    )

    private val sourceKeys = setOf(ADS, PRIVACY, BADWARE, UNBREAK, QUICK_FIXES)
    private val enabledConditions = setOf("env_chromium", "env_mobile")
    private val disabledConditions = setOf(
        "false", "env_edge", "env_firefox", "env_mv3", "env_safari",
        "ext_abp", "ext_devbuild", "ext_ublock", "ext_ubol",
        "cap_html_filtering", "cap_ipaddress", "cap_user_stylesheet"
    )

    fun downloadUrl(sourceKey: String): String = expandedFeeds[sourceKey] ?: sourceKey

    fun lines(content: String, sourceKey: String?): Sequence<String> {
        if (sourceKey !in sourceKeys) return content.lineSequence()

        return sequence {
            val conditions = ArrayDeque<Condition>()
            var active = true
            for (line in content.lineSequence()) {
                val directive = line.trim()
                when {
                    directive.startsWith("!#if ") -> {
                        val expression = directive.removePrefix("!#if ").trim()
                        val token = expression.removePrefix("!")
                        val value = when (token) {
                            in enabledConditions -> true
                            in disabledConditions -> false
                            else -> null
                        }
                        val matches = value?.let { if (expression.startsWith("!")) !it else it }
                        conditions.addLast(Condition(active, matches))
                        active = active && matches == true
                    }
                    directive == "!#else" -> {
                        val condition = conditions.lastOrNull() ?: continue
                        active = condition.parentActive && condition.matches == false
                    }
                    directive == "!#endif" -> {
                        active = conditions.removeLastOrNull()?.parentActive ?: active
                    }
                    active -> yield(line)
                }
            }
        }
    }

    private data class Condition(val parentActive: Boolean, val matches: Boolean?)
}
