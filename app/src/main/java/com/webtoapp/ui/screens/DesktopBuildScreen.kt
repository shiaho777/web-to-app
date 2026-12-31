package com.webtoapp.ui.screens

import android.app.Application
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.LaptopMac
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.webtoapp.core.desktopbuilder.DesktopExporter
import com.webtoapp.core.desktopbuilder.DesktopGodot
import com.webtoapp.core.desktopbuilder.DesktopInputs
import com.webtoapp.core.desktopbuilder.DesktopNativeExtensions
import com.webtoapp.core.desktopbuilder.DesktopProject
import com.webtoapp.core.desktopbuilder.DesktopTarget
import com.webtoapp.core.desktopbuilder.TemplateDownloadFailure
import com.webtoapp.core.desktopbuilder.TemplateProgress
import com.webtoapp.core.desktopbuilder.TemplateState
import com.webtoapp.core.host.files.DocumentSource
import com.webtoapp.core.i18n.AppLanguage
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.privacy.IsolationConfig
import com.webtoapp.core.shell.GodotAndroidRuntime
import com.webtoapp.data.dao.withSharedBuildOptions
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.ApkRuntimePermissions
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.NotificationAccess
import com.webtoapp.data.model.SharedBrowserSettings
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.backButtonPosition
import com.webtoapp.data.model.notificationAccess
import com.webtoapp.data.model.playbackMode
import com.webtoapp.data.model.sharedBrowserSettings
import com.webtoapp.data.model.withNotificationAccess
import com.webtoapp.data.model.withProjectBrowser
import com.webtoapp.ui.components.BackgroundRunConfigCard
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
        download = null
        if (clear) error = null else reset()
        progress = Strings.preparing
        job = viewModelScope.launch {
            try {
                if (clear) exporter.templates.clear(target)
                else {
                    exportedTarget = target
                    source = project
                    output = exporter.build(project, target, {
                        download = it
                        if (it == null) progress = Strings.building
                    }) { label -> if (download == null) progress = label }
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

    fun retryCache() {
        cacheRevision++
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
    val schemes = com.webtoapp.ui.appearance.LocalSchemes.current
    val mode = com.webtoapp.ui.appearance.LocalPreferences.current.darkMode.name
    val project = remember(app, archive, automatic, fields, schemes, mode) {
        DesktopProject(app, archive, automatic, fields, schemes, mode)
    }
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
    var cacheFailed by remember(target, project.engine, browserPack) { mutableStateOf(false) }
    var confirmClear by rememberSaveable(target.name) { mutableStateOf(false) }
    if (confirmClear) {
        WtaAlertDialog(
            onDismissRequest = { confirmClear = false },
            icon = Icons.Outlined.DeleteSweep,
            title = Strings.desktopClear,
            text = "${target.platform} · ${target.architecture}",
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    session.start(project, target, clear = true)
                }) { Text(Strings.confirm, color = colors.error) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(Strings.cancel) } }
        )
    }
    LaunchedEffect(target, project.engine, browserPack, session.cacheRevision, busy) {
        if (!busy) {
            cacheFailed = false
            cache = null
            try {
                cache = session.exporter.templates.state(target, project.engine, browserPack)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                AppLogger.e("DesktopExport", "Template status failed", failure)
                cacheFailed = true
            }
        }
    }
    BackHandler(enabled = busy) { session.cancel() }
    BuildPage(
        title = Strings.buildAppTitle,
        onBack = { if (busy) session.cancel() else onBack() },
        bottomBar = {
            BuildActions {
                (issue ?: if (cacheFailed) Strings.desktopCacheError else session.error)?.let {
                    Text(it, color = colors.error, style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp).heightIn(max = 96.dp).verticalScroll(rememberScrollState()))
                }
                when {
                    busy -> WtaButton(onClick = session::cancel, text = Strings.cancel, leadingIcon = Icons.Outlined.Close, modifier = Modifier.fillMaxWidth(), variant = WtaButtonVariant.Tonal)
                    result != null -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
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
                            variant = WtaButtonVariant.Tonal,
                            modifier = Modifier.weight(1f)
                        )
                        WtaButton(onClick = { save(result) }, text = Strings.save,
                            leadingIcon = Icons.Outlined.SaveAlt, modifier = Modifier.weight(1f))
                    }
                    cacheFailed -> WtaButton(onClick = session::retryCache,
                        text = Strings.btnRetry, leadingIcon = Icons.Outlined.Refresh, modifier = Modifier.fillMaxWidth())
                    else -> WtaButton(
                        onClick = { session.start(project, target) },
                        text = if (session.error == null) "${Strings.export} ${target.platform}" else Strings.btnRetry,
                        leadingIcon = target.platformIcon,
                        enabled = issue == null && cache != null && (project.engine == null || cache?.serverRuntime == true),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    ) { actionHeight ->
        DesktopSections(source, select, busy, result != null, actionHeight) { section ->
            when (section) {
                DesktopSection.Platform -> {
                    DesktopScopeHeader(project.name, Strings.desktopSessionSettings)
                    DesktopTargetPicker(targets, target, enabled = !busy) {
                        if (!busy && target != it) {
                            session.target = it
                            session.reset()
                        }
                    }
                    WtaSettingCard(contentPadding = PaddingValues(WtaSpacing.RowHorizontal)) {
                        Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
                            Row(verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                                Icon(Icons.Outlined.Language, null, tint = colors.primary, modifier = Modifier.size(21.dp))
                                Text(Strings.desktopEngine, Modifier.weight(1f), style = MaterialTheme.typography.titleSmallEmphasized)
                                WtaBadge(target.archive.substringAfter('.').uppercase())
                            }
                            val native = target.webEngine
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
                            TemplateStatus(cache, cacheFailed)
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
                        WtaSettingCard {
                            WtaSettingRow(title = Strings.njsDependencies, icon = Icons.Outlined.Inventory2) {
                                WtaBadge(target.platform + " · " + target.architecture)
                            }
                            WtaToggleRow(title = Strings.desktopResolveDependencies, checked = automatic, enabled = !busy,
                                onCheckedChange = { session.automatic = it; session.reset() })
                            Column(Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal)
                                .padding(bottom = WtaSpacing.Small).animateContentSize(MaterialTheme.motionScheme.fastSpatialSpec()),
                                verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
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
                                    }, enabled = !busy, text = Strings.selectZipFile, leadingIcon = Icons.Outlined.FolderZip, modifier = Modifier.weight(1f),
                                        variant = WtaButtonVariant.Tonal)
                                    if (archive != null) {
                                        WtaIconButton(onClick = {
                                            session.archives.remove(target)
                                            session.reset()
                                        }, enabled = !busy, icon = Icons.Outlined.Delete, contentDescription = Strings.remove)
                                    }
                                }
                            }
                        }
                    }
                    if (project.google) {
                        WtaSettingCard(contentPadding = PaddingValues(16.dp)) {
                            WtaTextField(value = fields.googleId, label = Strings.desktopGoogleId + " · " + Strings.desktopSavedOnDevice, singleLine = true,
                                enabled = !busy, modifier = Modifier.fillMaxWidth(),
                                onValueChange = { update(fields.copy(googleId = it.trim())) })
                            Spacer(Modifier.height(WtaSpacing.Small))
                            BuildSecretField(value = fields.googleSecret, label = Strings.desktopGoogleSecret,
                                enabled = !busy, modifier = Modifier.fillMaxWidth(),
                                onValueChange = { update(fields.copy(googleSecret = it.trim())) })
                        }
                    }
                    DesktopFeatureSettings(source, draft, busy, godot) {
                        editDraft(it)
                    }
                }
                DesktopSection.Project -> {
                    Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
                        DesktopScopeHeader(project.name, Strings.desktopProjectSettings)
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
                            appName = project.name,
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
                }
                DesktopSection.Details -> {
                    WtaSettingCard {
                        WtaSettingRow(title = "${target.platform} · ${target.architecture}",
                            icon = target.platformIcon, subtitle = target.archive.substringAfter('.').uppercase()) {
                            if (cache?.hasCache == true && !busy) {
                                WtaIconButton(onClick = { confirmClear = true },
                                    icon = Icons.Outlined.DeleteSweep, contentDescription = Strings.desktopClear)
                            }
                        }
                        Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal).padding(bottom = WtaSpacing.Medium),
                            verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                            TemplateStatus(cache, cacheFailed)
                        }
                        if (showDescriptions) {
                            BuildGroup(Strings.viewDetails, Icons.Outlined.Info) {
                                Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal),
                                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                                    Text(when (target) {
                                        DesktopTarget.MACOS_ARM64 -> Strings.desktopMacHint
                                        DesktopTarget.WINDOWS_X64 -> if (gecko || godot) Strings.desktopWindowsGeckoHint else Strings.desktopWindowsHint
                                        DesktopTarget.LINUX_X64 -> Strings.desktopLinuxHint
                                    }, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                    if (!godot) {
                                        if (project.downloads) {
                                            Text(project.web.downloadLocationMode.desktopHint, style = MaterialTheme.typography.bodySmall)
                                        }
                                        if (project.showCountdown) {
                                            Text(Strings.desktopCountdownHint, style = MaterialTheme.typography.bodySmall)
                                        }
                                        if (!project.persistCookies || project.resumeLastPage) {
                                            Text(if (project.persistCookies) Strings.desktopResumeHint else Strings.desktopSessionHint,
                                                style = MaterialTheme.typography.bodySmall)
                                        }
                                        Text(Strings.desktopScope, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                    DesktopProjectSummary(project, target, issue)
                }
                null -> {
                    if (progress != null || result != null) {
                        WtaSettingCard(
                            modifier = Modifier.animateContentSize(MaterialTheme.motionScheme.fastSpatialSpec()),
                            contentPadding = PaddingValues(16.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Icon(if (result != null) Icons.Outlined.CheckCircle else target.platformIcon,
                                    null, tint = colors.primary, modifier = Modifier.size(26.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(result?.let { Strings.desktopSaved } ?: target.platform,
                                        style = MaterialTheme.typography.titleMediumEmphasized)
                                    Text(result?.file?.name ?: target.architecture,
                                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                }
                                if (result != null) WtaBadge(formatFileSize(result.bytes))
                            }
                            Spacer(Modifier.height(12.dp))
                            if (result == null && progress != null) {
                                val transfer = session.download
                                RuntimeTaskProgress(
                                    if (transfer == null) RuntimeProgress(progress)
                                    else RuntimeProgress(
                                        label = listOf(Strings.downloading, transfer.component).filter(String::isNotBlank).joinToString(" · "),
                                        fraction = transfer.percent / 100f,
                                        details = "${transfer.host} · ${transfer.attempt}/${transfer.total}"
                                    )
                                )
                            }
                            if (result != null) {
                                WtaButton(onClick = session::reset, text = Strings.buildAgain,
                                    modifier = Modifier.fillMaxWidth(), leadingIcon = Icons.Outlined.Refresh, variant = WtaButtonVariant.Text)
                            }
                        }
                    }
                    DesktopProjectSummary(project, target, issue)
                }
            }
        }
    }
}

private enum class DesktopSection { Platform, Project, Details }

private val DesktopTarget.webEngine: String
    get() = when (this) {
        DesktopTarget.WINDOWS_X64 -> "WebView2"
        DesktopTarget.MACOS_ARM64 -> "WKWebView"
        DesktopTarget.LINUX_X64 -> "WebKitGTK"
    }

private val DesktopTarget.platformIcon: ImageVector
    get() = when (this) {
        DesktopTarget.WINDOWS_X64 -> Icons.Outlined.DesktopWindows
        DesktopTarget.MACOS_ARM64 -> Icons.Outlined.LaptopMac
        DesktopTarget.LINUX_X64 -> Icons.Outlined.Terminal
    }

@Composable
private fun DesktopTargetPicker(
    targets: List<DesktopTarget>,
    selected: DesktopTarget,
    enabled: Boolean,
    change: (DesktopTarget) -> Unit
) {
    WtaSelectionStrip(
        count = targets.size, selectedIndex = targets.indexOf(selected), enabled = enabled,
        onSelect = { change(targets[it]) }
    ) { index, _ ->
        val target = targets[index]
        Icon(target.platformIcon, null, Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(target.platform)
        Text(target.architecture, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun TemplateStatus(cache: TemplateState?, failed: Boolean) {
    val colors = MaterialTheme.colorScheme
    val label = when {
        failed -> Strings.desktopCacheError
        cache == null -> Strings.preparing
        cache.cached -> Strings.desktopCached
        else -> "${Strings.desktopDownload} · ${formatFileSize(cache.bytes)}"
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
        if (cache == null && !failed) WtaLoadingIndicator(size = 18.dp)
        else Icon(when {
            failed -> Icons.Outlined.ErrorOutline
            cache?.cached == true -> Icons.Outlined.CheckCircle
            else -> Icons.Outlined.CloudDownload
        }, null, Modifier.size(18.dp), tint = if (failed) colors.error else colors.primary)
        AnimatedContent(label, label = "desktopTemplate") {
            Text(it, style = MaterialTheme.typography.bodySmall,
                color = if (failed) colors.error else colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun DesktopSections(
    source: WebApp,
    select: (BuildSurface) -> Unit,
    busy: Boolean,
    completed: Boolean,
    actionHeight: androidx.compose.ui.unit.Dp,
    content: @Composable ColumnScope.(DesktopSection?) -> Unit
) {
    val sections = rememberSaveableStateHolder()
    var selected by rememberSaveable(source.id) { mutableStateOf(DesktopSection.Platform) }
    val section = selected.takeUnless { busy || completed }
    Column(Modifier.fillMaxSize()) {
        if (!busy) {
            Box(Modifier.padding(horizontal = WtaSpacing.ScreenHorizontal, vertical = WtaSpacing.Small)) {
                BuildModeRow(source, BuildSurface.Desktop, select)
            }
        }
        if (section != null) {
            ProjectTabs(
                listOf(Strings.desktopPlatformTab, Strings.desktopProjectTab, Strings.desktopDetailsTab),
                section.ordinal
            ) { selected = DesktopSection.entries[it] }
        }
        val motion = MaterialTheme.motionScheme
        AnimatedContent(
            targetState = section,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = { fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) },
            label = "desktopSection"
        ) { current ->
            sections.SaveableStateProvider("${source.id}/${current?.name}") {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                        .padding(horizontal = WtaSpacing.ScreenHorizontal)
                        .padding(top = WtaSpacing.Small, bottom = actionHeight + WtaSpacing.Small),
                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                ) { content(current) }
            }
        }
    }
}

@Composable
private fun DesktopScopeHeader(name: String, scope: String) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMediumEmphasized,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        WtaBadge(scope, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun DesktopProjectSummary(project: DesktopProject, target: DesktopTarget, issue: String?) {
    val app = project.app
    val godot = project.godot
    val colors = MaterialTheme.colorScheme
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
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                fun status(active: Boolean) = if (active) Strings.enabled else Strings.offlineDisabled
                val engine = when {
                    project.gecko -> "Gecko"
                    project.macNetworkRuntime(target) -> "WKWebView / Gecko"
                    else -> target.webEngine
                }
                BuildSummaryRow(Strings.desktopEngine, engine)
                BuildSummaryRow(pageLayoutTitle(), project.web.layoutLabel)
                BuildSummaryRow("JavaScript", status(project.javaScript))
                if (project.scripts.isNotEmpty()) BuildSummaryRow(Strings.userScripts, project.scripts.size.toString())
                BuildSummaryRow(Strings.popupBlockerSetting, status(project.blockPopups))
                BuildSummaryRow(Strings.download, if (project.downloads) project.web.downloadLocationMode.locationLabel else Strings.offlineDisabled)
                if (project.javaScript) {
                    BuildSummaryRow(Strings.playbackMode, project.web.playbackMode.label)
                    BuildSummaryRow(backPositionTitle(), project.web.backButtonPosition.label)
                    if (project.web.performanceOptimization) BuildSummaryRow(Strings.pageAcceleration, Strings.enabled)
                }
                if (app.apkExportConfig?.performanceOptimization == true &&
                    (project.entry != null || app.splashEnabled || app.announcementEnabled || app.bgmEnabled)) {
                    BuildSummaryRow(Strings.perfResourceOptimize, Strings.enabled)
                }
                if (!project.overscroll) BuildSummaryRow(Strings.overscrollEffectSetting, Strings.offlineDisabled)
                if (project.offline.mode.runtime) BuildSummaryRow(Strings.offlineVisited, Strings.enabled)
                if (project.offline.mode.bundled) BuildSummaryRow(Strings.offlineBundled, Strings.enabled)
                if (project.freshSession) BuildSummaryRow(Strings.freshSessionModeTitle, Strings.enabled)
                BuildSummaryRow(Strings.cookiePersistenceTitle, status(project.persistCookies))
                if (project.resumeLastPage) BuildSummaryRow(Strings.resumeLastPageOnLaunchTitle, Strings.enabled)
                project.refreshSeconds?.let {
                    BuildSummaryRow(Strings.autoRefreshSettingLabel, Strings.autoRefreshIntervalValue(it))
                }
                project.userAgent?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
