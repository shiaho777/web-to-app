package com.webtoapp.data.model

import com.google.gson.annotations.SerializedName
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.IDN

enum class CleartextMode {
    @SerializedName("AUTO") AUTO,
    @SerializedName("BLOCK") BLOCK,
    @SerializedName("CUSTOM") CUSTOM,
    @SerializedName("ALLOW_ALL") ALLOW_ALL
}

data class CleartextPolicy(
    val allowAll: Boolean = false,
    val hosts: Set<String> = emptySet()
) {
    fun permits(url: String): Boolean {
        if (allowAll || !url.startsWith("http:", ignoreCase = true)) return true
        return url.toHttpUrlOrNull()?.host?.let(::normalizeHost) in hosts
    }

    companion object {
        val loopback = setOf("localhost", "127.0.0.1")
        private val separators = Regex("[,，;；\\s]+")
        private val numeric = Regex("[0-9.]+")
        private val ipv6 = Regex("[0-9a-fA-F:.]+")

        fun normalizeHost(value: String): String? {
            if (value.isBlank() || value.length > 253) return null
            if (':' in value) {
                val literal = value.removeSurrounding("[", "]")
                if (!ipv6.matches(literal)) return null
                return "http://[$literal]/".toHttpUrlOrNull()?.host
            }
            val host = try {
                IDN.toASCII(value, IDN.USE_STD3_ASCII_RULES).lowercase().removeSuffix(".")
            } catch (_: IllegalArgumentException) {
                return null
            }
            if (host.isBlank() || host.length > 253 || host.split('.').any { it.isEmpty() }) return null
            if (numeric.matches(host)) {
                val octets = host.split('.')
                if (octets.size != 4 || octets.any { it.toIntOrNull() !in 0..255 || it.length > 1 && it.startsWith('0') }) return null
            }
            return host
        }

        fun parseHosts(input: String): Set<String>? {
            val hosts = sortedSetOf<String>()
            for (token in input.split(separators)) {
                if (token.isEmpty()) continue
                hosts.add(normalizeHost(token) ?: return null)
            }
            return hosts.takeIf { it.isNotEmpty() }
        }

        fun targets(type: String, url: String, fileScheme: Boolean): Set<String> {
            val appType = AppType.fromPersistedName(type)
            if (appType?.requiresProcessExec == true) return loopback
            if (appType == AppType.HTML || appType == AppType.FRONTEND) return if (fileScheme) emptySet() else loopback
            if (appType != AppType.WEB) return emptySet()
            val parsed = url.toHttpUrlOrNull() ?: return emptySet()
            return if (parsed.isHttps) emptySet() else setOfNotNull(normalizeHost(parsed.host))
        }
    }
}

fun NetworkTrustConfig.resolveCleartext(targets: Set<String>): CleartextPolicy = when (trafficMode) {
    CleartextMode.AUTO -> CleartextPolicy(hosts = targets)
    CleartextMode.BLOCK -> CleartextPolicy()
    CleartextMode.CUSTOM -> CleartextPolicy(hosts = CleartextPolicy.parseHosts(trafficHosts).orEmpty())
    CleartextMode.ALLOW_ALL -> CleartextPolicy(allowAll = true)
}
