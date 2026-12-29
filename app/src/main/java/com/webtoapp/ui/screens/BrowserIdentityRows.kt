package com.webtoapp.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
    val identityLabel = when (result.source) {
        IdentitySource.ISOLATION -> Strings.identityIsolation
        IdentitySource.DEVICE -> Strings.deviceDisguiseTitle
        IdentitySource.PRESET -> web.selectedBrowser.displayName.substringBefore(" (").removeSuffix(" Desktop") +
            " · " + (if (result.desktop) Strings.desktopVersion else Strings.mobileVersion)
        IdentitySource.DESKTOP -> Strings.desktopModeLabel
        IdentitySource.ENGINE -> Strings.userAgentDefault
        else -> Strings.userAgentCustom
    }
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
        Text(
            "${Strings.currentUserAgent} · $identityLabel",
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.wtaSettingAnchor(Strings.currentUserAgent)
        )
        if (rotating) {
            Text(Strings.identityRotating, style = MaterialTheme.typography.bodySmall)
        } else if (!custom || controlled || result.source == IdentitySource.DEVICE && !customDevice ||
            customText.isNullOrBlank()) {
            result.identity.userAgent?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
        if (!controlled || wtaSettingRequested(Strings.userAgentMode)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                WtaChip(selected = !custom && result.source in setOf(IdentitySource.ENGINE, IdentitySource.DESKTOP),
                    enabled = editable, label = Strings.userAgentDefault, showSelectedCheck = false,
                    onClick = { selectBrowser(KernelFlavor.SYSTEM_DEFAULT) })
                if (device != null) {
                    WtaChip(selected = !custom && result.source == IdentitySource.DEVICE,
                        enabled = editable, label = Strings.deviceDisguiseTitle, showSelectedCheck = false,
                        onClick = {
                            change(web.selectBrowser(KernelFlavor.SYSTEM_DEFAULT).copy(
                                customUserAgent = customText ?: web.customUserAgent
                            ), device.copy(enabled = true, customUserAgent = null))
                        })
                }
                WtaChip(selected = custom, enabled = editable, label = Strings.userAgentCustom,
                    modifier = Modifier.wtaSettingAnchor(Strings.userAgentCustom), showSelectedCheck = false,
                    onClick = { selectCustom(customText) })
            }
            if (custom || wtaSettingRequested(Strings.userAgentCustom)) {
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
            for (wide in listOf(false, true)) {
                val title = if (wide) Strings.desktopVersion else Strings.mobileVersion
                Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.wtaSettingAnchor(title))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                    KernelFlavor.entries.filter { it != KernelFlavor.SYSTEM_DEFAULT && it.isDesktop == wide }.forEach { flavor ->
                        WtaChip(
                            selected = result.source == IdentitySource.PRESET && web.selectedBrowser == flavor,
                            enabled = editable, onClick = { selectBrowser(flavor) },
                            label = flavor.displayName.substringBefore(" (").removeSuffix(" Desktop"),
                            showSelectedCheck = false
                        )
                    }
                }
            }
            if (result.source !in setOf(IdentitySource.PRESET, IdentitySource.DEVICE) || wtaSettingRequested(Strings.desktopModeLabel)) {
                WtaToggleRow(title = Strings.desktopModeLabel, checked = result.desktop,
                    enabled = editable && result.source !in setOf(IdentitySource.PRESET, IdentitySource.DEVICE),
                    onCheckedChange = { change(web.copy(desktopMode = it), device) })
            }
        }
        WtaSectionDivider()
        WtaToggleRow(
            title = Strings.kernelDisguiseTitle,
            subtitle = if (desktop) null else Strings.kernelDisguiseDesc.ifDescriptionsShown(),
            checked = web.enableKernelDisguise, enabled = enabled,
            onCheckedChange = { change(web.copy(enableKernelDisguise = it), device) }
        )
        if (wtaSettingChildrenVisible(Strings.kernelDisguiseTitle, web.enableKernelDisguise)) {
            BrowserPolicyRow(Strings.kernelDisguiseLevelLabel, web.kernelDisguiseLevel, listOf(
                KernelDisguiseLevel.BASIC to Strings.kernelDisguiseLevelBasic,
                KernelDisguiseLevel.STANDARD to Strings.kernelDisguiseLevelStandard,
                KernelDisguiseLevel.DEEP to Strings.kernelDisguiseLevelDeep
            ), enabled && web.enableKernelDisguise) { change(web.copy(kernelDisguiseLevel = it), device) }
        }
    }
}
