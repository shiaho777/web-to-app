package com.webtoapp.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.DnsConfig
import com.webtoapp.data.model.DnsProvider
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.design.*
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
                Column(
                    modifier = Modifier.padding(
                        horizontal = WtaSpacing.RowHorizontal,
                        vertical = WtaSpacing.ContentGap
                    ),
                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
                ) {
                    val providers = DnsProvider.entries
                    val provider = DnsProvider.fromKey(dnsConfig.provider)
                    val options = providers.map {
                        if (it == DnsProvider.CUSTOM) WtaPreset(Strings.customOption)
                        else WtaPreset(it.displayName, it.dohUrl)
                    }
                    WtaPresetField(
                        title = Strings.dnsProviderLabel, value = options[provider.ordinal],
                        icon = Icons.Outlined.Dns, options = options, searchable = options.size > 4, selected = provider.ordinal, enabled = enabled
                    ) { onDnsConfigChange(dnsConfig.copy(provider = providers[it].key)) }
                    val custom = dnsConfig.provider == DnsProvider.CUSTOM.key
                    AnimatedVisibility(
                        visible = custom || wtaSettingRequested(Strings.dnsCustomDohUrl),
                        enter = CardExpandTransition,
                        exit = CardCollapseTransition
                    ) {
                        WtaTextField(
                            value = dnsConfig.customDohUrl,
                            onValueChange = { onDnsConfigChange(dnsConfig.copy(customDohUrl = it)) },
                            label = Strings.dnsCustomDohUrl,
                            placeholder = Strings.dnsCustomDohUrlPlaceholder,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            modifier = Modifier.fillMaxWidth().wtaSettingAnchor(Strings.dnsCustomDohUrl),
                            enabled = enabled && custom,
                            singleLine = true
                        )
                    }
                    WtaLabeledChoices(
                        title = Strings.dohModeLabel, labels = listOf(Strings.dohModeAutomatic, Strings.dohModeStrict),
                        selected = if (dnsConfig.dohMode == "strict") 1 else 0,
                        enabled = enabled, modifier = Modifier.wtaSettingAnchor(Strings.advancedOptions)
                    ) { onDnsConfigChange(dnsConfig.copy(dohMode = if (it == 0) "automatic" else "strict")) }
                }
                WtaToggleRow(
                    title = Strings.dnsBypassSystemDns,
                    subtitle = Strings.dnsBypassSystemDnsDesc.ifDescriptionsShown(),
                    checked = dnsConfig.bypassSystemDns, enabled = enabled,
                    onCheckedChange = { onDnsConfigChange(dnsConfig.copy(bypassSystemDns = it)) }
                )
                WtaToggleRow(
                    title = Strings.dnsEchLabel,
                    subtitle = Strings.dnsEchDesc.ifDescriptionsShown(),
                    checked = dnsConfig.echEnabled,
                    enabled = enabled,
                    onCheckedChange = { toggleEch(it) }
                )
            }
        }
    }
}
