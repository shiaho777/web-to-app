package com.webtoapp.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.webtoapp.core.appearance.DeviceDisguiseConfig
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.kernel.*
import com.webtoapp.core.privacy.IsolationConfig
import com.webtoapp.data.model.KernelDisguiseLevel
import com.webtoapp.data.model.UserAgentMode
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.ifDescriptionsShown

internal fun identitySummary(web: WebViewConfig, result: ProjectBrowserIdentity): String =
    when (result.source) {
        IdentitySource.ISOLATION -> Strings.identityIsolation
        IdentitySource.DEVICE -> Strings.deviceDisguiseTitle
        IdentitySource.PRESET -> web.selectedBrowser.displayName.substringBefore(" (").removeSuffix(" Desktop") +
            " · " + (if (result.desktop) Strings.desktopVersion else Strings.mobileVersion)
        IdentitySource.DESKTOP -> Strings.desktopModeLabel
        IdentitySource.ENGINE -> Strings.userAgentDefault
        else -> Strings.userAgentCustom
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BrowserIdentityRows(
    web: WebViewConfig,
    device: DeviceDisguiseConfig?,
    isolation: IsolationConfig?,
    enabled: Boolean,
    desktop: Boolean,
    change: (WebViewConfig, DeviceDisguiseConfig?) -> Unit
) {
    val isolated = remember(isolation) { isolation.projectUserAgent() }
    val result = remember(web, device, isolated) { web.browserIdentity(device, isolated) }
    val controlled = result.source == IdentitySource.ISOLATION
    val customDevice = device?.enabled == true && !device.customUserAgent.isNullOrBlank() &&
        result.source == IdentitySource.DEVICE
    val legacy = result.source == IdentitySource.LEGACY
    val custom = web.userAgentMode == UserAgentMode.CUSTOM || customDevice || legacy
    val customText = when {
        customDevice -> device?.customUserAgent
        legacy -> web.userAgent
        else -> web.customUserAgent
    }
    val identityLabel = identitySummary(web, result)
    val rotating = !desktop && controlled && isolation?.fingerprintConfig?.let {
        it.regenerateOnLaunch && it.customUserAgent.isNullOrBlank()
    } == true
    val editable = enabled && !controlled
    fun selectBrowser(flavor: KernelFlavor) {
        change(web.selectBrowser(flavor).copy(customUserAgent = customText), device?.copy(enabled = false))
    }
    fun selectCustom(text: String?) {
        change(web.copy(
            userAgent = null, userAgentMode = UserAgentMode.CUSTOM, customUserAgent = text?.takeIf { it.isNotBlank() },
            kernelFlavor = KernelFlavor.SYSTEM_DEFAULT,
            desktopMode = if (customDevice) result.desktop else web.desktopMode,
            enableKernelDisguise = custom && web.enableKernelDisguise
        ), device?.copy(enabled = false, customUserAgent = if (customDevice) null else device.customUserAgent))
    }
    Column(Modifier.fillMaxWidth().wtaSettingAnchor(Strings.userAgentMode),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
        val presets = KernelFlavor.entries.filter { it != KernelFlavor.SYSTEM_DEFAULT }
        val options = buildList {
            add(WtaPreset(Strings.userAgentDefault, symbol = Icons.Outlined.Language))
            if (device != null) add(WtaPreset(Strings.deviceDisguiseTitle,
                device.deviceModelName.takeIf { it.isNotBlank() }, symbol = Icons.Outlined.PhoneAndroid))
            add(WtaPreset(Strings.userAgentCustom, "User-Agent", symbol = Icons.Outlined.Edit))
            presets.forEach { flavor ->
                val form = if (flavor.isDesktop) Strings.desktopVersion else Strings.mobileVersion
                add(WtaPreset(flavor.displayName.substringBefore(" (").removeSuffix(" Desktop"),
                    "$form · ${flavor.engineFamily}", flavor.displayName,
                    if (flavor.isDesktop) Icons.Outlined.DesktopWindows else Icons.Outlined.Smartphone))
            }
        }
        val offset = options.size - presets.size
        val index = when {
            controlled -> -1
            custom -> offset - 1
            result.source == IdentitySource.DEVICE && device != null -> 1
            result.source == IdentitySource.PRESET -> presets.indexOf(web.selectedBrowser).let { if (it < 0) 0 else it + offset }
            else -> 0
        }
        val current = options.getOrNull(index) ?: WtaPreset(identityLabel)
        WtaReveal(!controlled || wtaSettingRequested(Strings.userAgentMode) || wtaSettingRequested(Strings.userAgentCustom)) {
            WtaPresetField(
                Strings.userAgentMode, current, Icons.Outlined.Language, options, index,
                modifier = Modifier.wtaSettingAnchor(Strings.mobileVersion).wtaSettingAnchor(Strings.desktopVersion)
                    .wtaSettingAnchor(Strings.userAgentDefault).wtaSettingAnchor(Strings.userAgentCustom),
                enabled = editable, searchable = true
            ) { selected ->
                when {
                    selected == 0 -> selectBrowser(KernelFlavor.SYSTEM_DEFAULT)
                    selected == offset - 1 -> selectCustom(customText)
                    selected >= offset -> selectBrowser(presets[selected - offset])
                    else -> device?.let { profile -> change(web.selectBrowser(KernelFlavor.SYSTEM_DEFAULT).copy(
                        customUserAgent = customText ?: web.customUserAgent
                    ), profile.copy(enabled = true, customUserAgent = null)) }
                }
            }
            WtaReveal(custom || wtaSettingRequested(Strings.userAgentCustom)) {
                WtaTextField(
                    value = customText.orEmpty(),
                    onValueChange = { raw ->
                        val value = raw.filterNot(Char::isISOControl)
                        selectCustom(value)
                    },
                    label = "User-Agent", placeholder = Strings.userAgentCustomHint,
                    enabled = editable && custom, minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth()
                )
            }
            WtaReveal(result.source !in setOf(IdentitySource.PRESET, IdentitySource.DEVICE) || wtaSettingRequested(Strings.desktopModeLabel)) {
                WtaToggleRow(title = Strings.desktopModeLabel, checked = result.desktop,
                    enabled = editable && result.source !in setOf(IdentitySource.PRESET, IdentitySource.DEVICE),
                    onCheckedChange = { change(web.copy(desktopMode = it), device) })
            }
        }
        if (rotating) {
            Text(Strings.identityRotating, Modifier.wtaSettingAnchor(Strings.currentUserAgent), style = MaterialTheme.typography.bodySmall)
        } else if (result.identity.userAgent != null || controlled || wtaSettingRequested(Strings.currentUserAgent)) {
            var expanded by rememberWtaSettingExpansion(Strings.currentUserAgent)
            WtaChoiceRow(
                title = Strings.currentUserAgent, value = if (controlled) identityLabel else "",
                isExpanded = expanded, onClick = { expanded = !expanded }
            )
            WtaReveal(expanded) {
                val ua = result.identity.userAgent ?: identityLabel
                val clipboard = LocalClipboardManager.current
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLowest) {
                    Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f).padding(vertical = 8.dp)) {
                            SelectionContainer {
                                Text(ua, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        IconButton(onClick = { clipboard.setText(AnnotatedString(ua)) }) {
                            Icon(Icons.Outlined.ContentCopy, Strings.copy, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
        WtaToggleRow(
            title = Strings.kernelDisguiseTitle,
            subtitle = if (desktop) null else Strings.kernelDisguiseDesc.ifDescriptionsShown(),
            checked = web.enableKernelDisguise, enabled = enabled,
            onCheckedChange = { change(web.copy(enableKernelDisguise = it), device) }
        )
        WtaReveal(wtaSettingChildrenVisible(Strings.kernelDisguiseTitle, web.enableKernelDisguise)) {
            BrowserPolicyRow(Strings.kernelDisguiseLevelLabel, web.kernelDisguiseLevel, listOf(
                KernelDisguiseLevel.BASIC to Strings.kernelDisguiseLevelBasic,
                KernelDisguiseLevel.STANDARD to Strings.kernelDisguiseLevelStandard,
                KernelDisguiseLevel.DEEP to Strings.kernelDisguiseLevelDeep
            ), enabled && web.enableKernelDisguise) { change(web.copy(kernelDisguiseLevel = it), device) }
        }
    }
}
