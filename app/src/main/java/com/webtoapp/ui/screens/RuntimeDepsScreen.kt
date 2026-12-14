package com.webtoapp.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Javascript
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.webtoapp.core.download.DependencyDownloadEngine
import com.webtoapp.core.golang.GoDependencyManager
import com.webtoapp.core.golang.GoToolchainManager
import com.webtoapp.core.linux.LocalBuildEnvironment
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.network.DownloadMirrorPreference
import com.webtoapp.core.nodejs.NodeDependencyManager
import com.webtoapp.core.python.PythonDependencyManager
import com.webtoapp.core.wordpress.WordPressDependencyManager
import com.webtoapp.ui.design.WtaAlertDialog
import com.webtoapp.ui.design.WtaButton
import com.webtoapp.ui.design.WtaButtonSize
import com.webtoapp.ui.design.WtaButtonVariant
import com.webtoapp.ui.design.WtaCard
import com.webtoapp.ui.design.WtaCardTone
import com.webtoapp.ui.design.WtaChip
import com.webtoapp.ui.design.WtaColors
import com.webtoapp.ui.design.WtaLoadingIndicator
import com.webtoapp.ui.design.WtaLoadingState
import com.webtoapp.ui.design.WtaRadius
import com.webtoapp.ui.design.WtaScreen
import com.webtoapp.ui.theme.AppColors
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.ifDescriptionsShown
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private data class RuntimeEntry(
    val kind: RuntimeKind,
    val title: String,
    val description: String,
    val version: String,
    val icon: ImageVector,
    val accent: Color,
    val isReady: Boolean,
    val cacheSize: Long,
    val projectCount: Int,
    val section: RuntimeSection
)

private enum class RuntimeSection {
    RUNTIME,
    PLUGIN
}

