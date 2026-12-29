package com.webtoapp.ui.screens

import com.webtoapp.core.host.ProjectProxyInput
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.ui.theme.LocalShowDescriptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.outlined.Route
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.*
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.ifDescriptionsShown

@Composable
internal fun ProjectProxyRows(
    web: WebViewConfig,
    enabled: Boolean,
    desktop: Boolean,
    change: (WebViewConfig) -> Unit
) {
    val input = remember(web, desktop) { ProjectProxyInput(web, desktop) }
    val mode = web.projectProxyMode
    val manual = mode == ProjectProxyMode.STATIC
    val pac = mode == ProjectProxyMode.PAC
    BrowserPolicyRow(
        Strings.proxyModeLabel, mode, listOf(
            ProjectProxyMode.NONE to Strings.proxyModeNone,
            ProjectProxyMode.STATIC to Strings.proxyModeStatic,
            ProjectProxyMode.PAC to Strings.proxyModePac
        ), enabled
    ) { change(web.copy(proxyMode = it.name)) }

    val fields = Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap)
    val full = Modifier.fillMaxWidth()
    if (manual || wtaSettingRequested(Strings.proxyTypeLabel)) {
        val editable = enabled && manual
        val protocols = input.protocols
        BrowserPolicyRow(Strings.proxyTypeLabel, web.projectProxyType, (protocols + web.projectProxyType).distinct().map { it to it }, editable) {
            change(web.copy(proxyType = it))
        }
        Column(fields, verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
            if (input.invalidType) {
                Text(Strings.proxyProtocolError, color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall)
            }
            WtaTextField(
                web.proxyHost, { change(web.copy(proxyHost = it)) },
                modifier = full.wtaSettingAnchor(Strings.proxyHostLabel), label = Strings.proxyHostLabel,
                isError = input.invalidHost && web.proxyHost.isNotEmpty(),
                placeholder = Strings.proxyHostHint, singleLine = true, enabled = editable,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
            )
            WtaTextField(
                web.proxyPort.takeIf { it > 0 }?.toString().orEmpty(), { text ->
                    if (text.length <= 5 && text.all { it in '0'..'9' }) change(web.copy(proxyPort = text.toIntOrNull() ?: 0))
                },
                modifier = full.wtaSettingAnchor(Strings.proxyPortLabel), label = Strings.proxyPortLabel,
                placeholder = Strings.proxyPortHint, singleLine = true, enabled = editable,
                isError = input.invalidPort && web.proxyPort != 0,
                supportingText = Strings.proxyEndpointError.takeIf {
                    input.invalidHost && web.proxyHost.isNotEmpty() || input.invalidPort && web.proxyPort != 0
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
            Text(Strings.proxyAuthLabel, modifier = Modifier.wtaSettingAnchor(Strings.proxyAuthLabel),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            WtaTextField(
                web.proxyUsername, { change(web.copy(proxyUsername = it)) },
                modifier = full.wtaSettingAnchor(Strings.proxyUsernameLabel), label = Strings.proxyUsernameLabel,
                isError = input.invalidCredentials && web.proxyUsername.isBlank(),
                singleLine = true, enabled = editable
            )
            WtaTextField(
                web.proxyPassword, { change(web.copy(proxyPassword = it)) },
                modifier = full.wtaSettingAnchor(Strings.proxyPasswordLabel), label = Strings.proxyPasswordLabel,
                isError = input.invalidCredentials,
                supportingText = Strings.proxyAccountError.takeIf { input.invalidCredentials },
                visualTransformation = PasswordVisualTransformation(), singleLine = true, enabled = editable,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
            )
        }
    }
    if (pac || wtaSettingRequested(Strings.pacUrlLabel)) {
        WtaTextField(
            web.pacUrl, { change(web.copy(pacUrl = it)) },
            modifier = fields.wtaSettingAnchor(Strings.pacUrlLabel), label = Strings.pacUrlLabel,
            isError = input.invalidPac && web.pacUrl.isNotBlank(),
            supportingText = input.problem().takeIf { input.invalidPac && web.pacUrl.isNotBlank() },
            placeholder = if (desktop) Strings.pacUrlHint.replace("http://", "https://") else Strings.pacUrlHint, singleLine = true, enabled = enabled && pac,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
        )
    }
    if (web.hasProjectProxy || wtaSettingRequested(Strings.proxyBypassLabel)) {
        WtaTextField(
            web.proxyBypassRules.joinToString("\n"), { change(web.copy(proxyBypassRules = it.lines())) },
            modifier = fields.wtaSettingAnchor(Strings.proxyBypassLabel), label = Strings.proxyBypassLabel,
            placeholder = if (desktop) "*.example.com\nlocalhost" else Strings.proxyBypassHint,
            isError = input.invalidBypass, supportingText = Strings.desktopProxyError.takeIf { input.invalidBypass },
            minLines = 2, maxLines = 5, enabled = enabled && web.hasProjectProxy
        )
    }
}

@Composable
internal fun ProjectHttp3Row(web: WebViewConfig, enabled: Boolean, description: String, change: (WebViewConfig) -> Unit) {
    WtaToggleRow(
        title = Strings.forceHttp3Title,
        icon = Icons.Outlined.Bolt,
        checked = web.activeHttp3,
        enabled = enabled && !web.hasProjectProxy,
        subtitle = if (web.hasProjectProxy) Strings.proxyPriorityHint else description.ifDescriptionsShown(),
        onCheckedChange = { change(web.copy(forceHttp3 = it)) }
    )
}

@Composable
internal fun ProjectHostsRows(web: WebViewConfig, enabled: Boolean, change: (WebViewConfig) -> Unit) {
    val entries = web.hostsMappings
    var text by remember { mutableStateOf(entries.joinToString("\n") { "${it.ip} ${it.host}" }) }
    LaunchedEffect(entries) {
        if (parseHostsMappingsInput(text) != entries) {
            text = entries.joinToString("\n") { "${it.ip} ${it.host}" }
        }
    }
    WtaToggleRow(
        title = Strings.hostsMappingTitle,
        subtitle = when {
            web.hasProjectProxy -> Strings.hostsMappingProxyConflict
            web.activeHostsMapping && entries.isNotEmpty() -> Strings.hostsMappingParsedCount(entries.size)
            else -> Strings.hostsMappingSubtitle.ifDescriptionsShown()
        },
        icon = Icons.Outlined.Route,
        checked = web.activeHostsMapping,
        enabled = enabled && !web.hasProjectProxy,
        onCheckedChange = { change(web.copy(hostsMappingEnabled = it)) }
    )
    AnimatedVisibility(
        visible = wtaSettingChildrenVisible(Strings.hostsMappingTitle, web.activeHostsMapping),
        enter = CardExpandTransition,
        exit = CardCollapseTransition
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
        ) {
            if (LocalShowDescriptions.current) {
                Text(Strings.hostsMappingDescription, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            WtaTextField(
                value = text,
                onValueChange = {
                    text = it
                    val mappings = parseHostsMappingsInput(it)
                    if (mappings != entries) change(web.copy(hostsMappings = mappings))
                },
                enabled = enabled && web.activeHostsMapping,
                modifier = Modifier.fillMaxWidth().wtaSettingAnchor(Strings.hostsMappingDescription),
                placeholder = "1.2.3.4 example.com\n203.0.113.10 api.example.com",
                supportingText = Strings.hostsMappingHint.ifDescriptionsShown(),
                minLines = 4, maxLines = 8,
                textStyle = MaterialTheme.typography.bodySmall
            )
        }
    }
}

private fun parseHostsMappingsInput(text: String): List<HostMappingEntry> {
    val mappings = linkedMapOf<String, String>()
    text.lineSequence().forEach { rawLine ->
        val line = rawLine.substringBefore('#').trim()
        if (line.isBlank()) return@forEach
        val parts = line.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (parts.size < 2) return@forEach

        val first = normalizeIpv4(parts.first())
        val last = normalizeIpv4(parts.last())
        val pair = when {
            first != null -> parts.drop(1).firstOrNull()?.let { host -> host to first }
            last != null -> parts.firstOrNull()?.let { host -> host to last }
            else -> null
        } ?: return@forEach

        val host = normalizeHostMappingHost(pair.first) ?: return@forEach
        mappings[host] = pair.second
    }
    return mappings.map { HostMappingEntry(host = it.key, ip = it.value) }
}

private fun normalizeHostMappingHost(raw: String): String? {
    val host = raw.trim().trim('.').lowercase()
    if (host.isBlank()) return null
    if (!host.contains('.')) return null
    if (host.any { it.isWhitespace() || it == ':' || it == '/' }) return null
    return host
}

private fun normalizeIpv4(raw: String): String? {
    val parts = raw.trim().split('.')
    if (parts.size != 4) return null
    val normalized = parts.map { it.toIntOrNull() ?: return null }
    if (normalized.any { it !in 0..255 }) return null
    return normalized.joinToString(".")
}
