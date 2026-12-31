package com.webtoapp.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.webtoapp.core.desktopbuilder.desktopAwakeMode
import com.webtoapp.core.desktopbuilder.withDesktopAwakeMode
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.OfflinePolicy
import com.webtoapp.data.model.ScreenAwakeMode
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.ui.design.*

@Composable
internal fun DesktopRuntimeSettings(
    draft: WebApp,
    busy: Boolean,
    javaScript: Boolean,
    storage: Boolean,
    offline: OfflinePolicy,
    gecko: Boolean,
    update: (WebApp) -> Unit
) {
    val web = draft.webViewConfig
    fun change(config: WebViewConfig) = update(draft.copy(webViewConfig = config))

    @Composable
    fun setting(title: String, checked: Boolean, available: Boolean = true, set: (Boolean) -> Unit) {
        WtaToggleRow(title = title, checked = checked, enabled = !busy && available, onCheckedChange = set)
    }

    WtaSettingCard(contentPadding = PaddingValues(0.dp)) {
        BuildGroup(Strings.advancedSettings, Icons.Outlined.Tune, enabled = !busy) {
            WtaSection(
                title = Strings.sectionBrowserIdentity, headerStyle = WtaSectionHeaderStyle.Quiet,
                collapsible = true, initiallyExpanded = false
            ) {
                BrowserIdentityRows(web, draft.deviceDisguiseConfig, draft.apkExportConfig?.isolationConfig,
                    !busy, true) { next, device ->
                    update(draft.copy(webViewConfig = next, deviceDisguiseConfig = device))
                }
            }
            BrowserDownloads(web, desktop = true, javaScript = javaScript, enabled = !busy, change = ::change)
            PopupPolicyRows(web, !busy && javaScript, ::change)
            if (gecko) {
                CookiePolicyRow(web, !busy, ::change)
                MixedContentPolicyRow(web, !busy, ::change)
            }
            WtaSection(
                title = Strings.sectionOfflineCache, headerStyle = WtaSectionHeaderStyle.Quiet,
                collapsible = true, initiallyExpanded = false
            ) {
                BrowserStorageRows(web, offline, draft.appType == AppType.WEB,
                    scripts = javaScript, storage = storage,
                    desktop = true, enabled = !busy, change = ::change)
            }
            if (javaScript) {
                BuildGroup(Strings.permissionConfigTitle, Icons.Outlined.PermCameraMic, enabled = !busy) {
                    val options = draft.apkExportConfig ?: ApkExportConfig()
                    val permissions = options.runtimePermissions
                    setting(Strings.cameraAccessTitle, permissions.camera) {
                        update(draft.copy(apkExportConfig = options.copy(runtimePermissions = permissions.copy(camera = it))))
                    }
                    setting(Strings.microphoneAccessTitle, permissions.microphone) {
                        update(draft.copy(apkExportConfig = options.copy(runtimePermissions = permissions.copy(microphone = it))))
                    }
                    BrowserLocationRows(web, !busy, ::change)
                }
                setting(Strings.compatPolyfillsTitle, web.enableCompatPolyfills) { change(web.copy(enableCompatPolyfills = it)) }
                setting(Strings.imageRepairTitle, web.enableImageRepair) { change(web.copy(enableImageRepair = it)) }
                setting(Strings.followSystemDarkModeTitle, web.followSystemDarkMode) { change(web.copy(followSystemDarkMode = it)) }
                Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap),
                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
                    Text(Strings.linkOpeningMode, style = MaterialTheme.typography.labelMedium)
                    WtaSegmentedRow(
                        options = LinkOpeningMode.entries.map { it.title },
                        selectedIndex = web.linkOpeningMode.ordinal,
                        enabled = !busy,
                        onSelect = { change(web.withLinkOpeningMode(LinkOpeningMode.entries[it])) }
                    )
                }
            }
        }
        if (javaScript) {
            BuildGroup(Strings.catInteraction, Icons.Outlined.TouchApp, enabled = !busy) {
                VolumeKeyRow(web, !busy, true, ::change)
                setting(Strings.virtualController, web.virtualController.enabled) {
                    change(web.copy(virtualController = web.virtualController.copy(enabled = it)))
                }
                setting(Strings.nativeBridgeTitle, web.enableNativeBridge) { change(web.copy(enableNativeBridge = it)) }
                if (web.enableNativeBridge) {
                    BuildGroup(Strings.nativeBridgeCapabilitiesTitle, Icons.Outlined.Extension, enabled = !busy) {
                        val caps = web.nativeBridgeCapabilities
                        fun applyCaps(value: com.webtoapp.data.model.NativeBridgeCapabilities) =
                            change(web.copy(nativeBridgeCapabilities = value))
                        val permissions = listOf(
                            WtaOption(Strings.nativeBridgeCapsGoogleSignIn, caps.googleSignIn, enabled = !busy) { applyCaps(caps.copy(googleSignIn = it)) },
                            WtaOption(Strings.nativeBridgeCapsDirectory, caps.directory, enabled = !busy) { applyCaps(caps.copy(directory = it)) },
                            WtaOption(Strings.nativeBridgeCapsSecurityInfo, caps.securityInfo, enabled = !busy) { applyCaps(caps.copy(securityInfo = it)) },
                            WtaOption(Strings.nativeBridgeCapsNetworkInfo, caps.networkInfo, enabled = !busy) { applyCaps(caps.copy(networkInfo = it)) },
                            WtaOption(Strings.nativeBridgeCapsDeviceInfo, caps.deviceInfo, enabled = !busy) { applyCaps(caps.copy(deviceInfo = it)) },
                            WtaOption(Strings.nativeBridgeCapsScreenWake, caps.screenWake, enabled = !busy) { applyCaps(caps.copy(screenWake = it)) },
                            WtaOption(Strings.nativeBridgeCapsBrightness, caps.brightness, enabled = !busy) { applyCaps(caps.copy(brightness = it)) },
                            WtaOption(Strings.nativeBridgeCapsFullscreen, caps.fullscreen, enabled = !busy) { applyCaps(caps.copy(fullscreen = it)) },
                            WtaOption(Strings.nativeBridgeCapsVibration, caps.vibration, enabled = !busy) { applyCaps(caps.copy(vibration = it)) },
                            WtaOption(Strings.nativeBridgeCapsOpenExternal, caps.openExternal, enabled = !busy) { applyCaps(caps.copy(openExternal = it)) },
                            WtaOption(Strings.nativeBridgeCapsToast, caps.toast, enabled = !busy) { applyCaps(caps.copy(toast = it)) },
                            WtaOption(Strings.nativeBridgeCapsLogging, caps.logging, enabled = !busy) { applyCaps(caps.copy(logging = it)) },
                            WtaOption(Strings.nativeBridgeCapsFindInPage, caps.findInPage, enabled = !busy) { applyCaps(caps.copy(findInPage = it)) }
                        )
                        WtaOptionGrid(permissions, 2, Modifier.padding(horizontal = WtaSpacing.RowHorizontal), compact = true)
                    }
                }
                BrowserBridgeRows(web, !busy, ::change)
                setting(Strings.outboundShareTitle, web.enableShareBridge) { change(web.copy(enableShareBridge = it)) }
                ShareReceiveRows(web, !busy, true, ::change)
            }
            BuildGroup(Strings.catMedia, Icons.Outlined.PlayCircle, enabled = !busy) {
                if (!draft.splashConfig?.mediaPath.isNullOrBlank()) {
                    setting(Strings.splashScreen, draft.splashEnabled) { update(draft.copy(splashEnabled = it)) }
                }
                if (!draft.bgmConfig?.playlist.isNullOrEmpty()) {
                    setting(Strings.bgmTitle, draft.bgmEnabled) { update(draft.copy(bgmEnabled = it)) }
                }
                draft.announcement?.let { announcement ->
                    setting(Strings.announcementTitle, draft.announcementEnabled && announcement.enabled) {
                        update(draft.copy(announcementEnabled = it, announcement = announcement.copy(enabled = it)))
                    }
                }
                PlaybackRow(web, !busy && javaScript, ::change)
                VideoFullscreenRows(web, !busy && javaScript, false, ::change)
                BrowserPolicyRow(
                    Strings.screenAwakeModeLabel, draft.desktopAwakeMode, listOf(
                        ScreenAwakeMode.OFF to Strings.screenAwakeOff,
                        ScreenAwakeMode.ALWAYS to Strings.screenAwakeAlways,
                        ScreenAwakeMode.TIMED to Strings.screenAwakeTimed
                    ), !busy
                ) { update(draft.withDesktopAwakeMode(it)) }
                AnimatedVisibility(draft.desktopAwakeMode == ScreenAwakeMode.TIMED, enter = WtaExpandIn, exit = WtaShrinkOut) {
                    WtaSliderRow(
                        title = Strings.screenAwakeTimeoutLabel,
                        value = web.screenAwakeTimeoutMinutes.toFloat().coerceIn(5f, 120f),
                        onValueChange = { change(web.copy(screenAwakeTimeoutMinutes = it.toInt())) },
                        valueLabel = Strings.screenAwakeTimeoutValue(web.screenAwakeTimeoutMinutes),
                        valueRange = 5f..120f,
                        enabled = !busy
                    )
                }
            }
        }
    }
}
