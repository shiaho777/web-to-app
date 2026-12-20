package com.webtoapp.ui.screens

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.ForkRight
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.webtoapp.R
import com.webtoapp.core.agent.mcp.HostMcpController
import com.webtoapp.core.host.HostPermission
import com.webtoapp.core.host.HostRuntimePrefs
import com.webtoapp.core.i18n.AppLanguage
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.update.ApkUpdateInstaller
import com.webtoapp.core.update.UpdateChecker
import com.webtoapp.core.update.UpdateDownloadState
import com.webtoapp.ui.design.rememberHapticClick
import com.webtoapp.ui.design.wtaControlIndication
import com.webtoapp.ui.design.WtaAlertDialog
import com.webtoapp.ui.design.WtaButton
import com.webtoapp.ui.design.WtaButtonSize
import com.webtoapp.ui.design.WtaButtonVariant
import com.webtoapp.ui.design.WtaCard
import com.webtoapp.ui.design.WtaCardTone
import com.webtoapp.ui.design.WtaExpandIn
import com.webtoapp.ui.components.permissionSummary
import com.webtoapp.ui.components.permissionTitle
import com.webtoapp.ui.design.WtaBadge
import com.webtoapp.ui.design.WtaIconButton
import com.webtoapp.ui.design.WtaIconPlate
import com.webtoapp.ui.design.WtaLoadingIndicator
import com.webtoapp.ui.design.WtaMotion
import com.webtoapp.ui.design.WtaRadius
import com.webtoapp.ui.design.WtaScreen
import com.webtoapp.ui.design.WtaSection
import com.webtoapp.ui.design.WtaSectionDivider
import com.webtoapp.ui.design.WtaSegmentedRow
import com.webtoapp.ui.design.WtaSettingCard
import com.webtoapp.ui.design.WtaSettingRow
import com.webtoapp.ui.design.WtaShrinkOut
import com.webtoapp.ui.design.WtaSize
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.design.WtaToggleRow
import com.webtoapp.ui.design.disclosureRotation
import com.webtoapp.ui.design.progressMotionEnabled
import com.webtoapp.ui.theme.GitHubColors
import com.webtoapp.ui.theme.LocalIsDarkTheme
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.ThemeManager
import com.webtoapp.ui.theme.ifDescriptionsShown
import com.webtoapp.ui.webview.WebViewDocumentActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val inverseContactIconColors = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f
        )
    )
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val version = remember(context) { com.webtoapp.core.host.AppVersionInfo.read(context) }
    val updates = rememberAboutUpdates(version.name)
    var showProjects by rememberSaveable { mutableStateOf(false) }

    val reveal = com.webtoapp.ui.design.LocalWtaSettingReveal.current
    val first = when {
        reveal == null -> 0
        reveal.contains(Strings.hostPermissionsTitle) -> 3
        else -> 2
    }
    WtaScreen(title = Strings.about, onBack = onBack) {
        LazyColumn(
            state = androidx.compose.foundation.lazy.rememberLazyListState(first),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                horizontal = WtaSpacing.ScreenHorizontal,
                vertical = WtaSpacing.ScreenVertical
            ),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.SectionGap)
        ) {
            item(key = "hero") {
                AboutHeaderCard(
                    versionName = version.name,
                    versionCode = version.code,
                    updateCheckEnabled = !com.webtoapp.BuildConfig.FDROID,
                    updates = updates
                )
            }
            item(key = "help") { AboutSupport(version) }
            item(key = "preferences") { AboutPreferences() }
            item(key = "permissions") { AboutHostPermissions() }
            item(key = "community") { ContactGrid(onProjects = { showProjects = true }) }
            item(key = "legal") { TrustAndLicensesCard() }
            item(key = "footer") { MadeWithLoveFooter() }
        }
    }
    if (showProjects) {
        OtherProjectsSheet { showProjects = false }
    }
}

