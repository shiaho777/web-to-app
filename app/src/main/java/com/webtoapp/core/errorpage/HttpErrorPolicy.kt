package com.webtoapp.core.errorpage

import com.webtoapp.core.webview.CloudflareCompat
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

object HttpErrorPolicy {

    fun isAuthorizationCallback(url: String?): Boolean {
        if (url == null || '?' !in url) return false
        val target = url.toHttpUrlOrNull() ?: return false
        return target.isHttps &&
            !target.queryParameterValues("code").singleOrNull().isNullOrBlank() &&
            !target.queryParameterValues("state").singleOrNull().isNullOrBlank()
    }

    fun shouldPreserveCallback(
        statusCode: Int,
        method: String?,
        url: String?,
        mimeType: String?
    ): Boolean {
        if (statusCode != 404 || method != "GET") return false
        val type = mimeType?.substringBefore(';')?.trim()
        return (type.equals("text/html", true) || type.equals("application/xhtml+xml", true)) &&
            isAuthorizationCallback(url)
    }

    fun errorUiEnabled(config: ErrorPageConfig, statusCode: Int): Boolean = when {
        statusCode in 500..599 -> config.showHttp5xxErrorUi
        statusCode in 400..499 -> config.showHttp4xxErrorUi
        else -> true
    }

    fun keepsServerResponse(
        statusCode: Int,
        url: String?,
        reasonPhrase: String?,
        responseHeaders: Map<String, String>?
    ): Boolean = statusCode in 400..599 &&
        CloudflareCompat.hasCloudflareSignal(url, reasonPhrase, responseHeaders)

    fun reasonPhrase(statusLine: String?): String? {
        val line = statusLine?.trim().orEmpty()
        if (line.isEmpty()) return null
        val parts = line.split(' ', limit = 3)
        if (parts.size < 3 || !parts[0].startsWith("HTTP/", ignoreCase = true)) return null
        return parts[2].trim().takeIf { it.isNotEmpty() }
    }

    fun describe(statusCode: Int, reasonPhrase: String?): String {
        val reason = reasonPhrase?.takeIf { it.isNotBlank() } ?: "HTTP Error"
        return if (statusCode > 0) "HTTP $statusCode $reason" else reason
    }
}
