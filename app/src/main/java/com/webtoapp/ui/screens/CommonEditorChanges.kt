package com.webtoapp.ui.screens

import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.ScreenAwakeMode
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.ui.viewmodel.EditState
import com.webtoapp.ui.viewmodel.withRuntimePermissionsSyncedFromFeatures

internal class CommonChange(
    val card: EditorConfigCard,
    val title: String,
    val detail: String?,
    val restore: EditState.(EditState) -> EditState
)

internal fun commonChanges(saved: EditState, draft: EditState): List<CommonChange> = buildList {
    fun group(
        card: EditorConfigCard,
        title: String,
        detail: String? = null,
        restore: EditState.(EditState) -> EditState
    ) {
        val restored = draft.restore(saved)
        if (restored != draft && restored.withRuntimePermissionsSyncedFromFeatures() != draft) {
            add(CommonChange(card, title, detail, restore))
        }
    }

    fun toggle(before: Boolean, after: Boolean): String? = when {
        before == after -> null
        after -> Strings.enabled
        else -> Strings.hostsSourceDisabled
    }

    group(EditorConfigCard.BASIC_INFO, Strings.labelAppName, draft.name.ifBlank { Strings.editorEmptyValue }) {
        copy(name = it.name)
    }
    group(EditorConfigCard.BASIC_INFO, Strings.labelUrl) { copy(url = it.url) }
    group(EditorConfigCard.BASIC_INFO, Strings.labelIcon) {
        copy(
            iconUri = it.iconUri, iconBitmap = it.iconBitmap, savedIconPath = it.savedIconPath,
            apkExportConfig = apkExportConfig.copy(
                iconBackgroundColor = it.apkExportConfig.iconBackgroundColor,
                preserveIconShape = it.apkExportConfig.preserveIconShape
            )
        )
    }

    val projections = mutableListOf<WebViewConfig.(WebViewConfig) -> WebViewConfig>()
    fun browser(
        card: EditorConfigCard,
        title: String,
        detail: String? = null,
        project: WebViewConfig.(WebViewConfig) -> WebViewConfig
    ) {
        projections.add(project)
        group(card, title, detail) { copy(webViewConfig = webViewConfig.project(it.webViewConfig)) }
    }

    val before = saved.webViewConfig
    val after = draft.webViewConfig
    browser(EditorConfigCard.BROWSER_TOOLBAR, Strings.browserToolbarLabel,
        toggle(before.browserToolbarEnabled, after.browserToolbarEnabled)) {
        copy(
            browserToolbarEnabled = it.browserToolbarEnabled, toolbarShowTitle = it.toolbarShowTitle,
            toolbarShowUrl = it.toolbarShowUrl, toolbarShowBack = it.toolbarShowBack,
            toolbarShowForward = it.toolbarShowForward, toolbarShowRefresh = it.toolbarShowRefresh,
            toolbarShowConsole = it.toolbarShowConsole, toolbarShowFind = it.toolbarShowFind
        )
    }
    browser(EditorConfigCard.FULLSCREEN, Strings.fullscreenMode, toggle(before.hideToolbar, after.hideToolbar)) {
        copy(
            hideToolbar = it.hideToolbar, showStatusBarInFullscreen = it.showStatusBarInFullscreen,
            showNavigationBarInFullscreen = it.showNavigationBarInFullscreen,
            displayCutoutMode = it.displayCutoutMode, statusBarHeightDp = it.statusBarHeightDp,
            statusBarColorMode = it.statusBarColorMode, statusBarColor = it.statusBarColor,
            statusBarDarkIcons = it.statusBarDarkIcons, statusBarBackgroundType = it.statusBarBackgroundType,
            statusBarBackgroundImage = it.statusBarBackgroundImage, statusBarBackgroundAlpha = it.statusBarBackgroundAlpha,
            statusBarColorModeDark = it.statusBarColorModeDark, statusBarColorDark = it.statusBarColorDark,
            statusBarDarkIconsDark = it.statusBarDarkIconsDark, statusBarBackgroundTypeDark = it.statusBarBackgroundTypeDark,
            statusBarBackgroundImageDark = it.statusBarBackgroundImageDark,
            statusBarBackgroundAlphaDark = it.statusBarBackgroundAlphaDark,
            fullscreenContentPaddingDp = it.fullscreenContentPaddingDp,
            fullscreenContentPaddingTopDp = it.fullscreenContentPaddingTopDp,
            fullscreenContentPaddingBottomDp = it.fullscreenContentPaddingBottomDp,
            fullscreenContentPaddingStartDp = it.fullscreenContentPaddingStartDp,
            fullscreenContentPaddingEndDp = it.fullscreenContentPaddingEndDp,
            receiveShareImages = it.receiveShareImages, receiveShareText = it.receiveShareText,
            shareDeliveryMode = it.shareDeliveryMode, sharePromptBeforeUse = it.sharePromptBeforeUse,
            shareShowReceivedToast = it.shareShowReceivedToast, openWithEnabled = it.openWithEnabled
        )
    }
    browser(EditorConfigCard.ORIENTATION, Strings.orientationModeLabel) {
        copy(landscapeMode = it.landscapeMode, orientationMode = it.orientationMode)
    }
    val awake = when (after.screenAwakeMode) {
        ScreenAwakeMode.OFF -> Strings.screenAwakeOff
        ScreenAwakeMode.ALWAYS -> Strings.screenAwakeAlways
        ScreenAwakeMode.TIMED -> Strings.screenAwakeTimed
    }
    browser(EditorConfigCard.KEEP_SCREEN_ON, Strings.keepScreenOnLabel, awake) {
        copy(keepScreenOn = it.keepScreenOn, screenBrightness = it.screenBrightness,
            screenAwakeMode = it.screenAwakeMode, screenAwakeTimeoutMinutes = it.screenAwakeTimeoutMinutes)
    }
    browser(EditorConfigCard.CONTROL_ACCENT, Strings.controlAccent,
        toggle(before.controlAccent.enabled || before.controlAccent.selectionEnabled,
            after.controlAccent.enabled || after.controlAccent.selectionEnabled)) {
        copy(controlAccent = it.controlAccent)
    }
    browser(EditorConfigCard.CONTROLLER, Strings.virtualController,
        toggle(before.virtualController.enabled, after.virtualController.enabled)) {
        copy(virtualController = it.virtualController)
    }
    browser(EditorConfigCard.FLOATING_WINDOW, Strings.floatingWindowTitle,
        toggle(before.floatingWindowConfig.enabled, after.floatingWindowConfig.enabled)) {
        copy(floatingWindowConfig = it.floatingWindowConfig)
    }
    browser(EditorConfigCard.LONG_PRESS_MENU, Strings.longPressMenuSettings) {
        copy(longPressMenuStyle = it.longPressMenuStyle, longPressMenuEnabled = it.longPressMenuEnabled,
            longPressHapticOnActionOnly = it.longPressHapticOnActionOnly)
    }
    group(EditorConfigCard.SPLASH, Strings.splashScreen, toggle(saved.splashEnabled, draft.splashEnabled)) {
        copy(splashEnabled = it.splashEnabled, splashConfig = it.splashConfig,
            splashMediaUri = it.splashMediaUri, savedSplashPath = it.savedSplashPath)
    }
    group(EditorConfigCard.MUSIC, Strings.bgmTitle, toggle(saved.bgmEnabled, draft.bgmEnabled)) {
        copy(bgmEnabled = it.bgmEnabled, bgmConfig = it.bgmConfig)
    }
    group(EditorConfigCard.ANNOUNCEMENT, Strings.popupAnnouncement, toggle(saved.announcementEnabled, draft.announcementEnabled)) {
        copy(announcementEnabled = it.announcementEnabled, announcement = it.announcement)
    }
    group(EditorConfigCard.TRANSLATION, Strings.autoTranslate, toggle(saved.translateEnabled, draft.translateEnabled)) {
        copy(translateEnabled = it.translateEnabled, translateConfig = it.translateConfig)
    }
    group(EditorConfigCard.PLUGINS, Strings.pluginsTitle, toggle(saved.pluginsEnabled, draft.pluginsEnabled)) {
        copy(pluginsEnabled = it.pluginsEnabled, pluginIds = it.pluginIds)
    }
    group(EditorConfigCard.AD_BLOCK, Strings.adBlocking, toggle(saved.adBlockEnabled, draft.adBlockEnabled)) {
        copy(adBlockEnabled = it.adBlockEnabled, adBlockRules = it.adBlockRules, adBlockSubscriptions = it.adBlockSubscriptions)
    }
    group(EditorConfigCard.ACTIVATION, Strings.activationCodeVerify, toggle(saved.activationEnabled, draft.activationEnabled)) {
        copy(activationEnabled = it.activationEnabled, activationCodeList = it.activationCodeList,
            activationRequireEveryTime = it.activationRequireEveryTime, activationDialogConfig = it.activationDialogConfig,
            activationRemoteConfig = it.activationRemoteConfig)
    }
    browser(EditorConfigCard.DNS, Strings.dnsConfigTitle) { copy(dnsMode = it.dnsMode, dnsConfig = it.dnsConfig) }
    group(EditorConfigCard.DEVICE_DISGUISE, Strings.deviceDisguiseTitle) { copy(deviceDisguiseConfig = it.deviceDisguiseConfig) }
    group(EditorConfigCard.AUTO_START, Strings.autoStartSettings) { copy(autoStartConfig = it.autoStartConfig) }
    group(EditorConfigCard.BROWSER_ADVANCED, Strings.editorOtherBrowser) { baseline ->
        copy(webViewConfig = projections.fold(baseline.webViewConfig) { config, project -> config.project(webViewConfig) })
    }
    group(EditorConfigCard.EXPORT, Strings.apkExportConfig) {
        copy(apkExportConfig = it.apkExportConfig.copy(
            iconBackgroundColor = apkExportConfig.iconBackgroundColor, preserveIconShape = apkExportConfig.preserveIconShape
        ))
    }
}
