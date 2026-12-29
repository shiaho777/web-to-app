package com.webtoapp.ui.viewmodel

import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.withBrowserContent
import com.webtoapp.data.model.ActivationDialogConfig
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.isMeaningful

data class DraftBuildOverrides(
    val appNameFallback: String? = null,
    val categoryId: Long? = null,
)

data class DraftBuildPayload(
    val normalizedUrl: String,
    val iconPath: String?,
    val appType: com.webtoapp.data.model.AppType,
    val mediaConfig: com.webtoapp.data.model.MediaConfig?,
    val htmlConfig: com.webtoapp.data.model.HtmlConfig?,
    val splashConfig: com.webtoapp.data.model.SplashConfig?,
    val bgmConfig: com.webtoapp.data.model.BgmConfig?,
    val apkExportConfig: ApkExportConfig?,
    val translateConfig: com.webtoapp.data.model.TranslateConfig?,
    val currentThemeType: String,
    val externalizedWebViewConfig: com.webtoapp.data.model.WebViewConfig,
    val pluginIds: List<String>,
)

private fun ActivationDialogConfig?.normalize(): ActivationDialogConfig? {
    val config = this ?: return null
    return if (
        config.title.isBlank() &&
        config.subtitle.isBlank() &&
        config.inputLabel.isBlank() &&
        config.buttonText.isBlank()
    ) {
        null
    } else {
        config
    }
}

private fun com.webtoapp.data.model.RemoteActivationConfig?.normalize(): com.webtoapp.data.model.RemoteActivationConfig? {
    val config = this ?: return null
    return if (!config.enabled && config.verifyUrl.isBlank() && config.publicKeyBase64.isBlank()) {
        null
    } else {
        config
    }
}

fun EditState.toDraftPayload(
    normalizedUrl: String,
    iconPath: String?,
    pluginIds: Set<String>,
    currentThemeType: String,
    externalizedWebViewConfig: com.webtoapp.data.model.WebViewConfig,
): DraftBuildPayload {
    val resolvedSplashConfig = if (splashEnabled && savedSplashPath != null) {
        splashConfig.copy(mediaPath = savedSplashPath)
    } else {
        null
    }

    val resolvedBgmConfig = if (bgmEnabled && bgmConfig.playlist.isNotEmpty()) {
        bgmConfig
    } else {
        null
    }

    val resolvedApkExportConfig = apkExportConfig.takeIf { it.isMeaningful() }
    val resolvedTranslateConfig = translateConfig.takeIf { translateEnabled }

    return DraftBuildPayload(
        normalizedUrl = normalizedUrl,
        iconPath = iconPath,
        appType = appType,
        mediaConfig = mediaConfig,
        htmlConfig = if (appType == AppType.HTML || appType == AppType.FRONTEND) {
            htmlConfig?.withBrowserContent(externalizedWebViewConfig)
        } else htmlConfig,
        splashConfig = resolvedSplashConfig,
        bgmConfig = resolvedBgmConfig,
        apkExportConfig = resolvedApkExportConfig,
        translateConfig = resolvedTranslateConfig,
        currentThemeType = currentThemeType,
        externalizedWebViewConfig = externalizedWebViewConfig,
        pluginIds = pluginIds.toList(),
    )
}

fun WebApp?.applyDraft(
    editState: EditState,
    payload: DraftBuildPayload,
    overrides: DraftBuildOverrides = DraftBuildOverrides(),
): WebApp {
    val resolvedName = editState.name.ifBlank {
        overrides.appNameFallback ?: this?.name.orEmpty()
    }
    val resolvedActivationDialogConfig = editState.activationDialogConfig.normalize()
    val resolvedRemoteActivationConfig = editState.activationRemoteConfig.normalize()
    return this?.copy(
        name = resolvedName,
        url = payload.normalizedUrl,
        iconPath = payload.iconPath,
        appType = payload.appType,
        mediaConfig = payload.mediaConfig,
        htmlConfig = payload.htmlConfig,
        activationEnabled = editState.activationEnabled,
        activationCodeList = editState.activationCodeList,
        activationRequireEveryTime = editState.activationRequireEveryTime,
        activationDialogConfig = resolvedActivationDialogConfig,
        activationRemoteConfig = resolvedRemoteActivationConfig,
        announcementEnabled = editState.announcementEnabled,
        announcement = editState.announcement,
        adBlockEnabled = editState.adBlockEnabled,
        adBlockRules = editState.adBlockRules,
        adBlockSubscriptions = editState.adBlockSubscriptions,
        webViewConfig = payload.externalizedWebViewConfig,
        splashEnabled = editState.splashEnabled,
        splashConfig = payload.splashConfig,
        bgmEnabled = editState.bgmEnabled,
        bgmConfig = payload.bgmConfig,
        apkExportConfig = payload.apkExportConfig,
        themeType = payload.currentThemeType,
        translateEnabled = editState.translateEnabled,
        translateConfig = payload.translateConfig,
        pluginIds = payload.pluginIds,
        pluginsEnabled = editState.pluginsEnabled,
        autoStartConfig = editState.autoStartConfig,
        deviceDisguiseConfig = editState.deviceDisguiseConfig,
    ) ?: WebApp(
        name = resolvedName,
        url = payload.normalizedUrl,
        iconPath = payload.iconPath,
        appType = payload.appType,
        mediaConfig = payload.mediaConfig,
        htmlConfig = payload.htmlConfig,
        activationEnabled = editState.activationEnabled,
        activationCodeList = editState.activationCodeList,
        activationRequireEveryTime = editState.activationRequireEveryTime,
        activationDialogConfig = resolvedActivationDialogConfig,
        activationRemoteConfig = resolvedRemoteActivationConfig,
        announcementEnabled = editState.announcementEnabled,
        announcement = editState.announcement,
        adBlockEnabled = editState.adBlockEnabled,
        adBlockRules = editState.adBlockRules,
        adBlockSubscriptions = editState.adBlockSubscriptions,
        webViewConfig = payload.externalizedWebViewConfig,
        splashEnabled = editState.splashEnabled,
        splashConfig = payload.splashConfig,
        bgmEnabled = editState.bgmEnabled,
        bgmConfig = payload.bgmConfig,
        apkExportConfig = payload.apkExportConfig,
        themeType = payload.currentThemeType,
        translateEnabled = editState.translateEnabled,
        translateConfig = payload.translateConfig,
        pluginIds = payload.pluginIds,
        pluginsEnabled = editState.pluginsEnabled,
        autoStartConfig = editState.autoStartConfig,
        deviceDisguiseConfig = editState.deviceDisguiseConfig,
        categoryId = overrides.categoryId,
    )
}
