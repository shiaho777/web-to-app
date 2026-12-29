package com.webtoapp.core.webview

internal object PopupFilter {
    val patterns = listOf(
        "doubleclick", "googlesyndication", "googleadservices", "facebook.com/tr",
        "analytics", "tracker", "popunder", "clickunder", "adserver", "adservice",
        "adsense", "javascript:void", "data:text/html"
    )

    fun matches(url: String): Boolean =
        !OAuthProviderHosts.isOAuthHost(url) && patterns.any { url.contains(it, ignoreCase = true) }
}
