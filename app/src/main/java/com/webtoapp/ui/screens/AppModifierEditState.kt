package com.webtoapp.ui.screens

import android.net.Uri
import androidx.compose.runtime.Stable
import com.webtoapp.core.activation.ActivationCode
import com.webtoapp.core.activation.ActivationCertPin
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.RemoteActivationTrustMode
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import com.webtoapp.core.appmodifier.AppModifyConfig
import com.webtoapp.core.appmodifier.InstalledAppInfo
import com.webtoapp.data.model.ActivationDialogConfig
import com.webtoapp.data.model.Announcement
import com.webtoapp.data.model.SplashConfig

@Stable
data class AppModifierEditState(
    val newAppName: String = "",
    val newPackageName: String = "",
    val newIconPath: String? = null,

    val splashEnabled: Boolean = false,
    val splashConfig: SplashConfig = SplashConfig(),

    val splashMediaUri: Uri? = null,

    val activationEnabled: Boolean = false,
    val activationCodes: List<ActivationCode> = emptyList(),
    val activationRequireEveryTime: Boolean = false,
    val activationDialogConfig: ActivationDialogConfig = ActivationDialogConfig(),
    val activationRemoteConfig: com.webtoapp.data.model.RemoteActivationConfig = com.webtoapp.data.model.RemoteActivationConfig(),

    val announcementEnabled: Boolean = false,
    val announcement: Announcement = Announcement()
) {
    internal val hasShortcutOptions: Boolean
        get() = newIconPath != null || activationEnabled || announcementEnabled || splashEnabled

    internal fun shortcutProblem(): String? {
        val remote = activationRemoteConfig
        return when {
            activationEnabled && !remote.enabled && activationCodes.isEmpty() -> Strings.modifierNeedCode
            activationEnabled && remote.enabled && remote.verifyUrl.toHttpUrlOrNull()?.isHttps != true ->
                Strings.remoteActivationInsecureUrl
            activationEnabled && remote.enabled && remote.publicKeyBase64.isBlank() ->
                Strings.remoteActivationPublicKeySupporting
            activationEnabled && remote.enabled && remote.encryptUrl && remote.aesKeyBase64.isBlank() ->
                Strings.remoteActivationEncryptUrlNeedsKey
            activationEnabled && remote.enabled && remote.trustMode == RemoteActivationTrustMode.PINNED &&
                ActivationCertPin.validatePinnedConfig(remote.verifyUrl, remote.pinnedCertificate, remote.pinnedCertHost) != null ->
                Strings.remoteActivationPinInvalid
            announcementEnabled && announcement.title.isBlank() -> Strings.modifierNeedTitle
            splashEnabled && splashConfig.mediaPath.isNullOrBlank() -> Strings.modifierNeedMedia
            else -> null
        }
    }

    fun toConfig(originalApp: InstalledAppInfo, clone: Boolean): AppModifyConfig {
        if (clone) return AppModifyConfig(
            originalApp = originalApp,
            newAppName = newAppName.trim(),
            newPackageName = newPackageName.trim()
        )
        return AppModifyConfig(
            originalApp = originalApp,
            newAppName = newAppName.trim(),
            newIconPath = newIconPath,
            splashEnabled = splashEnabled,
            splashConfig = splashConfig,
            activationEnabled = activationEnabled,
            activationCodes = activationCodes,
            activationRequireEveryTime = activationRequireEveryTime,
            activationDialogConfig = activationDialogConfig,
            activationRemoteConfig = activationRemoteConfig,
            announcementEnabled = announcementEnabled,
            announcement = announcement
        )
    }
}
