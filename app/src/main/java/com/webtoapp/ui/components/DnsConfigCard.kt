package com.webtoapp.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.DnsConfig
import com.webtoapp.data.model.DnsProvider
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.design.WtaAlpha
import com.webtoapp.ui.design.WtaBadge
import com.webtoapp.ui.design.WtaChip
import com.webtoapp.ui.design.WtaSectionDivider
import com.webtoapp.ui.design.WtaSegmentedRow
import com.webtoapp.ui.design.WtaSettingCard
import com.webtoapp.ui.design.WtaSettingRow
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.design.WtaTextField
import com.webtoapp.ui.design.WtaToggleRow
import com.webtoapp.ui.design.hapticChange
import com.webtoapp.ui.design.wtaSettingAnchor
import com.webtoapp.ui.design.wtaSettingChildrenVisible
import com.webtoapp.ui.design.wtaSettingRequested
import com.webtoapp.ui.theme.ifDescriptionsShown

@Composable
fun DnsConfigCard(
    dnsMode: String,
    dnsConfig: DnsConfig,
    onDnsModeChange: (String) -> Unit,
    onDnsConfigChange: (DnsConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    val enabled = dnsMode != "SYSTEM"

    fun toggleEch(on: Boolean) {
        if (!on) {
            onDnsConfigChange(dnsConfig.copy(echEnabled = false))
            return
        }
        if (dnsMode == "SYSTEM") onDnsModeChange("DOH")
        onDnsConfigChange(dnsConfig.copy(echEnabled = true))
    }

    WtaSettingCard(modifier = modifier) {
        WtaToggleRow(
            title = Strings.dnsConfigTitle,
            icon = Icons.Outlined.Dns,
            checked = enabled,
            onCheckedChange = { onDnsModeChange(if (it) "DOH" else "SYSTEM") }
        )

        AnimatedVisibility(
            visible = wtaSettingChildrenVisible(Strings.dnsConfigTitle, enabled),
            enter = CardExpandTransition,
            exit = CardCollapseTransition
        ) {
            Column {
                WtaSectionDivider()
                Column(
                    modifier = Modifier.padding(
                        horizontal = WtaSpacing.RowHorizontal,
                        vertical = WtaSpacing.ContentGap
                    ),
                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
                ) {
                    DnsProviderSection(dnsConfig, onDnsConfigChange)
                    val custom = dnsConfig.provider == DnsProvider.CUSTOM.key
                    AnimatedVisibility(
                        visible = custom || wtaSettingRequested(Strings.dnsCustomDohUrl),
                        enter = CardExpandTransition,
                        exit = CardCollapseTransition
                    ) {
                        WtaTextField(
                            value = dnsConfig.customDohUrl,
                            onValueChange = { onDnsConfigChange(dnsConfig.copy(customDohUrl = it)) },
                            label = {
                                Text(
                                    text = Strings.dnsCustomDohUrl,
                                    modifier = Modifier.wtaSettingAnchor(Strings.dnsCustomDohUrl),
                                    color = if (custom) Color.Unspecified else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            placeholder = { Text(Strings.dnsCustomDohUrlPlaceholder) },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = custom,
                            singleLine = true
                        )
                    }
                    DohModeSection(dnsConfig, onDnsConfigChange)
                }
                WtaSectionDivider()
                Text(
                    text = Strings.advancedOptions,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(start = WtaSpacing.RowHorizontal, top = WtaSpacing.ContentGap)
                        .wtaSettingAnchor(Strings.advancedOptions)
                )
                WtaToggleRow(
                    title = Strings.dnsBypassSystemDns,
                    subtitle = Strings.dnsBypassSystemDnsDesc.ifDescriptionsShown(),
                    checked = dnsConfig.bypassSystemDns,
                    onCheckedChange = { onDnsConfigChange(dnsConfig.copy(bypassSystemDns = it)) }
                )
                WtaSectionDivider()
                WtaSettingRow(
                    title = Strings.dnsEchLabel,
                    subtitle = Strings.dnsEchDesc.ifDescriptionsShown(),
                    icon = Icons.Outlined.Shield,
                    active = dnsConfig.echEnabled,
                    modifier = Modifier.toggleable(
                        value = dnsConfig.echEnabled,
                        role = Role.Switch,
                        onValueChange = hapticChange(::toggleEch)
                    ),
                    trailingMaxWidth = 200.dp
                ) {
                    WtaBadge(
                        text = Strings.dnsEchGeckoBadge,
                        compact = true,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = WtaAlpha.Medium),
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    Spacer(Modifier.width(WtaSpacing.Small))
                    Switch(
                        checked = dnsConfig.echEnabled,
                        onCheckedChange = null,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    )
                }
            }
        }
    }
}

@Composable
private fun DnsProviderSection(
    dnsConfig: DnsConfig,
    onDnsConfigChange: (DnsConfig) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
        Text(
            text = Strings.dnsProviderLabel,
            modifier = Modifier.wtaSettingAnchor(Strings.dnsProviderLabel),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        DnsProvider.entries.chunked(3).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)
            ) {
                row.forEach { provider ->
                    WtaChip(
                        selected = dnsConfig.provider == provider.key,
                        onClick = { onDnsConfigChange(dnsConfig.copy(provider = provider.key)) },
                        label = if (provider == DnsProvider.CUSTOM) Strings.customOption else provider.displayName,
                        modifier = Modifier.weight(1f),
                        showSelectedCheck = false
                    )
                }
                repeat(3 - row.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun DohModeSection(
    dnsConfig: DnsConfig,
    onDnsConfigChange: (DnsConfig) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
        Text(
            text = Strings.dohModeLabel,
            modifier = Modifier.wtaSettingAnchor(Strings.dohModeLabel),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        WtaSegmentedRow(
            options = listOf(Strings.dohModeAutomatic, Strings.dohModeStrict),
            selectedIndex = when (dnsConfig.dohMode) {
                "automatic" -> 0
                "strict" -> 1
                else -> -1
            },
            onSelect = { index ->
                onDnsConfigChange(dnsConfig.copy(dohMode = if (index == 0) "automatic" else "strict"))
            }
        )
    }
}
