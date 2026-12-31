package com.webtoapp.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.PhotoSizeSelectLarge
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Polyline
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.*
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.ifDescriptionsShown

@Composable
internal fun <T> BrowserPolicyRow(
    title: String,
    selected: T,
    choices: List<Pair<T, String>>,
    enabled: Boolean,
    description: String? = null,
    optionEnabled: (T) -> Boolean = { true },
    change: (T) -> Unit
) {
    Column(
        Modifier.fillMaxWidth().wtaSettingAnchor(title)
            .padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
    ) {
        if (choices.all { optionEnabled(it.first) }) {
            WtaLabeledChoices(title, choices.map { it.second }, choices.indexOfFirst { it.first == selected }, enabled = enabled) {
                change(choices[it].first)
            }
        } else {
            Text(title, style = MaterialTheme.typography.titleSmall)
            WtaAdaptiveChoices(
                options = choices.map { it.second },
                selectedIndex = choices.indexOfFirst { it.first == selected },
                enabled = enabled,
                optionEnabled = { optionEnabled(choices[it].first) },
                onSelect = { change(choices[it].first) }
            )
        }
        description.ifDescriptionsShown()?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun PopupPolicyRows(web: WebViewConfig, enabled: Boolean, change: (WebViewConfig) -> Unit) {
    val policy = web.popupPolicy
    BrowserPolicyRow(
        Strings.jsCanOpenWindowsTitle, policy, listOf(
            JsOpenWindowsPolicy.ALLOW to Strings.jsOpenPolicyAllow,
            JsOpenWindowsPolicy.PROMPT to Strings.jsOpenPolicyPrompt,
            JsOpenWindowsPolicy.BLOCK to Strings.jsOpenPolicyBlock
        ), enabled
    ) { change(web.withPopupPolicy(it)) }
    val permitted = policy != JsOpenWindowsPolicy.BLOCK
    WtaReveal(wtaSettingChildrenVisible(Strings.jsCanOpenWindowsTitle, permitted)) {
        BrowserPolicyRow(
            Strings.popupDestination, web.newWindowBehavior.takeUnless { it == NewWindowBehavior.BLOCK }
                ?: NewWindowBehavior.SAME_WINDOW, listOf(
                NewWindowBehavior.SAME_WINDOW to Strings.popupSameWindow,
                NewWindowBehavior.POPUP_WINDOW to Strings.popupNewWindow,
                NewWindowBehavior.EXTERNAL_BROWSER to Strings.popupBrowser
            ), enabled && permitted
        ) { change(web.copy(newWindowBehavior = it)) }
        WtaToggleRow(
            title = Strings.popupBlockerSetting,
            subtitle = Strings.popupBlockerSettingHint.ifDescriptionsShown(),
            enabled = enabled && permitted,
            checked = permitted && web.popupBlockerEnabled,
            onCheckedChange = { change(web.copy(popupBlockerEnabled = it)) }
        )
    }
}

@Composable
internal fun CookiePolicyRow(web: WebViewConfig, enabled: Boolean, change: (WebViewConfig) -> Unit) {
    BrowserPolicyRow(
        Strings.thirdPartyCookiesTitle, web.cookieMode, listOf(
            ThirdPartyCookieMode.NONE to Strings.thirdPartyCookieModeNone,
            ThirdPartyCookieMode.SAME_SITE_LAX to Strings.thirdPartyCookieModeSameSite,
            ThirdPartyCookieMode.ALL to Strings.thirdPartyCookieModeAll
        ), enabled, Strings.thirdPartyCookiesDesc
    ) { change(web.withCookieMode(it)) }
}

@Composable
internal fun MixedContentPolicyRow(web: WebViewConfig, enabled: Boolean, change: (WebViewConfig) -> Unit) {
    BrowserPolicyRow(
        Strings.mixedContentTitle, web.contentMode, listOf(
            MixedContentMode.NEVER to Strings.mixedContentModeNever,
            MixedContentMode.COMPATIBILITY to Strings.mixedContentModeCompat,
            MixedContentMode.ALWAYS to Strings.mixedContentModeAlways
        ), enabled, Strings.mixedContentDesc
    ) { change(web.withContentMode(it)) }
}

@Composable
internal fun BrowserLocationRows(web: WebViewConfig, enabled: Boolean, change: (WebViewConfig) -> Unit) {
    val policy = web.locationPolicy
    val allowed = policy != GeolocationPolicy.DENY_ALL
    BrowserPolicyRow(
        Strings.geolocationTitle, policy, listOf(
            GeolocationPolicy.DENY_ALL to Strings.geolocationPolicyDeny,
            GeolocationPolicy.ALWAYS_ASK to Strings.geolocationPolicyAlwaysAsk,
            GeolocationPolicy.REMEMBER_PER_HOST to Strings.geolocationPolicyRemember
        ), enabled
    ) { change(web.withLocationPolicy(it)) }
    WtaReveal(wtaSettingChildrenVisible(Strings.geolocationTitle, allowed)) {
        BrowserPolicyRow(
            Strings.geolocationAccuracyLabel, web.geolocationAccuracy, listOf(
                GeolocationAccuracy.COARSE to Strings.geolocationAccuracyCoarse,
                GeolocationAccuracy.FINE to Strings.geolocationAccuracyFine
            ), enabled && allowed
        ) { change(web.copy(geolocationAccuracy = it)) }
        WtaReveal(web.enableNativeBridge || wtaSettingRequested(Strings.locationBridgeLabel)) {
            WtaToggleRow(
                title = Strings.locationBridgeLabel,
                checked = allowed && web.enableNativeBridge && web.nativeBridgeCapabilities.geolocation,
                enabled = enabled && allowed && web.enableNativeBridge,
                onCheckedChange = { change(web.copy(nativeBridgeCapabilities = web.nativeBridgeCapabilities.copy(geolocation = it))) }
            )
        }
    }
}

internal val PlaybackMode.label: String
    get() = when (this) {
        PlaybackMode.PAGE -> Strings.playbackPage
        PlaybackMode.CONTROLS -> Strings.playbackControls
        PlaybackMode.BACKGROUND -> Strings.playbackBackground
    }

@Composable
internal fun PlaybackRow(web: WebViewConfig, enabled: Boolean, change: (WebViewConfig) -> Unit) {
    val mode = web.playbackMode
    BrowserPolicyRow(
        Strings.playbackMode, mode, PlaybackMode.entries.map { it to it.label }, enabled,
        when (mode) {
            PlaybackMode.PAGE -> null
            PlaybackMode.CONTROLS -> Strings.playbackControlsHint
            PlaybackMode.BACKGROUND -> Strings.playbackBackgroundHint
        }
    ) { change(web.withPlaybackMode(it)) }
}

private enum class OptimizationMode(val page: Boolean, val assets: Boolean) {
    OFF(false, false), PAGE(true, false), FILES(false, true), BOTH(true, true);

    val title: String
        get() = when (this) {
            OFF -> Strings.offlineDisabled
            PAGE -> Strings.pageAcceleration
            FILES -> Strings.perfResourceOptimize
            BOTH -> Strings.offlineBoth
        }
}

@Composable
internal fun OptimizationSettings(
    web: WebViewConfig,
    export: ApkExportConfig,
    page: Boolean,
    resources: Boolean = true,
    code: Boolean = true,
    webP: Boolean = true,
    enabled: Boolean = true,
    indexed: Boolean = false,
    change: (WebViewConfig, ApkExportConfig) -> Unit
) {
    if (!page && !resources) return
    val choices = OptimizationMode.entries.filter { (!it.page || page) && (!it.assets || resources) }
    val mode = choices.first { it.page == (page && web.performanceOptimization) &&
        it.assets == (resources && export.performanceOptimization) }
    val config = export.performanceConfig
    fun update(next: PerformanceOptimizationConfig) = change(web, export.copy(performanceConfig = next))
    val controls: @Composable () -> Unit = {
        fun choose(it: OptimizationMode) {
            change(
                if (page) web.copy(performanceOptimization = it.page) else web,
                if (resources) export.copy(performanceOptimization = it.assets) else export
            )
        }
        if (indexed) {
            Column(Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap)) {
                WtaAdaptiveChoices(choices.map { it.title }, choices.indexOf(mode), enabled) { choose(choices[it]) }
            }
        } else {
            BrowserPolicyRow(Strings.performanceOptimization, mode, choices.map { it to it.title }, enabled, change = ::choose)
        }
        WtaReveal(resources && wtaSettingChildrenVisible(Strings.performanceOptimization, mode.assets)) {
            val editing = enabled && mode.assets
            WtaSectionDivider()
            Column(
                Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.Small),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
            ) {
                WtaOptionGrid(buildList {
                    add(WtaOption(Strings.perfCompressImages, config.compressImages, Icons.Outlined.PhotoSizeSelectLarge,
                        enabled = editing) { update(config.copy(compressImages = it)) })
                    if (webP) add(WtaOption(Strings.perfConvertWebP, config.compressImages && config.convertToWebP,
                        Icons.Outlined.Collections, enabled = editing && config.compressImages) {
                        update(config.copy(convertToWebP = it))
                    })
                }, if (webP) 2 else 1)
                val hint = if (webP && config.compressImages && config.convertToWebP) Strings.perfConvertWebPHint
                    else Strings.perfCompressImagesHint
                hint.ifDescriptionsShown()?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            WtaReveal(wtaSettingChildrenVisible(Strings.perfCompressImages, config.compressImages)) {
                val quality = config.imageQuality.coerceIn(1, 100)
                WtaSliderRow(
                    title = Strings.optimizedImageQuality,
                    value = quality.toFloat(), valueLabel = "$quality%", valueRange = 1f..100f,
                    enabled = editing && config.compressImages,
                    onValueChange = { update(config.copy(imageQuality = it.toInt())) },
                    presets = listOf("60%" to 60f, "80%" to 80f, "90%" to 90f, "100%" to 100f)
                )
            }
            if (code) {
                WtaSectionDivider()
                WtaOptionGrid(
                    listOf(
                        WtaOption(Strings.perfMinifyCode, config.minifyCode, Icons.Outlined.Code, enabled = editing) { update(config.copy(minifyCode = it)) },
                        WtaOption(Strings.perfMinifySvg, config.minifySvg, Icons.Outlined.Polyline, enabled = editing) { update(config.copy(minifySvg = it)) },
                        WtaOption(Strings.perfRemoveUnused, config.removeUnusedResources, Icons.Outlined.CleaningServices, enabled = editing) {
                            update(config.copy(removeUnusedResources = it))
                        }
                    ), 3, Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap)
                )
                if (config.removeUnusedResources) {
                    Strings.perfRemoveUnusedHint.ifDescriptionsShown()?.let {
                        Text(it, Modifier.padding(horizontal = WtaSpacing.RowHorizontal).padding(bottom = WtaSpacing.ContentGap),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
    if (indexed) {
        WtaSection(
            title = Strings.performanceOptimization, summary = mode.title, icon = Icons.Outlined.Speed,
            headerStyle = WtaSectionHeaderStyle.Quiet, collapsible = true, initiallyExpanded = false
        ) {
            Column { controls() }
        }
    } else {
        WtaSettingCard(contentPadding = PaddingValues(0.dp)) { controls() }
    }
}

@Composable
internal fun BrowserBridgeRows(web: WebViewConfig, enabled: Boolean, change: (WebViewConfig) -> Unit) {
    val off = BridgeAccess.OFF to Strings.screenAwakeOff
    val both = BridgeAccess.BOTH to Strings.bridgeAndWeb
    val choices = listOf(off, BridgeAccess.NATIVE to Strings.bridgeNativeOnly, both)
    WtaReveal(wtaSettingChildrenVisible(Strings.nativeBridgeTitle, web.enableNativeBridge)) {
        BrowserPolicyRow(
            Strings.nativeBridgeCapsClipboard, web.bridgeAccess(BridgeFeature.CLIPBOARD),
            choices, enabled && web.enableNativeBridge, Strings.bridgeAccessHint
        ) { change(web.withBridgeAccess(BridgeFeature.CLIPBOARD, it)) }
        WtaSectionDivider()
        BrowserPolicyRow(
            Strings.nativeBridgeCapsOrientation, web.bridgeAccess(BridgeFeature.ORIENTATION),
            choices, enabled && web.enableNativeBridge, Strings.orientationPolyfillDesc
        ) { change(web.withBridgeAccess(BridgeFeature.ORIENTATION, it)) }
        WtaSectionDivider()
    }
    BrowserPolicyRow(
        Strings.nativeBridgeCapsPrint, web.bridgeAccess(BridgeFeature.PRINT),
        buildList {
            add(off)
            add(BridgeAccess.WEB to Strings.bridgeWebOnly)
            if (web.enableNativeBridge) add(both)
        }, enabled, Strings.enablePrintBridgeDesc
    ) { change(web.withBridgeAccess(BridgeFeature.PRINT, it)) }
}

@Composable
internal fun VideoFullscreenRows(
    web: WebViewConfig, enabled: Boolean, statusBar: Boolean, change: (WebViewConfig) -> Unit
) {
    BrowserPolicyRow<FullscreenVideoOrientation?>(
        Strings.fullscreenVideoSetting, web.fullscreenVideoOrientation.takeIf { web.fullscreenEnabled },
        listOf(
            null to Strings.screenAwakeOff,
            FullscreenVideoOrientation.KEEP_CURRENT to Strings.videoKeepOrientation,
            FullscreenVideoOrientation.AUTO_SENSOR_LANDSCAPE to Strings.videoAutoLandscape,
            FullscreenVideoOrientation.FORCE_LANDSCAPE to Strings.videoFixedLandscape
        ), enabled
    ) { mode ->
        change(web.copy(fullscreenEnabled = mode != null, fullscreenVideoOrientation = mode ?: web.fullscreenVideoOrientation))
    }
    WtaReveal(statusBar && wtaSettingChildrenVisible(Strings.fullscreenVideoSetting, web.fullscreenEnabled)) {
        WtaToggleRow(
            title = Strings.hideStatusBarInVideoFullscreenTitle,
            subtitle = Strings.hideStatusBarInVideoFullscreenDesc.ifDescriptionsShown(),
            enabled = enabled && web.fullscreenEnabled,
            checked = web.fullscreenEnabled && web.hideStatusBarInVideoFullscreen,
            onCheckedChange = { change(web.copy(hideStatusBarInVideoFullscreen = it)) }
        )
    }
}

@Composable
internal fun VolumeKeyRow(web: WebViewConfig, enabled: Boolean, desktop: Boolean, change: (WebViewConfig) -> Unit) {
    BrowserPolicyRow(
        Strings.volumeKeyRouting, web.volumeKeyMode, listOf(
            VolumeKeyMode.SYSTEM to Strings.volumeSystemOnly,
            VolumeKeyMode.BOTH to Strings.volumeSystemPage,
            VolumeKeyMode.PAGE to Strings.playbackPage
        ), enabled, if (desktop) Strings.volumeDesktopHint else Strings.forwardVolumeKeysHint
    ) { change(web.withVolumeKeyMode(it)) }
}

@Composable
internal fun ShareReceiveRows(web: WebViewConfig, enabled: Boolean, desktop: Boolean, change: (WebViewConfig) -> Unit) {
    BrowserPolicyRow(
        Strings.receiveShare, web.incomingShare, listOf(
            IncomingShare.OFF to Strings.screenAwakeOff,
            IncomingShare.IMAGES to Strings.image,
            IncomingShare.TEXT to Strings.shareTextLinks,
            IncomingShare.BOTH to Strings.shareAllTypes
        ), enabled, if (desktop) Strings.shareDesktopInput else Strings.receiveShareHint
    ) { change(web.withIncomingShare(it)) }
    WtaSectionDivider()
    WtaToggleRow(
        title = Strings.openWithTitle,
        subtitle = Strings.openWithHint.ifDescriptionsShown(),
        checked = web.openWithEnabled,
        enabled = enabled,
        onCheckedChange = { change(web.copy(openWithEnabled = it)) }
    )
    if (!web.hasIncomingContent && !wtaSettingRequested(Strings.receiveShareDeliveryMode)) return
    val active = enabled && web.hasIncomingContent
    val hint = buildList {
        add(when (web.shareDeliveryMode) {
            ShareDeliveryMode.JS_EVENT -> Strings.receiveShareModeEventHint
            ShareDeliveryMode.FILE_CHOOSER_PREFILL -> Strings.receiveShareModeChooserHint
            ShareDeliveryMode.BOTH -> Strings.receiveShareModeBothHint
        })
        if (web.prefillsFileChooser) {
            if (web.receiveShareText) add(Strings.shareTextFileHint)
            add(Strings.receiveShareCaveat)
        }
    }.joinToString("\n")
    WtaSectionDivider()
    BrowserPolicyRow(
        Strings.receiveShareDeliveryMode, web.shareDeliveryMode, listOf(
            ShareDeliveryMode.JS_EVENT to Strings.receiveShareModeEvent,
            ShareDeliveryMode.FILE_CHOOSER_PREFILL to Strings.receiveShareModeChooser,
            ShareDeliveryMode.BOTH to Strings.receiveShareModeBoth
        ), active, hint
    ) { change(web.copy(shareDeliveryMode = it)) }
    val prompt = web.prefillsFileChooser || desktop && web.openWithEnabled
    val deliveryOptions = buildList {
        WtaReveal(prompt || wtaSettingRequested(Strings.receiveSharePromptBeforeUse)) {
            add(WtaOption(Strings.receiveSharePromptBeforeUse, prompt && web.sharePromptBeforeUse,
                enabled = active && prompt) { change(web.copy(sharePromptBeforeUse = it)) })
        }
        WtaReveal(web.prefillsFileChooser || wtaSettingRequested(Strings.receiveShareShowToast)) {
            add(WtaOption(Strings.receiveShareShowToast, web.prefillsFileChooser && web.shareShowReceivedToast,
                enabled = active && web.prefillsFileChooser) { change(web.copy(shareShowReceivedToast = it)) })
        }
    }
    WtaOptionGrid(deliveryOptions, 2, Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap))
}
