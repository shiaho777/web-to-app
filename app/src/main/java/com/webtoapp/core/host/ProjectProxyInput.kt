package com.webtoapp.core.host

import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.CleartextPolicy
import com.webtoapp.data.model.ProjectProxyMode
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.data.model.projectProxyMode
import com.webtoapp.data.model.resolvedNetworkSettings
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal class ProjectProxyInput(source: WebViewConfig, private val desktop: Boolean) {
    private val web = source.resolvedNetworkSettings()
    private val manual = web.projectProxyMode == ProjectProxyMode.STATIC
    private val script = web.projectProxyMode == ProjectProxyMode.PAC
    val protocols = listOf("HTTP", "HTTPS", "SOCKS5")
    private val host = if (manual) CleartextPolicy.normalizeHost(web.proxyHost) else null
    val invalidHost = manual && host == null
    val invalidPort = manual && web.proxyPort !in 1..65535
    val invalidType = manual && web.proxyType !in protocols
    val authenticated = manual && web.proxyUsername.isNotBlank()
    val invalidCredentials = manual && (web.proxyUsername.isNotEmpty() || web.proxyPassword.isNotEmpty()) && (
        !authenticated || web.proxyPassword.isEmpty() ||
            (web.proxyType != "SOCKS5" && ':' in web.proxyUsername) ||
            (web.proxyUsername + web.proxyPassword).any { it.isISOControl() } ||
            (desktop || web.proxyType == "SOCKS5") &&
            (web.proxyUsername.toByteArray().size > 255 || web.proxyPassword.toByteArray().size > 255)
        )
    val proxy = host?.takeUnless { invalidPort || invalidType || invalidCredentials }?.let {
        val address = if (':' in it) "[$it]" else it
        "${web.proxyType.lowercase()}://$address:${web.proxyPort}"
    }
    val pac = if (script) web.pacUrl.toHttpUrlOrNull()?.takeIf {
        !desktop || it.username.isEmpty() && it.password.isEmpty() && it.fragment == null &&
            (it.isHttps || it.host in setOf("localhost", "127.0.0.1", "::1"))
    } else null
    val invalidPac = script && pac == null
    val bypass = web.proxyBypassRules.map { it.lowercase() }.distinct()
    val invalidBypass = desktop && bypass.any { rule ->
        rule !in setOf("<local>", "*") && CleartextPolicy.normalizeHost(rule.removePrefix("*.").removePrefix(".")) == null
    }

    val invalid = invalidPac || invalidType || invalidHost || invalidPort || invalidCredentials || invalidBypass

    fun problem(): String? = when {
        invalidPac -> if (desktop) Strings.desktopProxyError else Strings.hostsInvalidUrl
        invalidType -> Strings.proxyProtocolError
        invalidHost || invalidPort -> Strings.proxyEndpointError
        invalidCredentials -> Strings.proxyAccountError
        invalidBypass -> Strings.desktopProxyError
        else -> null
    }
}
