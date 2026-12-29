package com.webtoapp.data.model

enum class ProjectProxyMode {
    NONE, STATIC, PAC
}

val WebViewConfig.projectProxyMode: ProjectProxyMode
    get() = when (proxyMode.trim().uppercase()) {
        "STATIC", "MANUAL" -> ProjectProxyMode.STATIC
        "PAC" -> ProjectProxyMode.PAC
        else -> ProjectProxyMode.NONE
    }

val WebViewConfig.projectProxyType: String
    get() = when (val type = proxyType.trim().uppercase()) {
        "SOCKS" -> "SOCKS5"
        "" -> "HTTP"
        else -> type
    }

val WebViewConfig.hasProjectProxy: Boolean
    get() = projectProxyMode != ProjectProxyMode.NONE

val WebViewConfig.activeHostsMapping: Boolean
    get() = hostsMappingEnabled && !hasProjectProxy

val WebViewConfig.activeHttp3: Boolean
    get() = forceHttp3 && !hasProjectProxy

val WebViewConfig.canUseTlsFingerprint: Boolean
    get() = !hasProjectProxy || projectProxyMode == ProjectProxyMode.STATIC &&
        projectProxyType == "SOCKS5" && proxyBypassRules.all { rule ->
            rule.all { it.isWhitespace() || it == ',' || it == ';' }
        }

val WebViewConfig.activeTlsFingerprint: Boolean
    get() = tlsFingerprintEnabled && canUseTlsFingerprint

fun WebViewConfig.resolvedNetworkSettings(): WebViewConfig {
    val route = projectProxyMode
    val manual = route == ProjectProxyMode.STATIC
    val rules = if (route == ProjectProxyMode.NONE) emptyList() else proxyBypassRules
        .flatMap { it.split(',', ';', '\n') }.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    return copy(
        proxyMode = route.name,
        proxyType = if (manual) projectProxyType else "HTTP",
        proxyHost = if (manual) proxyHost.trim() else "",
        proxyPort = if (manual) proxyPort else 0,
        proxyUsername = if (manual) proxyUsername else "",
        proxyPassword = if (manual) proxyPassword else "",
        pacUrl = if (route == ProjectProxyMode.PAC) pacUrl.trim() else "",
        proxyBypassRules = rules,
        hostsMappingEnabled = activeHostsMapping,
        hostsMappings = if (activeHostsMapping) hostsMappings else emptyList(),
        forceHttp3 = activeHttp3,
        tlsFingerprintEnabled = activeTlsFingerprint,
        tlsFingerprintCustomCiphers = if (activeTlsFingerprint && tlsFingerprintTemplate == "CUSTOM") {
            tlsFingerprintCustomCiphers.filter { it.isNotBlank() }
        } else emptyList()
    )
}
