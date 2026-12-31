package com.webtoapp.ui.screens

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.webtoapp.core.download.DependencyDownloadEngine
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.linux.EnvironmentInfo
import com.webtoapp.core.network.DownloadMirrorPreference
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.ifDescriptionsShown
import java.util.Locale

private enum class BuildProfile {
    FRONTEND, PHP, PYTHON;

    val label: String get() = when (this) {
        FRONTEND -> Strings.appTypeFrontend
        PHP -> "PHP"
        PYTHON -> "Python"
    }

    val hint: String get() = when (this) {
        FRONTEND -> Strings.buildEnvFrontendHint
        PHP -> Strings.buildEnvPhpHint
        PYTHON -> Strings.buildEnvPythonHint
    }
}

@Composable
fun LinuxEnvironmentScreen(onBack: () -> Unit, onOpenRuntimes: () -> Unit) {
    val model = viewModel<BuildEnvironmentViewModel>()
    val snackbar = remember { SnackbarHostState() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val engine by DependencyDownloadEngine.state.collectAsStateWithLifecycle()
    val transfer = engine.runtimeProgress()
    val enabled = !model.busy && transfer == null
    var profile by rememberSaveable { mutableStateOf(BuildProfile.FRONTEND) }
    var confirm by rememberSaveable { mutableStateOf<EnvironmentAction?>(null) }
    var report by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val info = model.info
    val failure = model.failure
    val source = model.mirror
    val list = rememberLazyListState()
    LaunchedEffect(failure) {
        if (failure != null) list.animateScrollToItem(0)
    }
    fun copy(text: String) {
        context.copyToClipboard(Strings.menuLinuxEnvironment, text)
        model.notice = Strings.copiedToClipboard
    }
    fun select(action: EnvironmentAction) {
        if (action.maintenance) confirm = action else model.start(action)
    }
    LaunchedEffect(lifecycle, model) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { model.refresh() }
    }
    LaunchedEffect(model.notice) {
        val message = model.notice ?: return@LaunchedEffect
        snackbar.showSnackbar(message)
        model.notice = null
    }
    WtaScreen(
        title = Strings.menuLinuxEnvironment,
        onBack = onBack,
        snackbarHostState = snackbar,
        actions = {
            ToolIconButton({ report = true }, Icons.AutoMirrored.Outlined.FactCheck, Strings.aboutDiagnostics, enabled = info != null)
            if (model.refreshing) {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { WtaLoadingIndicator(size = 22.dp) }
            } else {
                ToolIconButton(model::refresh, Icons.Outlined.Refresh, Strings.refresh, enabled = enabled)
            }
        }
    ) {
        Column(Modifier.fillMaxSize()) {
            AnimatedVisibility(
                model.active != null || transfer != null,
                enter = CardExpandTransition, exit = CardCollapseTransition
            ) {
                EnvironmentTask(
                    model, transfer,
                    Modifier.padding(horizontal = WtaSpacing.ScreenHorizontal, vertical = WtaSpacing.Small)
                )
            }
            LazyColumn(
                state = list,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(horizontal = WtaSpacing.ScreenHorizontal, vertical = WtaSpacing.Small),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)
            ) {
                if (failure != null) {
                    item("failure") {
                        EnvironmentError(
                            failure, enabled, { copy(failure.details) },
                            { failure.action?.let(::select) ?: model.refresh() }, Modifier.animateItem()
                        )
                    }
                }
                if (info == null && failure == null) {
                    item { WtaLoadingState(message = Strings.checkingEnv, fillMaxSize = false) }
                }
                if (info != null) {
                    item("profiles") {
                        val motion = MaterialTheme.motionScheme
                        Column(Modifier.animateItem(), verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                            WtaTabRow(
                                BuildProfile.entries.map { WtaTab(it.label) }, profile.ordinal,
                                { profile = BuildProfile.entries[it] }
                            )
                            AnimatedContent(
                                targetState = profile,
                                transitionSpec = {
                                    (fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()))
                                        .using(SizeTransform { _, _ -> motion.defaultSpatialSpec() })
                                },
                                label = "buildProfile"
                            ) {
                                WtaSettingCard(contentPadding = PaddingValues(vertical = WtaSpacing.Small)) {
                                    EnvironmentTools(it, info, enabled, ::select)
                                }
                            }
                        }
                    }
                    item("source") {
                        RuntimeMirrorSettings(source, enabled, model::setSource, Modifier.animateItem())
                    }
                    item("maintenance") {
                        EnvironmentStorage(info, enabled, ::select, onOpenRuntimes, Modifier.animateItem())
                    }
                    item { Spacer(Modifier.height(WtaSpacing.Small)) }
                }
            }
        }
    }
    if (info != null && report) {
        val text = environmentReport(info, source)
        WtaAlertDialog(
            onDismissRequest = { report = false }, title = Strings.aboutDiagnostics,
            icon = Icons.AutoMirrored.Outlined.FactCheck,
            content = {
                SelectionContainer(Modifier.verticalScroll(rememberScrollState())) {
                    Text(text, style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                WtaButton({ copy(text); report = false }, Strings.buildEnvCopy, leadingIcon = Icons.Outlined.ContentCopy)
            },
            dismissButton = { WtaButton({ report = false }, Strings.close, variant = WtaButtonVariant.Text) }
        )
    }
    confirm?.let { action ->
        val reset = action == EnvironmentAction.RESET
        WtaAlertDialog(
            onDismissRequest = { confirm = null },
            title = action.label,
            icon = if (reset) Icons.Outlined.RestartAlt else Icons.Outlined.CleaningServices,
            iconTint = if (reset) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            text = if (reset) Strings.buildEnvResetScope else Strings.clearCacheConfirm + "\n\n" +
                Strings.wpCacheSize + "  " + environmentSize(info?.cacheSize ?: 0L),
            confirmButton = {
                WtaButton(
                    { confirm = null; model.start(action) }, if (reset) Strings.btnReset else Strings.clean,
                    variant = if (reset) WtaButtonVariant.Destructive else WtaButtonVariant.Primary, enabled = enabled
                )
            },
            dismissButton = { WtaButton({ confirm = null }, Strings.cancel, variant = WtaButtonVariant.Text) }
        )
    }
}

@Composable
private fun EnvironmentTools(
    profile: BuildProfile,
    info: EnvironmentInfo,
    enabled: Boolean,
    select: (EnvironmentAction) -> Unit
) {
    val primary = when (profile) {
        BuildProfile.FRONTEND -> EnvironmentAction.CORE
        BuildProfile.PHP -> EnvironmentAction.PHP
        BuildProfile.PYTHON -> EnvironmentAction.PYTHON
    }
    val ready = primary.ready(info)
    Column(Modifier.fillMaxWidth()) {
        if (LocalShowDescriptions.current) {
            Text(
                profile.hint, Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.Medium),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        when (profile) {
            BuildProfile.FRONTEND -> {
                BuildToolRow("Node.js", Icons.Outlined.Code, info.nodeReady, info.nodeVersion, Strings.linuxEnvRoleRuntime)
                WtaSectionDivider()
                BuildToolRow("npm", Icons.Outlined.Terminal, info.npmReady, info.npmVersion, Strings.linuxEnvNpmDefault)
            }
            BuildProfile.PHP -> {
                BuildToolRow("PHP", Icons.Outlined.Terminal, info.phpReady, info.phpVersion, Strings.linuxEnvRoleRuntime)
            }
            BuildProfile.PYTHON -> {
                BuildToolRow("Python", Icons.Outlined.Code, info.pythonReady, info.pythonVersion, Strings.linuxEnvRoleRuntime)
                WtaSectionDivider()
                BuildToolRow("pip", Icons.Outlined.Inventory2, info.pipReady, null, Strings.linuxEnvRolePackageManager)
            }
        }
        if (!ready) {
            val required = if (primary == EnvironmentAction.CORE && info.nodeReady) "npm" else primary.label
            WtaButton(
                { select(primary) }, Strings.buildEnvPrepare.format(required),
                Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap),
                enabled = enabled, leadingIcon = Icons.Outlined.Download
            )
        }
        when (profile) {
            BuildProfile.FRONTEND -> {
                WtaSectionDivider()
                Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.Medium)) {
                    Text(Strings.linuxEnvPackageManagers, style = MaterialTheme.typography.titleMedium)
                    if (LocalShowDescriptions.current) {
                        Text(
                            Strings.buildEnvPackagesHint, Modifier.padding(top = WtaSpacing.Tiny),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                val needsNode = if (ready) null else Strings.buildEnvNeeded.format(if (info.nodeReady) "npm" else "Node.js + npm")
                BuildToolRow("pnpm", Icons.Outlined.Inventory2, info.pnpmReady, info.pnpmVersion,
                    "pnpm-lock.yaml", needsNode, enabled) { select(EnvironmentAction.PNPM) }
                WtaSectionDivider()
                BuildToolRow("Yarn", Icons.Outlined.Layers, info.yarnReady, info.yarnVersion,
                    "yarn.lock", needsNode, enabled) { select(EnvironmentAction.YARN) }
                WtaSectionDivider()
                BuildToolRow("esbuild", Icons.Outlined.Bolt, info.esbuildAvailable, null,
                    Strings.linuxEnvCapEsbuild, enabled = enabled) { select(EnvironmentAction.ESBUILD) }
                if (!EnvironmentAction.FRONTEND.ready(info)) {
                    ToolSecondary(
                        { select(EnvironmentAction.FRONTEND) }, Strings.buildEnvAllTools,
                        Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.Small),
                        enabled = enabled, leadingIcon = Icons.Outlined.Build
                    )
                }
            }
            BuildProfile.PHP -> {
                WtaSectionDivider()
                BuildToolRow("Composer", Icons.Outlined.Inventory2, info.composerReady, info.composerVersion,
                    "composer.json", if (ready) null else Strings.buildEnvNeeded.format("PHP"), enabled) {
                    select(EnvironmentAction.COMPOSER)
                }
            }
            BuildProfile.PYTHON -> Unit
        }
    }
}

@Composable
private fun BuildToolRow(
    title: String,
    icon: ImageVector,
    ready: Boolean,
    version: String?,
    hint: String,
    dependency: String? = null,
    enabled: Boolean = true,
    install: (() -> Unit)? = null
) {
    WtaSettingRow(
        title,
        subtitle = version?.takeIf { it.isNotBlank() } ?: dependency ?: hint.ifDescriptionsShown(),
        iconContent = { ToolGlyph(icon) }, showIconPlate = false
    ) {
        if (ready || install == null) {
            WtaBadge(
                if (ready) Strings.linuxEnvToolReady else Strings.envNotInstalled,
                compact = true,
                icon = if (ready) Icons.Outlined.Check else null,
                contentColor = if (ready) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            ToolSecondary(
                install, Strings.depInstall,
                size = WtaButtonSize.Small, enabled = enabled, leadingIcon = Icons.Outlined.Download
            )
        }
    }
}

@Composable
private fun EnvironmentTask(
    model: BuildEnvironmentViewModel,
    transfer: RuntimeProgress?,
    modifier: Modifier
) {
    val active = model.active
    WtaCard(modifier.fillMaxWidth()) {
        val progress = when {
            model.cancelling -> RuntimeProgress(Strings.buildEnvStopping)
            transfer != null -> transfer
            else -> RuntimeProgress(model.step, fraction = model.fraction)
        }
        RuntimeTaskProgress(progress)
        if (active != null && !active.maintenance && !model.refreshing) {
            Row(
                Modifier.fillMaxWidth().padding(top = WtaSpacing.Small),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (transfer?.transferStart != null) {
                    ToolSecondary(
                        { if (transfer.paused) DependencyDownloadEngine.resume() else DependencyDownloadEngine.pause() },
                        if (transfer.paused) Strings.depDownloadResume else Strings.depDownloadPause,
                        size = WtaButtonSize.Small,
                        enabled = !model.cancelling
                    )
                }
                WtaButton(
                    model::cancel, Strings.cancel, variant = WtaButtonVariant.Text, size = WtaButtonSize.Small,
                    enabled = !model.cancelling
                )
            }
        }
    }
}

@Composable
private fun EnvironmentError(
    failure: EnvironmentFailure,
    enabled: Boolean,
    copy: () -> Unit,
    retry: () -> Unit,
    modifier: Modifier
) {
    val title = when {
        failure.action == null -> Strings.buildEnvReadFailed
        failure.action.maintenance -> failure.action.label
        else -> Strings.envInstallFailed + " · " + failure.action.label
    }
    WtaCard(modifier.fillMaxWidth(), tone = WtaCardTone.Critical) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (failure.details != title) {
            WtaExpandableText(failure.details, Modifier.padding(top = WtaSpacing.Small), collapsedMaxLines = 3)
        }
        Row(Modifier.fillMaxWidth().padding(top = WtaSpacing.Small), verticalAlignment = Alignment.CenterVertically) {
            ToolIconButton(copy, Icons.Outlined.ContentCopy, Strings.errorCopyDetails)
            Spacer(Modifier.weight(1f))
            ToolSecondary(retry, Strings.retry, size = WtaButtonSize.Small,
                enabled = enabled, leadingIcon = Icons.Outlined.Refresh)
        }
    }
}

internal val DownloadMirrorPreference.Mode.mirrorLabel: String
    get() = when (this) {
        DownloadMirrorPreference.Mode.AUTO -> Strings.depMirrorAuto
        DownloadMirrorPreference.Mode.CN -> Strings.depMirrorCN
        DownloadMirrorPreference.Mode.GLOBAL -> Strings.depMirrorGlobal
    }

@Composable
internal fun RuntimeMirrorSettings(
    mode: DownloadMirrorPreference.Mode,
    enabled: Boolean,
    onChange: (DownloadMirrorPreference.Mode) -> Unit,
    modifier: Modifier,
    hint: String = Strings.buildEnvMirrorHint
) {
    val options = DownloadMirrorPreference.Mode.entries
    WtaCard(modifier.fillMaxWidth()) {
        Text(Strings.depMirrorSource, style = MaterialTheme.typography.titleMedium)
        if (LocalShowDescriptions.current) {
            val china = DownloadMirrorPreference.prefersChina(
                DownloadMirrorPreference.Mode.AUTO, Strings.lang, Locale.getDefault()
            )
            Text(
                hint.format(if (china) Strings.depMirrorCN else Strings.depMirrorGlobal),
                Modifier.padding(top = WtaSpacing.Tiny), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        WtaSegmentedRow(
            options.map { it.mirrorLabel }, mode.ordinal, { onChange(options[it]) },
            modifier = Modifier.padding(top = WtaSpacing.Medium), enabled = enabled
        )
    }
}

private fun environmentSize(bytes: Long) = DependencyDownloadEngine.formatSize(bytes.coerceAtLeast(0L))

@Composable
private fun EnvironmentStorage(
    info: EnvironmentInfo,
    enabled: Boolean,
    select: (EnvironmentAction) -> Unit,
    onOpenRuntimes: () -> Unit,
    modifier: Modifier
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    WtaSettingCard(modifier) {
        WtaChoiceRow(
            Strings.depSectionStorage, environmentSize(info.storageUsed),
            subtitle = Strings.buildEnvFree + " · " + environmentSize(info.freeSpace),
            icon = Icons.Outlined.Storage, isExpanded = expanded
        ) { expanded = !expanded }
        AnimatedVisibility(expanded, enter = CardExpandTransition, exit = CardCollapseTransition) {
            Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.Small)) {
                StorageLine(Strings.buildEnvFiles, info.storageUsed - info.cacheSize)
                StorageLine("npm · " + Strings.cache, info.npmCacheSize)
                StorageLine(Strings.buildEnvWork, info.workSize)
                val other = info.cacheSize - info.npmCacheSize - info.workSize
                if (other > 0) StorageLine(Strings.cache, other)
            }
        }
        WtaSectionDivider()
        WtaSettingRow(
            Strings.btnClearCache,
            subtitle = if (info.cacheSize == 0L) Strings.depStorageEmpty else environmentSize(info.cacheSize),
            icon = Icons.Outlined.CleaningServices, enabled = enabled && info.cacheSize > 0L,
            onClick = { select(EnvironmentAction.CACHE) }
        )
        WtaSectionDivider()
        WtaSettingRow(
            Strings.menuRuntimeDeps, subtitle = Strings.buildEnvShared.ifDescriptionsShown(),
            icon = Icons.Outlined.Memory, enabled = enabled, onClick = onOpenRuntimes
        ) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null)
        }
        WtaSectionDivider()
        WtaSettingRow(
            Strings.resetEnvironment,
            icon = Icons.Outlined.RestartAlt, tone = WtaRowTone.Danger,
            enabled = enabled && info.storageUsed > 0, onClick = { select(EnvironmentAction.RESET) }
        )
    }
}

