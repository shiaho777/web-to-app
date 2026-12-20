package com.webtoapp.ui.screens

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.webtoapp.core.apkbuilder.ApkBuilder
import com.webtoapp.core.apkbuilder.ApkExportPreflight
import com.webtoapp.core.apkbuilder.BuildHistoryEntry
import com.webtoapp.core.apkbuilder.BuildResult
import com.webtoapp.core.apkbuilder.ExportRuntimeEnsure
import com.webtoapp.core.host.files.DocumentSource
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.notification.NotificationFcmManager
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.NotificationType
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.forBrowserLaunch
import com.webtoapp.data.model.withRuntimePermissionsSyncedFromFeatures
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun ApkExportConfig.notificationWarning(): String? {
    if (!notificationEnabled) return null
    val config = notificationConfig
    val missing = when (config.type) {
        NotificationType.NONE -> return Strings.notificationSelectChannel
        NotificationType.WEB_API -> return null
        NotificationType.POLLING -> if (config.pollUrl.isBlank()) Strings.notificationPollUrl else return null
        NotificationType.WEBSOCKET -> if (config.wsUrl.isBlank()) Strings.notificationWsUrl else return null
        NotificationType.FCM -> {
            val resolved = NotificationFcmManager.resolveConfig(NotificationFcmManager.FcmConfig(
                projectId = config.fcmProjectId,
                applicationId = config.fcmApplicationId,
                apiKey = config.fcmApiKey,
                senderId = config.fcmSenderId,
                googleServicesJson = config.fcmGoogleServicesJson
            ))
            when {
                resolved.projectId.isBlank() -> Strings.notificationFcmProjectId
                resolved.applicationId.isBlank() -> Strings.notificationFcmApplicationId
                resolved.apiKey.isBlank() -> Strings.notificationFcmApiKey
                resolved.senderId.isBlank() -> Strings.notificationFcmSenderId
                else -> return null
            }
        }
    }
    return Strings.notificationFieldMissing(missing)
}

internal fun WebApp.buildInput(config: ApkExportConfig): WebApp {
    val input = copy(apkExportConfig = config)
    return input.copy(
        updatedAt = 0L,
        packageName = ApkBuilder.resolvePackageName(input),
        apkExportConfig = config.copy(publishedPerAppSigning = null)
    )
}

internal class BuildOutput(
    val input: WebApp,
    val app: WebApp,
    val result: BuildResult.Success,
    val packageName: String?,
    val version: String?
) {
    val document = DocumentSource(result.apkFile)
    val size get() = document.bytes

    fun available(): Boolean = size > 0 && document.matchesFile()
}

internal class BuildHistoryItem(val entry: BuildHistoryEntry) {
    val snapshot = entry.apkPath?.let { DocumentSource(java.io.File(it)) }
        ?.takeIf { entry.apkExists && it.file.isFile }
    val document = snapshot?.takeIf { it.bytes > 0 }
}

internal sealed interface BuildStatus {
    class Waiting(val app: WebApp) : BuildStatus
    class Running(val app: WebApp, val percent: Int? = null) : BuildStatus
    class Complete(val output: BuildOutput) : BuildStatus
    class Failed(val report: BuildFailureReport, val showDetails: Boolean = true) : BuildStatus
}

internal class BuildSession : ViewModel() {
    var project by mutableStateOf<WebApp?>(null)
    var draft by mutableStateOf<ApkExportConfig?>(null)
    var status by mutableStateOf<BuildStatus?>(null)
        private set

    var startedAtNanos: Long = 0
        private set

    fun request(app: WebApp) {
        if (status !is BuildStatus.Running && status !is BuildStatus.Waiting) {
            startedAtNanos = System.nanoTime()
            status = BuildStatus.Waiting(app)
        }
    }

    fun fail(report: BuildFailureReport) {
        status = BuildStatus.Failed(report)
    }

    fun showFailure() {
        val failed = status as? BuildStatus.Failed ?: return
        status = BuildStatus.Failed(failed.report)
    }

    fun dismissFailure() {
        val failed = status as? BuildStatus.Failed ?: return
        status = BuildStatus.Failed(failed.report, showDetails = false)
    }

    fun invalidate(output: BuildOutput) {
        if ((status as? BuildStatus.Complete)?.output === output) status = null
    }