private data class ProjectStat(
    val name: String,
    val count: Int,
    val color: Color
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RuntimeDepsScreen(onBack: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var installed by remember { mutableStateOf<Set<RuntimeKind>?>(null) }

    var wpCacheSize by remember { mutableLongStateOf(0L) }
    var nodeCacheSize by remember { mutableLongStateOf(0L) }
    var pythonCacheSize by remember { mutableLongStateOf(0L) }
    var goCacheSize by remember { mutableLongStateOf(0L) }

    var wpProjectCount by remember { mutableIntStateOf(0) }
    var nodeProjectCount by remember { mutableIntStateOf(0) }
    var pythonProjectCount by remember { mutableIntStateOf(0) }
    var goProjectCount by remember { mutableIntStateOf(0) }
    var docsProjectCount by remember { mutableIntStateOf(0) }

    var mirrorMode by remember { mutableStateOf(DownloadMirrorPreference.get(context)) }
    val session = viewModel<RuntimeInstallSession>()
    var isRefreshing by remember { mutableStateOf(false) }
    var showClearAllDialog by remember { mutableStateOf(false) }
    var clearTarget by remember { mutableStateOf<RuntimeKind?>(null) }

    val engineState by DependencyDownloadEngine.state.collectAsStateWithLifecycle()
    val transfer = remember(engineState, Strings.lang) { engineState.runtimeProgress() }
    val isDownloading = session.active != null || transfer != null

    suspend fun refreshSizesAndProjects() {
        withContext(Dispatchers.IO) {
            wpCacheSize = WordPressDependencyManager.getCacheSize(context)
            nodeCacheSize = NodeDependencyManager.getCacheSize(context)
            pythonCacheSize = PythonDependencyManager.getCacheSize(context)
            goCacheSize = GoDependencyManager.getCacheSize(context)
            wpProjectCount = countSubdirs(WordPressDependencyManager.getWordPressProjectsDir(context))
            nodeProjectCount = countSubdirs(NodeDependencyManager.getNodeProjectsDir(context))
            pythonProjectCount = countSubdirs(File(context.filesDir, "python_projects"))
            goProjectCount = countSubdirs(File(context.filesDir, "go_projects"))
            docsProjectCount = countSubdirs(File(context.filesDir, "docs_projects"))
        }
    }

    suspend fun refreshReadyFlags() {
        installed = withContext(Dispatchers.IO) {
            buildSet {
                if (WordPressDependencyManager.isPhpReady(context)) add(RuntimeKind.PHP)
                if (WordPressDependencyManager.isWordPressReady(context)) add(RuntimeKind.WORDPRESS)
                if (WordPressDependencyManager.isSqlitePluginReady(context)) add(RuntimeKind.SQLITE)
                if (LocalBuildEnvironment.isNpmReady(context)) add(RuntimeKind.NODE)
                if (PythonDependencyManager.isPythonReady(context)) add(RuntimeKind.PYTHON)
                if (GoDependencyManager.isGoToolchainReady(context)) add(RuntimeKind.GO)
            }
        }
    }

    suspend fun fullRefresh() {
        isRefreshing = true
        try {
            refreshReadyFlags()
            refreshSizesAndProjects()
        } finally {
            isRefreshing = false
        }
    }

    LaunchedEffect(session.active == null, engineState is DependencyDownloadEngine.State.Complete) {
        if (installed == null || session.active == null) fullRefresh()
    }

    LaunchedEffect(session.message) {
        val message = session.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        session.acknowledge(message)
    }

    LaunchedEffect(engineState as? DependencyDownloadEngine.State.Error) {
        val error = engineState as? DependencyDownloadEngine.State.Error ?: return@LaunchedEffect
        if (session.active == null && session.message == null) snackbarHostState.showSnackbar(error.message)
    }

    val ready = installed
    if (ready == null) {
        WtaScreen(title = Strings.runtimeDepsTitle, onBack = onBack) { WtaLoadingState() }
        return
    }
    val phpReady = RuntimeKind.PHP in ready
    val wpReady = RuntimeKind.WORDPRESS in ready
    val sqliteReady = RuntimeKind.SQLITE in ready
    val nodeReady = RuntimeKind.NODE in ready
    val pythonReady = RuntimeKind.PYTHON in ready
    val goReady = RuntimeKind.GO in ready
    val totalCacheSize = wpCacheSize + nodeCacheSize + pythonCacheSize + goCacheSize
    val readyCount = ready.size
    val totalCount = RuntimeKind.entries.size
    val allReady = readyCount == totalCount

    val entries = remember(
        phpReady, wpReady, sqliteReady, nodeReady, pythonReady, goReady,
        wpCacheSize, nodeCacheSize, pythonCacheSize, goCacheSize,
        wpProjectCount, nodeProjectCount, pythonProjectCount, goProjectCount
    ) {
        listOf(
            RuntimeEntry(
                kind = RuntimeKind.PHP,
                title = Strings.depPhpRuntime,
                description = Strings.depPhpDesc,
                version = WordPressDependencyManager.PHP_VERSION,
                icon = Icons.Outlined.Code,
                accent = AppColors.Php,
                isReady = phpReady,
                cacheSize = wpCacheSize,
                projectCount = 0,
                section = RuntimeSection.RUNTIME
            ),
            RuntimeEntry(
                kind = RuntimeKind.WORDPRESS,
                title = Strings.depWpCore,
                description = Strings.depWpCoreDesc,
                version = WordPressDependencyManager.WORDPRESS_VERSION,
                icon = Icons.Outlined.Language,
                accent = AppColors.WordPress,
                isReady = wpReady,
                cacheSize = wpCacheSize,
                projectCount = wpProjectCount,
                section = RuntimeSection.RUNTIME
            ),
            RuntimeEntry(
                kind = RuntimeKind.NODE,
                title = Strings.depNodeRuntime,
                description = Strings.depNodeDesc,
                version = NodeDependencyManager.NODE_VERSION,
                icon = Icons.Outlined.Javascript,
                accent = AppColors.NodeJs,
                isReady = nodeReady,
                cacheSize = nodeCacheSize,
                projectCount = nodeProjectCount,
                section = RuntimeSection.RUNTIME
            ),
            RuntimeEntry(
                kind = RuntimeKind.PYTHON,
                title = Strings.depPythonRuntime,
                description = Strings.depPythonDesc,
                version = PythonDependencyManager.PYTHON_VERSION,
                icon = Icons.Outlined.Terminal,
                accent = AppColors.Python,
                isReady = pythonReady,
                cacheSize = pythonCacheSize,
                projectCount = pythonProjectCount,
                section = RuntimeSection.RUNTIME
            ),
            RuntimeEntry(
                kind = RuntimeKind.GO,
                title = Strings.depGoRuntime,
                description = Strings.depGoDesc,
                version = GoToolchainManager.GO_VERSION,
                icon = Icons.Outlined.RocketLaunch,
                accent = AppColors.Go,
                isReady = goReady,
                cacheSize = goCacheSize,
                projectCount = goProjectCount,
                section = RuntimeSection.RUNTIME
            ),
            RuntimeEntry(
                kind = RuntimeKind.SQLITE,
                title = Strings.depSqlitePlugin,
                description = Strings.depSqliteDesc,
                version = WordPressDependencyManager.SQLITE_PLUGIN_VERSION,
                icon = Icons.Outlined.Storage,
                accent = AppColors.SQLite,
                isReady = sqliteReady,
                cacheSize = 0L,
                projectCount = 0,
                section = RuntimeSection.PLUGIN
            )
        )
    }

    val projectStats = remember(wpProjectCount, nodeProjectCount, pythonProjectCount, goProjectCount, docsProjectCount) {
        listOf(
            ProjectStat(Strings.depWpProjects, wpProjectCount, AppColors.WordPress),
            ProjectStat(Strings.depNodeProjects, nodeProjectCount, AppColors.NodeJs),
            ProjectStat(Strings.depPythonProjects, pythonProjectCount, AppColors.Python),
            ProjectStat(Strings.depGoProjects, goProjectCount, AppColors.Go),
            ProjectStat(Strings.depDocsProjects, docsProjectCount, AppColors.NeutralAccent)
        )
    }

    fun applyMirror(mode: DownloadMirrorPreference.Mode) {
        DownloadMirrorPreference.set(context, mode)
        mirrorMode = mode
    }

    suspend fun clearKind(kind: RuntimeKind) {
        withContext(Dispatchers.IO) {
            when (kind) {
                RuntimeKind.PHP, RuntimeKind.WORDPRESS, RuntimeKind.SQLITE -> {
                    WordPressDependencyManager.clearCache(context)
                }
                RuntimeKind.NODE -> NodeDependencyManager.clearCache(context)
                RuntimeKind.PYTHON -> PythonDependencyManager.clearCache(context)
                RuntimeKind.GO -> GoDependencyManager.clearCache(context)
            }
        }
    }

    fun runInstall(kind: RuntimeKind, reinstall: Boolean = false) {
        if (isDownloading) return
        session.start(listOf(kind), Strings.depInstallSuccess) {
            if (reinstall) clearKind(it)
            it.install(context)
        }
    }

    fun runDownloadAll() {
        if (isDownloading || allReady) return
        val missing = buildList {
            if (!phpReady || !wpReady || !sqliteReady) add(RuntimeKind.WORDPRESS)
            if (!nodeReady) add(RuntimeKind.NODE)
            if (!pythonReady) add(RuntimeKind.PYTHON)
            if (!goReady) add(RuntimeKind.GO)
        }
        session.start(missing, Strings.depAllReady) { it.install(context) }
    }

    WtaScreen(
        title = Strings.runtimeDepsTitle,
        subtitle = Strings.runtimeDepsSubtitle.ifDescriptionsShown(),
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        actions = {
            IconButton(
                onClick = {
                    scope.launch { fullRefresh() }
                },
                enabled = !isDownloading && !isRefreshing
            ) {
                if (isRefreshing) {
                    WtaLoadingIndicator(size = 18.dp)
                } else {
                    Icon(Icons.Outlined.Refresh, contentDescription = Strings.refresh)
                }
            }
            if (totalCacheSize > 0) {
                IconButton(
                    onClick = { showClearAllDialog = true },
                    enabled = !isDownloading
                ) {
                    Icon(Icons.Outlined.DeleteSweep, contentDescription = Strings.depClearAll)
                }
            }
        }
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                StatusOverviewCard(
                    readyCount = readyCount,
                    totalCount = totalCount,
                    allReady = allReady,
                    totalCacheSize = totalCacheSize,
                    progress = transfer ?: session.active?.let { RuntimeProgress(Strings.preparing) },
                    cancelling = session.cancelling,
                    onDownloadAll = ::runDownloadAll,
                    onPause = { DependencyDownloadEngine.pause() },
                    onResume = { DependencyDownloadEngine.resume() },
                    onCancel = session::cancel
                )
            }

            item {
                DownloadMirrorCard(
                    mirrorMode = mirrorMode,
                    isDownloading = isDownloading,
                    onMirrorChange = ::applyMirror
                )
            }

            val runtimes = entries.filter { it.section == RuntimeSection.RUNTIME }
            val plugins = entries.filter { it.section == RuntimeSection.PLUGIN }

            if (runtimes.isNotEmpty()) {
                item {
                    SectionLabel(Strings.depSectionRuntimes)
                }
                items(runtimes, key = { it.kind.name }) { entry ->
                    RuntimeEntryCard(
                        entry = entry,
                        busy = isDownloading,
                        onInstall = { runInstall(entry.kind, reinstall = false) },
                        onReinstall = { runInstall(entry.kind, reinstall = true) },
                        onClear = { clearTarget = entry.kind }
                    )
                }
            }

            if (plugins.isNotEmpty()) {
                item {
                    SectionLabel(Strings.depSectionRuntimePlugins)
                }
                items(plugins, key = { it.kind.name }) { entry ->
                    RuntimeEntryCard(
                        entry = entry,
                        busy = isDownloading,
                        onInstall = { runInstall(entry.kind, reinstall = false) },
                        onReinstall = { runInstall(entry.kind, reinstall = true) },
                        onClear = { clearTarget = entry.kind }
                    )
                }
            }

            item {
                SectionLabel(Strings.depSectionProjects)
            }
            item {
                ProjectsCard(projectStats)
            }

            item {
                SectionLabel(Strings.depSectionStorage)
            }
            item {
                StorageCard(
                    wpCacheSize = wpCacheSize,
                    nodeCacheSize = nodeCacheSize,
                    pythonCacheSize = pythonCacheSize,
                    goCacheSize = goCacheSize,
                    totalSize = totalCacheSize,
                    enabled = !isDownloading && totalCacheSize > 0,
                    onClearAll = { showClearAllDialog = true }
                )
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showClearAllDialog) {
        WtaAlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            icon = Icons.Outlined.DeleteSweep,
            iconTint = MaterialTheme.colorScheme.error,
            title = Strings.depClearAll,
            text = Strings.depClearConfirm,
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearAllDialog = false
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                WordPressDependencyManager.clearCache(context)
                                NodeDependencyManager.clearCache(context)
                                PythonDependencyManager.clearCache(context)
                                GoDependencyManager.clearCache(context)
                            }
                            refreshReadyFlags()
                            refreshSizesAndProjects()
                            snackbarHostState.showSnackbar(Strings.depClearDone)
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text(Strings.btnConfirm)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllDialog = false }) {
                    Text(Strings.btnCancel)
                }
            }
        )
    }

    clearTarget?.let { kind ->
        val label = when (kind) {
            RuntimeKind.PHP, RuntimeKind.WORDPRESS, RuntimeKind.SQLITE -> "WordPress"
            RuntimeKind.NODE -> "Node.js"
            RuntimeKind.PYTHON -> "Python"
            RuntimeKind.GO -> "Go"
        }
        WtaAlertDialog(
            onDismissRequest = { clearTarget = null },
            icon = Icons.Outlined.Delete,
            iconTint = MaterialTheme.colorScheme.error,
            title = Strings.depClearRuntime,
            text = Strings.depConfirmClearCache(label),
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = kind
                        clearTarget = null
                        scope.launch {
                            clearKind(target)
                            refreshReadyFlags()
                            refreshSizesAndProjects()
                            snackbarHostState.showSnackbar(Strings.depClearDone)
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text(Strings.confirm)
                }
            },
            dismissButton = {
                TextButton(onClick = { clearTarget = null }) {
                    Text(Strings.btnCancel)
                }
            }
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
    )
}

