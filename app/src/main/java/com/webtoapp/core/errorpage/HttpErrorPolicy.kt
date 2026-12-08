package com.webtoapp.core.errorpage

import com.webtoapp.core.webview.CloudflareCompat

object HttpErrorPolicy {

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
