package com.webtoapp.ui.screens

import com.webtoapp.core.desktopbuilder.desktopAwakeMode
import com.webtoapp.core.desktopbuilder.withDesktopAwakeMode
import com.webtoapp.data.model.OfflinePolicy
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.ScreenAwakeMode
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.ui.design.*

@Composable
internal fun DesktopRuntimeSettings(
    draft: WebApp,
    busy: Boolean,
    javaScript: Boolean,
    offline: OfflinePolicy,
    gecko: Boolean,
    update: (WebApp) -> Unit
) {
    val web = draft.webViewConfig
    var expanded by rememberSaveable(draft.id) { mutableStateOf(false) }
    var controls by rememberSaveable(draft.id) { mutableStateOf(false) }
    var capabilities by rememberSaveable(draft.id) { mutableStateOf(false) }
    var media by rememberSaveable(draft.id) { mutableStateOf(false) }
    fun change(config: WebViewConfig) = update(draft.copy(webViewConfig = config))

    @Composable
    fun setting(title: String, checked: Boolean, available: Boolean = true, set: (Boolean) -> Unit) {
        WtaSectionDivider()
        WtaToggleRow(title = title, checked = checked, enabled = !busy && available, onCheckedChange = set)
    }

    WtaSettingCard(contentPadding = PaddingValues(0.dp)) {
        WtaChoiceRow(title = Strings.advancedSettings, value = "", isExpanded = expanded, enabled = !busy) {
            expanded = !expanded
        }
        AnimatedVisibility(visible = expanded) {
            Column {
                WtaSection(
                    title = Strings.sectionBrowserIdentity, headerStyle = WtaSectionHeaderStyle.Quiet,
                    collapsible = true, initiallyExpanded = false
                ) {
                    BrowserIdentityRows(web, draft.deviceDisguiseConfig, draft.apkExportConfig?.isolationConfig,
                        !busy, true) { next, device ->
                        update(draft.copy(webViewConfig = next, deviceDisguiseConfig = device))
                    }
                }
                WtaSectionDivider()
                BrowserDownloads(web, desktop = true, javaScript = javaScript, enabled = !busy, change = ::change)
                WtaSectionDivider()
                PopupPolicyRows(web, !busy && javaScript, ::change)
                setting(Strings.zoomSetting, web.zoomEnabled) { change(web.copy(zoomEnabled = it)) }
                if (gecko) {
                    WtaSectionDivider()
                    CookiePolicyRow(web, !busy, ::change)
                    WtaSectionDivider()
                    MixedContentPolicyRow(web, !busy, ::change)
                }
                setting(Strings.domStorageSetting, web.domStorageEnabled) { change(web.copy(domStorageEnabled = it)) }
                WtaSectionDivider()
                WtaSection(
                    title = Strings.sectionOfflineCache, headerStyle = WtaSectionHeaderStyle.Quiet,
                    collapsible = true, initiallyExpanded = false
                ) {
                    BrowserStorageRows(web, offline, draft.appType == AppType.WEB && javaScript,
                        desktop = true, enabled = !busy, change = ::change)
                }
                if (javaScript) {
                    setting(Strings.scrollMemoryTitle, web.enableScrollMemory, web.domStorageEnabled) {
                        change(web.copy(enableScrollMemory = it))
                    }
                    val options = draft.apkExportConfig ?: ApkExportConfig()
                    val permissions = options.runtimePermissions
                    setting(Strings.cameraAccessTitle, permissions.camera) {
                        update(draft.copy(apkExportConfig = options.copy(runtimePermissions = permissions.copy(camera = it))))
                    }
                    setting(Strings.microphoneAccessTitle, permissions.microphone) {
                        update(draft.copy(apkExportConfig = options.copy(runtimePermissions = permissions.copy(microphone = it))))
                    }
                    WtaSectionDivider()
                    BrowserLocationRows(web, !busy, ::change)
                    setting(Strings.compatPolyfillsTitle, web.enableCompatPolyfills) { change(web.copy(enableCompatPolyfills = it)) }
                    setting(Strings.backStatePreservationTitle, web.enableBackStatePreservation) { change(web.copy(enableBackStatePreservation = it)) }
                    setting(Strings.imageRepairTitle, web.enableImageRepair) { change(web.copy(enableImageRepair = it)) }
                    setting(Strings.followSystemDarkModeTitle, web.followSystemDarkMode) { change(web.copy(followSystemDarkMode = it)) }
                    WtaSectionDivider()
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
        }
        if (javaScript) {
            WtaSectionDivider()
            WtaChoiceRow(title = Strings.catInteraction, value = "", isExpanded = controls, enabled = !busy) {
                controls = !controls
            }
            AnimatedVisibility(visible = controls) {
                Column {
                    if (web.browserToolbarEnabled) {
                        setting(Strings.toolbarShowTitleLabel, web.toolbarShowTitle) { change(web.copy(toolbarShowTitle = it)) }
                        setting(Strings.toolbarShowUrlLabel, web.toolbarShowUrl) { change(web.copy(toolbarShowUrl = it)) }
                        setting(Strings.toolbarShowBackLabel, web.toolbarShowBack) { change(web.copy(toolbarShowBack = it)) }
                        setting(Strings.toolbarShowForwardLabel, web.toolbarShowForward) { change(web.copy(toolbarShowForward = it)) }
                        setting(Strings.toolbarShowRefreshLabel, web.toolbarShowRefresh) { change(web.copy(toolbarShowRefresh = it)) }
                        setting(Strings.toolbarShowFindLabel, web.toolbarShowFind) { change(web.copy(toolbarShowFind = it)) }
                        setting(Strings.toolbarShowConsoleLabel, web.toolbarShowConsole) { change(web.copy(toolbarShowConsole = it)) }
                    }
                    WtaSectionDivider()
                    VolumeKeyRow(web, !busy, true, ::change)
                    setting(Strings.showFloatingBackButtonLabel, web.showFloatingBackButton) { change(web.copy(showFloatingBackButton = it)) }
                    setting(Strings.swipeRefreshSetting, web.swipeRefreshEnabled) { change(web.copy(swipeRefreshEnabled = it)) }
                    setting(Strings.autoRefreshSettingLabel, web.autoRefreshEnabled) { change(web.copy(autoRefreshEnabled = it)) }
                    if (web.autoRefreshEnabled) {
                        setting(Strings.autoRefreshShowCountdownLabel, web.autoRefreshShowCountdown) { change(web.copy(autoRefreshShowCountdown = it)) }
                    }
                    setting(Strings.virtualController, web.virtualController.enabled) {
                        change(web.copy(virtualController = web.virtualController.copy(enabled = it)))
                    }
                    setting(Strings.nativeBridgeTitle, web.enableNativeBridge) { change(web.copy(enableNativeBridge = it)) }
                    if (web.enableNativeBridge) {
                        WtaSectionDivider()
                        WtaChoiceRow(title = Strings.nativeBridgeCapabilitiesTitle, value = "",
                            isExpanded = capabilities, enabled = !busy) { capabilities = !capabilities }
                        if (capabilities) {
                            val caps = web.nativeBridgeCapabilities
                            fun applyCaps(value: com.webtoapp.data.model.NativeBridgeCapabilities) =
                                change(web.copy(nativeBridgeCapabilities = value))
                            setting(Strings.nativeBridgeCapsGoogleSignIn, caps.googleSignIn) { applyCaps(caps.copy(googleSignIn = it)) }
                            setting(Strings.nativeBridgeCapsDirectory, caps.directory) { applyCaps(caps.copy(directory = it)) }
                            setting(Strings.nativeBridgeCapsSecurityInfo, caps.securityInfo) { applyCaps(caps.copy(securityInfo = it)) }
                            setting(Strings.nativeBridgeCapsNetworkInfo, caps.networkInfo) { applyCaps(caps.copy(networkInfo = it)) }
                            setting(Strings.nativeBridgeCapsDeviceInfo, caps.deviceInfo) { applyCaps(caps.copy(deviceInfo = it)) }
                            setting(Strings.nativeBridgeCapsScreenWake, caps.screenWake) { applyCaps(caps.copy(screenWake = it)) }
                            setting(Strings.nativeBridgeCapsBrightness, caps.brightness) { applyCaps(caps.copy(brightness = it)) }
                            setting(Strings.nativeBridgeCapsFullscreen, caps.fullscreen) { applyCaps(caps.copy(fullscreen = it)) }
                            setting(Strings.nativeBridgeCapsVibration, caps.vibration) { applyCaps(caps.copy(vibration = it)) }
                            setting(Strings.nativeBridgeCapsOpenExternal, caps.openExternal) { applyCaps(caps.copy(openExternal = it)) }
                            setting(Strings.nativeBridgeCapsToast, caps.toast) { applyCaps(caps.copy(toast = it)) }
                            setting(Strings.nativeBridgeCapsLogging, caps.logging) { applyCaps(caps.copy(logging = it)) }
                            setting(Strings.nativeBridgeCapsFindInPage, caps.findInPage) { applyCaps(caps.copy(findInPage = it)) }
                        }
                    }
                    BrowserBridgeRows(web, !busy, ::change)
                    setting(Strings.outboundShareTitle, web.enableShareBridge) { change(web.copy(enableShareBridge = it)) }
                    WtaSectionDivider()
                    ShareReceiveRows(web, !busy, true, ::change)
                }
            }
            WtaSectionDivider()
            WtaChoiceRow(title = Strings.catMedia, value = "", isExpanded = media, enabled = !busy) {
                media = !media
            }
            AnimatedVisibility(visible = media) {
                Column {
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
                    setting(Strings.mediaAutoplayTitle, web.mediaAutoplayEnabled, javaScript) { change(web.copy(mediaAutoplayEnabled = it)) }
                    WtaSectionDivider()
                    PlaybackRow(web, !busy && javaScript, ::change)
                    WtaSectionDivider()
                    VideoFullscreenRows(web, !busy && javaScript, false, ::change)
                    WtaSectionDivider()
                    BrowserPolicyRow(
                        Strings.screenAwakeModeLabel, draft.desktopAwakeMode, listOf(
                            ScreenAwakeMode.OFF to Strings.screenAwakeOff,
                            ScreenAwakeMode.ALWAYS to Strings.screenAwakeAlways,
                            ScreenAwakeMode.TIMED to Strings.screenAwakeTimed
                        ), !busy
                    ) { update(draft.withDesktopAwakeMode(it)) }
                    if (draft.desktopAwakeMode == ScreenAwakeMode.TIMED) {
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
}
