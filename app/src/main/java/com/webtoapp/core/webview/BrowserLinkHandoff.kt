package com.webtoapp.core.webview

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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

    private fun browserQuery(scheme: String) =
        Intent(Intent.ACTION_VIEW, Uri.Builder().scheme(scheme).build()).addCategory(Intent.CATEGORY_BROWSABLE)

    private fun browserPackages(context: Context, query: Intent): List<String> =
        context.packageManager.queryIntentActivities(query, PackageManager.MATCH_DEFAULT_ONLY)
            .mapNotNull { result -> result.activityInfo?.takeIf { it.exported }?.packageName }
            .filterNot { it == context.packageName }
            .distinct()

    fun availableSchemes(context: Context): List<String> =
        listOf("http", "https").filter { browserPackages(context, browserQuery(it)).isNotEmpty() }

    fun open(context: Context, url: String): Boolean {
        val target = httpUri(url) ?: return false
        val viewIntent = Intent(Intent.ACTION_VIEW, target).addCategory(Intent.CATEGORY_BROWSABLE)
        val browserQuery = browserQuery(requireNotNull(target.scheme))
        val browserIntents = browserPackages(context, browserQuery)
            .map { Intent(viewIntent).setPackage(it) }
        if (browserIntents.isEmpty()) return false

        val defaultBrowser = context.packageManager.resolveActivity(browserQuery, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName
        val intent = browserIntents.firstOrNull { it.`package` == defaultBrowser }
            ?: browserIntents.singleOrNull()
            ?: Intent.createChooser(browserIntents.first(), null)
                .putExtra(Intent.EXTRA_ALTERNATE_INTENTS, browserIntents.drop(1).toTypedArray())
        return try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    private fun httpUri(url: String): Uri? = Uri.parse(url).normalizeScheme().takeIf {
        it.scheme in setOf("http", "https") && !it.host.isNullOrBlank()
    }
}
