package com.webtoapp.ui.screens

import com.webtoapp.ui.design.WtaSwap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.core.animateFloatAsState
import com.webtoapp.ui.design.wtaPanelTransform
import com.webtoapp.ui.design.wtaPageChange
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Cached
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GetApp
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.webtoapp.core.apkbuilder.ApkBuilder
import com.webtoapp.core.apkbuilder.ApkInstaller
import com.webtoapp.core.apkbuilder.ExportRuntimeEnsure
import com.webtoapp.core.desktopbuilder.supportsDesktop
import com.webtoapp.core.host.files.DocumentSource
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.data.dao.withBuildOptions
import com.webtoapp.data.dao.withSharedBuildOptions
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.BrowserLaunchConfig
import com.webtoapp.data.model.NotificationAccess
import com.webtoapp.data.model.SharedBrowserSettings
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.notificationAccess
import com.webtoapp.data.model.sharedBrowserSettings
import com.webtoapp.data.model.unifyBrowserContent
import com.webtoapp.data.model.unifyNotifications
import com.webtoapp.data.model.withNotificationAccess
import com.webtoapp.data.model.withProjectBrowser
import com.webtoapp.data.model.withRuntimePermissionsSyncedFromFeatures
import com.webtoapp.data.repository.WebAppRepository
import com.webtoapp.ui.animation.projectCardBounds
import com.webtoapp.ui.components.AppIconStyleSelector
import com.webtoapp.ui.components.BackgroundRunConfigCard
import com.webtoapp.ui.components.EncryptionConfigCard
import com.webtoapp.ui.components.IsolationConfigCard
import com.webtoapp.ui.components.NotificationConfigCard
import com.webtoapp.ui.design.WtaAlertDialog
import com.webtoapp.ui.design.WtaBadge
import com.webtoapp.ui.design.WtaButton
import com.webtoapp.ui.design.WtaButtonVariant
import com.webtoapp.ui.design.WtaCard
import com.webtoapp.ui.design.WtaCardTone
import com.webtoapp.ui.design.WtaChoiceRow
import com.webtoapp.ui.design.WtaDropdownMenu
import com.webtoapp.ui.design.WtaErrorState
import com.webtoapp.ui.design.WtaExpandIn
import com.webtoapp.ui.design.WtaIconButton
import com.webtoapp.ui.design.WtaLoadingIndicator
import com.webtoapp.ui.design.WtaLoadingState
import com.webtoapp.ui.design.WtaRadius
import com.webtoapp.ui.design.WtaRowTone
import com.webtoapp.ui.design.WtaSegmentedRow
import com.webtoapp.ui.design.WtaSettingCard
import com.webtoapp.ui.design.WtaSettingRow
import com.webtoapp.ui.design.WtaShrinkOut
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.design.WtaToggleRow
import com.webtoapp.ui.screens.files.FileAction
import com.webtoapp.ui.screens.files.rememberDocumentSaver
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.ifDescriptionsShown
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BuildApkScreen(
    appId: Long,
    onBack: () -> Unit,
    onOpenBrowserKernel: () -> Unit,
    onExportAab: (WebApp) -> Unit = {}
) {
    val repository = remember {
        org.koin.java.KoinJavaComponent.get<WebAppRepository>(WebAppRepository::class.java)
    }
    val session = viewModel<BuildSession>(key = "build-$appId")
    var resolved by remember(appId) { mutableStateOf(false) }
    LaunchedEffect(appId, session) {
        repository.getWebAppById(appId).collect { project ->
            val current = project?.unifyBrowserContent()?.unifyNotifications()
            session.project = current
            if (current?.webViewConfig?.notificationAccess == session.notificationAccessDraft) {
                session.notificationAccessDraft = null
            }
            if (current?.sharedBrowserSettings == session.browserSettingsDraft) {
                session.browserSettingsDraft = null
            }
            val saved = current?.apkExportConfig
            val draft = session.draft
            if (saved != null && draft != null && saved.withBuildOptions(draft) == saved) {
                session.draft = null
            }
            resolved = true
        }
    }
    val savedApp = session.project?.takeIf { it.id == appId }
    val app = remember(savedApp, session.notificationAccessDraft, session.browserSettingsDraft) {
        savedApp?.let { project ->
            val updated = session.browserSettingsDraft?.applyTo(project) ?: project
            updated.withProjectBrowser(updated.webViewConfig.withNotificationAccess(session.notificationAccessDraft))
        }
    }
    if (app == null) {
        ProjectScreen(
            title = Strings.buildDialogTitle,
            onBack = onBack
        ) { _ ->
            if (resolved) WtaErrorState(message = Strings.appNotFound) else WtaLoadingState()
        }
        return
    }

    LaunchedEffect(session.draft, session.notificationAccessDraft, session.browserSettingsDraft) {
        val pending = session.draft
        val access = session.notificationAccessDraft
        val browserSettings = session.browserSettingsDraft
        if (pending == null && access == null && browserSettings == null) return@LaunchedEffect
        delay(400)
        persistBuildScreenExportConfig(repository, app.id, pending, access, browserSettings)
    }
    DisposableEffect(app.id) {
        onDispose {
            val pending = session.draft
            val access = session.notificationAccessDraft
            val browserSettings = session.browserSettingsDraft
            if (pending != null || access != null || browserSettings != null) {
                CoroutineScope(Dispatchers.IO).launch {
                    persistBuildScreenExportConfig(repository, app.id, pending, access, browserSettings)
                }
            }
        }
    }

    var mode by rememberSaveable(appId) { mutableStateOf(BuildSurface.Apk) }
    val select: (BuildSurface) -> Unit = { mode = it }
    val pages = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val position = animateFloatAsState(
        mode.ordinal.toFloat(), MaterialTheme.motionScheme.fastSpatialSpec(), label = "buildMode"
    )
    CompositionLocalProvider(LocalBuildModePosition provides position) {
        Box(Modifier.fillMaxSize().wtaPageChange(mode, mode.ordinal)) {
            pages.SaveableStateProvider("${app.id}/${mode.name}") {
                if (mode == BuildSurface.Entry) {
                    EntryBuildScreen(repository, app, onBack, select)
                    return@SaveableStateProvider
                }
                if (mode == BuildSurface.Desktop && app.supportsDesktop) {
                    val options = session.draft?.let { (app.apkExportConfig ?: ApkExportConfig()).withBuildOptions(it) }
                    DesktopBuildScreen(options?.let { app.copy(apkExportConfig = it) } ?: app, onBack, select,
                        onNotificationAccess = { session.notificationAccessDraft = it },
                        onBrowserSettings = { session.browserSettingsDraft = it }
                    ) { changed ->
                        val current = session.draft ?: app.apkExportConfig ?: ApkExportConfig()
                        session.draft = current.withSharedBuildOptions(changed)
                    }
                    return@SaveableStateProvider
                }
                BuildApkContent(
                    select = select,
                    repository = repository,
                    session = session,
                    webApp = app,
                    onBack = onBack,
                    onOpenBrowserKernel = onOpenBrowserKernel,
                    onExportAab = onExportAab
                )
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun BuildApkContent(
    select: (BuildSurface) -> Unit,
    repository: WebAppRepository,
    session: BuildSession,
    webApp: WebApp,
    onBack: () -> Unit,
    onOpenBrowserKernel: () -> Unit,
    onExportAab: (WebApp) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var apkBuilderState by remember { mutableStateOf<ApkBuilder?>(null) }
    var builderInitError by remember(webApp.id) { mutableStateOf<Throwable?>(null) }
    val appContext = context.applicationContext
    val status = session.status
    val isBuilding = status is BuildStatus.Waiting || status is BuildStatus.Running
    val failure = status as? BuildStatus.Failed
    var initTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(initTick) {
        try {
            apkBuilderState = withContext(Dispatchers.IO) { ApkBuilder(appContext) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AppLogger.e("BuildApkScreen", "ApkBuilder init failed", error)
            builderInitError = error
        }
    }

    var showExportAabConfirm by remember { mutableStateOf(false) }
    var showInstallPermissionDialog by remember { mutableStateOf(false) }
    var isEnsuringRuntime by remember { mutableStateOf(false) }
    var ensureRuntimeText by remember { mutableStateOf<String?>(null) }
    val depDownloadState by com.webtoapp.core.download.DependencyDownloadEngine.state
        .collectAsStateWithLifecycle()
    var clearingCache by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var exportingAab by remember { mutableStateOf(false) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var showChecks by rememberSaveable { mutableStateOf(false) }
    var checkTick by remember { mutableIntStateOf(0) }
    val settingsPages = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val options = remember(webApp.apkExportConfig, webApp.appType, session.draft) {
        val saved = webApp.apkExportConfig ?: ApkExportConfig(
            isolationConfig = com.webtoapp.core.privacy.IsolationConfig.DISABLED
        )
        val draft = session.draft
        if (draft != null) saved.withBuildOptions(draft)
        else if (webApp.appType == AppType.FRONTEND &&
            saved.engineType == com.webtoapp.core.shell.GodotAndroidRuntime.engineType
        ) saved else saved.copy(
            engineType = com.webtoapp.core.engine.EngineType.fromString(saved.engineType).availableForDistribution().name
        )
    }
    fun edit(transform: ApkExportConfig.() -> ApkExportConfig) {
        if (session.status is BuildStatus.Running || session.status is BuildStatus.Waiting || exportingAab) return
        session.draft = (session.draft?.let { options.withBuildOptions(it) } ?: options).transform()
    }
    val resolvedPackageName = ApkBuilder.resolvePackageName(webApp)
    val completed = (status as? BuildStatus.Complete)?.output
    val output = remember(completed, webApp, options) {
        completed?.takeIf { it.input == webApp.buildInput(options) }
    }
    val changed = completed != null && output == null
    var advancedNotifications by rememberSaveable(webApp.id) { mutableStateOf(false) }

    val buildHistoryReader = remember { com.webtoapp.core.apkbuilder.BuildHistoryReader(context) }
    var historyTick by remember(webApp.id) { mutableIntStateOf(0) }
    val saveDocument = rememberDocumentSaver { historyTick++ }
    var buildHistory by remember(webApp.id) {
        mutableStateOf<List<BuildHistoryItem>>(emptyList())
    }
    var entryPendingDelete by remember {
        mutableStateOf<BuildHistoryItem?>(null)
    }
    var targetInstalled by remember(resolvedPackageName) { mutableStateOf(false) }
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val resumed = lifecycleState == Lifecycle.State.RESUMED
    LaunchedEffect(resolvedPackageName, resumed) {
        if (!resumed) return@LaunchedEffect
        targetInstalled = withContext(Dispatchers.IO) {
            ApkBuilder.findInstalledVersionCode(context, resolvedPackageName) != null
        }
    }
    LaunchedEffect(historyTick, resumed, completed, resolvedPackageName, webApp.name, isBuilding) {
        if (!resumed || isBuilding) return@LaunchedEffect
        if (completed != null && !withContext(Dispatchers.IO) { completed.available() }) {
            session.invalidate(completed)
        }
        buildHistory = withContext(Dispatchers.IO) {
            buildHistoryReader.listFor(resolvedPackageName, webApp.name).map(::BuildHistoryItem)
        }
    }

    fun toast(message: String) {
        android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
    }

    fun useApk(source: DocumentSource, share: Boolean) {
        scope.launch {
            val file = source.file
            val available = withContext(Dispatchers.IO) { source.bytes > 0 && source.matchesFile() }
            if (!available) {
                completed?.takeIf { it.document == source }?.let(session::invalidate)
                historyTick++
                toast(Strings.fileSourceChanged)
            } else if (share) {
                openApkWithChooser(context, file)
            } else if (!ApkInstaller.canInstallFromThisApp(context)) {
                showInstallPermissionDialog = true
            } else {
                toast(if (ApkInstaller.install(context, file)) Strings.fileManagerInstallStarted
                    else Strings.fileManagerInstallFailed)
            }
        }
    }

    fun launchInstalledApp() {
        val started = ApkBuilder.launchInstalledPackage(context, resolvedPackageName)
        if (!started) {
            android.widget.Toast.makeText(
                context,
                Strings.launchInstalledAppFailed,
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }
    val engineFileManager = remember { com.webtoapp.core.engine.download.EngineFileManager(context) }
    var isGeckoDownloaded by remember { mutableStateOf<Boolean?>(null) }
    var hasGodotPack by remember(webApp.htmlConfig) { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(resumed, checkTick, options.architecture) {
        if (!resumed) return@LaunchedEffect
        isGeckoDownloaded = withContext(Dispatchers.IO) {
            engineFileManager.geckoForExport(options.architecture)
        }
    }
    LaunchedEffect(webApp.htmlConfig, resumed, checkTick) {
        if (resumed && webApp.appType == AppType.FRONTEND) {
            hasGodotPack = withContext(Dispatchers.IO) {
                com.webtoapp.core.apkbuilder.GodotAndroidExport.findPack(context, webApp.htmlConfig)
                    ?.let(com.webtoapp.core.apkbuilder.GodotAndroidExport::packMatchesRuntime) == true
            }
        }
    }

    fun startBuild(builder: ApkBuilder) {
        ensureRuntimeText = null
        session.run { request, progress -> buildOutput(appContext, builder, request, progress) }
    }

    fun launchBuild() {
        val builder = apkBuilderState
        val action = buildStartAction(isBuilding, builder != null, isEnsuringRuntime)
        if (action == BuildStartAction.IgnoreAlreadyBuilding) return
        if (clearingCache || exportingAab) return
        session.request(webApp.copy(apkExportConfig = options))
        if (action == BuildStartAction.Start && builder != null) {
            startBuild(builder)
        } else if (builderInitError != null) {
            builderInitError = null
            initTick++
        }
    }

    LaunchedEffect(webApp.appType, webApp.needsCronet, options.architecture, checkTick) {
        if (session.status is BuildStatus.Running) return@LaunchedEffect
        val request = webApp.copy(apkExportConfig = options)
        isEnsuringRuntime = true
        try {
            val needed = withContext(Dispatchers.IO) {
                ExportRuntimeEnsure.needsEnsure(
                    appContext, request.appType, request.needsCronet, options.architecture.abiFilters
                )
            }
            if (!needed) {
                ensureRuntimeText = null
                return@LaunchedEffect
            }
            ensureRuntimeText = when (request.appType) {
                AppType.PYTHON_APP -> Strings.preparingPythonEnv
                AppType.NODEJS_APP -> Strings.preparingNodeEnv
                else -> Strings.preparing
            }
            val ready = withContext(Dispatchers.IO) { request.ensureBuildRuntime(appContext) }
            ensureRuntimeText = if (ready) null else request.runtimeFailure()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AppLogger.e("BuildApkScreen", "Runtime preparation failed", error)
            ensureRuntimeText = request.runtimeFailure()
        } finally {
            isEnsuringRuntime = false
        }
    }

    LaunchedEffect(apkBuilderState, builderInitError, isEnsuringRuntime, status is BuildStatus.Waiting) {
        val pending = session.status as? BuildStatus.Waiting ?: return@LaunchedEffect
        when (armedBuildStep(apkBuilderState != null, isEnsuringRuntime, builderInitError != null)) {
            ArmedBuild.Wait -> Unit
            ArmedBuild.Fail -> session.fail(buildActionFailureReport(
                title = Strings.apkBuildFailed,
                action = BuildFailureAction.BUILDER_INIT,
                webApp = pending.app,
                summary = builderInitError?.message ?: Strings.unknownError,
                throwable = builderInitError
            ))
            ArmedBuild.Start -> startBuild(apkBuilderState ?: return@LaunchedEffect)
        }
    }

    val activeRequest = when (status) {
        is BuildStatus.Waiting -> status.app
        is BuildStatus.Running -> status.app
        else -> null
    }
    val request = remember(webApp, options) { webApp.copy(apkExportConfig = options, updatedAt = 0L) }
    val engineError = when {
        webApp.usesExternalBrowser -> null
        options.engineType == com.webtoapp.core.shell.GodotAndroidRuntime.engineType && hasGodotPack == false ->
            Strings.godotNativeProjectRequired
        options.engineType == "GECKOVIEW" && isGeckoDownloaded == false -> Strings.engineGeckoNotDownloaded
        else -> null
    }
    var previewVersion by remember(resolvedPackageName, options.customVersionName, options.customVersionCode, options.autoVersionBump) {
        mutableStateOf<String?>(null)
    }
    var inspection by remember(request, checkTick, engineError, Strings.lang) { mutableStateOf<BuildInspection?>(null) }
    var checkFailed by remember(request, checkTick, engineError) { mutableStateOf(false) }
    LaunchedEffect(request, checkTick, resumed, isBuilding, isEnsuringRuntime, engineError, Strings.lang) {
        if (!resumed || isBuilding || isEnsuringRuntime) return@LaunchedEffect
        checkFailed = false
        try {
            delay(180)
            val result = withContext(Dispatchers.IO) { inspectBuild(appContext, request, engineError) }
            inspection = result
            previewVersion = result.version
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AppLogger.e("BuildApkScreen", "Build inspection failed", error)
            inspection = null
            checkFailed = true
        }
    }
    val blocked = engineError != null || (inspection?.report?.hasErrors == true && ensureRuntimeText == null)
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(isBuilding, completed, failure?.report) {
        if (isBuilding || output != null || failure != null) listState.scrollToItem(0)
    }
    BackHandler(enabled = isBuilding) { toast(Strings.shareApkBuilding) }

    if (showInstallPermissionDialog) {
        com.webtoapp.ui.components.InstallPermissionDialog(
            onDismiss = { showInstallPermissionDialog = false }
        )
    }

    BuildPage(
        title = if (webApp.supportsDesktop) Strings.buildAppTitle else Strings.buildDialogTitle,
        subtitle = webApp.name.takeIf { output != null },
        actions = {
            if (!isBuilding) {
                WtaIconButton(
                    onClick = { showHistory = true },
                    icon = Icons.Outlined.History,
                    contentDescription = Strings.buildHistoryTitle,
                    tonal = buildHistory.isNotEmpty()
                )
            }
        },
        onBack = { if (isBuilding) toast(Strings.shareApkBuilding) else onBack() },
        bottomBar = {
            if (!isBuilding) {
                BuildActions {
                    if (changed) {
                        Text(
                            Strings.buildSettingsChanged,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                    ) {
                        WtaButton(
                            onClick = { showExportAabConfirm = true },
                            enabled = !exportingAab && !clearingCache,
                            text = "AAB",
                            variant = WtaButtonVariant.Text,
                            leadingIcon = Icons.Outlined.PlayCircleOutline
                        )
                        if (targetInstalled) {
                            WtaIconButton(
                                onClick = { launchInstalledApp() },
                                icon = Icons.AutoMirrored.Outlined.OpenInNew,
                                contentDescription = Strings.launchInstalledApp
                            )
                        }
                        WtaButton(
                            modifier = Modifier.weight(1f),
                            onClick = {
                                if (output != null) useApk(output.document, share = false)
                                else if (blocked) showChecks = true
                                else launchBuild()
                            },
                            enabled = !clearingCache && !exportingAab,
                            leadingIcon = when {
                                output != null -> Icons.Outlined.GetApp
                                blocked -> Icons.Outlined.VerifiedUser
                                else -> Icons.Outlined.Build
                            },
                            text = when {
                                output != null -> Strings.install
                                blocked -> Strings.buildCheckAction
                                failure != null -> Strings.btnRetry
                                changed -> Strings.buildAgain
                                else -> Strings.btnStartBuild
                            }
                        )
                    }
                }
            }
        }
    ) { actionHeight ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = WtaSpacing.ScreenHorizontal, end = WtaSpacing.ScreenHorizontal,
                top = WtaSpacing.Small, bottom = WtaSpacing.Small + actionHeight),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
        ) {
            if (!isBuilding) {
                item(key = "mode") { BuildModeRow(webApp, BuildSurface.Apk, select) }
            }
            item(key = "project") {
                Box(
                    Modifier
                        .projectCardBounds(webApp.id, webApp.iconPath)
                        .fillMaxWidth()
                        .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())
                ) {
                    if (activeRequest != null) {
                        BuildProjectCard(
                            webApp = activeRequest,
                            options = requireNotNull(activeRequest.apkExportConfig),
                            version = previewVersion
                        ) {
                            BuildProgress(
                                percent = (status as? BuildStatus.Running)?.percent,
                                stageLabel = ensureRuntimeText.takeIf { isEnsuringRuntime } ?: Strings.buildServiceTitle,
                                transfer = if (isEnsuringRuntime && ensureRuntimeText != null) depDownloadState.runtimeProgress() else null
                            )
                        }
                    } else if (output == null) {
                        BuildProjectCard(
                            webApp = webApp,
                            options = options,
                            version = previewVersion,
                            report = inspection?.report,
                            failed = checkFailed,
                            onCheck = { if (checkFailed) checkTick++ else showChecks = true }
                        )
                    } else {
                        WtaCard {
                            BuildSummaryCard(
                                output = output,
                                durationMs = buildHistory.firstOrNull { it.document == output.document }?.entry?.durationMs,
                                onShare = { useApk(output.document, share = true) },
                                onSave = { saveDocument(output.document) },
                                onRebuild = ::launchBuild
                            )
                        }
                    }
                }
            }

            if (isBuilding) {
                item(key = "progress") {
                    BuildStageCard((status as? BuildStatus.Running)?.percent, session.startedAtNanos)
                }
                return@LazyColumn
            }

            if (failure != null) {
                item(key = "failure") {
                    WtaSettingCard {
                        WtaSettingRow(
                            title = Strings.buildPastFailure,
                            subtitle = failure.report.summary,
                            icon = Icons.Outlined.Autorenew,
                            tone = WtaRowTone.Danger,
                            onClick = session::showFailure
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, Strings.viewDetails)
                        }
                    }
                }
            }

            if (ensureRuntimeText != null) {
                item {
                    WtaCard(
                        tone = if (isEnsuringRuntime) WtaCardTone.Surface else WtaCardTone.Critical,
                        contentPadding = PaddingValues(12.dp)
                    ) {
                        if (isEnsuringRuntime) {
                            RuntimeTaskProgress(depDownloadState.runtimeProgress() ?: RuntimeProgress(ensureRuntimeText ?: Strings.preparing))
                        } else {
                            Text(
                                ensureRuntimeText.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            output?.result?.analysisReport?.let { report ->
                item(key = "analysis") { BuildAnalysisCard(report) }
            }

            stickyHeader(key = "settingsNavigation") {
                Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
                    ProjectTabs(listOf(Strings.buildFeaturesTab, Strings.buildOptionsSection), tab) { next ->
                        if (tab != next) {
                            tab = next
                            val header = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "settingsNavigation" }
                            if (header != null && header.offset <= 0) listState.requestScrollToItem(header.index)
                        }
                    }
                }
            }
            item(key = "settings") {
                val motion = MaterialTheme.motionScheme
                Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
                    AnimatedContent(
                        targetState = tab,
                        transitionSpec = { wtaPanelTransform(motion, targetState > initialState) },
                        label = "buildSettings"
                    ) { page ->
                        settingsPages.SaveableStateProvider(page) {
                            Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                                if (page == 0) {
                                    BuildFeatureSettings(
                                        webApp = webApp,
                                        options = options,
                                        edit = ::edit,
                                        onBrowserSettings = {
                                            if (!isBuilding && !exportingAab) session.browserSettingsDraft = it
                                        },
                                        onNotificationAccess = {
                                            if (!isBuilding && !exportingAab) session.notificationAccessDraft = it
                                        },
                                        editable = !isBuilding && !exportingAab,
                                        advancedNotifications = advancedNotifications,
                                        onAdvancedChange = { advancedNotifications = it }
                                    )
                                } else {
                                    BuildPackageSettings(
                                        webApp = webApp,
                                        options = options,
                                        edit = ::edit,
                                        isGeckoDownloaded = isGeckoDownloaded,
                                        hasGodotPack = hasGodotPack == true,
                                        onOpenBrowserKernel = onOpenBrowserKernel,
                                        clearingCache = clearingCache,
                                        canClearCache = apkBuilderState != null && !clearingCache && !exportingAab,
                                        onClearCache = { confirmClear = true }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showChecks) {
        BuildChecksSheet(
            inspection?.report, checkFailed,
            onDismiss = { showChecks = false },
            onRefresh = { checkTick++ },
            onSelectTab = { index ->
                tab = index
                val settings = listState.layoutInfo.totalItemsCount - 2
                if (settings >= 0) scope.launch { listState.animateScrollToItem(settings) }
            }
        )
    }

    if (showHistory) {
        BuildHistorySheet(
            entries = buildHistory,
            onDismiss = { showHistory = false },
            onRefresh = { historyTick++ },
            onInstall = { useApk(it, share = false) },
            onShare = { useApk(it, share = true) },
            onSave = saveDocument,
            onDelete = { entryPendingDelete = it }
        )
    }

    if (confirmClear) {
        WtaAlertDialog(
            onDismissRequest = { confirmClear = false },
            icon = Icons.Outlined.DeleteSweep,
            title = Strings.clearIncrementalCache,
            text = Strings.buildCacheConfirm,
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    val builder = apkBuilderState ?: return@TextButton
                    clearingCache = true
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) {
                                builder.clearIncrementalCache(request.withRuntimePermissionsSyncedFromFeatures())
                            }
                            toast(Strings.incrementalCacheCleared)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            AppLogger.e("BuildApkScreen", "Cache cleanup failed", error)
                            toast(Strings.deleteFailed)
                        } finally {
                            clearingCache = false
                        }
                    }
                }) { Text(Strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(Strings.btnCancel) }
            }
        )
    }

    if (showExportAabConfirm) {
        WtaAlertDialog(
            onDismissRequest = { showExportAabConfirm = false },
            icon = Icons.Outlined.PlayCircleOutline,
            title = Strings.playStoreExportAabConfirmTitle,
            text = Strings.playStoreExportAabConfirmBody,
            confirmButton = {
                TextButton(onClick = {
                    showExportAabConfirm = false
                    exportingAab = true
                    scope.launch {
                        try {
                            persistBuildScreenExportConfig(repository, webApp.id, options, session.notificationAccessDraft, session.browserSettingsDraft)
                            val project = repository.getWebApp(webApp.id)
                            if (project == null) toast(Strings.appNotFound) else onExportAab(project)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            AppLogger.e("BuildApkScreen", "AAB preparation failed", error)
                            toast(Strings.failed)
                        } finally {
                            exportingAab = false
                        }
                    }
                }) { Text(Strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showExportAabConfirm = false
                }) { Text(Strings.btnCancel) }
            }
        )
    }

    entryPendingDelete?.let { item ->
        val entry = item.entry
        WtaAlertDialog(
            onDismissRequest = { entryPendingDelete = null },
            icon = Icons.Outlined.DeleteSweep,
            title = Strings.btnDelete,
            text = listOf(
                entry.apkFileName,
                if (entry.apkExists) Strings.buildHistoryDeleteConfirm else Strings.buildHistoryRecordOnly
            ).joinToString("\n"),
            confirmButton = {
                TextButton(onClick = {
                    entryPendingDelete = null
                    scope.launch {
                        val removed = withContext(Dispatchers.IO) {
                            if (entry.apkExists) {
                                item.snapshot?.let { it.matchesFile() && apkBuilderState?.deleteApk(it.file) == true } == true
                            } else {
                                buildHistoryReader.deleteRecord(entry)
                                entry.metadataPath?.let { !java.io.File(it).exists() } == true
                            }
                        }
                        if (!removed) toast(Strings.deleteFailed)
                        if (removed && completed != null && completed.result.apkFile.absolutePath == entry.apkPath) {
                            session.invalidate(completed)
                        }
                        historyTick++
                    }
                }) { Text(Strings.btnDelete, color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { entryPendingDelete = null }) { Text(Strings.btnCancel) }
            }
        )
    }

    if (failure?.showDetails == true) {
        BuildFailureReportDialog(report = failure.report, onDismiss = session::dismissFailure)
    }
}

internal suspend fun persistBuildScreenExportConfig(
    repository: WebAppRepository,
    appId: Long,
    exportConfig: ApkExportConfig?,
    access: NotificationAccess? = null,
    browserSettings: SharedBrowserSettings? = null
) {
    repository.updateBuildOptions(appId, exportConfig, access, browserSettings)
}

private fun WebApp.browserLaunchTitle(): String = when (webViewConfig.browserLaunch.mode) {
    BrowserLaunchConfig.TWA -> Strings.webLaunchTrusted
    BrowserLaunchConfig.CUSTOM_TABS -> Strings.webLaunchTabs
    else -> Strings.webLaunchEmbedded
}

@Composable
private fun BuildFeatureSettings(
    webApp: WebApp,
    options: ApkExportConfig,
    edit: (ApkExportConfig.() -> ApkExportConfig) -> Unit,
    onBrowserSettings: (SharedBrowserSettings) -> Unit,
    onNotificationAccess: (NotificationAccess) -> Unit,
    editable: Boolean,
    advancedNotifications: Boolean,
    onAdvancedChange: (Boolean) -> Unit
) {
    EncryptionConfigCard(
        config = options.encryptionConfig,
        onConfigChange = { value -> edit { copy(encryptionConfig = value) } }
    )

    if (webApp.usesExternalBrowser) {
        WtaSettingCard { WtaSettingRow(title = Strings.webLaunchMode, subtitle = webApp.browserLaunchTitle()) }
    } else {
        if (webApp.appType.usesWebView && options.engineType != com.webtoapp.core.shell.GodotAndroidRuntime.engineType) {
            BuildBrowserCard(webApp.webViewConfig, editable, desktop = false, generated = false) {
                onBrowserSettings(webApp.withProjectBrowser(it).sharedBrowserSettings)
            }
        }

        IsolationConfigCard(
            config = options.isolationConfig,
            onConfigChange = { value -> edit { copy(isolationConfig = value) } }
        )

        BackgroundRunConfigCard(
            appName = webApp.name,
            enabled = options.backgroundRunEnabled,
            config = options.backgroundRunConfig,
            onEnabledChange = { value -> edit { copy(backgroundRunEnabled = value) } },
            onConfigChange = { value -> edit { copy(backgroundRunConfig = value) } }
        )

        NotificationConfigCard(
            web = webApp.webViewConfig,
            onAccessChange = onNotificationAccess,
            editable = editable,
            showAdvanced = advancedNotifications,
            onShowAdvancedChange = onAdvancedChange,
            enabled = options.notificationEnabled,
            config = options.notificationConfig,
            onEnabledChange = { value -> edit { copy(notificationEnabled = value) } },
            onConfigChange = { value -> edit { copy(notificationConfig = value) } }
        )
    }

    WtaSettingCard {
        AppDocumentsSettings(options, webApp.appType, ApkBuilder.resolvePackageName(webApp)) { updated ->
            edit { copy(appDocuments = updated.appDocuments, loggingEnabled = updated.loggingEnabled) }
        }
    }
}

@Composable
private fun BuildPackageSettings(
    webApp: WebApp,
    options: ApkExportConfig,
    edit: (ApkExportConfig.() -> ApkExportConfig) -> Unit,
    isGeckoDownloaded: Boolean?,
    hasGodotPack: Boolean,
    onOpenBrowserKernel: () -> Unit,
    clearingCache: Boolean,
    canClearCache: Boolean,
    onClearCache: () -> Unit
) {
    if (webApp.appType == AppType.FRONTEND || !webApp.usesExternalBrowser &&
        com.webtoapp.core.engine.EngineType.GECKOVIEW.supported && webApp.appType.usesWebView
    ) {
        WtaCard {
            EngineSelectionCard(
                selectedEngine = options.engineType,
                isGeckoDownloaded = isGeckoDownloaded,
                onOpenBrowserKernel = onOpenBrowserKernel,
                canNavigate = true,
                showGodot = webApp.appType == AppType.FRONTEND,
                hasGodotPack = hasGodotPack,
                onEngineSelected = { value -> edit { copy(engineType = value) } }
            )
        }
    }
    if (!webApp.iconPath.isNullOrBlank()) {
        WtaCard {
            AppIconStyleSelector(
                preserveIconShape = options.preserveIconShape,
                onChange = { value -> edit { copy(preserveIconShape = value) } },
                enabled = true
            )
        }
    }
    WtaSettingCard {
        if (webApp.appType.usesWebView) {
            WtaToggleRow(
                title = Strings.androidTvMode,
                icon = Icons.Outlined.Tv,
                checked = options.androidTvMode,
                subtitle = Strings.androidTvCompatibilityHint.ifDescriptionsShown(),
                onCheckedChange = { edit { copy(androidTvMode = it) } }
            )
        }
        WtaToggleRow(
            title = Strings.perAppSigningTitle,
            icon = Icons.Outlined.VerifiedUser,
            checked = options.perAppSigningEnabled,
            subtitle = Strings.perAppSigningHint.ifDescriptionsShown(),
            onCheckedChange = { edit { copy(perAppSigningEnabled = it) } }
        )
        ApkSaepPolicyRow(options.saepEnabled) { value -> edit { copy(saepEnabled = value) } }
    }
    WtaSettingCard {
        WtaToggleRow(
            title = Strings.forceFullRebuild,
            icon = Icons.Outlined.Cached,
            checked = options.encryptionConfig.enabled || options.forceFullRebuild,
            enabled = !options.encryptionConfig.enabled,
            subtitle = if (options.encryptionConfig.enabled) Strings.encryptedBuildFull
                else Strings.forceFullRebuildDesc.ifDescriptionsShown(),
            onCheckedChange = { edit { copy(forceFullRebuild = it) } }
        )
        WtaSettingRow(
            icon = Icons.Outlined.DeleteSweep,
            title = Strings.clearIncrementalCache,
            enabled = canClearCache,
            onClick = onClearCache
        ) {
            if (clearingCache) WtaLoadingIndicator(size = 20.dp)
            else Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null)
        }
    }
}

@Composable
private fun BuildSummaryCard(
    output: BuildOutput,
    durationMs: Long?,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onRebuild: () -> Unit
) {
    val webApp = output.app
    val apkFile = output.result.apkFile
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exportingSource by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
        ) {
            Icon(Icons.Outlined.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
            Text(
                Strings.buildLogSuccess,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium
            )
            WtaBadge(
                text = com.webtoapp.core.download.DependencyDownloadEngine.formatSize(output.size),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }

        output.packageName?.let { BuildSummaryRow(Strings.agentApkPackage, it) }
        output.version?.let { BuildSummaryRow(Strings.buildSummaryVersion, it) }
        if (webApp.usesExternalBrowser) {
            BuildSummaryRow(Strings.apkRuntimeTitle, webApp.browserLaunchTitle())
        } else if (webApp.appType.usesWebView) {
            val engine = when (webApp.apkExportConfig?.engineType) {
                "SYSTEM_WEBVIEW" -> Strings.engineSystemWebView
                "GECKOVIEW" -> Strings.engineGeckoView
                com.webtoapp.core.shell.GodotAndroidRuntime.engineType -> Strings.godotNativeEngine
                else -> null
            }
            engine?.let { BuildSummaryRow(Strings.apkRuntimeTitle, it) }
        }
        BuildSummaryRow(Strings.buildSummaryMode, incrementalBuildModeLabel(output.result.buildMode))
        durationMs?.let { BuildSummaryRow(Strings.buildDuration, formatBuildDuration(it)) }

        var showPath by rememberSaveable(apkFile.path) { mutableStateOf(false) }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            WtaChoiceRow(
                title = Strings.buildSummaryLocation, value = "", isExpanded = showPath,
                modifier = Modifier.weight(1f), icon = Icons.Outlined.FolderOpen
            ) { showPath = !showPath }
            WtaIconButton(onClick = {
                context.copyToClipboard(Strings.buildSummaryLocation, apkFile.absolutePath)
                if (android.os.Build.VERSION.SDK_INT < 33) {
                    android.widget.Toast.makeText(context, Strings.copiedToClipboard, android.widget.Toast.LENGTH_SHORT).show()
                }
            }, icon = Icons.Outlined.ContentCopy, contentDescription = Strings.buildSummaryCopyPath)
        }
        androidx.compose.animation.AnimatedVisibility(showPath, enter = WtaExpandIn, exit = WtaShrinkOut) {
            androidx.compose.foundation.text.selection.SelectionContainer {
                Text(apkFile.absolutePath, style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
        ) {
            WtaButton(
                onClick = onSave,
                text = Strings.fileLibrarySaveAs,
                variant = WtaButtonVariant.Tonal,
                leadingIcon = Icons.Outlined.SaveAlt,
                modifier = Modifier.weight(1f).widthIn(min = 136.dp)
            )
            WtaButton(
                onClick = onShare,
                text = Strings.share,
                variant = WtaButtonVariant.Tonal,
                leadingIcon = Icons.Outlined.Share,
                modifier = Modifier.weight(1f).widthIn(min = 112.dp)
            )
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
        ) {
            WtaButton(
                variant = WtaButtonVariant.Text,
                onClick = {
                    if (exportingSource) return@WtaButton
                    exportingSource = true
                    scope.launch {
                        val packed = withContext(Dispatchers.IO) {
                            runCatching { com.webtoapp.core.export.AppSourcePackager(context).pack(webApp) }
                        }
                        exportingSource = false
                        val file = packed.getOrNull()
                        val shared = file != null &&
                            com.webtoapp.core.export.AppSourcePackager(context).share(file)
                        if (!shared) {
                            packed.exceptionOrNull()?.let {
                                AppLogger.e("BuildSummaryCard", "Source export failed", it)
                            }
                            android.widget.Toast.makeText(
                                context,
                                Strings.exportAppSourceFailed,
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                },
                enabled = !exportingSource,
                modifier = Modifier.weight(1f).widthIn(min = 152.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                if (exportingSource) {
                    WtaLoadingIndicator(size = 16.dp)
                } else {
                    Icon(Icons.Outlined.Code, null, Modifier.size(16.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text(Strings.exportAppSource)
            }
            WtaButton(
                onClick = onRebuild,
                enabled = !exportingSource,
                text = Strings.buildAgain,
                leadingIcon = Icons.Outlined.Autorenew,
                modifier = Modifier.weight(1f).widthIn(min = 136.dp),
                variant = WtaButtonVariant.Text
            )
        }
    }
}

@Composable
internal fun BuildSummaryRow(label: String, value: String) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            modifier = Modifier.weight(1f, fill = false),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            value,
            style = MaterialTheme.typography.labelLarge.copy(textDirection = TextDirection.ContentOrLtr),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = if (rtl) TextAlign.Left else TextAlign.Right,
            modifier = Modifier.weight(1f).padding(start = 12.dp)
        )
    }
}

internal fun openApkWithChooser(context: android.content.Context, apkFile: java.io.File) {
    try {
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", apkFile
        )
        val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = if (apkFile.extension == "zip") "application/zip" else "application/vnd.android.package-archive"
            putExtra(android.content.Intent.EXTRA_STREAM, uri)
            clipData = android.content.ClipData.newRawUri(apkFile.name, uri)
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = android.content.Intent.createChooser(sendIntent, Strings.buildSummaryOpenWith)
        chooser.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    } catch (e: Exception) {
        AppLogger.e("BuildSummaryCard", "openApkWithChooser failed", e)
        android.widget.Toast.makeText(
            context, Strings.apkShareFailed,
            android.widget.Toast.LENGTH_SHORT
        ).show()
    }
}

@Composable
fun EngineSelectionCard(
    selectedEngine: String,
    isGeckoDownloaded: Boolean?,
    onOpenBrowserKernel: () -> Unit,
    canNavigate: Boolean,
    showGodot: Boolean = false,
    hasGodotPack: Boolean = false,
    onEngineSelected: (String) -> Unit
) {
    val showGecko = com.webtoapp.core.engine.EngineType.GECKOVIEW.supported
    var requestedGecko by remember(selectedEngine) { mutableStateOf(false) }
    val choices = buildList {
        add("SYSTEM_WEBVIEW" to Strings.engineSystemWebView)
        if (showGecko) add("GECKOVIEW" to Strings.engineGeckoView)
        if (showGodot) add(com.webtoapp.core.shell.GodotAndroidRuntime.engineType to Strings.godotNativeEngine)
    }
    val colors = MaterialTheme.colorScheme
    val index = choices.indexOfFirst { it.first == selectedEngine }.coerceAtLeast(0)
    val missing = showGecko && isGeckoDownloaded == false && (requestedGecko || selectedEngine == "GECKOVIEW")
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (showGodot) Strings.apkRuntimeTitle else Strings.engineSelectTitle,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmallEmphasized
            )
            if (canNavigate) {
                TextButton(onClick = onOpenBrowserKernel, contentPadding = PaddingValues(horizontal = 6.dp)) {
                    Text(Strings.browserKernelTitle, style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.size(15.dp))
                }
            }
        }
        com.webtoapp.ui.design.WtaSelectionStrip(
            count = choices.size,
            selectedIndex = index,
            onSelect = { position ->
                val id = choices[position].first
                requestedGecko = id == "GECKOVIEW" && isGeckoDownloaded == false
                if (!requestedGecko && (id != "GECKOVIEW" || isGeckoDownloaded == true)) onEngineSelected(id)
            }
        ) { position, _ ->
            val (id, name) = choices[position]
            if (id == "GECKOVIEW" && isGeckoDownloaded == null) WtaLoadingIndicator(size = 20.dp)
            else Icon(when (id) {
                "SYSTEM_WEBVIEW" -> Icons.Outlined.Language
                "GECKOVIEW" -> Icons.Outlined.LocalFireDepartment
                else -> Icons.Outlined.SportsEsports
            }, null, Modifier.size(20.dp))
            Spacer(Modifier.height(4.dp))
            Text(name, textAlign = TextAlign.Center)
            if (id == "GECKOVIEW" && isGeckoDownloaded == false) {
                Text(Strings.engineNotDownloaded, style = MaterialTheme.typography.labelSmall)
            }
        }
        if (LocalShowDescriptions.current) {
            WtaSwap(choices[index].first) { engine ->
                Text(when (engine) {
                    "SYSTEM_WEBVIEW" -> Strings.engineSystemWebViewDesc
                    "GECKOVIEW" -> Strings.engineGeckoViewDesc
                    else -> Strings.godotNativeEngineDesc
                }, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
        if (missing) {
            WtaSettingRow(title = Strings.engineGeckoNotDownloaded, icon = Icons.Outlined.GetApp,
                titleStyle = MaterialTheme.typography.bodyMedium, titleMaxLines = Int.MAX_VALUE,
                onClick = if (canNavigate) onOpenBrowserKernel else null)
        } else if (selectedEngine == com.webtoapp.core.shell.GodotAndroidRuntime.engineType && !hasGodotPack) {
            Text(Strings.godotNativeProjectRequired, style = MaterialTheme.typography.bodySmall, color = colors.error)
        } else if (LocalShowDescriptions.current && selectedEngine == "GECKOVIEW") {
            Text(Strings.kernelAbiHint + "\n" + Strings.audioMixingDesc,
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

internal fun incrementalBuildModeLabel(mode: String?): String {
    return when (mode) {
        "CONTENT_OVERLAY" -> Strings.buildModeContentOverlay
        "REUSE_UNSIGNED" -> Strings.buildModeReuseUnsigned
        "FULL" -> Strings.buildModeFull
        else -> mode?.takeIf { it.isNotBlank() } ?: Strings.buildModeFull
    }
}

@Composable
internal fun BuildFailureReportDialog(
    report: BuildFailureReport,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var showLocalDetails by remember(report) { mutableStateOf(false) }

    WtaAlertDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Outlined.Build,
        iconTint = MaterialTheme.colorScheme.error,
        title = report.title,
        content = {
            Text(
                report.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(onClick = { showLocalDetails = !showLocalDetails }) {
                Text(if (showLocalDetails) Strings.publicBuildReport else Strings.logDetails)
            }
            WtaCard(
                modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
                contentPadding = PaddingValues(0.dp),
                shape = RoundedCornerShape(WtaRadius.Control)
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = if (showLocalDetails) report.localDetails else report.publicDetails,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                            .padding(bottom = 48.dp)
                            .verticalScroll(androidx.compose.foundation.rememberScrollState()),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                    )

                    androidx.compose.material3.FilledTonalButton(
                        onClick = { context.copyToClipboard(Strings.publicBuildReport, report.publicDetails) },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(12.dp)
                    ) {
                        Icon(Icons.Outlined.ContentCopy, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(Strings.copyPublicBuildReport)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(Strings.close)
            }
        }
    )
}

@Composable
internal fun BuildHistoryRow(
    item: BuildHistoryItem,
    onInstall: (DocumentSource) -> Unit,
    onShare: (DocumentSource) -> Unit,
    onSave: (DocumentSource) -> Unit,
    onDelete: (BuildHistoryItem) -> Unit
) {
    val dateFormat = remember { java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault()) }
    val entry = item.entry
    val document = item.document
    val contentAlpha = if (document != null) 1f else 0.55f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(WtaRadius.Control))
            .clickable(enabled = document != null, onClickLabel = Strings.install) { document?.let(onInstall) }
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(WtaRadius.Control))
                .background(
                    MaterialTheme.colorScheme.primary.copy(
                        alpha = if (entry.apkExists) 0.10f else 0.05f
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.Android,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary.copy(alpha = contentAlpha)
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = entry.apkFileName,
                style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.ContentOrLtr),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis
            )
            val details = buildList {
                entry.versionName?.let { version ->
                    add("v$version" + (entry.versionCode?.let { " ($it)" } ?: ""))
                }
                entry.buildMode?.let { add(incrementalBuildModeLabel(it)) }
            }
            if (details.isNotEmpty()) {
                Text(
                    details.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha)
                )
            }
            Text(
                text = if (document != null) {
                    buildList {
                        entry.sizeBytes?.let {
                            add(com.webtoapp.core.download.DependencyDownloadEngine.formatSize(it))
                        }
                        add(dateFormat.format(java.util.Date(entry.generatedAtMs)))
                        entry.durationMs?.let { add(formatBuildDuration(it)) }
                    }.joinToString(" · ")
                } else {
                    (if (entry.apkExists) Strings.fileSourceChanged else Strings.buildHistoryFileMissing) + " · " +
                        dateFormat.format(java.util.Date(entry.generatedAtMs))
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (document != null) {
            WtaIconButton(
                onClick = { onShare(document) },
                icon = Icons.Outlined.Share,
                contentDescription = Strings.shareApk
            )
        }
        Box {
            var expanded by remember(item) { mutableStateOf(false) }
            WtaIconButton(
                onClick = { expanded = true },
                icon = Icons.Outlined.MoreVert,
                contentDescription = "${Strings.moreOptions} · ${entry.apkFileName}"
            )
            WtaDropdownMenu(expanded, { expanded = false }) {
                if (document != null) {
                    FileAction(Strings.install, Icons.Outlined.GetApp) {
                        expanded = false
                        onInstall(document)
                    }
                    FileAction(Strings.fileLibrarySaveAs, Icons.Outlined.SaveAlt) {
                        expanded = false
                        onSave(document)
                    }
                }
                FileAction(Strings.btnDelete, Icons.Outlined.Delete) {
                    expanded = false
                    onDelete(item)
                }
            }
        }
    }
}
