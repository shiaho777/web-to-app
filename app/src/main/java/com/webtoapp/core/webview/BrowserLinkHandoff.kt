package com.webtoapp.core.webview

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import androidx.webkit.WebResourceRequestCompat
import androidx.webkit.WebViewFeature

internal object BrowserLinkHandoff {

    fun canOpen(targetUrl: String, currentUrl: String?): Boolean {
        val target = httpUri(targetUrl) ?: return false
        val current = currentUrl?.let(Uri::parse) ?: return false
        if (current.scheme?.lowercase() !in setOf("http", "https", "file")) return false
        if (target.buildUpon().fragment(null).build() == current.buildUpon().fragment(null).build()) return false
        if (WebViewManager.isLocalAppUrl(targetUrl) && WebViewManager.isLocalAppUrl(currentUrl)) return false
        return !OAuthProviderHosts.isOAuthHost(targetUrl)
    }

    fun isTappedNavigation(request: WebResourceRequest, hasGesture: Boolean): Boolean =
        request.isForMainFrame && request.method == "GET" && hasGesture &&
            (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_RESOURCE_REQUEST_IS_REDIRECT) ||
                !WebResourceRequestCompat.isRedirect(request))

    fun open(context: Context, url: String): Boolean {
        val target = httpUri(url) ?: return false
        val intent = Intent(Intent.ACTION_VIEW, target).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            selector = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    private fun httpUri(url: String): Uri? = Uri.parse(url).takeIf {
        it.scheme?.lowercase() in setOf("http", "https") && !it.host.isNullOrBlank()
    }
}
