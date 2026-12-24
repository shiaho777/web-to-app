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
        return isHtml(mimeType) && isAuthorizationCallback(url)
    }

    private fun isHtml(mimeType: String?): Boolean {
        val type = mimeType?.substringBefore(';')?.trim()
        return type.equals("text/html", true) || type.equals("application/xhtml+xml", true)
    }

    internal enum class LuCiLogin { IDENTIFIED, MISSING_CONTENT_TYPE, NONE }

    internal fun luciLogin(
        statusCode: Int,
        path: String?,
        contentType: String?,
        loginRequired: String?
    ): LuCiLogin {
        if (statusCode != 401 && statusCode != 403) return LuCiLogin.NONE
        if (!contentType.isNullOrBlank() && !isHtml(contentType)) return LuCiLogin.NONE
        if (loginRequired != null) {
            return if (loginRequired.trim().equals("yes", ignoreCase = true)) LuCiLogin.IDENTIFIED else LuCiLogin.NONE
        }
        val entry = path == "/cgi-bin/luci" || path == "/cgi-bin/luci/" ||
            path == "/cgi-bin/luci/admin" || path?.startsWith("/cgi-bin/luci/admin/") == true
        return when {
            !entry -> LuCiLogin.NONE
            contentType.isNullOrBlank() -> LuCiLogin.MISSING_CONTENT_TYPE
            else -> LuCiLogin.IDENTIFIED
        }
    }

    fun shouldPreserveDocument(
        statusCode: Int,
        method: String?,
        url: String?,
        responseHeaders: Map<String, String>?,
        mimeType: String? = null
    ): Boolean {
        fun header(name: String) = responseHeaders?.entries
            ?.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value?.trim()
        val type = header("Content-Type")?.takeIf { it.isNotEmpty() } ?: mimeType
        if (statusCode == 404) return shouldPreserveCallback(statusCode, method, url, type)
        if (statusCode != 401 && statusCode != 403) return false
        val loginRequired = header("X-LuCI-Login-Required")
        if (loginRequired == null && isHtml(type) && !header("WWW-Authenticate").isNullOrBlank()) return true
        return luciLogin(statusCode, url?.toHttpUrlOrNull()?.encodedPath, type, loginRequired) == LuCiLogin.IDENTIFIED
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