@Composable
private fun StatusOverviewCard(
    readyCount: Int,
    totalCount: Int,
    allReady: Boolean,
    totalCacheSize: Long,
    progress: RuntimeProgress?,
    cancelling: Boolean,
    onDownloadAll: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit
) {
    val isDownloading = progress != null
    val isPaused = progress?.paused == true
    val statusColor = when {
        isDownloading -> MaterialTheme.colorScheme.primary
        allReady -> WtaColors.semantic.success
        else -> MaterialTheme.colorScheme.tertiary
    }
    WtaCard(tone = WtaCardTone.Surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(MaterialTheme.motionScheme.fastSpatialSpec())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(statusColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when {
                            cancelling -> Icons.Outlined.Speed
                            isPaused -> Icons.Filled.Pause
                            isDownloading -> Icons.Outlined.CloudDownload
                            allReady -> Icons.Filled.CheckCircle
                            else -> Icons.Outlined.Speed
                        },
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (allReady) Strings.depAllReady else Strings.depSomeNotReady,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = Strings.depReadyOfTotal(readyCount, totalCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatSize(totalCacheSize),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = Strings.depTotalStorage,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (progress == null) {
                LinearProgressIndicator(
                    progress = { readyCount.toFloat() / totalCount },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                    color = statusColor,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    gapSize = ProgressIndicatorDefaults.LinearIndicatorTrackGapSize
                )
                if (!allReady) {
                    WtaButton(
                        onClick = onDownloadAll,
                        text = Strings.depDownloadAll,
                        variant = WtaButtonVariant.Primary,
                        modifier = Modifier.fillMaxWidth(),
                        leadingIcon = Icons.Outlined.CloudDownload
                    )
                }
            } else if (cancelling) {
                Text(Strings.downloadCanceled, style = MaterialTheme.typography.bodySmall)
            } else {
                RuntimeTaskProgress(progress)
                if (progress.transferStart != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WtaButton(
                            onClick = { if (isPaused) onResume() else onPause() },
                            text = if (isPaused) Strings.depDlResume else Strings.depDlPause,
                            variant = WtaButtonVariant.Tonal,
                            size = WtaButtonSize.Small,
                            leadingIcon = if (isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                            modifier = Modifier.weight(1f)
                        )
                        WtaButton(
                            onClick = onCancel,
                            text = Strings.depDlCancel,
                            variant = WtaButtonVariant.Outlined,
                            size = WtaButtonSize.Small,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadMirrorCard(
    mirrorMode: DownloadMirrorPreference.Mode,
    isDownloading: Boolean,
    onMirrorChange: (DownloadMirrorPreference.Mode) -> Unit
) {

    WtaCard(tone = WtaCardTone.Surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = Strings.depMirrorSource,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            if (LocalShowDescriptions.current) {
                Text(
                    text = Strings.depMirrorDesc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WtaChip(
                    selected = mirrorMode == DownloadMirrorPreference.Mode.CN,
                    onClick = { onMirrorChange(DownloadMirrorPreference.Mode.CN) },
                    label = Strings.depMirrorCN,
                    enabled = !isDownloading
                )
                WtaChip(
                    selected = mirrorMode == DownloadMirrorPreference.Mode.GLOBAL,
                    onClick = { onMirrorChange(DownloadMirrorPreference.Mode.GLOBAL) },
                    label = Strings.depMirrorGlobal,
                    enabled = !isDownloading
                )
                WtaChip(
                    selected = mirrorMode == DownloadMirrorPreference.Mode.AUTO,
                    onClick = { onMirrorChange(DownloadMirrorPreference.Mode.AUTO) },
                    label = Strings.depMirrorAuto,
                    enabled = !isDownloading
                )
            }
        }
    }
}

@Composable
private fun RuntimeEntryCard(
    entry: RuntimeEntry,
    busy: Boolean,
    onInstall: () -> Unit,
    onReinstall: () -> Unit,
    onClear: () -> Unit
) {
    WtaCard(tone = WtaCardTone.Surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(entry.accent.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        entry.icon,
                        contentDescription = null,
                        tint = entry.accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = entry.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(Modifier.width(8.dp))
                        StatusBadge(
                            text = if (entry.isReady) Strings.depStatusReady else Strings.depStatusNotInstalled,
                            ready = entry.isReady
                        )
                    }
                    if (LocalShowDescriptions.current) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = entry.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        MetaChip("v${entry.version}")
                        if (entry.cacheSize > 0) {
                            MetaChip(formatSize(entry.cacheSize))
                        }
                        if (entry.projectCount > 0) {
                            MetaChip(Strings.depProjectCount(entry.projectCount))
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!entry.isReady) {
                    WtaButton(
                        onClick = onInstall,
                        text = Strings.depInstall,
                        variant = WtaButtonVariant.Tonal,
                        size = WtaButtonSize.Small,
                        enabled = !busy,
                        leadingIcon = Icons.Filled.Download,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    WtaButton(
                        onClick = onReinstall,
                        text = Strings.depReinstall,
                        variant = WtaButtonVariant.Tonal,
                        size = WtaButtonSize.Small,
                        enabled = !busy,
                        leadingIcon = Icons.Outlined.Refresh,
                        modifier = Modifier.weight(1f)
                    )
                    WtaButton(
                        onClick = onClear,
                        text = Strings.depClearRuntime,
                        variant = WtaButtonVariant.Outlined,
                        size = WtaButtonSize.Small,
                        enabled = !busy,
                        leadingIcon = Icons.Outlined.Delete,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusBadge(text: String, ready: Boolean) {
    val container = if (ready) {
        WtaColors.semantic.success.copy(alpha = 0.12f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val content = if (ready) {
        WtaColors.semantic.success
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = CircleShape,
        color = container,
        contentColor = content
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun MetaChip(text: String) {
    Surface(
        shape = RoundedCornerShape(WtaRadius.Chip),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProjectsCard(stats: List<ProjectStat>) {
    WtaCard(
        tone = WtaCardTone.Surface,
        contentPadding = PaddingValues(12.dp)
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            stats.forEach { stat ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(stat.color)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stat.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${stat.count}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StorageCard(
    wpCacheSize: Long,
    nodeCacheSize: Long,
    pythonCacheSize: Long,
    goCacheSize: Long,
    totalSize: Long,
    enabled: Boolean,
    onClearAll: () -> Unit
) {
    WtaCard(tone = WtaCardTone.Surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = Strings.depTotalStorage,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = formatSize(totalSize),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (totalSize > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape)
                ) {
                    listOf(
                        wpCacheSize to AppColors.WordPress,
                        nodeCacheSize to AppColors.NodeJs,
                        pythonCacheSize to AppColors.Python,
                        goCacheSize to AppColors.Go
                    ).filter { it.first > 0 }.forEach { (size, color) ->
                        val fraction = (size.toFloat() / totalSize).coerceAtLeast(0.01f)
                        Box(
                            modifier = Modifier
                                .weight(fraction, true)
                                .fillMaxHeight()
                                .background(color)
                        )
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (wpCacheSize > 0) {
                        StorageLegendItem("WordPress", wpCacheSize, AppColors.WordPress)
                    }
                    if (nodeCacheSize > 0) {
                        StorageLegendItem("Node.js", nodeCacheSize, AppColors.NodeJs)
                    }
                    if (pythonCacheSize > 0) {
                        StorageLegendItem("Python", pythonCacheSize, AppColors.Python)
                    }
                    if (goCacheSize > 0) {
                        StorageLegendItem("Go", goCacheSize, AppColors.Go)
                    }
                }
            } else {
                Text(
                    text = Strings.depStorageEmpty,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            WtaButton(
                onClick = onClearAll,
                text = Strings.depClearAll,
                variant = WtaButtonVariant.Outlined,
                modifier = Modifier.fillMaxWidth(),
                enabled = enabled,
                leadingIcon = Icons.Outlined.DeleteForever
            )
        }
    }
}

@Composable
private fun StorageLegendItem(label: String, size: Long, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = "$label ${formatSize(size)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun formatSize(bytes: Long): String {
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        bytes < 1024L * 1024 * 1024 -> String.format(Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0))
        else -> String.format(Locale.getDefault(), "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    }
}

private fun countSubdirs(dir: File): Int {
    if (!dir.exists()) return 0
    return dir.listFiles()?.count { it.isDirectory } ?: 0
}
