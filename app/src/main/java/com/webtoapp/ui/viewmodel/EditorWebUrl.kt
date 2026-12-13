package com.webtoapp.ui.viewmodel

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal fun editorWebUrl(input: String): String? {
    val value = input.trim()
    if (value.isEmpty() || value.any { it.isISOControl() }) return null
    val explicit = value.startsWith("http://", true) || value.startsWith("https://", true)
    val scheme = if (value.startsWith("https://", true)) "https" else "http"
    val address = if (explicit) value.substringAfter("://") else value.removePrefix("//")
    val authority = address.takeWhile { it != '/' && it != '?' && it != '#' }
    if (authority.isBlank() || authority.endsWith(':') || '\\' in authority) return null
    if (!explicit && '@' in authority) return null
    val normalized = "$scheme://$address"
    val parsed = normalized.toHttpUrlOrNull() ?: return null
    if (!explicit && parsed.host != "localhost" && '.' !in parsed.host && ':' !in parsed.host) return null
    return normalized
}
