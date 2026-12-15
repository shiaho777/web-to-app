package com.webtoapp.ui.shell

import android.net.Uri
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.util.ensureWebUrlScheme
import com.webtoapp.util.normalizeExternalIntentUrl

internal fun formatTimeMs(ms: Long): String {
    val seconds = (ms / 1000) % 60
    val minutes = (ms / 1000 / 60) % 60
    val hours = ms / 1000 / 60 / 60
    return if (hours > 0) {
        String.format(java.util.Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(java.util.Locale.getDefault(), "%02d:%02d", minutes, seconds)
    }
}

internal fun normalizeShellTargetUrlForSecurity(rawUrl: String): String {
    val trimmed = rawUrl.trim()

    val withScheme = if (!trimmed.startsWith("http://", ignoreCase = true) &&
                          !trimmed.startsWith("https://", ignoreCase = true)) {

        "http://$trimmed"
    } else {
        trimmed
    }
    return withScheme
}

internal fun resolveShellDeepLinkUrl(
    rawUrl: String,
    config: com.webtoapp.core.shell.ShellConfig
): String {
    val trimmed = rawUrl.trim()
    val parsed = runCatching { Uri.parse(trimmed) }.getOrNull()
    val scheme = parsed?.scheme?.lowercase()
    val allowedSchemes = config.deepLinkSchemes.map { it.lowercase() }.toSet()
    if (!scheme.isNullOrBlank() && scheme in allowedSchemes) {
        val embeddedUrl = parsed.getQueryParameter("url")
            ?: parsed.getQueryParameter("target")
            ?: parsed.getQueryParameter("redirect")
            ?: parsed.getQueryParameter("redirect_url")
            ?: parsed.getQueryParameter("returnUrl")
            ?: parsed.getQueryParameter("return_url")
        val candidate = embeddedUrl?.takeIf { it.isNotBlank() } ?: buildUrlFromCustomScheme(parsed, config.targetUrl)
        val safeCandidate = normalizeShellTargetUrlForSecurity(candidate)
        return validateDeepLinkUrl(safeCandidate, config.deepLinkHosts, config.targetUrl)
    }

    val safeUrl = normalizeShellTargetUrlForSecurity(trimmed)
    return if (config.deepLinkEnabled || config.deepLinkHosts.isNotEmpty()) {
        validateDeepLinkUrl(safeUrl, config.deepLinkHosts, config.targetUrl)
    } else {
        safeUrl
    }
}

private fun buildUrlFromCustomScheme(uri: Uri, targetUrl: String): String {
    val targetUri = runCatching { Uri.parse(normalizeShellTargetUrlForSecurity(targetUrl)) }.getOrNull()
    val base = targetUri?.buildUpon()?.encodedPath(null)?.encodedQuery(null)?.fragment(null)?.build()?.toString()?.trimEnd('/')
        ?: normalizeShellTargetUrlForSecurity(targetUrl).trimEnd('/')
    val hostPart = uri.host?.takeIf { it.isNotBlank() }
    val pathPart = uri.encodedPath?.takeIf { it.isNotBlank() } ?: ""
    val queryPart = uri.encodedQuery?.takeIf { it.isNotBlank() }?.let { "?$it" } ?: ""
    val fragmentPart = uri.encodedFragment?.takeIf { it.isNotBlank() }?.let { "#$it" } ?: ""
    val encodedPath = buildString {
        if (!hostPart.isNullOrBlank() && hostPart != "oauth-return") {
            append("/")
            append(Uri.encode(hostPart))
        }
        append(pathPart)
    }.ifBlank { "/" }
    return base + encodedPath + queryPart + fragmentPart
}

internal fun buildPackagedHtmlShellBaseUrl(packageName: String): String {
    val stablePort = com.webtoapp.core.webview.LocalHttpServer.stablePortForPackageName(packageName)
    return "http://127.0.0.1:$stablePort"
}

internal fun buildPackagedHtmlShellEntryUrl(packageName: String, entryFile: String): String {
    val normalizedEntry = entryFile.removePrefix("/").ifBlank { "index.html" }
    return "${buildPackagedHtmlShellBaseUrl(packageName)}/${android.net.Uri.encode(normalizedEntry, "/")}"
}

internal fun buildPackagedHtmlFileSchemeEntryUrl(entryFile: String): String {
    val normalizedEntry = entryFile.removePrefix("/").ifBlank { "index.html" }
    return "file:///android_asset/html/${android.net.Uri.encode(normalizedEntry, "/")}"
}

internal fun validateDeepLinkUrl(url: String, allowedHosts: List<String>, targetUrl: String): String {
    val effectiveHosts = if (allowedHosts.isEmpty()) {
        runCatching { java.net.URL(targetUrl).host?.lowercase() }.getOrNull()
            ?.let { listOf(it) }
            ?: emptyList()
    } else {
        allowedHosts
    }
    if (effectiveHosts.isEmpty()) return url

    val urlHost = try {
        java.net.URL(url).host?.lowercase()
    } catch (e: Exception) {
        AppLogger.w("ShellActivity", "Invalid deep link URL: $url")
        return targetUrl
    }

    if (urlHost.isNullOrBlank()) {
        AppLogger.w("ShellActivity", "Deep link URL has no host: $url")
        return targetUrl
    }

    val configHost = try {
        java.net.URL(normalizeShellTargetUrlForSecurity(targetUrl)).host?.lowercase()
    } catch (e: Exception) { null }

    val allAllowed = buildSet {
        addAll(effectiveHosts.map { it.lowercase() })
        configHost?.let { add(it) }
    }

    val isAllowed = allAllowed.any { allowedHost ->
        urlHost == allowedHost || urlHost.endsWith(".$allowedHost")
    }

    if (!isAllowed) {
        AppLogger.w("ShellActivity", "Deep link URL host '$urlHost' not in allowed list: $allAllowed, redirecting to target URL")
        return targetUrl
    }

    return url
}

internal fun normalizeExternalUrlForIntent(rawUrl: String): String {
    val safeUrl = normalizeExternalIntentUrl(rawUrl)
    if (safeUrl.isEmpty()) {
        AppLogger.w("ShellActivity", "Blocked invalid or dangerous external URL: $rawUrl")
        return ""
    }
    return normalizeShellTargetUrlForSecurity(safeUrl)
}
