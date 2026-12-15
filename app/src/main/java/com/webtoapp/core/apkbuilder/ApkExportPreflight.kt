package com.webtoapp.core.apkbuilder

import android.content.Context
import com.webtoapp.core.host.AdvancedAppTypes
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.WebApp

data class ApkExportPreflightReport(
    val issues: List<ApkExportPreflightIssue>
) {
    val errors: List<ApkExportPreflightIssue> get() = issues.filter { it.severity == ApkExportPreflightSeverity.Error }
    val warnings: List<ApkExportPreflightIssue> get() = issues.filter { it.severity == ApkExportPreflightSeverity.Warning }
    val hasErrors: Boolean get() = errors.isNotEmpty()
    val passed: Boolean get() = !hasErrors
}

data class ApkExportPreflightIssue(
    val severity: ApkExportPreflightSeverity,
    val key: String,
    val title: String,
    val message: String,
    val path: String? = null
) {
    fun summary(): String {
        val location = path?.takeIf { it.isNotBlank() }?.let { " [$it]" }.orEmpty()
        return "$key: $title - $message$location"
    }
}

enum class ApkExportPreflightSeverity {
    Error,
    Warning
}

internal fun remoteMediaReference(source: WebApp): String? {
    if (source.appType != AppType.IMAGE && source.appType != AppType.VIDEO) return null
    val mediaRef = source.mediaConfig?.mediaPath?.takeIf { it.isNotBlank() }
        ?: source.url.takeIf { it.isNotBlank() }
        ?: return null
    return mediaRef.takeIf { it.startsWith("http://") || it.startsWith("https://") }
}

object ApkExportPreflight {

    fun check(context: Context, webApp: WebApp): ApkExportPreflightReport {
        val issues = mutableListOf<ApkExportPreflightIssue>()
        if (!AdvancedAppTypes.isUsable(context, webApp.appType)) {
            issues += ApkExportPreflightIssue(
                severity = ApkExportPreflightSeverity.Error,
                key = "advanced_features_off",
                title = Strings.advancedFeatures,
                message = Strings.advancedFeaturesOff,
            )
        }
        val inputPreflight = BuildInputPreflight.check(webApp.toBuildInputPreflightRequest(context))

        inputPreflight.issues.forEach { issue ->
            issues += ApkExportPreflightIssue(
                severity = ApkExportPreflightSeverity.Error,
                key = issue.key,
                title = issue.title(),
                message = issue.message,
                path = issue.path
            )
        }

        issues.addGeneralWarnings(webApp)
        issues.addNetworkTrustWarnings(webApp)
        issues.addMultiWebRemoteMediaWarnings(webApp)

        return ApkExportPreflightReport(issues)
    }

    private fun MutableList<ApkExportPreflightIssue>.addMultiWebRemoteMediaWarnings(webApp: WebApp) {
        if (webApp.appType != AppType.MULTI_WEB) return
        val sites = webApp.multiWebConfig?.sites.orEmpty().filter { it.enabled && it.sourceAppId > 0 }
        if (sites.isEmpty()) return
        val repo = try {
            org.koin.java.KoinJavaComponent.get<com.webtoapp.data.repository.WebAppRepository>(
                com.webtoapp.data.repository.WebAppRepository::class.java
            )
        } catch (_: Exception) {
            return
        }
        sites.forEachIndexed { index, site ->
            val source = try {
                kotlinx.coroutines.runBlocking { repo.getWebApp(site.sourceAppId) }
            } catch (_: Exception) {
                null
            } ?: return@forEachIndexed
            val mediaRef = remoteMediaReference(source) ?: return@forEachIndexed
            add(
                ApkExportPreflightIssue(
                    severity = ApkExportPreflightSeverity.Warning,
                    key = "multiWebSites[$index].remoteMedia",
                    title = Strings.preflightRuntimeProjectIssue,
                    message = "Multi-web site \"${site.name}\" streams its ${source.appType.name.lowercase()} from a remote URL. " +
                        "The media is not embedded in the APK and requires a network connection at runtime.",
                    path = mediaRef
                )
            )
        }
    }

    fun WebApp.toBuildInputPreflightRequest(context: Context): BuildInputPreflightRequest =
        ApkBuildInputs(context, this).preflight()

    private fun MutableList<ApkExportPreflightIssue>.addGeneralWarnings(webApp: WebApp) {
        if (ApkBuilder.customPackageName(webApp) == null && webApp.packageName.isNullOrBlank()) {
            add(
                ApkExportPreflightIssue(
                    severity = ApkExportPreflightSeverity.Warning,
                    key = "packageName",
                    title = Strings.preflightPackageAutoTitle,
                    message = Strings.preflightPackageAutoMessage
                )
            )
        }

        if (webApp.iconPath.isNullOrBlank()) {
            add(
                ApkExportPreflightIssue(
                    severity = ApkExportPreflightSeverity.Warning,
                    key = "icon",
                    title = Strings.preflightIconMissingTitle,
                    message = Strings.preflightIconMissingMessage
                )
            )
        }

        val runtimePermissions = webApp.apkExportConfig?.runtimePermissions
        if (runtimePermissions?.systemAlertWindow == true) {
            add(
                ApkExportPreflightIssue(
                    severity = ApkExportPreflightSeverity.Warning,
                    key = "permission.systemAlertWindow",
                    title = Strings.preflightOverlayPermissionTitle,
                    message = Strings.preflightOverlayPermissionMessage
                )
            )
        }
    }

    private fun MutableList<ApkExportPreflightIssue>.addNetworkTrustWarnings(webApp: WebApp) {
        val networkTrust = webApp.apkExportConfig?.networkTrustConfig ?: return
        val trustUserCa = networkTrust.trustUserCa && !webApp.webViewConfig.antiCapture
        if (!networkTrust.trustSystemCa && !trustUserCa && networkTrust.customCaCertificates.isEmpty()) {
            add(
                ApkExportPreflightIssue(
                    severity = ApkExportPreflightSeverity.Error,
                    key = "networkTrust",
                    title = Strings.preflightNoCaAnchorTitle,
                    message = Strings.preflightNoCaAnchorMessage
                )
            )
        }

        if (networkTrust.cleartextTrafficPermitted) {
            add(
                ApkExportPreflightIssue(
                    severity = ApkExportPreflightSeverity.Warning,
                    key = "network.cleartext",
                    title = Strings.preflightCleartextTitle,
                    message = Strings.preflightCleartextMessage
                )
            )
        }
    }

    private fun BuildInputIssue.title(): String {
        return when {
            key.startsWith("customCa") -> Strings.preflightCustomCaUnavailable
            key.startsWith("htmlEntryFile") -> Strings.preflightEntryFileIssue
            key.startsWith("htmlFiles") -> Strings.preflightHtmlFileIssue
            key.startsWith("galleryItems") -> Strings.preflightGalleryIssue
            key.startsWith("multiWebSites") || key == "multiWebProjectDir" -> Strings.preflightRuntimeProjectIssue
            key.endsWith("ProjectDir") -> Strings.preflightRuntimeProjectIssue
            key == "mediaContentPath" -> Strings.preflightMediaFileIssue
            else -> Strings.preflightInputIssue
        }
    }
}
