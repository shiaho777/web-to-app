package com.webtoapp.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.material.icons.outlined.GetApp
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProgressIndicatorDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.webtoapp.WebToAppApplication
import com.webtoapp.core.apkbuilder.ApkBuilder
import com.webtoapp.core.apkbuilder.ApkInstaller
import com.webtoapp.core.apkbuilder.ExportRuntimeEnsure
import com.webtoapp.core.host.files.DocumentSource
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.data.dao.withBuildOptions
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.NotificationType
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.withRuntimePermissionsSyncedFromFeatures
import com.webtoapp.ui.components.AppIconImage
import com.webtoapp.ui.components.AppIconStyleSelector
import com.webtoapp.ui.components.BackgroundRunConfigCard
import com.webtoapp.ui.components.EncryptionConfigCard
import com.webtoapp.ui.components.EnhancedElevatedCard
import com.webtoapp.ui.components.IsolationConfigCard
import com.webtoapp.ui.components.NotificationConfigCard
import com.webtoapp.ui.design.WtaAlertDialog
import com.webtoapp.ui.design.WtaBadge
import com.webtoapp.ui.design.WtaButton
import com.webtoapp.ui.design.WtaButtonVariant
import com.webtoapp.ui.design.WtaCard
import com.webtoapp.ui.design.WtaCardTone
import com.webtoapp.ui.design.WtaIconButton
import com.webtoapp.ui.design.WtaLoadingIndicator
import com.webtoapp.ui.design.WtaLoadingState
import com.webtoapp.ui.design.WtaRadius
import com.webtoapp.ui.design.WtaScreen
import com.webtoapp.ui.design.WtaSegmentedRow
import com.webtoapp.ui.design.WtaSettingRow
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.design.WtaSwitch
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
    onExportAab: (Long) -> Unit = {}
) {
    val repository = remember { WebToAppApplication.repository }
    val webApp by remember(appId) { repository.getWebAppById(appId) }.collectAsState(initial = null)

    val app = webApp
    if (app == null) {
        WtaScreen(
            title = Strings.buildDialogTitle,
            onBack = onBack
        ) { _ ->
            WtaLoadingState()
        }
        return
    }

    BuildApkContent(
        webApp = app,
        onBack = onBack,
        onOpenBrowserKernel = onOpenBrowserKernel,
        onExportAab = { onExportAab(app.id) }
    )
}