    fun run(build: suspend (WebApp, (Int) -> Unit) -> BuildStatus) {
        val request = status as? BuildStatus.Waiting ?: return
        status = BuildStatus.Running(request.app)
        viewModelScope.launch {
            try {
                val result = build(request.app) { value ->
                    val running = status as? BuildStatus.Running
                    if (running != null && isActive) {
                        val next = nextBuildPercent(running.percent, value)
                        if (next != running.percent) status = BuildStatus.Running(request.app, next)
                    }
                }
                ensureActive()
                status = result
            } catch (cancelled: CancellationException) {
                status = null
                throw cancelled
            } catch (error: Exception) {
                ensureActive()
                fail(buildActionFailureReport(
                    title = Strings.apkBuildFailed,
                    action = BuildFailureAction.BUILD_APK,
                    webApp = request.app,
                    summary = error.message ?: Strings.unknownError,
                    throwable = error
                ))
            }
        }
    }
}

internal fun WebApp.runtimeFailure(): String = when (appType) {
    AppType.PYTHON_APP -> Strings.pythonRuntimeDownloadFailed
    AppType.NODEJS_APP -> Strings.njsDownloadFailed
    AppType.PHP_APP -> Strings.phpRuntimeDownloadFailed
    AppType.WORDPRESS -> Strings.wpDownloadFailed
    else -> Strings.downloadFailed
}

internal val WebApp.usesExternalBrowser: Boolean
    get() = appType == AppType.WEB && webViewConfig.browserLaunch.external

internal val WebApp.needsCronet: Boolean
    get() = !usesExternalBrowser && (webViewConfig.forceHttp3 || webViewConfig.dnsConfig.echEffective)

internal suspend fun WebApp.ensureBuildRuntime(context: Context): Boolean =
    ExportRuntimeEnsure.ensure(context, appType, needsCronet, apkExportConfig?.architecture?.abiFilters)

internal fun WebApp.prepareBuild(context: Context): WebApp =
    ApkBuilder.withInstallAwareVersion(context, forBrowserLaunch().withRuntimePermissionsSyncedFromFeatures())

internal suspend fun buildOutput(
    context: Context,
    builder: ApkBuilder,
    request: WebApp,
    progress: (Int) -> Unit
): BuildStatus = withContext(Dispatchers.IO) {
    val app = request.prepareBuild(context)
    if (!app.ensureBuildRuntime(context)) {
        return@withContext BuildStatus.Failed(buildActionFailureReport(
            title = Strings.apkBuildFailed,
            action = BuildFailureAction.BUILD_APK,
            webApp = app,
            summary = app.runtimeFailure()
        ))
    }
    val preflight = ApkExportPreflight.check(context, app)
    if (preflight.hasErrors) {
        return@withContext BuildStatus.Failed(buildActionFailureReport(
            title = Strings.apkExportPreflightTitle,
            action = BuildFailureAction.EXPORT_PREFLIGHT,
            webApp = app,
            summary = Strings.apkExportPreflightBlocked.format(preflight.errors.size),
            preflight = preflight
        ))
    }
    val result = builder.buildApk(app, app.apkExportConfig?.forceFullRebuild == true) { p, _ -> progress(p) }
    when (result) {
        is BuildResult.Error -> BuildStatus.Failed(buildActionFailureReport(
            title = Strings.apkBuildFailed,
            action = BuildFailureAction.BUILD_APK,
            webApp = app,
            summary = result.message,
            logPath = result.logPath,
            diagnostic = result.diagnostic
        ))
        is BuildResult.Success -> {
            val info = context.packageManager.getPackageArchiveInfo(result.apkFile.absolutePath, 0)
            val version = info?.let { "${it.versionName.orEmpty()} (${androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(it)})" }
            val output = BuildOutput(
                request.buildInput(requireNotNull(request.apkExportConfig)), app, result,
                info?.packageName ?: result.packageName, version
            )
            if (output.available()) BuildStatus.Complete(output)
            else BuildStatus.Failed(buildActionFailureReport(
                title = Strings.apkBuildFailed,
                action = BuildFailureAction.BUILD_APK,
                webApp = app,
                summary = Strings.buildHistoryFileMissing,
                logPath = result.logPath
            ))
        }
    }
}