@Composable
private fun StorageLine(label: String, bytes: Long) {
    Row(Modifier.fillMaxWidth().padding(vertical = WtaSpacing.Tiny), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(environmentSize(bytes), style = MaterialTheme.typography.labelLarge)
    }
}

private fun environmentReport(info: EnvironmentInfo, mode: DownloadMirrorPreference.Mode): String = buildString {
    fun tool(name: String, ready: Boolean, version: String? = null) {
        appendLine(name + "  ·  " + if (ready) version ?: Strings.linuxEnvToolReady else Strings.envNotInstalled)
    }
    appendLine("Android ${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT} · ${Build.SUPPORTED_ABIS.firstOrNull().orEmpty()}")
    appendLine(Strings.depMirrorSource + "  ·  " + mode.mirrorLabel)
    appendLine()
    tool("Node.js", info.nodeReady, info.nodeVersion)
    tool("npm", info.npmReady, info.npmVersion)
    tool("pnpm", info.pnpmReady, info.pnpmVersion)
    tool("Yarn", info.yarnReady, info.yarnVersion)
    tool("esbuild", info.esbuildAvailable)
    tool("PHP", info.phpReady, info.phpVersion)
    tool("Composer", info.composerReady, info.composerVersion)
    tool("Python", info.pythonReady, info.pythonVersion)
    tool("pip", info.pipReady)
    appendLine()
    appendLine(Strings.depTotalStorage + "  ·  " + environmentSize(info.storageUsed))
    appendLine(Strings.wpCacheSize + "  ·  " + environmentSize(info.cacheSize))
    append(Strings.buildEnvFree + "  ·  " + environmentSize(info.freeSpace))
}
