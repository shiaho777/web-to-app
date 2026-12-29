package com.webtoapp.ui.viewmodel

import com.webtoapp.data.model.unifyBrowserContent
import com.webtoapp.data.model.withoutLegacyNotifications
import com.webtoapp.data.model.withSmartNotifications
import com.webtoapp.data.model.hasToolbarControls
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.Stable
import com.webtoapp.core.announcement.enabledAnnouncement
import com.webtoapp.core.activation.ActivationCode
import com.webtoapp.core.appearance.DeviceDisguiseConfig
import com.webtoapp.data.model.ActivationDialogConfig
import com.webtoapp.data.model.Announcement
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.withRuntimePermissionsSyncedFromFeatures
import com.webtoapp.data.model.supportsNotificationDiscovery
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.AutoStartConfig
import com.webtoapp.data.model.BgmConfig
import com.webtoapp.data.model.HtmlConfig
import com.webtoapp.data.model.MediaConfig
import com.webtoapp.data.model.SplashConfig
import com.webtoapp.data.model.TranslateConfig
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.WebViewConfig

@Stable
data class EditState(
    val name: String = "",
    val url: String = "",
    val iconUri: Uri? = null,
    val savedIconPath: String? = null,
    val iconBitmap: Bitmap? = null,
    val appType: AppType = AppType.WEB,
    val mediaConfig: MediaConfig? = null,
    val htmlConfig: HtmlConfig? = null,
    val activationEnabled: Boolean = false,
    val activationCodeList: List<ActivationCode> = emptyList(),
    val activationRequireEveryTime: Boolean = false,
    val activationDialogConfig: ActivationDialogConfig = ActivationDialogConfig(),
    val activationRemoteConfig: com.webtoapp.data.model.RemoteActivationConfig? = null,
    val announcementEnabled: Boolean = false,
    val announcement: Announcement = Announcement(),
    val adBlockEnabled: Boolean = false,
    val adBlockRules: List<String> = emptyList(),
    val adBlockSubscriptions: List<String> = emptyList(),
    val webViewConfig: WebViewConfig = WebViewConfig(),
    val splashEnabled: Boolean = false,
    val splashConfig: SplashConfig = SplashConfig(),
    val splashMediaUri: Uri? = null,
    val savedSplashPath: String? = null,
    val bgmEnabled: Boolean = false,
    val bgmConfig: BgmConfig = BgmConfig(),
    val apkExportConfig: ApkExportConfig = ApkExportConfig(),
    val themeType: String = "AURORA",
    val translateEnabled: Boolean = false,
    val translateConfig: TranslateConfig = TranslateConfig(),
    val pluginsEnabled: Boolean = false,
    val pluginIds: Set<String> = emptySet(),
    val autoStartConfig: AutoStartConfig? = null,
    val deviceDisguiseConfig: DeviceDisguiseConfig = DeviceDisguiseConfig(),
)

fun WebApp.toEditState(): EditState {
    val synced = unifyBrowserContent().withRuntimePermissionsSyncedFromFeatures()
    return EditState(
        name = synced.name,
        url = synced.url,
        iconUri = synced.iconPath?.let(Uri::parse),
        savedIconPath = synced.iconPath,
        appType = synced.appType,
        mediaConfig = synced.mediaConfig,
        htmlConfig = synced.htmlConfig,
        activationEnabled = synced.activationEnabled,
        activationCodeList = synced.activationCodeList,
        activationRequireEveryTime = synced.activationRequireEveryTime,
        activationDialogConfig = synced.activationDialogConfig ?: ActivationDialogConfig(),
        activationRemoteConfig = synced.activationRemoteConfig,
        announcementEnabled = synced.enabledAnnouncement != null,
        announcement = synced.announcement?.copy(enabled = true) ?: Announcement(),
        adBlockEnabled = synced.adBlockEnabled,
        adBlockRules = synced.adBlockRules,
        adBlockSubscriptions = synced.adBlockSubscriptions,
        webViewConfig = synced.webViewConfig,
        splashEnabled = synced.splashEnabled,
        splashConfig = synced.splashConfig ?: SplashConfig(),
        splashMediaUri = synced.splashConfig?.mediaPath?.let(Uri::parse),
        savedSplashPath = synced.splashConfig?.mediaPath,
        bgmEnabled = synced.bgmEnabled,
        bgmConfig = synced.bgmConfig ?: BgmConfig(),
        apkExportConfig = synced.apkExportConfig ?: ApkExportConfig(),
        themeType = synced.themeType,
        translateEnabled = synced.translateEnabled,
        translateConfig = synced.translateConfig ?: TranslateConfig(),
        pluginsEnabled = synced.pluginsEnabled,
        pluginIds = synced.pluginIds.toSet(),
        autoStartConfig = synced.autoStartConfig,
        deviceDisguiseConfig = synced.deviceDisguiseConfig ?: DeviceDisguiseConfig(),
    )
}

fun EditState.withRuntimePermissionsSyncedFromFeatures(): EditState {
    val web = webViewConfig.withoutLegacyNotifications()
    val syncedExport = apkExportConfig.withSmartNotifications(webViewConfig).withRuntimePermissionsSyncedFromFeatures(
        webViewConfig = web,
        autoStartConfig = autoStartConfig,
        bgmEnabled = bgmEnabled,
        notificationDiscovery = supportsNotificationDiscovery(appType, url)
    )
    return if (web === webViewConfig && syncedExport == apkExportConfig) {
        this
    } else {
        copy(webViewConfig = web, apkExportConfig = syncedExport)
    }
}


fun WebViewConfig.withBrowserToolbarEnabled(enabled: Boolean): WebViewConfig {
    if (!enabled) return copy(
        browserToolbarEnabled = false,
        showFloatingBackButton = showFloatingBackButton && !(browserToolbarEnabled && toolbarShowBack)
    )
    val controls = copy(browserToolbarEnabled = true, toolbarShowBack = toolbarShowBack && !showFloatingBackButton)
    if (controls.hasToolbarControls) return controls
    return copy(
        browserToolbarEnabled = true,
        toolbarShowTitle = true,
        toolbarShowUrl = true,
        toolbarShowBack = !showFloatingBackButton,
        toolbarShowForward = true,
        toolbarShowRefresh = true,
        toolbarShowConsole = true,
        toolbarShowFind = true
    )
}

fun EditState.hasPreviewableContent(): Boolean = when (appType) {
    AppType.WEB -> url.isNotBlank()
    AppType.HTML, AppType.FRONTEND -> htmlConfig?.files?.isNotEmpty() == true
    AppType.IMAGE, AppType.VIDEO -> url.isNotBlank()
    else -> true
}
