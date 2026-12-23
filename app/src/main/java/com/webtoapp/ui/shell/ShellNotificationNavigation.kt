package com.webtoapp.ui.shell

import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.webtoapp.core.notification.NotificationClick
import com.webtoapp.core.shell.ShellConfig
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal class ShellNotificationNavigation {
    private var pending by mutableStateOf<String?>(null)

    val hasPending: Boolean get() = pending != null

    fun restore(state: Bundle?, intent: Intent?, config: ShellConfig) {
        pending = if (state?.containsKey(STATE_KEY) == true) {
            state.getString(STATE_KEY)?.let { prepare(it, config) }
        } else {
            target(intent, config)
        }
    }

    fun save(state: Bundle) {
        state.putString(STATE_KEY, pending)
    }

    fun receive(intent: Intent, config: ShellConfig?): Boolean {
        val value = target(intent, config) ?: return false
        pending = value
        return true
    }

    private fun target(intent: Intent?, config: ShellConfig?): String? {
        val fallback = config?.notificationConfig?.takeIf { config.notificationEnabled && it.type == "fcm" }?.clickUrl
        val raw = NotificationClick.fromIntent(intent, fallback) ?: return null
        return if (config == null) raw else prepare(raw, config)
    }

    private fun prepare(raw: String, config: ShellConfig): String? =
        if (config.appType == "WEB") resolveNotificationUrl(raw, config, config.targetUrl) else raw

    fun destination(config: ShellConfig, startUrl: String): String? {
        val value = pending ?: return null
        return if (config.appType == "WEB") value else resolveNotificationUrl(value, config, startUrl)
    }

    fun take(config: ShellConfig, startUrl: String): String? =
        destination(config, startUrl).also { clear() }

    fun clear() {
        pending = null
    }

    companion object {
        private const val STATE_KEY = "com.webtoapp.PENDING_NOTIFICATION_URL"
    }
}

private val schemePrefix = Regex("^[A-Za-z][A-Za-z0-9+.-]*:")

internal fun resolveNotificationUrl(raw: String, config: ShellConfig, startUrl: String): String? {
    val value = raw.trim()
    if (value.isEmpty() || value.startsWith("//") || value.any { it == '\\' || it.isISOControl() }) return null
    val scheme = schemePrefix.find(value)?.value?.dropLast(1)?.lowercase()
    val target = when {
        scheme == "http" || scheme == "https" -> {
            if (!value.startsWith("$scheme://", ignoreCase = true) || value.startsWith("$scheme:///", ignoreCase = true)) return null
            value.toHttpUrlOrNull()
        }
        scheme != null -> {
            if (scheme in setOf("javascript", "file", "data", "content", "intent") ||
                !value.startsWith("$scheme://", ignoreCase = true) ||
                config.deepLinkSchemes.none { it.equals(scheme, ignoreCase = true) }
            ) return null
            resolveShellDeepLinkUrl(value, config).toHttpUrlOrNull()
        }
        else -> {
            val base = normalizeShellTargetUrlForSecurity(startUrl).toHttpUrlOrNull() ?: return null
            val directory = if (value.first() in "/?#" || base.encodedPath.endsWith('/')) base
                else base.newBuilder().addPathSegment("").build()
            directory.resolve(value)
        }
    } ?: return null
    if (target.username.isNotEmpty() || target.password.isNotEmpty()) return null
    if (config.deepLinkEnabled || config.deepLinkHosts.isNotEmpty()) {
        val home = normalizeShellTargetUrlForSecurity(config.targetUrl).toHttpUrlOrNull()?.host
        val allowed = config.deepLinkHosts + listOfNotNull(home)
        if (allowed.none { it.isNotBlank() && (target.host.equals(it, true) || target.host.endsWith(".$it", true)) }) return null
    }
    return target.toString()
}
