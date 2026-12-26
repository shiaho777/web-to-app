package com.webtoapp.core.apkbuilder

import com.webtoapp.data.model.CleartextPolicy
import com.webtoapp.data.model.resolveCleartext
import com.webtoapp.data.model.NetworkTrustConfig
import com.webtoapp.util.NetworkTrustStorage
import java.io.File

object NetworkSecurityConfigBuilder {
    fun build(config: NetworkTrustConfig, policy: CleartextPolicy = config.resolveCleartext(emptySet())): String {
        val anchors = buildAnchors(config, customRawEntries(config))
        return buildString {
            appendLine("""<?xml version="1.0" encoding="utf-8"?>""")
            appendLine("<network-security-config>")
            appendLine("""    <base-config cleartextTrafficPermitted="${policy.allowAll}">""")
            appendLine(anchors)
            appendLine("    </base-config>")
            if (policy.hosts.isNotEmpty()) {
                appendLine("""    <domain-config cleartextTrafficPermitted="true">""")
                for (host in policy.hosts.sorted()) {
                    require(CleartextPolicy.normalizeHost(host) == host)
                    appendLine("""        <domain includeSubdomains="false">$host</domain>""")
                }
                appendLine("    </domain-config>")
            }
            append("</network-security-config>")
        }
    }

    fun customRawEntries(config: NetworkTrustConfig): List<CustomCaRawEntry> {
        var seq = 0
        return config.customCaCertificates.mapNotNull { certificate ->
            val file = File(certificate.filePath)
            if (!file.isFile || !file.canRead()) return@mapNotNull null
            CustomCaRawEntry(
                resourceName = NetworkTrustStorage.rawResourceName(seq++),
                sourceFile = file
            )
        }
    }

    private fun buildAnchors(
        config: NetworkTrustConfig,
        entries: List<CustomCaRawEntry>
    ): String {
        val certs = mutableListOf<String>()
        if (config.trustSystemCa) certs += """            <certificates src="system" />"""
        if (config.trustUserCa) certs += """            <certificates src="user" />"""
        entries.forEach { entry ->
            certs += """            <certificates src="@raw/${entry.resourceName}" />"""
        }
        val body = if (certs.isEmpty()) {
            """            <certificates src="system" />"""
        } else {
            certs.joinToString("\n")
        }
        return """
        <trust-anchors>
$body
        </trust-anchors>
        """.trimIndent()
    }
}

data class CustomCaRawEntry(
    val resourceName: String,
    val sourceFile: File
)