@Composable
private fun BuildApkContent(
    webApp: WebApp,
    onBack: () -> Unit,
    onOpenBrowserKernel: () -> Unit,
    onExportAab: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { WebToAppApplication.repository }

    var uiReady by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(220L)
        uiReady = true
    }
    var apkBuilderState by remember { mutableStateOf<ApkBuilder?>(null) }
    var builderInitError by remember(webApp.id) { mutableStateOf<Throwable?>(null) }
    val appContext = context.applicationContext
    val session = viewModel<BuildSession>(key = "build-${webApp.id}")
    val status = session.status
    val isBuilding = status is BuildStatus.Waiting || status is BuildStatus.Running
    val failure = status as? BuildStatus.Failed
    var initTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(uiReady, initTick) {
        if (!uiReady) return@LaunchedEffect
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
    var cacheMessage by remember { mutableStateOf<String?>(null) }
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
        session.draft = (session.draft ?: options).transform()
    }
    val resolvedPackageName = ApkBuilder.resolvePackageName(webApp)
    val completed = (status as? BuildStatus.Complete)?.output
    val output = remember(completed, webApp, options) {
        completed?.takeIf { it.input == webApp.buildInput(options) }
    }
    val changed = completed != null && output == null
    val selectedEngineType = options.engineType
    val notificationWarning = remember(options.notificationEnabled, options.notificationConfig, Strings.lang) {
        options.notificationWarning()
    }
    var advancedNotifications by rememberSaveable(options.notificationConfig.type) { mutableStateOf(false) }
    val notificationIndex = if (webApp.iconPath.isNullOrBlank()) 4 else 5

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
    var installProbeTick by remember(resolvedPackageName) { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, resolvedPackageName) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) installProbeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(resolvedPackageName, uiReady, installProbeTick) {
        if (!uiReady) return@LaunchedEffect
        targetInstalled = withContext(Dispatchers.IO) {
            ApkBuilder.findInstalledVersionCode(context, resolvedPackageName) != null
        }
    }
    LaunchedEffect(uiReady, historyTick, installProbeTick, completed, resolvedPackageName, webApp.name, isBuilding) {
        if (!uiReady || isBuilding) return@LaunchedEffect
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
    var hasGodotPack by remember(webApp.id) { mutableStateOf(false) }
    LaunchedEffect(installProbeTick, uiReady) {
        if (!uiReady) return@LaunchedEffect
        isGeckoDownloaded = withContext(Dispatchers.IO) {
            engineFileManager.isEngineDownloaded(
                com.webtoapp.core.engine.EngineType.GECKOVIEW,
                com.webtoapp.core.engine.download.GeckoEngineDownloader.DEFAULT_VERSION
            )
        }
    }
    LaunchedEffect(webApp.htmlConfig, uiReady) {
        if (webApp.appType == AppType.FRONTEND && uiReady) {
            hasGodotPack = withContext(Dispatchers.IO) {
                com.webtoapp.core.apkbuilder.GodotAndroidExport.findPack(context, webApp.htmlConfig)
                    ?.let(com.webtoapp.core.apkbuilder.GodotAndroidExport::packMatchesRuntime) == true
            }
        }
    }

    LaunchedEffect(session.draft) {
        val pending = session.draft ?: return@LaunchedEffect
        delay(400)
        persistBuildScreenExportConfig(repository, webApp.id, pending)
    }
    DisposableEffect(webApp.id) {
        onDispose {
            session.draft?.let { pending ->
                CoroutineScope(Dispatchers.IO).launch {
                    persistBuildScreenExportConfig(repository, webApp.id, pending)
                }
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
        cacheMessage = null
        session.request(webApp.copy(apkExportConfig = options))
        if (action == BuildStartAction.Start && builder != null) {
            startBuild(builder)
        } else if (builderInitError != null) {
            builderInitError = null
            initTick++
        }
    }

    LaunchedEffect(uiReady, webApp.appType, webApp.needsCronet, options.architecture) {
        if (!uiReady || session.status is BuildStatus.Running) return@LaunchedEffect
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

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(completed) {
        if (output != null) listState.scrollToItem(0)
    }
    BackHandler(enabled = isBuilding) { toast(Strings.shareApkBuilding) }

    if (showInstallPermissionDialog) {
        com.webtoapp.ui.components.InstallPermissionDialog(
            onDismiss = { showInstallPermissionDialog = false }
        )
    }

    WtaScreen(
        title = Strings.buildDialogTitle,
        subtitle = webApp.name,
        onBack = { if (isBuilding) toast(Strings.shareApkBuilding) else onBack() },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
            ) {
                if (isBuilding) {
                    BuildProgress((status as? BuildStatus.Running)?.percent, ensureRuntimeText)
                } else {
                    if (notificationWarning != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable {
                                    if (options.notificationConfig.type == NotificationType.FCM) advancedNotifications = true
                                    scope.launch { listState.animateScrollToItem(notificationIndex) }
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                        ) {
                            Icon(Icons.Outlined.Info, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                            Text(
                                notificationWarning,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(18.dp))
                        }
                    } else if (changed) {
                        Text(
                            Strings.buildSettingsChanged,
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
                            text = "AAB",
                            variant = WtaButtonVariant.Outlined,
                            leadingIcon = Icons.Outlined.PlayCircleOutline
                        )
                        if (targetInstalled) {
                            WtaIconButton(
                                onClick = { launchInstalledApp() },
                                icon = Icons.AutoMirrored.Outlined.OpenInNew,
                                contentDescription = Strings.launchInstalledApp,
                                tonal = true
                            )
                        }
                        WtaButton(
                            modifier = Modifier.weight(1f),
                            onClick = {
                                if (output != null) useApk(output.document, share = false)
                                else launchBuild()
                            },
                            leadingIcon = if (output != null) Icons.Outlined.GetApp else Icons.Outlined.Build,
                            text = when {
                                output != null -> Strings.install
                                failure != null -> Strings.btnRetry
                                changed -> Strings.buildAgain
                                else -> Strings.btnStartBuild
                            }
                        )
                    }
                }
            }
        }
    ) { _ ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (output != null) {
                item(key = "summary") {
                    WtaCard {
                        BuildSummaryCard(
                            output = output,
                            onShare = { useApk(output.document, share = true) },
                            onSave = { saveDocument(output.document) },
                            onRebuild = { launchBuild() }
                        )
                    }
                }
            } else {
                item(key = "project") {
                    val headerContent: @Composable ColumnScope.() -> Unit = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val iconPath = webApp.iconPath
                            Box(
                                modifier = Modifier.size(44.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!iconPath.isNullOrBlank()) {
                                    AppIconImage(
                                        model = iconPath,
                                        contentDescription = null,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(WtaRadius.IconPlate))
                                            .background(
                                                MaterialTheme.colorScheme.primary.copy(
                                                    alpha = com.webtoapp.ui.design.WtaAlpha.MutedContainer
                                                )
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Filled.Android,
                                            null,
                                            modifier = Modifier.size(24.dp),
                                            tint = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    webApp.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    when (webApp.appType) {
                                        AppType.IMAGE -> {
                                            webApp.mediaConfig?.mediaPath ?: webApp.url
                                        }
                                        AppType.VIDEO -> {
                                            webApp.mediaConfig?.mediaPath ?: webApp.url
                                        }
                                        AppType.HTML -> {
                                            webApp.htmlConfig?.entryFile?.takeIf { it.isNotBlank() } ?: "index.html"
                                        }
                                        else -> webApp.url
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    resolvedPackageName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (targetInstalled) {
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    Icons.AutoMirrored.Outlined.OpenInNew,
                                    contentDescription = Strings.launchInstalledApp,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    if (targetInstalled) {
                        WtaCard(onClick = { launchInstalledApp() }, content = headerContent)
                    } else {
                        WtaCard(content = headerContent)
                    }
                }
            }

            if (!webApp.iconPath.isNullOrBlank()) {
                item {
                    WtaCard {
                        AppIconStyleSelector(
                            preserveIconShape = options.preserveIconShape,
                            onChange = { value -> edit { copy(preserveIconShape = value) } },
                            enabled = !isBuilding && !isEnsuringRuntime
                        )
                    }
                }
            }

            item {
                EncryptionConfigCard(
                    config = options.encryptionConfig,
                    onConfigChange = { value -> edit { copy(encryptionConfig = value) } }
                )
            }

            item {
                IsolationConfigCard(
                    config = options.isolationConfig,
                    onConfigChange = { value -> edit { copy(isolationConfig = value) } }
                )
            }

            item {
                BackgroundRunConfigCard(
                    enabled = options.backgroundRunEnabled,
                    config = options.backgroundRunConfig,
                    onEnabledChange = { value -> edit { copy(backgroundRunEnabled = value) } },
                    onConfigChange = { value -> edit { copy(backgroundRunConfig = value) } }
                )
            }

            item(key = "notifications") {
                NotificationConfigCard(
                    showAdvanced = advancedNotifications,
                    onShowAdvancedChange = { advancedNotifications = it },
                    enabled = options.notificationEnabled,
                    config = options.notificationConfig,
                    onEnabledChange = { value -> edit { copy(notificationEnabled = value) } },
                    onConfigChange = { value -> edit { copy(notificationConfig = value) } }
                )
            }

            if (webApp.appType == AppType.FRONTEND || com.webtoapp.core.engine.EngineType.GECKOVIEW.supported &&
                (webApp.appType == AppType.WEB || webApp.appType == AppType.MULTI_WEB ||
                    webApp.appType == AppType.HTML)
            ) {
                item {
                    WtaCard {
                        EngineSelectionCard(
                            selectedEngine = selectedEngineType,
                            isGeckoDownloaded = isGeckoDownloaded,
                            onOpenBrowserKernel = onOpenBrowserKernel,
                            canNavigate = !isBuilding,
                            showGodot = webApp.appType == AppType.FRONTEND,
                            hasGodotPack = hasGodotPack,
                            onEngineSelected = { value -> edit { copy(engineType = value) } }
                        )
                    }
                }
            }

            if (!isBuilding) {
                item {
                    EnhancedElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                        ) {
                            Text(
                                text = Strings.buildOptionsSection,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (webApp.appType.usesWebView) {
                                WtaSettingRow(
                                    icon = Icons.Outlined.Tv,
                                    title = Strings.androidTvMode,
                                    subtitle = Strings.androidTvCompatibilityHint.ifDescriptionsShown(),
                                    active = options.androidTvMode,
                                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 6.dp),
                                    onClick = { edit { copy(androidTvMode = !androidTvMode) } }
                                ) {
                                    WtaSwitch(checked = options.androidTvMode, onCheckedChange = { value -> edit { copy(androidTvMode = value) } })
                                }
                            }
                            WtaSettingRow(
                                icon = Icons.Outlined.Cached,
                                title = Strings.forceFullRebuild,
                                subtitle = Strings.forceFullRebuildDesc.ifDescriptionsShown(),
                                active = options.forceFullRebuild,
                                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 6.dp),
                                onClick = { edit { copy(forceFullRebuild = !forceFullRebuild) } }
                            ) {
                                WtaSwitch(
                                    checked = options.forceFullRebuild,
                                    onCheckedChange = { value -> edit { copy(forceFullRebuild = value) } }
                                )
                            }
                            WtaSettingRow(
                                icon = Icons.Outlined.VerifiedUser,
                                title = Strings.perAppSigningTitle,
                                subtitle = Strings.perAppSigningHint.ifDescriptionsShown(),
                                active = options.perAppSigningEnabled,
                                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 6.dp),
                                onClick = { edit { copy(perAppSigningEnabled = !perAppSigningEnabled) } }
                            ) {
                                WtaSwitch(
                                    checked = options.perAppSigningEnabled,
                                    onCheckedChange = { value -> edit { copy(perAppSigningEnabled = value) } }
                                )
                            }
                            WtaSettingRow(
                                icon = Icons.Outlined.VerifiedUser,
                                title = Strings.saepPolicyTitle,
                                subtitle = Strings.saepPolicyHint.ifDescriptionsShown(),
                                active = options.saepEnabled,
                                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 6.dp),
                                onClick = { edit { copy(saepEnabled = !saepEnabled) } }
                            ) {
                                WtaSwitch(
                                    checked = options.saepEnabled,
                                    onCheckedChange = { value -> edit { copy(saepEnabled = value) } }
                                )
                            }
                            WtaSettingRow(
                                icon = Icons.Outlined.DeleteSweep,
                                title = Strings.clearIncrementalCache,
                                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 6.dp),
                                onClick = {
                                    val builder = apkBuilderState
                                    if (builder != null) {
                                        val request = webApp.copy(apkExportConfig = options).withRuntimePermissionsSyncedFromFeatures()
                                        scope.launch {
                                            withContext(Dispatchers.IO) { builder.clearIncrementalCache(request) }
                                            cacheMessage = Strings.incrementalCacheCleared
                                        }
                                    }
                                }
                            ) {
                                if (cacheMessage != null) {
                                    WtaBadge(
                                        text = cacheMessage!!,
                                        compact = true,
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                } else {
                                    Icon(
                                        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (ensureRuntimeText != null && !isBuilding) {
                item {
                    WtaCard(
                        tone = if (isEnsuringRuntime) WtaCardTone.Highlighted else WtaCardTone.Critical,
                        contentPadding = PaddingValues(12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val downloading =
                                (depDownloadState as? com.webtoapp.core.download.DependencyDownloadEngine.State.Downloading)
                                    ?.takeIf { isEnsuringRuntime }
                            Text(
                                text = if (downloading != null) {
                                    "$ensureRuntimeText — ${downloading.displayName} " +
                                        "${downloading.bytesDownloaded / 1024 / 1024}MB" +
                                        (downloading.totalBytes.takeIf { it > 0 }
                                            ?.let { " / ${it / 1024 / 1024}MB" } ?: "") +
                                        " · ${com.webtoapp.core.download.DependencyDownloadEngine.formatSpeed(downloading.speedBytesPerSec)}/s"
                                } else {
                                    ensureRuntimeText ?: Strings.preparing
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isEnsuringRuntime) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onErrorContainer
                                }
                            )
                            if (isEnsuringRuntime) {
                                if (downloading != null && downloading.totalBytes > 0) {
                                    LinearProgressIndicator(
                                        progress = { downloading.progress },
                                        modifier = Modifier.fillMaxWidth(),
                                        gapSize = ProgressIndicatorDefaults.LinearIndicatorTrackGapSize
                                    )
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), gapSize = ProgressIndicatorDefaults.LinearIndicatorTrackGapSize)
                                }
                            }
                        }
                    }
                }
            }

            if (buildHistory.isNotEmpty() && !isBuilding) {
                item(key = "history") {
                    WtaCard {
                        BuildHistoryCard(
                            entries = buildHistory,
                            onInstall = { useApk(it, share = false) },
                            onShare = { useApk(it, share = true) },
                            onSave = saveDocument,
                            onDelete = { entry -> entryPendingDelete = entry }
                        )
                    }
                }
            }

            output?.result?.analysisReport?.let { report ->
                item {
                    WtaCard {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.PieChart,
                                        null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        Strings.apkAnalysisTitle,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                }
                                WtaBadge(
                                    text = report.totalSizeFormatted,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(WtaRadius.Button))
                            ) {
                                report.categories.forEach { cat ->
                                    val segColor = try {
                                        Color(android.graphics.Color.parseColor(cat.category.color))
                                    } catch (_: Exception) {
                                        MaterialTheme.colorScheme.primary
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(cat.percentage.coerceAtLeast(0.01f))
                                            .fillMaxHeight()
                                            .background(segColor)
                                    )
                                }
                            }

                            report.categories.forEach { cat ->
                                val catColor = try {
                                    Color(android.graphics.Color.parseColor(cat.category.color))
                                } catch (_: Exception) {
                                    MaterialTheme.colorScheme.primary
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .background(catColor, RoundedCornerShape(WtaRadius.Button))
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        cat.category.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.weight(weight = 1f, fill = true)
                                    )
                                    Text(
                                        "${com.webtoapp.core.download.DependencyDownloadEngine.formatSize(cat.totalCompressedSize)} · " +
                                            String.format("%.1f%%", cat.percentage),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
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
                    scope.launch {
                        persistBuildScreenExportConfig(repository, webApp.id, options)
                        onExportAab()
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
                    scope.launch {
                        val removed = withContext(Dispatchers.IO) {
                            if (entry.apkExists) {
                                item.document?.let { it.matchesFile() && apkBuilderState?.deleteApk(it.file) == true } == true
                            } else {
                                buildHistoryReader.deleteRecord(entry)
                                entry.metadataPath?.let { !java.io.File(it).exists() } == true
                            }
                        }
                        if (!removed) toast(Strings.deleteFailed)
                        if (removed && completed != null && completed.result.apkFile.absolutePath == entry.apkPath) {
                            session.invalidate(completed)
                        }
                        entryPendingDelete = null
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

@Composable
private fun BuildProgress(percent: Int?, preparing: String?) {
    val animated by animateFloatAsState((percent ?: 0) / 100f, label = "buildProgress")
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
    ) {
        Text(
            when {
                percent == null || percent < 10 -> preparing ?: Strings.preparing
                percent < 70 -> Strings.shareApkBuilding
                percent < 85 -> Strings.signingApk
                percent < 90 -> Strings.updateVerifying
                else -> Strings.apkAnalysisTitle
            },
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall
        )
        if (percent != null && percent > 0) {
            Text("$percent%", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
        }
    }
    if (percent == null || percent == 0) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    } else {
        LinearProgressIndicator(progress = { animated }, modifier = Modifier.fillMaxWidth())
    }
}

internal suspend fun persistBuildScreenExportConfig(
    repository: com.webtoapp.data.repository.WebAppRepository,
    appId: Long,
    exportConfig: ApkExportConfig
) {
    repository.updateBuildOptions(appId, exportConfig)
}

@Composable
private fun BuildSummaryCard(
    output: BuildOutput,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onRebuild: () -> Unit
) {
    val webApp = output.app
    val apkFile = output.result.apkFile
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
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
        if (webApp.appType.usesWebView) {
            val engine = when (webApp.apkExportConfig?.engineType) {
                "SYSTEM_WEBVIEW" -> Strings.engineSystemWebView
                "GECKOVIEW" -> Strings.engineGeckoView
                com.webtoapp.core.shell.GodotAndroidRuntime.engineType -> Strings.godotNativeEngine
                else -> null
            }
            engine?.let { BuildSummaryRow(Strings.apkRuntimeTitle, it) }
        }
        BuildSummaryRow(Strings.buildSummaryMode, incrementalBuildModeLabel(output.result.buildMode))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(WtaRadius.Control))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .clickable(onClickLabel = Strings.buildSummaryCopyPath) {
                    clipboardManager.setText(AnnotatedString(apkFile.absolutePath))
                    android.widget.Toast.makeText(
                        context, Strings.copiedToClipboard, android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
                .padding(WtaSpacing.Medium),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    Strings.buildSummaryLocation,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    apkFile.absolutePath,
                    style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Icon(Icons.Outlined.ContentCopy, Strings.buildSummaryCopyPath, Modifier.size(18.dp))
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
                variant = WtaButtonVariant.Outlined,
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
                variant = WtaButtonVariant.Outlined
            )
        }
    }
}

@Composable
private fun BuildSummaryRow(label: String, value: String) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.ContentOrLtr),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = if (rtl) TextAlign.Left else TextAlign.Right,
            modifier = Modifier.weight(1f).padding(start = 12.dp)
        )
    }
}

private fun openApkWithChooser(context: android.content.Context, apkFile: java.io.File) {
    try {
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", apkFile
        )
        val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "application/vnd.android.package-archive"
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
    var requestedGecko by remember { mutableStateOf(false) }
    val choices = buildList {
        add("SYSTEM_WEBVIEW" to Strings.engineSystemWebView)
        if (showGecko) add("GECKOVIEW" to Strings.engineGeckoView)
        if (showGodot) add(com.webtoapp.core.shell.GodotAndroidRuntime.engineType to Strings.godotNativeEngine)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(WtaRadius.Control))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Outlined.Language,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                if (showGodot) Strings.apkRuntimeTitle else Strings.engineSelectTitle,
                style = MaterialTheme.typography.titleSmall
            )
        }
        if (!showGodot && LocalShowDescriptions.current) {
            Text(
                Strings.engineSelectDesc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        WtaSegmentedRow(
            options = choices.map { it.second },
            selectedIndex = choices.indexOfFirst { it.first == selectedEngine }.coerceAtLeast(0),
            enabled = !showGecko || isGeckoDownloaded != null,
            onSelect = { index ->
                val engine = choices[index].first
                requestedGecko = engine == "GECKOVIEW" && isGeckoDownloaded == false
                if (!requestedGecko) onEngineSelected(engine)
            }
        )
        if (showGecko && isGeckoDownloaded == false && (requestedGecko || selectedEngine == "GECKOVIEW")) {
            Text(
                Strings.engineGeckoNotDownloaded,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
            WtaButton(
                onClick = onOpenBrowserKernel,
                text = Strings.browserKernelTitle,
                leadingIcon = Icons.AutoMirrored.Outlined.OpenInNew,
                enabled = canNavigate,
                variant = WtaButtonVariant.Tonal
            )
        } else if (selectedEngine == com.webtoapp.core.shell.GodotAndroidRuntime.engineType && !hasGodotPack) {
            Text(
                Strings.godotNativeProjectRequired,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        } else if (LocalShowDescriptions.current) {
            val descriptions = when (selectedEngine) {
                "SYSTEM_WEBVIEW" -> listOf(Strings.engineSystemWebViewDesc)
                "GECKOVIEW" -> listOf(
                    Strings.engineApkSizeWarning.replace("%s", com.webtoapp.core.engine.EngineType.GECKOVIEW.estimatedSizeMb.toString()),
                    Strings.geckoPagePluginNote
                )
                else -> listOf(Strings.godotNativeEngineDesc)
            }
            descriptions.forEach { description ->
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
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
    val clipboardManager = LocalClipboardManager.current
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
                        onClick = { clipboardManager.setText(AnnotatedString(report.publicDetails)) },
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
private fun BuildHistoryCard(
    entries: List<BuildHistoryItem>,
    onInstall: (DocumentSource) -> Unit,
    onShare: (DocumentSource) -> Unit,
    onSave: (DocumentSource) -> Unit,
    onDelete: (BuildHistoryItem) -> Unit
) {
    val dateFormat = remember { java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault()) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Outlined.History,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                Strings.buildHistoryTitle,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f)
            )
            WtaBadge(
                text = "${entries.size}",
                compact = true,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }

        entries.forEach { item ->
            val entry = item.entry
            val document = item.document
            val contentAlpha = if (entry.apkExists) 1f else 0.55f
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(WtaRadius.Control))
                    .clickable(enabled = entry.apkExists, onClickLabel = Strings.install) { document?.let(onInstall) }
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.apkFileName,
                        style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.ContentOrLtr),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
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
                        text = if (entry.apkExists) {
                            buildList {
                                entry.sizeBytes?.let {
                                    add(com.webtoapp.core.download.DependencyDownloadEngine.formatSize(it))
                                }
                                add(dateFormat.format(java.util.Date(entry.generatedAtMs)))
                                entry.durationMs?.let { add("${it / 1000}s") }
                            }.joinToString(" · ")
                        } else {
                            Strings.buildHistoryFileMissing + " · " +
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
                    DropdownMenu(expanded, { expanded = false }) {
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
    }
}
