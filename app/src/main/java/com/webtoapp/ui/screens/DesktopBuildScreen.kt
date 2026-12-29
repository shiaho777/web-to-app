package com.webtoapp.ui.screens

import com.webtoapp.core.privacy.IsolationConfig
import com.webtoapp.data.model.ApkRuntimePermissions
import com.webtoapp.data.model.backButtonPosition
import com.webtoapp.data.model.withProjectBrowser
import com.webtoapp.data.model.SharedBrowserSettings
import com.webtoapp.data.model.sharedBrowserSettings
import com.webtoapp.data.model.NotificationAccess
import com.webtoapp.data.model.notificationAccess
import com.webtoapp.data.model.withNotificationAccess
import com.webtoapp.ui.components.BackgroundRunConfigCard
import com.webtoapp.data.dao.withSharedBuildOptions
import com.webtoapp.data.model.playbackMode
import android.app.Application
import android.os.Build
import com.webtoapp.core.desktopbuilder.DesktopGodot
import com.webtoapp.core.desktopbuilder.DesktopNativeExtensions
import com.webtoapp.core.shell.GodotAndroidRuntime
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.webtoapp.core.desktopbuilder.DesktopExporter
import com.webtoapp.core.desktopbuilder.DesktopInputs
import com.webtoapp.core.desktopbuilder.DesktopProject
import com.webtoapp.core.desktopbuilder.DesktopTarget
import com.webtoapp.core.desktopbuilder.TemplateDownloadFailure
import com.webtoapp.core.desktopbuilder.TemplateProgress
import com.webtoapp.core.desktopbuilder.TemplateState
import com.webtoapp.core.host.files.DocumentSource
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.i18n.AppLanguage
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.WebApp
import com.webtoapp.ui.components.WtaAppIcon
import com.webtoapp.ui.components.formatFileSize
import com.webtoapp.ui.design.*
import com.webtoapp.ui.screens.files.rememberDocumentSaver
import com.webtoapp.ui.screens.files.sendFiles
import com.webtoapp.ui.theme.LocalShowDescriptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal class DesktopBuildSession(app: Application) : AndroidViewModel(app) {
    val exporter = DesktopExporter(app)
    val defaults = ApkExportConfig(isolationConfig = IsolationConfig.DISABLED)
    var edits by mutableStateOf<WebApp?>(null)
    var selectedEngine by mutableStateOf<String?>(null)
    var target by mutableStateOf(DesktopTarget.WINDOWS_X64)
    var automatic by mutableStateOf(true)
    var inputs by mutableStateOf<DesktopInputs?>(null)
    var encryptionSource by mutableStateOf<com.webtoapp.data.model.ApkEncryptionConfig?>(null)
    val archives = mutableStateMapOf<DesktopTarget, android.net.Uri>()
    var progress by mutableStateOf<String?>(null)
        private set
    var download by mutableStateOf<TemplateProgress?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    private var exportedTarget by mutableStateOf<DesktopTarget?>(null)
    private var source by mutableStateOf<DesktopProject?>(null)
    private var output by mutableStateOf<DocumentSource?>(null)
        private set
    var cacheRevision by mutableIntStateOf(0)
        private set
    private var job: Job? = null

    private fun WebApp.desktopInput(): WebApp {
        val options = apkExportConfig ?: defaults
        return copy(
            updatedAt = 0L,
            apkExportConfig = options.copy(
                isolationConfig = options.isolationConfig.takeIf { it.enabled } ?: IsolationConfig.DISABLED,
                runtimePermissions = ApkRuntimePermissions(
                    camera = options.runtimePermissions.camera,
                    microphone = options.runtimePermissions.microphone
                ),
                autoEnabledPermissions = ApkRuntimePermissions()
            )
        )
    }

    fun result(project: DesktopProject, target: DesktopTarget): DocumentSource? = output?.takeIf {
        val built = source ?: return@takeIf false
        exportedTarget == target && built.dependencyArchive == project.dependencyArchive &&
            built.autoDependencies == project.autoDependencies && built.inputs == project.inputs &&
            built.app.desktopInput() == project.app.desktopInput()
    }

    fun reset() {
        source = null
        download = null
        output = null
        error = null
    }

    fun cancel() {
        job?.cancel()
    }

    fun start(project: DesktopProject, target: DesktopTarget, clear: Boolean = false) {
        if (progress != null) return
        if (clear) error = null else reset()
        progress = Strings.preparing
        job = viewModelScope.launch {
            try {
                if (clear) exporter.templates.clear(target)
                else {
                    exportedTarget = target
                    source = project
                    output = exporter.build(project, target, { download = it }) { progress = it }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: UnsatisfiedLinkError) {
                AppLogger.e("DesktopExport", "Could not load signer", failure)
                error = Strings.desktopSignerError
            } catch (failure: Exception) {
                AppLogger.e("DesktopExport", "Export failed for $target", failure)
                error = when {
                    clear -> Strings.desktopCacheError
                    failure is IllegalArgumentException || failure is IllegalStateException ->
                        failure.message?.takeUnless { it.startsWith("Failed requirement") || it.startsWith("Check failed") }
                            ?: Strings.desktopBuildError
                    failure is TemplateDownloadFailure -> Strings.downloadFailed
                    else -> Strings.desktopBuildError
                }
            } finally {
                progress = null
                cacheRevision++
            }
        }
    }

    fun cacheError() {
        error = Strings.desktopCacheError
    }
}

@Composable
internal fun DesktopBuildScreen(
    source: WebApp,
    onBack: () -> Unit,
    select: (BuildSurface) -> Unit,
    onNotificationAccess: (NotificationAccess) -> Unit,
    onBrowserSettings: (SharedBrowserSettings) -> Unit,
    onSharedOptions: (ApkExportConfig) -> Unit
) {
    val context = LocalContext.current
    val session = viewModel<DesktopBuildSession>(key = "desktop-${source.id}")
    val projectOptions = source.apkExportConfig ?: session.defaults
    val defaultEngine = remember(source) {
        val original = DesktopProject(source)
        when {
            original.godot -> GodotAndroidRuntime.engineType
            original.gecko -> "GECKOVIEW"
            else -> "SYSTEM_WEBVIEW"
        }
    }
    val draft = remember(source, session.edits, session.selectedEngine, session.encryptionSource) {
        val local = session.edits ?: source
        val options = local.apkExportConfig ?: projectOptions
        val shared = source.sharedBrowserSettings.applyTo(local)
        val browser = shared.webViewConfig.withNotificationAccess(source.webViewConfig.notificationAccess)
        shared.withProjectBrowser(browser).copy(
            apkExportConfig = options.withSharedBuildOptions(projectOptions).copy(
                engineType = session.selectedEngine ?: defaultEngine,
                appDocuments = projectOptions.appDocuments,
                encryptionConfig = if (session.encryptionSource == projectOptions.encryptionConfig) {
                    options.encryptionConfig
                } else projectOptions.encryptionConfig
            )
        )
    }
    val app = draft
    val buildOptions = requireNotNull(draft.apkExportConfig)
    val gecko = buildOptions.engineType == "GECKOVIEW"
    val godot = buildOptions.engineType == GodotAndroidRuntime.engineType
    fun editDraft(next: WebApp) {
        if (session.progress != null) return
        val options = requireNotNull(next.apkExportConfig)
        if (projectOptions.withSharedBuildOptions(options) != projectOptions) {
            onSharedOptions(options)
        }
        val browserSettings = next.sharedBrowserSettings
        if (browserSettings != draft.sharedBrowserSettings) onBrowserSettings(browserSettings)
        session.edits = next
        session.encryptionSource = projectOptions.encryptionConfig
        session.reset()
    }
    val targets = remember { listOf(DesktopTarget.WINDOWS_X64, DesktopTarget.MACOS_ARM64, DesktopTarget.LINUX_X64) }
    val target = session.target
    val archive = session.archives[target]
    var pickerTarget by rememberSaveable(app.id) { mutableStateOf(target) }
    val pickArchive = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            session.archives[pickerTarget] = uri
            session.reset()
        }
    }
    val automatic = session.automatic
    val store = remember(app.id) { context.getSharedPreferences("desktop-options-" + app.id, 0) }
    LaunchedEffect(store) {
        val stale = store.all.keys.intersect(setOf("web","vapid","repository"))
        if (stale.isNotEmpty()) store.edit().also { editor -> stale.forEach { editor.remove(it) } }.apply()
    }
    val savedInputs = remember(store) { DesktopInputs(googleId = store.getString("oauth", "").orEmpty()) }
    val fields = session.inputs ?: savedInputs
    fun update(value: DesktopInputs) {
        session.inputs = value
        if (source.id > 0) store.edit().putString("oauth", value.googleId).apply()
        session.reset()
    }
    fun editOptions(value: ApkExportConfig) = editDraft(draft.copy(apkExportConfig = value))
    val project = remember(app, archive, automatic, fields) { DesktopProject(app, archive, automatic, fields) }
    val progress = session.progress
    val busy = progress != null
    val mac = target == DesktopTarget.MACOS_ARM64
    val result = session.result(project, target)
    val browserPack = project.bundlesBrowser(target)
    var cache by remember(target, project.engine, browserPack) { mutableStateOf<TemplateState?>(null) }
    val issue = when {
        mac && Build.SUPPORTED_ABIS.firstOrNull() != "arm64-v8a" -> Strings.desktopSignerError
        (project.engine != null || project.macNetworkRuntime(target)) && cache?.serverRuntime == false -> Strings.desktopServerTemplateRequired
        cache?.serverRuntime == false && (project.google || project.systemFiles || project.notifications.native) -> Strings.desktopServerTemplateRequired
        project.google && !fields.validGoogle() -> Strings.desktopGoogleId
        !godot -> project.problem() ?: project.notifications.problem()
        else -> project.problem()
    }
    val save = rememberDocumentSaver { session.reset() }
    val showDescriptions = LocalShowDescriptions.current
    val colors = MaterialTheme.colorScheme
    LaunchedEffect(target, project.engine, browserPack, session.cacheRevision) {
        if (!busy) {
            try {
                cache = session.exporter.templates.state(target, project.engine, browserPack)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                AppLogger.e("DesktopExport", "Template status failed", failure)
                session.cacheError()
            }
        }
    }
    BackHandler(enabled = busy) { session.cancel() }
    WtaScreen(
        title = Strings.buildAppTitle,
        onBack = { if (busy) session.cancel() else onBack() },
        bottomBar = {
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
            ) {
                when {
                    busy -> WtaButton(onClick = session::cancel, text = Strings.cancel, modifier = Modifier.fillMaxWidth())
                    result != null -> {
                        WtaButton(
                            onClick = {
                                try {
                                    context.sendFiles(session.exporter.library, listOf(result.file), true)
                                } catch (failure: Exception) {
                                    AppLogger.e("DesktopExport", "Sharing failed", failure)
                                    Toast.makeText(context, Strings.shareFailed, Toast.LENGTH_SHORT).show()
                                }
                            },
                            text = Strings.share,
                            leadingIcon = Icons.Outlined.Share,
                            variant = WtaButtonVariant.Outlined,
                            modifier = Modifier.weight(1f)
                        )
                        WtaButton(onClick = { save(result) }, text = Strings.save,
                            leadingIcon = Icons.Outlined.SaveAlt, modifier = Modifier.weight(1f))
                    }
                    else -> WtaButton(
                        onClick = { session.start(project, target) },
                        text = if (session.error == null) "${Strings.export} ${target.platform}" else Strings.btnRetry,
                        leadingIcon = Icons.Outlined.DesktopWindows,
                        enabled = issue == null && cache != null && (project.engine == null || cache?.serverRuntime == true),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    ) { _ ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!busy) BuildModeRow(source, BuildSurface.Desktop, select)
            WtaSettingCard(contentPadding = PaddingValues(0.dp)) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    WtaAppIcon(app, size = 48.dp)
                    Column(Modifier.weight(1f)) {
                        Text(project.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(project.identifier, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    WtaBadge("v${project.version}")
                }
                WtaSectionDivider()
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val description = if (godot) {
                        Strings.desktopServerDependencies + " · Godot 4.7.1 · " + DesktopGodot.name(target) + " / game.pck"
                    } else when (app.appType) {
                        AppType.NODEJS_APP -> if (project.server != null) Strings.appTypeNodeJs else "${Strings.appTypeNodeJs} · index.html"
                        AppType.PHP_APP -> Strings.appTypePhp
                        AppType.PYTHON_APP -> Strings.appTypePython
                        AppType.GO_APP -> Strings.appTypeGo
                        AppType.WORDPRESS -> Strings.appTypeWordPress
                        AppType.IMAGE -> Strings.appTypeImage
                        AppType.VIDEO -> Strings.appTypeVideo
                        AppType.GALLERY -> Strings.appTypeGallery
                        AppType.MULTI_WEB -> "${Strings.appTypeMultiWeb} · ${project.sites.size}"
                        else -> project.entry ?: project.url?.redact()?.takeIf { issue != null } ?: app.url
                    }
                    Text(description, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    project.server?.let {
                        val components = listOf(it.runtime) + DesktopNativeExtensions(app).names
                        Text(Strings.desktopServerDependencies + " · " + components.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                    }
                    if (!godot) {
                        Text("JavaScript ${if (project.javaScript) "✓" else "✕"} · ${pageLayoutTitle()} · ${project.web.layoutLabel}",
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        val settings = buildList {
                            if (project.scripts.isNotEmpty()) add("${Strings.userScripts} ${project.scripts.size}")
                            add("${Strings.popupBlockerSetting} ${if (project.blockPopups) "✓" else "✕"}")
                            add("${Strings.download} · ${if (project.downloads) project.web.downloadLocationMode.locationLabel else Strings.hostsSourceDisabled}")
                            if (project.javaScript) add("${Strings.playbackMode} · ${project.web.playbackMode.label}")
                            if (project.javaScript && project.web.performanceOptimization) add(Strings.pageAcceleration)
                            if (app.apkExportConfig?.performanceOptimization == true &&
                                (project.entry != null || app.splashEnabled || app.announcementEnabled || app.bgmEnabled)) {
                                add(Strings.perfResourceOptimize)
                            }
                            if (project.javaScript) add("${backPositionTitle()} · ${project.web.backButtonPosition.label}")
                            if (!project.overscroll) add("${Strings.overscrollEffectSetting} ✕")
                            if (project.offline.mode.runtime) add(Strings.offlineVisited)
                            if (project.offline.mode.bundled) add(Strings.offlineBundled)
                            if (project.freshSession) add("${Strings.freshSessionModeTitle} ✓")
                            add("${Strings.cookiePersistenceTitle} ${if (project.persistCookies) "✓" else "✕"}")
                            if (project.resumeLastPage) add("${Strings.resumeLastPageOnLaunchTitle} ✓")
                            project.refreshSeconds?.let {
                                add("${Strings.autoRefreshSettingLabel} ${Strings.autoRefreshIntervalValue(it)}")
                            }
                        }
                        Text(settings.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                        project.userAgent?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            Text(Strings.desktopSessionSettings, style = MaterialTheme.typography.titleSmall, color = colors.primary)
            WtaSettingCard(contentPadding = PaddingValues(0.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
                    WtaSegmentedRow(options = targets.map { it.platform }, selectedIndex = targets.indexOf(target),
                        enabled = !busy,
                        onSelect = {
                            if (target != targets[it]) {
                                session.target = targets[it]
                                session.reset()
                            }
                        })
                    Text(Strings.desktopEngine, style = MaterialTheme.typography.titleSmall)
                    val native = when (target) {
                        DesktopTarget.WINDOWS_X64 -> "WebView2"
                        DesktopTarget.MACOS_ARM64 -> "WKWebView"
                        DesktopTarget.LINUX_X64 -> "WebKitGTK"
                    }
                    val engines = if (app.appType == AppType.FRONTEND) listOf(native, "Gecko", "Godot") else listOf(native, "Gecko")
                    val selected = if (godot) 2 else if (gecko) 1 else 0
                    WtaSegmentedRow(options = engines, selectedIndex = selected, enabled = !busy,
                        onSelect = {
                            if (it != selected) {
                                session.selectedEngine = when (it) {
                                    2 -> GodotAndroidRuntime.engineType
                                    1 -> "GECKOVIEW"
                                    else -> "SYSTEM_WEBVIEW"
                                }
                                session.reset()
                            }
                        })
                    if (project.macNetworkRuntime(target)) {
                        val extra = cache?.browserBytes?.takeIf { it > 0 }?.let { " (+${formatFileSize(it)})" }.orEmpty()
                        Text("macOS 11–13 · Gecko$extra    macOS 14+ · WKWebView", style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant)
                        if (showDescriptions) Text(macNetworkRuntimeHint(), style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant)
                    }
                    if (gecko && cache != null) Text(if (cache?.bundledGecko == true) "${Strings.desktopServerDependencies} · Gecko" else Strings.desktopFirefoxRequired, style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant)
                }
            }
            if (!godot) {
                DesktopTrustSettings(app.id, buildOptions.networkTrustConfig, busy, draft.webViewConfig, gecko, project.proxyTls, { web ->
                    editDraft(draft.copy(webViewConfig = web))
                }) {
                    editOptions(buildOptions.copy(networkTrustConfig = it))
                }
            }
            if (project.server != null) {
                WtaSettingCard(contentPadding = PaddingValues(16.dp)) {
                    Text(Strings.njsDependencies + " · " + target.platform + " " + target.architecture,
                        style = MaterialTheme.typography.titleSmall)
                    WtaToggleRow(title = Strings.desktopResolveDependencies, checked = automatic, enabled = !busy,
                        onCheckedChange = { session.automatic = it; session.reset() })
                    if (automatic && showDescriptions) Text(Strings.desktopResolveHint,
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    if (archive != null) {
                        Text(archive.lastPathSegment?.substringAfterLast('/') ?: "ZIP",
                            style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (showDescriptions) Text(when (project.engine) {
                        "python" -> ".pypackages/ · python_exts/ · lib/ · bin/"
                        "php" -> "vendor/ · php_exts/ · lib/ · bin/"
                        "node" -> "node_modules/ · nodejs_exts/ · lib/ · bin/"
                        else -> "vendor/ · gomod/ · lib/ · bin/"
                    }, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    Spacer(Modifier.height(WtaSpacing.ContentGap))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
                        WtaButton(onClick = {
                            pickerTarget = target
                            pickArchive.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
                        }, enabled = !busy, text = Strings.selectZipFile, modifier = Modifier.weight(1f),
                            variant = WtaButtonVariant.Outlined)
                        if (archive != null) {
                            WtaIconButton(onClick = {
                                session.archives.remove(target)
                                session.reset()
                            }, enabled = !busy, icon = Icons.Outlined.Delete, contentDescription = Strings.remove)
                        }
                    }
                }
            }
            if (project.google) {
                WtaSettingCard(contentPadding = PaddingValues(16.dp)) {
                    WtaTextField(value = fields.googleId, label = Strings.desktopGoogleId + " · " + Strings.desktopSavedOnDevice, singleLine = true,
                        enabled = !busy, modifier = Modifier.fillMaxWidth(),
                        onValueChange = { update(fields.copy(googleId = it.trim())) })
                    WtaTextField(value = fields.googleSecret, label = Strings.desktopGoogleSecret, singleLine = true,
                        enabled = !busy, modifier = Modifier.fillMaxWidth(),
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        onValueChange = { update(fields.copy(googleSecret = it.trim())) })
                }
            }
            DesktopFeatureSettings(source, draft, busy, godot) {
                editDraft(it)
            }
            Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
                Text(Strings.desktopProjectSettings, style = MaterialTheme.typography.titleSmall, color = colors.primary)
                if (showDescriptions) {
                    Text(Strings.desktopSharedOptionsHint, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
            if (godot) {
                WtaSettingCard(contentPadding = PaddingValues(0.dp)) {
                    WtaToggleRow(title = Strings.fullscreenMode, checked = draft.webViewConfig.hideToolbar, enabled = !busy,
                        onCheckedChange = { editDraft(draft.copy(webViewConfig = draft.webViewConfig.copy(hideToolbar = it))) })
                }
            } else {
                BuildBrowserCard(
                    draft.webViewConfig, editable = !busy, desktop = true, generated = project.generated,
                    webMedia = project.webMedia
                ) {
                    editDraft(draft.copy(webViewConfig = it))
                }
            }
            if (!app.iconPath.isNullOrBlank()) {
                WtaSettingCard(contentPadding = PaddingValues(16.dp)) {
                    com.webtoapp.ui.components.AppIconStyleSelector(
                        preserveIconShape = buildOptions.preserveIconShape,
                        onChange = { editOptions(buildOptions.copy(preserveIconShape = it)) },
                        enabled = !busy
                    )
                }
            }
            if (!godot && project.javaScript && !busy) {
                com.webtoapp.ui.components.IsolationConfigCard(
                    config = buildOptions.isolationConfig,
                    onConfigChange = { editOptions(buildOptions.copy(isolationConfig = it)) }
                )
            }
            if (!godot) {
                val mediaAssets = app.splashEnabled || app.announcementEnabled || app.bgmEnabled
                OptimizationSettings(
                    draft.webViewConfig, buildOptions, page = project.javaScript,
                    resources = project.entry != null || mediaAssets,
                    code = project.entry != null && (!project.generated || app.appType == AppType.MULTI_WEB),
                    webP = project.generated || mediaAssets, enabled = !busy
                ) { web, options ->
                    editDraft(draft.copy(webViewConfig = web, apkExportConfig = options))
                }
            }
            if (cache?.serverRuntime == true) {
                val options = buildOptions
                BackgroundRunConfigCard(
                    enabled = options.backgroundRunEnabled,
                    config = options.backgroundRunConfig,
                    onEnabledChange = { editOptions(options.copy(backgroundRunEnabled = it)) },
                    onConfigChange = { editOptions(options.copy(backgroundRunConfig = it)) },
                    editable = !busy,
                    desktop = true,
                    showNotification = project.persistentNotification
                )
                if (project.server != null || gecko || godot) {
                    WtaSettingCard(contentPadding = PaddingValues(0.dp)) {
                        DiagnosticLogRow(options, editable = !busy, desktop = true, change = ::editOptions)
                    }
                }
                if (gecko) {
                    WtaSettingCard(contentPadding = PaddingValues(0.dp)) {
                        WtaToggleRow(title = Strings.systemAutofillTitle, checked = draft.webViewConfig.systemAutofillEnabled, enabled = !busy,
                            onCheckedChange = {
                                editDraft(draft.copy(webViewConfig = draft.webViewConfig.copy(systemAutofillEnabled = it)))
                            })
                        WtaSectionDivider()
                        WtaToggleRow(title = Strings.geckoLogins, checked = draft.webViewConfig.geckoLoginsEnabled, enabled = !busy,
                            onCheckedChange = {
                                editDraft(draft.copy(webViewConfig = draft.webViewConfig.copy(geckoLoginsEnabled = it)))
                            })
                    }
                }
            }
            if (!godot) {
                val options = buildOptions
                var advanced by rememberSaveable(app.id) { mutableStateOf(false) }
                com.webtoapp.ui.components.NotificationConfigCard(
                    enabled = options.notificationEnabled,
                    config = options.notificationConfig,
                    onEnabledChange = { editOptions(options.copy(notificationEnabled = it)) },
                    onConfigChange = { editOptions(options.copy(notificationConfig = it)) },
                    showAdvanced = advanced,
                    onShowAdvancedChange = { advanced = it },
                    desktop = true,
                    editable = !busy,
                    web = draft.webViewConfig,
                    scripts = project.javaScript,
                    onAccessChange = { access ->
                        if (!busy) {
                            onNotificationAccess(access)
                            session.reset()
                        }
                    }
                )
            }
            if (!godot) DesktopRuntimeSettings(draft, busy, project.javaScript, project.storage, project.offline, gecko) {
                editDraft(it)
            }
            WtaSettingCard(contentPadding = PaddingValues(16.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${target.platform} · ${target.architecture} · ${target.archive.substringAfter('.')}",
                            style = MaterialTheme.typography.titleSmall)
                        cache?.let {
                            Text(when {
                                it.cached -> Strings.desktopCached
                                else -> "${Strings.desktopDownload} · ${formatFileSize(it.bytes)}"
                            },
                                style = MaterialTheme.typography.bodySmall, color = colors.primary)
                        }
                    }
                    if (cache?.hasCache == true && !busy) {
                        WtaIconButton(onClick = { session.start(project, target, clear = true) },
                            icon = Icons.Outlined.Delete, contentDescription = Strings.desktopClear)
                    }
                }
                if (showDescriptions) {
                    Spacer(Modifier.height(8.dp))
                    Text(when (target) {
                        DesktopTarget.MACOS_ARM64 -> Strings.desktopMacHint
                        DesktopTarget.WINDOWS_X64 -> if (gecko || godot) Strings.desktopWindowsGeckoHint else Strings.desktopWindowsHint
                        DesktopTarget.LINUX_X64 -> Strings.desktopLinuxHint
                    }, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    if (!godot) {
                        Spacer(Modifier.height(6.dp))
                        if (project.downloads) {
                            Text(project.web.downloadLocationMode.desktopHint, style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(6.dp))
                        }
                        if (project.showCountdown) {
                            Text(Strings.desktopCountdownHint, style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(6.dp))
                        }
                        if (!project.persistCookies || project.resumeLastPage) {
                            Text(if (project.persistCookies) Strings.desktopResumeHint else Strings.desktopSessionHint,
                                style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(6.dp))
                        }
                        Text(Strings.desktopScope, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                }
            }
            (issue ?: session.error)?.let { Text(it, color = colors.error) }
            if (progress != null) {
                Text(progress, style = MaterialTheme.typography.titleSmall)
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            if (result != null) {
                WtaSettingCard(contentPadding = PaddingValues(16.dp)) {
                    Text(Strings.desktopSaved, style = MaterialTheme.typography.titleSmall, color = colors.primary)
                    session.download?.let {
                        Text("${it.host} · ${it.attempt}/${it.total}", style = MaterialTheme.typography.bodySmall)
                    }
                    Text("${result.file.name} · ${formatFileSize(result.bytes)}", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    WtaButton(onClick = session::reset, text = Strings.buildAgain,
                        modifier = Modifier.fillMaxWidth(), variant = WtaButtonVariant.Outlined)
                }
            }
        }
    }
}

private fun macNetworkRuntimeHint(): String = when (Strings.lang) {
    AppLanguage.CHINESE -> "为让旧版 macOS 的网页请求使用项目代理，将自动下载并随应用打包 Gecko。无需安装 Firefox。"
    AppLanguage.ENGLISH -> "Gecko is downloaded and bundled to route web requests through the project proxy on older macOS versions. No Firefox installation is needed."
    AppLanguage.ARABIC -> "يُنزل Gecko ويُضمّن تلقائيًا لتمرير طلبات الويب عبر وكيل المشروع على إصدارات macOS الأقدم. لا يلزم تثبيت Firefox."
    AppLanguage.PORTUGUESE -> "O Gecko será baixado e incluído para encaminhar as solicitações pelo proxy do projeto em versões antigas do macOS. Não é preciso instalar o Firefox."
    AppLanguage.SPANISH -> "Se descargará e incluirá Gecko para pasar las solicitudes por el proxy del proyecto en versiones anteriores de macOS. No necesitas instalar Firefox."
    AppLanguage.FRENCH -> "Gecko est téléchargé et intégré pour acheminer les requêtes via le proxy du projet sur les anciennes versions de macOS. Aucune installation de Firefox requise."
    AppLanguage.GERMAN -> "Gecko wird für ältere macOS-Versionen mitgeliefert, damit Webanfragen über den Projektproxy laufen. Firefox muss nicht installiert werden."
    AppLanguage.RUSSIAN -> "Gecko загружается и включается в приложение, чтобы на старых версиях macOS запросы шли через прокси проекта. Устанавливать Firefox не нужно."
    AppLanguage.JAPANESE -> "旧版 macOS でウェブリクエストをプロジェクトのプロキシに通すため、Gecko を自動でダウンロードして同梱します。Firefox のインストールは不要です。"
    AppLanguage.KOREAN -> "이전 macOS에서 웹 요청이 프로젝트 프록시를 거치도록 Gecko를 자동으로 다운로드하여 포함합니다. Firefox를 설치할 필요가 없습니다."
}
