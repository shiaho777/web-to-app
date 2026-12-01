package com.webtoapp.core.engine

import com.webtoapp.core.i18n.Strings

enum class EngineType(
    val displayName: String,

    val estimatedSizeMb: Int,

    val requiresDownload: Boolean
) {

    SYSTEM_WEBVIEW(
        displayName = "System WebView",
        estimatedSizeMb = 0,
        requiresDownload = false
    ),

    GECKOVIEW(
        displayName = "GeckoView (Firefox)",
        estimatedSizeMb = 80,
        requiresDownload = true
    );

    val supported: Boolean
        get() = this == SYSTEM_WEBVIEW || !com.webtoapp.BuildConfig.FDROID

    fun availableForDistribution(): EngineType = if (supported) this else SYSTEM_WEBVIEW

    val description: String
        get() = when (this) {
            SYSTEM_WEBVIEW -> Strings.engineSystemWebviewDesc
            GECKOVIEW -> Strings.engineGeckoviewDesc
        }

    companion object {
        fun fromString(value: String): EngineType {
            return entries.find { it.name.equals(value, ignoreCase = true) } ?: SYSTEM_WEBVIEW
        }
    }
}