@Composable
private fun AboutHostPermissions() {
    val context = LocalContext.current
    val permissions = remember { HostPermission.manageable() }
    if (permissions.isEmpty()) return
    var granted by remember(context) { mutableStateOf(permissions.associateWith { it.isGranted(context) }) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        granted = permissions.associateWith { it.isGranted(context) }
    }

    WtaSection(title = Strings.hostPermissionsTitle) {
        WtaSettingCard {
            permissions.forEachIndexed { index, permission ->
                if (index > 0) WtaSectionDivider()
                val allowed = granted[permission] == true
                WtaSettingRow(
                    title = permission.permissionTitle,
                    subtitle = permission.permissionSummary.ifDescriptionsShown(),
                    icon = when (permission) {
                        HostPermission.NOTIFICATIONS -> Icons.Rounded.Notifications
                        HostPermission.LEGACY_STORAGE -> Icons.Rounded.Folder
                    },
                    onClick = {
                        if (!permission.openSettings(context)) {
                            Toast.makeText(context, Strings.hostPermissionSettingsUnavailable, Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    WtaBadge(
                        text = if (allowed) Strings.granted else Strings.hostPermissionNotGranted,
                        icon = Icons.Rounded.NorthEast,
                        containerColor = if (allowed) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = if (allowed) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun AboutPreferences() {
    WtaSection(
        title = aboutPreferencesTitle()
    ) {
        WtaSettingCard {
            DescriptionsToggle()
            WtaSectionDivider()
            ListThumbnailsToggle()
            WtaSectionDivider()
            AutoHealthChecksToggle()
            WtaSectionDivider()
            SeparateTasksToggle()
            WtaSectionDivider()
            AdvancedFeaturesToggle()
            WtaSectionDivider()
            LocalMcpSettings()
        }
    }
}

@Composable
private fun DescriptionsToggle() {
    val context = LocalContext.current
    val themeManager = remember { ThemeManager.getInstance(context) }
    val showDescriptions by themeManager.showDescriptionsFlow.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    WtaToggleRow(
        title = Strings.showDescriptions,
        checked = showDescriptions,
        onCheckedChange = { scope.launch { themeManager.setShowDescriptions(it) } },
        subtitle = Strings.showDescriptionsHint.ifDescriptionsShown(),
        icon = Icons.Rounded.Subtitles
    )
}

@Composable
private fun ListThumbnailsToggle() {
    val context = LocalContext.current
    val themeManager = remember { ThemeManager.getInstance(context) }
    val enabled by themeManager.showListThumbnailsFlow.collectAsStateWithLifecycle(initialValue = true)
    val scope = rememberCoroutineScope()

    WtaToggleRow(
        title = Strings.showListThumbnails,
        checked = enabled,
        onCheckedChange = { scope.launch { themeManager.setShowListThumbnails(it) } },
        subtitle = Strings.showListThumbnailsHint.ifDescriptionsShown(),
        icon = Icons.Rounded.Image
    )
}

@Composable
private fun AutoHealthChecksToggle() {
    val context = LocalContext.current
    val themeManager = remember { ThemeManager.getInstance(context) }
    val enabled by themeManager.autoHealthChecksFlow.collectAsStateWithLifecycle(initialValue = true)
    val scope = rememberCoroutineScope()

    WtaToggleRow(
        title = Strings.autoHealthChecks,
        checked = enabled,
        onCheckedChange = { scope.launch { themeManager.setAutoHealthChecks(it) } },
        subtitle = Strings.autoHealthChecksHint.ifDescriptionsShown(),
        icon = Icons.Rounded.HealthAndSafety
    )
}

@Composable
private fun AutoUpdateToggle() {
    val context = LocalContext.current
    val updatePrefs = remember { com.webtoapp.core.update.UpdatePrefs.getInstance(context) }
    val autoCheck by updatePrefs.autoCheckFlow.collectAsStateWithLifecycle(initialValue = true)
    val scope = rememberCoroutineScope()

    WtaToggleRow(
        title = Strings.autoCheckUpdates,
        checked = autoCheck,
        onCheckedChange = { scope.launch { updatePrefs.setAutoCheckEnabled(it) } },
        subtitle = Strings.autoCheckUpdatesDesc.ifDescriptionsShown(),
        icon = Icons.Rounded.SystemUpdate
    )
}

@Composable
private fun AdvancedFeaturesToggle() {
    val context = LocalContext.current
    val hostPrefs = remember { HostRuntimePrefs.getInstance(context) }
    val enabled by hostPrefs.advancedFeaturesFlow.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    WtaToggleRow(
        title = Strings.advancedFeatures,
        checked = enabled,
        onCheckedChange = { scope.launch { hostPrefs.setAdvancedFeaturesEnabled(it) } },
        subtitle = Strings.advancedFeaturesDesc.ifDescriptionsShown(),
        icon = Icons.Rounded.Tune
    )
}

@Composable
private fun SeparateTasksToggle() {
    val context = LocalContext.current
    val hostPrefs = remember { HostRuntimePrefs.getInstance(context) }
    val separateTasks by hostPrefs.separateTasksFlow.collectAsStateWithLifecycle()

    WtaToggleRow(
        title = Strings.webAppSeparateTasks,
        checked = separateTasks,
        onCheckedChange = { enabled ->
            hostPrefs.setSeparateTasksEnabled(enabled)
            if (!enabled) {
                WebViewDocumentActivity.finishAllDocumentTasks()
            }
        },
        subtitle = Strings.webAppSeparateTasksDesc.ifDescriptionsShown(),
        icon = Icons.Rounded.FilterNone
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LocalMcpSettings() {
    val context = LocalContext.current
    val hostPrefs = remember { HostRuntimePrefs.getInstance(context) }
    val mcp by hostPrefs.mcpFlow.collectAsStateWithLifecycle()
    val status by HostMcpController.status.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    Column {
        WtaToggleRow(
            title = Strings.localMcp,
            checked = mcp.enabled,
            onCheckedChange = { enabled ->
                scope.launch {
                    hostPrefs.setMcpEnabled(enabled)
                    HostMcpController.apply(context.applicationContext)
                }
            },
            subtitle = Strings.localMcpDesc.ifDescriptionsShown(),
            icon = Icons.Rounded.Hub
        )
        AnimatedVisibility(
            visible = mcp.enabled,
            enter = com.webtoapp.ui.animation.CardExpandTransition,
            exit = com.webtoapp.ui.animation.CardCollapseTransition
        ) {
            Column {
                WtaSectionDivider()
                Column(
                    modifier = Modifier.padding(
                        horizontal = WtaSpacing.RowHorizontal,
                        vertical = WtaSpacing.ContentGap
                    ),
                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
                ) {
                    val port = (status as? HostMcpController.Status.Running)?.port ?: mcp.port
                    CopyOnLongPressText(
                        text = "http://127.0.0.1:$port/mcp",
                        clipLabel = "webtoapp-mcp-url",
                        toast = Strings.localMcpAddressCopied,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (mcp.token.isNotEmpty()) {
                        CopyOnLongPressText(
                            text = mcp.token,
                            clipLabel = "webtoapp-mcp-token",
                            toast = Strings.localMcpTokenCopied,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    val failed = status as? HostMcpController.Status.Failed
                    if (failed != null) {
                        Text(
                            text = Strings.localMcpBindFailed(failed.message),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    if (LocalShowDescriptions.current) {
                        Text(
                            text = Strings.localMcpAdb(port),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                    ) {
                        TextButton(onClick = {
                            context.copyToClipboard(
                                "webtoapp-mcp",
                                HostMcpController.configSnippet(port, mcp.token)
                            )
                            Toast.makeText(context, Strings.localMcpCopied, Toast.LENGTH_SHORT).show()
                        }) {
                            Text(Strings.localMcpCopyConfig)
                        }
                        TextButton(onClick = {
                            scope.launch { hostPrefs.rotateMcpToken() }
                        }) {
                            Text(Strings.localMcpRotateToken)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CopyOnLongPressText(
    text: String,
    clipLabel: String,
    toast: String,
    style: TextStyle,
    color: Color,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    Text(
        text = text,
        style = style,
        color = color,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = {},
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    context.copyToClipboard(clipLabel, text)
                    Toast.makeText(context, toast, Toast.LENGTH_SHORT).show()
                }
            )
    )
}

private class UpdateActions(
    val checking: Boolean,
    val result: UpdateChecker.Result?,
    val check: () -> Unit,
    val details: () -> Unit,
    val history: () -> Unit
)

@Composable
private fun rememberAboutUpdates(versionName: String): UpdateActions {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var updateResult by remember { mutableStateOf<UpdateChecker.Result?>(null) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var downloadState by remember { mutableStateOf<UpdateDownloadState>(UpdateDownloadState.Idle) }
    var showInstallPermissionDialog by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var historyLoading by remember { mutableStateOf(false) }
    var historyError by remember { mutableStateOf<String?>(null) }
    var historyReleases by remember { mutableStateOf<List<UpdateChecker.ReleaseSummary>>(emptyList()) }
    val historyDownloadStates = remember { androidx.compose.runtime.mutableStateMapOf<String, UpdateDownloadState>() }
    var downloadJob by remember { mutableStateOf<Job?>(null) }
    var request by remember { mutableStateOf<Any?>(null) }
    var activeTag by remember { mutableStateOf<String?>(null) }

    fun stopDownload() {
        request = null
        downloadJob?.cancel()
        downloadJob = null
        activeTag?.let { tag ->
            if (historyDownloadStates[tag] !is UpdateDownloadState.Done) historyDownloadStates.remove(tag)
        }
        activeTag = null
        downloadState = UpdateDownloadState.Idle
    }

    DisposableEffect(Unit) {
        onDispose { downloadJob?.cancel() }
    }

    fun download(url: String, version: String, sha256: String?, tag: String? = null) {
        stopDownload()
        activeTag = tag
        val token = Any()
        request = token
        downloadJob = ApkUpdateInstaller.download(
            context = context,
            url = url,
            version = version,
            expectedSha256 = sha256
        ) { state ->
            scope.launch(Dispatchers.Main) {
                if (request === token) {
                    if (tag == null) downloadState = state else historyDownloadStates[tag] = state
                }
            }
        }
    }

    fun install(file: java.io.File) {
        if (!com.webtoapp.core.apkbuilder.ApkInstaller.canInstallFromThisApp(context)) {
            showInstallPermissionDialog = true
        } else if (!com.webtoapp.core.apkbuilder.ApkInstaller.install(context.applicationContext, file)) {
            Toast.makeText(context, Strings.fileManagerInstallFailed, Toast.LENGTH_SHORT).show()
        }
    }

    fun loadHistory() {
        if (historyLoading) return
        historyLoading = true
        historyError = null
        scope.launch {
            try {
                historyReleases = UpdateChecker.fetchAllReleases()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                historyError = e.message ?: e.javaClass.simpleName
            } finally {
                historyLoading = false
            }
        }
    }

    if (showInstallPermissionDialog) {
        com.webtoapp.ui.components.InstallPermissionDialog(
            onDismiss = { showInstallPermissionDialog = false }
        )
    }
    if (showUpdateDialog && !com.webtoapp.BuildConfig.FDROID) {
        UpdateCheckDialog(
            result = requireNotNull(updateResult),
            currentVersionName = versionName,
            downloadState = downloadState,
            onDownload = { info -> download(info.downloadUrl, info.version, info.sha256) },
            onCancelDownload = ::stopDownload,
            onInstall = ::install,
            onDismiss = {
                stopDownload()
                showUpdateDialog = false
            },
            onSkipVersion = { version ->
                scope.launch { com.webtoapp.core.update.UpdatePrefs.getInstance(context).setSkippedVersion(version) }
                showUpdateDialog = false
            }
        )
    }
    if (showHistorySheet) {
        VersionHistorySheet(
            releases = historyReleases,
            loading = historyLoading,
            error = historyError,
            currentVersion = versionName,
            downloadStates = historyDownloadStates,
            onDownload = { release ->
                release.downloadUrl?.let { download(it, release.version, release.sha256, release.tag) }
            },
            onCancelDownload = ::stopDownload,
            onInstall = ::install,
            onRetry = ::loadHistory,
            onDismiss = {
                stopDownload()
                showHistorySheet = false
            }
        )
    }

    return UpdateActions(
        checking = isCheckingUpdate,
        result = updateResult,
        check = {
            if (!isCheckingUpdate && !com.webtoapp.BuildConfig.FDROID) {
                isCheckingUpdate = true
                updateResult = null
                scope.launch {
                    try {
                        updateResult = UpdateChecker.check(versionName)
                    } finally {
                        isCheckingUpdate = false
                    }
                }
            }
        },
        details = { if (updateResult != null) showUpdateDialog = true },
        history = {
            showHistorySheet = true
            if (historyReleases.isEmpty()) loadHistory()
        }
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AboutHeaderCard(
    versionName: String,
    versionCode: Long,
    updateCheckEnabled: Boolean,
    updates: UpdateActions
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val copied = versionCopiedToast()
    val copyLabel = Strings.aboutCopyVersion
    val author = aboutAuthorByLine()
    WtaSettingCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(WtaSpacing.Large),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)
            ) {
                Image(
                    painter = painterResource(R.drawable.about_avatar),
                    contentDescription = null,
                    modifier = Modifier.size(62.dp).clip(MaterialTheme.shapes.large),
                    contentScale = ContentScale.Crop
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("WebToApp", style = MaterialTheme.typography.titleLargeEmphasized)
                    Text(
                        "v$versionName ($versionCode)  ·  $author",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
                WtaIconButton(
                    icon = Icons.Rounded.ContentCopy,
                    contentDescription = copyLabel,
                    tonal = true,
                    onClick = {
                        context.copyToClipboard(copyLabel, "WebToApp v$versionName ($versionCode)")
                        Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
                    }
                )
            }
            if (LocalShowDescriptions.current) {
                Text(
                    Strings.aboutAppDescription,
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            if (!updateCheckEnabled) {
                Text(Strings.fdroidUpdatesManaged, style = MaterialTheme.typography.bodySmall)
            }
            VersionActions(updateCheckEnabled, updates)
        }
        if (updateCheckEnabled) {
            WtaSectionDivider()
            AutoUpdateToggle()
        }
    }
}

@Composable
private fun VersionActions(updateCheckEnabled: Boolean, updates: UpdateActions) {
    val result = updates.result
    val failed = result is UpdateChecker.Result.Failed
    val available = result is UpdateChecker.Result.UpdateAvailable
    val status = when {
        updates.checking -> Strings.updateChecking
        result is UpdateChecker.Result.UpToDate -> Strings.updateUpToDate
        result is UpdateChecker.Result.UpdateAvailable -> "${Strings.updateAvailableTitle} v${result.info.version}"
        failed -> Strings.aboutCheckFailed
        else -> null
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stacked = maxWidth < 290.dp || LocalDensity.current.fontScale > 1.2f
        val actions: @Composable (Modifier) -> Unit = { width ->
            if (updateCheckEnabled) {
                WtaButton(
                    onClick = if (available) updates.details else updates.check,
                    enabled = !updates.checking,
                    text = when {
                        available -> Strings.viewDetails
                        failed -> Strings.updateRetry
                        else -> Strings.updateCheckTitle
                    },
                    leadingIcon = if (available) Icons.Outlined.Download else Icons.Outlined.Sync,
                    size = WtaButtonSize.Small,
                    modifier = width
                )
            }
            WtaButton(
                onClick = updates.history,
                text = Strings.versionHistoryTitle,
                leadingIcon = Icons.Rounded.History,
                variant = WtaButtonVariant.Tonal,
                size = WtaButtonSize.Small,
                modifier = width
            )
        }
        if (stacked) {
            Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) { actions(Modifier.fillMaxWidth()) }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) { actions(Modifier.weight(1f)) }
        }
    }
    AnimatedVisibility(visible = status != null, enter = WtaExpandIn, exit = WtaShrinkOut) {
        Row(
            Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
        ) {
            if (updates.checking) WtaLoadingIndicator(size = 18.dp)
            Text(
                status.orEmpty(), Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge,
                color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
            if (failed) {
                WtaButton(
                    onClick = updates.details, text = Strings.viewDetails,
                    variant = WtaButtonVariant.Text, size = WtaButtonSize.Small
                )
            }
        }
    }
}

@Composable
private fun ContactGrid(onProjects: () -> Unit) {
    val context = LocalContext.current
    val groupWord = groupWord()
    val qqCopied = qqCopiedToast()

    val issues = Strings.aboutIssues
    val entries = remember(groupWord, qqCopied, issues) {
        listOf(
            ContactEntry(
                iconAsset = "docs",
                label = issues,
                value = "GitHub Issues",
                action = ContactAction.OpenUrl("$AboutProjectUrl/issues")
            ),
            ContactEntry(
                iconAsset = "telegram",
                label = "Telegram",
                value = "@webtoapp777",
                action = ContactAction.OpenUrl("https://t.me/webtoapp777")
            ),
            ContactEntry(
                iconAsset = "x",
                label = "X",
                value = "@shiaho777",
                action = ContactAction.OpenUrl("https://x.com/shiaho777"),
                invertInLightTheme = true
            ),
            ContactEntry(
                iconAsset = "bilibili",
                label = "Bilibili",
                value = "b23.tv/8mGDo2N",
                action = ContactAction.OpenUrl("https://b23.tv/8mGDo2N")
            ),
            ContactEntry(
                iconAsset = "qq",
                label = "QQ $groupWord",
                value = "1041130206",
                action = ContactAction.CopyText(
                    label = "QQ Group",
                    text = "1041130206",
                    toast = qqCopied
                )
            ),
            ContactEntry(
                iconAsset = "projects",
                label = "Shiaho",
                value = "@shiaho777",
                action = ContactAction.OpenUrl("https://github.com/shiaho777")
            )
        )
    }

    val onContactAction: (ContactAction) -> Unit = remember(context) {
        { action ->
            when (action) {
                is ContactAction.OpenUrl -> context.openUrl(action.url)
                is ContactAction.CopyText -> {
                    context.copyToClipboard(action.label, action.text)
                    Toast.makeText(context, action.toast, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    WtaSection(
        title = Strings.aboutCommunity
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val minTileWidth = 168.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
            val columns = if (maxWidth >= minTileWidth * 2 + WtaSpacing.CardGap) 2 else 1

            Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.CardGap)) {
                GitHubRepoCard(onClick = { context.openUrl(AboutProjectUrl) })
                entries.chunked(columns).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(WtaSpacing.CardGap)) {
                        row.forEach { entry ->
                            ContactTile(
                                entry = entry,
                                modifier = Modifier.weight(1f),
                                onAction = onContactAction
                            )
                        }
                    }
                }
            }
        }
        WtaSettingCard {
            AboutAction(Icons.Outlined.ForkRight, Strings.contributeTitle, Strings.contributeDesc.ifDescriptionsShown(), external = true) {
                context.openUrl("$AboutProjectUrl/blob/main/.github/CONTRIBUTING.md")
            }
            WtaSectionDivider()
            AboutAction(Icons.Rounded.Groups, Strings.contributorsTitle, Strings.contributorsDesc.ifDescriptionsShown(), external = true) {
                context.openUrl("$AboutProjectUrl/graphs/contributors")
            }
            WtaSectionDivider()
            AboutAction(Icons.Rounded.Book, otherProjectsTitle(), onClick = onProjects)
        }
    }
}

private data class ContactEntry(
    val iconAsset: String,
    val label: String,
    val value: String,
    val action: ContactAction,
    val invertInLightTheme: Boolean = false
)

private sealed interface ContactAction {
    data class OpenUrl(val url: String) : ContactAction
    data class CopyText(
        val label: String,
        val text: String,
        val toast: String
    ) : ContactAction
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GitHubRepoCard(onClick: () -> Unit) {
    val isDark = LocalIsDarkTheme.current
    val badgeColor = if (isDark) GitHubColors.Light else GitHubColors.Dark
    val markColor = if (isDark) GitHubColors.Dark else Color.White

    WtaCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        tone = WtaCardTone.Elevated,
        contentPadding = PaddingValues(
            horizontal = WtaSpacing.RowHorizontal,
            vertical = WtaSpacing.ContentGap
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(WtaSize.IconPlate)
                    .clip(RoundedCornerShape(WtaRadius.IconPlate))
                    .background(badgeColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_github_mark),
                    contentDescription = null,
                    modifier = Modifier.size(WtaSize.Icon),
                    tint = markColor
                )
            }
            Spacer(Modifier.width(WtaSpacing.IconTextGap))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "shiaho777 / web-to-app",
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                AnimatedVisibility(visible = LocalShowDescriptions.current, enter = WtaExpandIn, exit = WtaShrinkOut) {
                    Text(
                        text = "github.com/shiaho777/web-to-app",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(WtaSpacing.Small))
            Icon(
                imageVector = Icons.Rounded.NorthEast,
                contentDescription = null,
                modifier = Modifier.size(WtaSize.IconSmall),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ContactTile(
    entry: ContactEntry,
    modifier: Modifier = Modifier,
    onAction: (ContactAction) -> Unit
) {
    WtaCard(
        onClick = { onAction(entry.action) },
        modifier = modifier,
        tone = WtaCardTone.Surface,
        contentPadding = PaddingValues(
            horizontal = WtaSpacing.Medium,
            vertical = WtaSpacing.Small
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = "file:///android_asset/contact_icons/${entry.iconAsset}.png",
                contentDescription = null,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(WtaRadius.IconPlate)),
                colorFilter = if (entry.invertInLightTheme && !LocalIsDarkTheme.current) {
                    inverseContactIconColors
                } else {
                    null
                }
            )
            Spacer(Modifier.width(WtaSpacing.Small))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = entry.label,
                    style = MaterialTheme.typography.labelLargeEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = entry.value,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (entry.action is ContactAction.CopyText) {
                Spacer(Modifier.width(WtaSpacing.Tiny))
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = Strings.copy,
                    modifier = Modifier.size(WtaSize.IconSmall),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TrustAndLicensesCard() {
    var license by rememberSaveable { mutableStateOf<AboutLicense?>(null) }
    var showPrivacy by rememberSaveable { mutableStateOf(false) }
    var showDisclaimer by rememberSaveable { mutableStateOf(false) }

    WtaSection(title = Strings.aboutLegal) {
        WtaSettingCard {
            AboutAction(Icons.Rounded.Policy, Strings.privacyStatement, Strings.privacyStatementDesc.ifDescriptionsShown()) {
                showPrivacy = true
            }
            WtaSectionDivider()
            AboutAction(Icons.Rounded.Description, Strings.legalDisclaimer) { showDisclaimer = true }
            WtaSectionDivider()
            AboutAction(Icons.Rounded.Code, Strings.projectLicenseSection, "The Unlicense") {
                license = AboutLicense.Project
            }
            WtaSectionDivider()
            AboutAction(Icons.Rounded.FilterNone, Strings.thirdPartyLicenses, Strings.thirdPartyLicensesDesc.ifDescriptionsShown()) {
                license = AboutLicense.Dependencies
            }
        }
    }
    license?.let { AboutLicenseSheet(it) { license = null } }
    if (showPrivacy) PrivacyStatementSheet { showPrivacy = false }
    if (showDisclaimer) {
        HostModalSheet(onDismiss = { showDisclaimer = false }) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(WtaSpacing.Large),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.Large)
            ) {
                Text(Strings.legalDisclaimer, style = MaterialTheme.typography.titleLarge)
                LegalSection(Strings.legalDisclaimerTitle1, Strings.legalDisclaimerContent1, 0)
                LegalSection(Strings.legalDisclaimerTitle2, Strings.legalDisclaimerContent2, 1)
                LegalSection(Strings.legalDisclaimerTitle3, Strings.legalDisclaimerContent3, 2)
                LegalSection(Strings.legalDisclaimerTitle4, Strings.legalDisclaimerContent4, 3)
                LegalSection(Strings.legalDisclaimerTitle5, Strings.legalDisclaimerContent5, 4)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LegalSection(title: String, content: String, shapeIndex: Int) {
    val colors = MaterialTheme.colorScheme
    val markerColor = when (shapeIndex % 3) {
        0 -> colors.primary
        1 -> colors.secondary
        else -> colors.tertiary
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(markerColor)
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLargeEmphasized,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            text = content,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 18.dp)
        )
    }
}

@Composable
private fun UpdateCheckDialog(
    result: UpdateChecker.Result,
    currentVersionName: String,
    downloadState: UpdateDownloadState,
    onDownload: (UpdateChecker.ReleaseInfo) -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: (java.io.File) -> Unit,
    onDismiss: () -> Unit,
    onSkipVersion: ((String) -> Unit)? = null
) {
    val available = result as? UpdateChecker.Result.UpdateAvailable
    val downloading = downloadState is UpdateDownloadState.Downloading ||
        downloadState is UpdateDownloadState.Verifying
    val hasActionButton = available != null ||
        downloadState is UpdateDownloadState.Done

    WtaAlertDialog(
        onDismissRequest = {
            if (!downloading) onDismiss()
        },
        icon = Icons.Outlined.Sync,
        iconTint = MaterialTheme.colorScheme.primary,
        title = Strings.updateCheckTitle,
        content = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                when {
                    available != null -> {
                        UpdateAvailableContent(
                            info = available.info,
                            currentVersion = available.currentVersion,
                            downloadState = downloadState
                        )
                        if (onSkipVersion != null &&
                            downloadState is UpdateDownloadState.Idle
                        ) {
                            Spacer(Modifier.height(8.dp))
                            androidx.compose.material3.TextButton(onClick = { onSkipVersion(available.info.version) }) {
                                Text(Strings.updateSkipVersion)
                            }
                        }
                    }
                    result is UpdateChecker.Result.UpToDate -> {
                        Text(Strings.updateUpToDate, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "v${result.version}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    result is UpdateChecker.Result.Failed -> {
                        com.webtoapp.ui.components.WtaErrorDetailsSection(
                            report = com.webtoapp.ui.components.buildErrorReport(
                                scope = "Update check",
                                message = result.message,
                                throwable = result.throwable,
                                contextLines = listOf("currentVersion=$currentVersionName")
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            when {
                downloadState is UpdateDownloadState.Done -> {
                    androidx.compose.material3.TextButton(onClick = {
                        onInstall(downloadState.file)
                    }) {
                        Text(Strings.install)
                    }
                }
                downloadState is UpdateDownloadState.Failed && available != null -> {
                    androidx.compose.material3.TextButton(onClick = { onDownload(available.info) }) {
                        Text(Strings.updateRetry)
                    }
                }
                downloading -> {
                    androidx.compose.material3.TextButton(onClick = onCancelDownload) {
                        Text(Strings.updateCancelDownload)
                    }
                }
                available != null -> {
                    androidx.compose.material3.TextButton(onClick = { onDownload(available.info) }) {
                        Text(Strings.updateDownloadButton)
                    }
                }
                else -> {
                    androidx.compose.material3.TextButton(onClick = onDismiss) {
                        Text(Strings.close)
                    }
                }
            }
        },
        dismissButton = if (hasActionButton) {
            {
                androidx.compose.material3.TextButton(onClick = onDismiss) {
                    Text(Strings.close)
                }
            }
        } else null
    )
}

@Composable
private fun UpdateAvailableContent(
    info: UpdateChecker.ReleaseInfo,
    currentVersion: String,
    downloadState: UpdateDownloadState
) {
    Text(
        Strings.updateAvailableTitle,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary
    )
    Spacer(Modifier.height(8.dp))
    Text(
        "${Strings.updateNewVersionLabel}: v${info.version}",
        style = MaterialTheme.typography.bodyMedium
    )
    Text(
        "${Strings.updateCurrentVersionLabel}: v$currentVersion",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    if (info.sizeBytes > 0) {
        Text(
            "${Strings.updateSizeLabel}: ${formatBytes(info.sizeBytes)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    Spacer(Modifier.height(12.dp))

    when (downloadState) {
        is UpdateDownloadState.Downloading -> {
            DownloadProgressRow(
                downloaded = downloadState.downloadedBytes,
                total = downloadState.totalBytes,
                speed = downloadState.speedBytesPerSec
            )
        }
        UpdateDownloadState.Verifying -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WtaLoadingIndicator(size = 16.dp)
                Spacer(Modifier.width(10.dp))
                Text(Strings.updateVerifying, style = MaterialTheme.typography.bodyMedium)
            }
        }
        is UpdateDownloadState.Done -> {
            Text(
                Strings.updateInstallReady,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(2.dp))
            Text(
                Strings.updateReadyHint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        is UpdateDownloadState.Failed -> {
            Text(
                Strings.updateDownloadFailed,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.error
            )
            Spacer(Modifier.height(2.dp))
            Text(
                downloadState.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        UpdateDownloadState.Idle -> {
            if (info.releaseNotes.isNotBlank()) {
                Text(
                    Strings.updateReleaseNotesLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                com.webtoapp.ui.components.ReleaseNotesMarkdown(text = info.releaseNotes)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VersionHistorySheet(
    releases: List<UpdateChecker.ReleaseSummary>,
    loading: Boolean,
    error: String?,
    currentVersion: String,
    downloadStates: androidx.compose.runtime.snapshots.SnapshotStateMap<String, UpdateDownloadState>,
    onDownload: (UpdateChecker.ReleaseSummary) -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: (java.io.File) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    HostModalSheet(onDismiss) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AboutTonalIcon(
                    icon = Icons.Rounded.History,
                    shapeIndex = 7,
                    plateSize = 34.dp,
                    iconSize = 18.dp
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    Strings.versionHistoryTitle,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            when {
                loading && releases.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            WtaLoadingIndicator(size = 28.dp)
                            Spacer(Modifier.height(12.dp))
                            Text(
                                Strings.versionHistoryLoading,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                error != null && releases.isEmpty() -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            Strings.versionHistoryLoadFailed,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        WtaButton(onClick = onRetry, text = Strings.updateRetry, leadingIcon = Icons.Outlined.Sync)
                    }
                }
                releases.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            Strings.versionHistoryEmpty,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = WtaSpacing.Large, vertical = WtaSpacing.Medium),
                        verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                    ) {
                        items(releases, key = { it.tag }) { release ->
                            VersionHistoryItem(
                                release = release,
                                isCurrent = release.version == currentVersion,
                                downloadState = downloadStates[release.tag]
                                    ?: UpdateDownloadState.Idle,
                                onDownload = { onDownload(release) },
                                onCancelDownload = onCancelDownload,
                                onInstall = onInstall
                            )
                        }
                        item { Spacer(Modifier.height(8.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun VersionHistoryItem(
    release: UpdateChecker.ReleaseSummary,
    isCurrent: Boolean,
    downloadState: UpdateDownloadState,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: (java.io.File) -> Unit
) {
    var expanded by rememberSaveable(release.tag) { mutableStateOf(false) }
    val date = remember(release.publishedAt) { release.publishedAt.substringBefore('T').ifBlank { release.publishedAt } }
    val hasNotes = release.body.isNotBlank()
    val canExpand = hasNotes || !isCurrent
    val onToggle = rememberHapticClick { expanded = !expanded }
    WtaSettingCard(contentPadding = PaddingValues()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (canExpand) Modifier.clickable(
                        role = Role.Button,
                        onClickLabel = if (expanded) Strings.collapse else Strings.expand,
                        interactionSource = null,
                        indication = wtaControlIndication(),
                        onClick = onToggle
                    ) else Modifier
                )
                .padding(horizontal = WtaSpacing.Large, vertical = WtaSpacing.RowVertical),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "v${release.version}",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isCurrent) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface
                    )
                    if (isCurrent) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                Strings.versionHistoryCurrentVersion,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                val metadata = listOfNotNull(
                    date.takeIf { it.isNotBlank() },
                    release.sizeBytes.takeIf { it > 0 }?.let { formatBytes(it) }
                )
                if (metadata.isNotEmpty()) {
                    Text(
                        metadata.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (canExpand) {
                Icon(
                    Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp).disclosureRotation(expanded)
                )
            }
        }

        AnimatedVisibility(visible = expanded && canExpand, enter = WtaExpandIn, exit = WtaShrinkOut) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.Large).padding(bottom = WtaSpacing.Medium),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
            ) {
                if (hasNotes) {
                    Text(
                        Strings.updateReleaseNotesLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    com.webtoapp.ui.components.ReleaseNotesMarkdown(text = release.body)
                }
                if (com.webtoapp.BuildConfig.FDROID) {
                    Text(
                        Strings.fdroidUpdatesManaged,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (!isCurrent) {
                    VersionHistoryDownloadRow(
                        release = release,
                        downloadState = downloadState,
                        onDownload = onDownload,
                        onCancelDownload = onCancelDownload,
                        onInstall = onInstall
                    )
                }
            }
        }
    }
}

@Composable
private fun VersionHistoryDownloadRow(
    release: UpdateChecker.ReleaseSummary,
    downloadState: UpdateDownloadState,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: (java.io.File) -> Unit
) {
    when (downloadState) {
        is UpdateDownloadState.Downloading -> {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        Strings.updateDownloading,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onCancelDownload) {
                        Text(Strings.updateCancelDownload)
                    }
                }
                Spacer(Modifier.height(4.dp))
                DownloadProgressRow(
                    downloaded = downloadState.downloadedBytes,
                    total = downloadState.totalBytes,
                    speed = downloadState.speedBytesPerSec
                )
            }
        }
        UpdateDownloadState.Verifying -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WtaLoadingIndicator(size = 16.dp)
                Spacer(Modifier.width(10.dp))
                Text(Strings.updateVerifying, style = MaterialTheme.typography.bodyMedium)
            }
        }
        is UpdateDownloadState.Done -> {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    Strings.updateInstallReady,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(4.dp))
                Row {
                    TextButton(onClick = { onInstall(downloadState.file) }) {
                        Text(Strings.versionHistoryInstall)
                    }
                }
            }
        }
        is UpdateDownloadState.Failed -> {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    Strings.updateDownloadFailed,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    downloadState.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                if (release.downloadUrl != null) {
                    TextButton(onClick = onDownload) {
                        Text(Strings.updateRetry)
                    }
                }
            }
        }
        UpdateDownloadState.Idle -> {
            if (release.downloadUrl == null) {
                Text(
                    Strings.versionHistoryNoApk,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                TextButton(onClick = onDownload) {
                    Icon(
                        Icons.Outlined.Download,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(Strings.versionHistoryDownload)
                }
            }
        }
    }
}

@Composable
private fun DownloadProgressRow(downloaded: Long, total: Long, speed: Long) {
    val percent = if (total > 0) {
        (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    } else {
        -1f
    }
    Text(Strings.updateDownloading, style = MaterialTheme.typography.labelMedium)
    Spacer(Modifier.height(6.dp))
    TaskProgressBar(percent.takeIf { it >= 0f })
    Spacer(Modifier.height(6.dp))
    val percentText = if (percent >= 0f) "${(percent * 100).toInt()}% · " else ""
    val totalText = if (total > 0) "${formatBytes(downloaded)} / ${formatBytes(total)}" else formatBytes(downloaded)
    Text(
        "$percentText$totalText · ${formatBytes(speed)}${Strings.updatePerSec}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB")
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1024 && unit < units.size - 1) {
        value /= 1024
        unit++
    }
    return if (unit == 0) "${bytes} B" else "%.1f %s".format(value, units[unit])
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MadeWithLoveFooter() {
    val colors = MaterialTheme.colorScheme
    val pulse = if (progressMotionEnabled()) {
        rememberInfiniteTransition(label = "madeWithLove").animateFloat(
            initialValue = 1f,
            targetValue = 1.16f,
            animationSpec = infiniteRepeatable(
                animation = WtaMotion.standardTween(900),
                repeatMode = RepeatMode.Reverse
            ),
            label = "heartPulse"
        )
    } else null

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Favorite,
            contentDescription = null,
            modifier = Modifier
                .size(28.dp)
                .graphicsLayer {
                    scaleX = pulse?.value ?: 1f
                    scaleY = scaleX
                },
            tint = colors.primary
        )
        Text(
            text = Strings.madeWithLove,
            style = MaterialTheme.typography.labelLargeEmphasized,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
internal fun AboutTonalIcon(
    icon: ImageVector,
    shapeIndex: Int,
    modifier: Modifier = Modifier,
    plateSize: androidx.compose.ui.unit.Dp = 36.dp,
    iconSize: androidx.compose.ui.unit.Dp = 18.dp
) {
    val colors = MaterialTheme.colorScheme
    val onContainer = when (shapeIndex % 3) {
        0 -> colors.onPrimaryContainer
        1 -> colors.onSecondaryContainer
        else -> colors.onTertiaryContainer
    }
    WtaIconPlate(
        modifier = modifier.size(plateSize),
        toneIndex = shapeIndex
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(iconSize),
            tint = onContainer
        )
    }
}

internal fun Context.copyToClipboard(label: String, text: String) {
    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

internal fun Context.openUrl(url: String) {
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, Strings.cannotOpenLink, Toast.LENGTH_SHORT).show()
    } catch (_: Exception) {
        Toast.makeText(this, Strings.cannotOpenLink, Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun aboutAuthorByLine(): String = when (Strings.lang) {
    AppLanguage.CHINESE -> "开发者 Shiaho"
    AppLanguage.ENGLISH -> "by Shiaho"
    AppLanguage.ARABIC -> "بواسطة Shiaho"
    AppLanguage.PORTUGUESE -> "by Shiaho"
    AppLanguage.SPANISH -> "by Shiaho"
    AppLanguage.FRENCH -> "by Shiaho"
    AppLanguage.GERMAN -> "by Shiaho"
    AppLanguage.RUSSIAN -> "by Shiaho"
    AppLanguage.JAPANESE -> "by Shiaho"
    AppLanguage.KOREAN -> "by Shiaho"
}

@Composable
private fun aboutPreferencesTitle(): String = when (Strings.lang) {
    AppLanguage.CHINESE -> "应用设置"
    AppLanguage.ENGLISH -> "App settings"
    AppLanguage.ARABIC -> "إعدادات التطبيق"
    AppLanguage.PORTUGUESE -> "Configurações do app"
    AppLanguage.SPANISH -> "Ajustes de la aplicación"
    AppLanguage.FRENCH -> "Paramètres de l’application"
    AppLanguage.GERMAN -> "App-Einstellungen"
    AppLanguage.RUSSIAN -> "Настройки приложения"
    AppLanguage.JAPANESE -> "アプリ設定"
    AppLanguage.KOREAN -> "앱 설정"
}

@Composable
private fun groupWord(): String = when (Strings.lang) {
    AppLanguage.CHINESE -> "群"
    AppLanguage.ENGLISH -> "Group"
    AppLanguage.ARABIC -> "مجموعة"
    AppLanguage.PORTUGUESE -> "Group"
    AppLanguage.SPANISH -> "Group"
    AppLanguage.FRENCH -> "Group"
    AppLanguage.GERMAN -> "Group"
    AppLanguage.RUSSIAN -> "Group"
    AppLanguage.JAPANESE -> "Group"
    AppLanguage.KOREAN -> "Group"
}

@Composable
private fun qqCopiedToast(): String = when (Strings.lang) {
    AppLanguage.CHINESE -> "QQ 群号已复制"
    AppLanguage.ENGLISH -> "QQ group number copied"
    AppLanguage.ARABIC -> "تم نسخ رقم مجموعة QQ"
    AppLanguage.PORTUGUESE -> "QQ group number copied"
    AppLanguage.SPANISH -> "QQ group number copied"
    AppLanguage.FRENCH -> "QQ group number copied"
    AppLanguage.GERMAN -> "QQ group number copied"
    AppLanguage.RUSSIAN -> "QQ group number copied"
    AppLanguage.JAPANESE -> "QQ group number copied"
    AppLanguage.KOREAN -> "QQ group number copied"
}

@Composable
private fun versionCopiedToast(): String = when (Strings.lang) {
    AppLanguage.CHINESE -> "版本号已复制"
    AppLanguage.ENGLISH -> "Version copied"
    AppLanguage.ARABIC -> "تم نسخ الإصدار"
    AppLanguage.PORTUGUESE -> "Version copied"
    AppLanguage.SPANISH -> "Version copied"
    AppLanguage.FRENCH -> "Version copied"
    AppLanguage.GERMAN -> "Version copied"
    AppLanguage.RUSSIAN -> "Version copied"
    AppLanguage.JAPANESE -> "Version copied"
    AppLanguage.KOREAN -> "Version copied"
}

private enum class RepoSortMode { STARS, RECENT }

private class AuthorReposState {
    var repos by mutableStateOf<List<UpdateChecker.RepoSummary>>(emptyList())
    var refreshing by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)

    suspend fun load(context: android.content.Context) {
        if (refreshing) return
        refreshing = true
        error = null
        try {
            if (repos.isEmpty()) {
                repos = withContext(Dispatchers.IO) {
                    com.webtoapp.core.update.AuthorReposCache.read(context).orEmpty()
                }
            }
            repos = UpdateChecker.fetchAuthorRepos(context)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: e.javaClass.simpleName
        } finally {
            refreshing = false
        }
    }
}

@Composable
private fun OtherProjectsSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext
    val state = remember { AuthorReposState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var sort by rememberSaveable { mutableStateOf(RepoSortMode.STARS) }
    val sorted = remember(state.repos, sort) {
        when (sort) {
            RepoSortMode.STARS -> state.repos.sortedByDescending { it.stars }
            RepoSortMode.RECENT -> state.repos.sortedByDescending { it.pushedAt }
        }
    }
    val refresh: () -> Unit = { scope.launch { state.load(app) } }
    LaunchedEffect(app) { state.load(app) }
    HostModalSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.Large),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(otherProjectsTitle(), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (state.refreshing) {
                    WtaLoadingIndicator(size = 20.dp, modifier = Modifier.padding(WtaSpacing.Medium))
                } else {
                    WtaIconButton(onClick = refresh, icon = Icons.Outlined.Sync, contentDescription = Strings.refresh)
                }
            }
            if (sorted.isNotEmpty()) {
                WtaSegmentedRow(
                    options = listOf(sortByStarsLabel(), sortByUpdatedLabel()),
                    selectedIndex = sort.ordinal,
                    onSelect = {
                        sort = RepoSortMode.entries[it]
                        scope.launch { listState.scrollToItem(0) }
                    }
                )
            }
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.CardGap),
                contentPadding = PaddingValues(vertical = WtaSpacing.Medium)
            ) {
                if (state.error != null) {
                    item { RepoLoadErrorCard(message = state.error, onRetry = refresh) }
                }
                if (sorted.isEmpty() && state.refreshing) {
                    items(3) { RepoCardSkeleton() }
                } else if (sorted.isEmpty() && state.error == null) {
                    item { Text(otherProjectsEmpty(), style = MaterialTheme.typography.bodyMedium) }
                }
                itemsIndexed(sorted, key = { _, repo -> repo.url }) { index, repo ->
                    RepoCard(repo, index) { context.openUrl(repo.url) }
                }
                item {
                    WtaButton(
                        onClick = { context.openUrl("https://github.com/shiaho777?tab=repositories") },
                        text = viewAllOnGitHub(),
                        trailingIcon = Icons.Outlined.NorthEast,
                        variant = WtaButtonVariant.Text,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RepoCard(
    repo: UpdateChecker.RepoSummary,
    shapeIndex: Int,
    onClick: () -> Unit
) {
    val pushedDate = remember(repo.pushedAt) {
        repo.pushedAt.substringBefore('T').ifBlank { repo.pushedAt }
    }

    WtaCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        tone = WtaCardTone.Surface,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AboutTonalIcon(
                    icon = Icons.Rounded.Book,
                    shapeIndex = shapeIndex,
                    plateSize = 36.dp,
                    iconSize = 18.dp
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = repo.name,
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Icon(
                    Icons.Outlined.NorthEast,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.outline
                )
            }

            AnimatedVisibility(visible = LocalShowDescriptions.current, enter = WtaExpandIn, exit = WtaShrinkOut) {
                Text(
                    text = repo.description.ifBlank { repoNoDescription() },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (repo.description.isBlank()) MaterialTheme.colorScheme.outline
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 44.dp)
                )
            }

            Row(
                modifier = Modifier.padding(start = 44.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                repo.language?.let { lang ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(GitHubColors.language(lang))
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            lang,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.Star,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = GitHubColors.Star
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        repo.stars.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (repo.forks > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.ForkRight,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = MaterialTheme.colorScheme.outline
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            repo.forks.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (pushedDate.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(12.dp),
                            tint = MaterialTheme.colorScheme.outline
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            pushedDate,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RepoCardSkeleton() {
    WtaCard(
        modifier = Modifier.fillMaxWidth(),
        tone = WtaCardTone.Surface,
        contentPadding = PaddingValues(14.dp)
    ) {
        com.webtoapp.ui.components.ShimmerBrush { brush ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(brush)
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .width(120.dp)
                            .height(15.dp)
                            .clip(RoundedCornerShape(WtaRadius.SmallBadge))
                            .background(brush)
                    )
                }
                Box(
                    modifier = Modifier
                        .padding(start = 44.dp)
                        .fillMaxWidth(0.85f)
                        .height(11.dp)
                        .clip(RoundedCornerShape(WtaRadius.SmallBadge))
                        .background(brush)
                )
                Row(
                    modifier = Modifier.padding(start = 44.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(Modifier.width(48.dp).height(9.dp).clip(RoundedCornerShape(WtaRadius.SmallBadge)).background(brush))
                    Box(Modifier.width(30.dp).height(9.dp).clip(RoundedCornerShape(WtaRadius.SmallBadge)).background(brush))
                    Box(Modifier.width(64.dp).height(9.dp).clip(RoundedCornerShape(WtaRadius.SmallBadge)).background(brush))
                }
            }
        }
    }
}

@Composable
private fun RepoLoadErrorCard(message: String?, onRetry: () -> Unit) {
    WtaCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                otherProjectsFailed(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.error
            )
            if (!message.isNullOrBlank()) {
                Text(
                    message,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            androidx.compose.material3.FilledTonalButton(
                onClick = onRetry,
                contentPadding = PaddingValues(
                    horizontal = 14.dp, vertical = 6.dp
                )
            ) {
                Icon(Icons.Outlined.RestartAlt, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(Strings.updateRetry, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun otherProjectsTitle(): String = when (Strings.lang) {
    AppLanguage.CHINESE -> "作者的其他项目"
    AppLanguage.ENGLISH -> "More projects"
    AppLanguage.ARABIC -> "مشاريع أخرى"
    AppLanguage.PORTUGUESE -> "Mais projetos"
    AppLanguage.SPANISH -> "Más proyectos"
    AppLanguage.FRENCH -> "Plus de projets"
    AppLanguage.GERMAN -> "Weitere Projekte"
    AppLanguage.RUSSIAN -> "Другие проекты"
    AppLanguage.JAPANESE -> "その他のプロジェクト"
    AppLanguage.KOREAN -> "다른 프로젝트"
}

@Composable
private fun sortByStarsLabel(): String = when (Strings.lang) {
    AppLanguage.CHINESE -> "按星标"
    AppLanguage.ENGLISH -> "Stars"
    AppLanguage.ARABIC -> "بالنجوم"
    AppLanguage.PORTUGUESE -> "Estrelas"
    AppLanguage.SPANISH -> "Estrellas"
    AppLanguage.FRENCH -> "Étoiles"
    AppLanguage.GERMAN -> "Sterne"
    AppLanguage.RUSSIAN -> "По звёздам"
    AppLanguage.JAPANESE -> "スター順"
    AppLanguage.KOREAN -> "별점순"
}

@Composable
private fun sortByUpdatedLabel(): String = when (Strings.lang) {
    AppLanguage.CHINESE -> "按更新"
    AppLanguage.ENGLISH -> "Latest"
    AppLanguage.ARABIC -> "الأحدث"
    AppLanguage.PORTUGUESE -> "Recentes"
    AppLanguage.SPANISH -> "Recientes"
    AppLanguage.FRENCH -> "Récents"
    AppLanguage.GERMAN -> "Neueste"
    AppLanguage.RUSSIAN -> "Сначала новые"
    AppLanguage.JAPANESE -> "更新順"
    AppLanguage.KOREAN -> "최신순"
}

@Composable
private fun otherProjectsFailed(): String = when (Strings.lang) {
    AppLanguage.CHINESE -> "项目加载失败"
    AppLanguage.ENGLISH -> "Failed to load projects"
    AppLanguage.ARABIC -> "فشل تحميل المشاريع"
    AppLanguage.PORTUGUESE -> "Falha ao carregar projetos"
    AppLanguage.SPANISH -> "Error al cargar proyectos"
    AppLanguage.FRENCH -> "Échec du chargement des projets"
    AppLanguage.GERMAN -> "Projekte konnten nicht geladen werden"
    AppLanguage.RUSSIAN -> "Не удалось загрузить проекты"
    AppLanguage.JAPANESE -> "プロジェクトの読み込みに失敗しました"
    AppLanguage.KOREAN -> "프로젝트를 불러오지 못했습니다"
}

@Composable
private fun otherProjectsEmpty(): String = when (Strings.lang) {
    AppLanguage.CHINESE -> "暂无其他公开项目"
    AppLanguage.ENGLISH -> "No other public projects"
    AppLanguage.ARABIC -> "لا توجد مشاريع عامة أخرى"
    AppLanguage.PORTUGUESE -> "Nenhum outro projeto público"
    AppLanguage.SPANISH -> "No hay otros proyectos públicos"
    AppLanguage.FRENCH -> "Aucun autre projet public"
    AppLanguage.GERMAN -> "Keine weiteren öffentlichen Projekte"
    AppLanguage.RUSSIAN -> "Других публичных проектов нет"
    AppLanguage.JAPANESE -> "他の公開プロジェクトはありません"
    AppLanguage.KOREAN -> "다른 공개 프로젝트가 없습니다"
}

@Composable
private fun repoNoDescription(): String = when (Strings.lang) {
    AppLanguage.CHINESE -> "暂无简介"
    AppLanguage.ENGLISH -> "No description"
    AppLanguage.ARABIC -> "بدون وصف"
    AppLanguage.PORTUGUESE -> "Sem descrição"
    AppLanguage.SPANISH -> "Sin descripción"
    AppLanguage.FRENCH -> "Pas de description"
    AppLanguage.GERMAN -> "Keine Beschreibung"
    AppLanguage.RUSSIAN -> "Без описания"
    AppLanguage.JAPANESE -> "説明なし"
    AppLanguage.KOREAN -> "설명 없음"
}

@Composable
private fun viewAllOnGitHub(): String = when (Strings.lang) {
    AppLanguage.CHINESE -> "在 GitHub 查看全部"
    AppLanguage.ENGLISH -> "View all on GitHub"
    AppLanguage.ARABIC -> "عرض الكل على GitHub"
    AppLanguage.PORTUGUESE -> "Ver tudo no GitHub"
    AppLanguage.SPANISH -> "Ver todo en GitHub"
    AppLanguage.FRENCH -> "Tout voir sur GitHub"
    AppLanguage.GERMAN -> "Alle auf GitHub ansehen"
    AppLanguage.RUSSIAN -> "Смотреть все на GitHub"
    AppLanguage.JAPANESE -> "GitHub ですべて見る"
    AppLanguage.KOREAN -> "GitHub에서 모두 보기"
}
