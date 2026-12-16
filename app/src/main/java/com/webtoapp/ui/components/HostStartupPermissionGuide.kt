package com.webtoapp.ui.components

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.webtoapp.core.host.HostPermission
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.animation.startupActionColors
import com.webtoapp.core.onboarding.OnboardingPrefs
import com.webtoapp.ui.animation.LocalPermissionMotion
import com.webtoapp.ui.animation.PermissionTransition
import com.webtoapp.ui.design.WtaAlertDialog
import com.webtoapp.ui.design.WtaBadge
import com.webtoapp.ui.design.WtaButton
import com.webtoapp.ui.design.WtaSectionDivider
import com.webtoapp.ui.design.WtaSettingRow
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.ifDescriptionsShown
import kotlinx.coroutines.launch
import java.io.IOException

internal val HostPermission.permissionSummary: String
    get() = when (this) {
        HostPermission.NOTIFICATIONS -> Strings.startupPermissionNotificationsMessage
        HostPermission.LEGACY_STORAGE -> if (Manifest.permission.WRITE_EXTERNAL_STORAGE in runtimePermissions()) {
            Strings.startupPermissionStorageMessage
        } else {
            Strings.permissionStorageRead
        }
    }

internal val HostPermission.permissionTitle: String
    get() = when (this) {
        HostPermission.NOTIFICATIONS -> Strings.hostPermissionNotifications
        HostPermission.LEGACY_STORAGE -> Strings.hostPermissionStorage
    }

@Composable
internal fun HostStartupPermissionGuide(preferences: OnboardingPrefs, messages: SnackbarHostState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val motion = LocalPermissionMotion.current
    var pendingPermission by remember { mutableStateOf<HostPermission?>(null) }
    var requesting by rememberSaveable { mutableStateOf<HostPermission?>(null) }
    var savingChoice by remember { mutableStateOf(false) }
    var saveFailed by remember { mutableStateOf(false) }

    fun showResult(permission: HostPermission) {
        val granted = permission.isGranted(context)
        val status = if (granted) Strings.granted else Strings.hostPermissionNotGranted
        scope.launch {
            val result = messages.showSnackbar(
                message = "${permission.permissionTitle} · $status",
                actionLabel = if (granted) null else Strings.shortcutPermissionGoToSettings,
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed && !permission.openSettings(context)) {
                messages.showSnackbar(Strings.hostPermissionSettingsUnavailable)
            }
        }
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val permission = requesting
        requesting = null
        if (permission != null) showResult(permission)
    }

    LaunchedEffect(preferences, motion) {
        try {
            if (preferences.isStartupPermissionGuidePending()) {
                pendingPermission = HostPermission.manageable().firstOrNull {
                    it.missingRuntimePermissions(context).isNotEmpty()
                }
                if (pendingPermission == null) {
                    preferences.finishStartupPermissionGuide()
                } else {
                    motion.visible.targetState = true
                }
            }
        } catch (_: IOException) {
            messages.showSnackbar(Strings.permissionGuideUnavailable)
        }
    }

    val permission = pendingPermission ?: return
    if (motion.visible.isIdle && !motion.visible.targetState) return

    fun finishGuide(requestPermission: Boolean) {
        if (savingChoice) return
        savingChoice = true
        saveFailed = false
        scope.launch {
            try {
                preferences.finishStartupPermissionGuide()
            } catch (_: IOException) {
                savingChoice = false
                if (requestPermission) {
                    saveFailed = true
                } else {
                    motion.visible.targetState = false
                    messages.showSnackbar(Strings.saveFailed)
                }
                return@launch
            }
            motion.visible.targetState = false
            if (requestPermission) {
                val missing = permission.missingRuntimePermissions(context)
                if (missing.isEmpty()) {
                    showResult(permission)
                } else {
                    requesting = permission
                    launcher.launch(missing.toTypedArray())
                }
            }
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (permission.missingRuntimePermissions(context).isEmpty()) finishGuide(requestPermission = false)
    }

    PermissionTransition { layer ->
        WtaAlertDialog(
            modifier = layer,
            onDismissRequest = { finishGuide(requestPermission = false) },
            content = {
                Column(
                    Modifier.fillMaxWidth().weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .semantics { paneTitle = Strings.startupPermissionTitle },
                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)
                ) {
                    PermissionExplanation(permission)
                    if (saveFailed) {
                        Text(
                            Strings.saveFailed,
                            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                WtaButton(
                    enabled = !savingChoice,
                    colors = startupActionColors(),
                    onClick = { finishGuide(requestPermission = true) }
                ) {
                    Text(
                        when (permission) {
                            HostPermission.NOTIFICATIONS -> Strings.enableProgressNotifications
                            HostPermission.LEGACY_STORAGE -> Strings.allowStorageAccess
                        }
                    )
                }
            },
            dismissButton = {
                TextButton(enabled = !savingChoice, onClick = { finishGuide(requestPermission = false) }) {
                    Text(Strings.startupPermissionLater)
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PermissionExplanation(permission: HostPermission) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Medium),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            permission.permissionTitle,
            modifier = Modifier.weight(1f, fill = false).semantics { heading() },
            style = MaterialTheme.typography.titleLargeEmphasized,
            color = colors.onSurface
        )
        WtaBadge(
            text = Strings.permissionOptional,
            containerColor = colors.primaryContainer,
            contentColor = colors.onPrimaryContainer
        )
    }

    Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainer) {
        val insets = PaddingValues(horizontal = WtaSpacing.Small, vertical = WtaSpacing.Medium)
        Column {
            when (permission) {
                HostPermission.NOTIFICATIONS -> {
                    WtaSettingRow(
                        title = Strings.buildDialogTitle,
                        subtitle = Strings.permissionBuildProgress.ifDescriptionsShown(),
                        subtitleMaxLines = Int.MAX_VALUE,
                        icon = Icons.Outlined.Build,
                        showIconPlate = false,
                        contentPadding = insets
                    )
                    WtaSectionDivider()
                    WtaSettingRow(
                        title = Strings.runtimeDownloadChannel,
                        subtitle = Strings.permissionDownloadActions.ifDescriptionsShown(),
                        subtitleMaxLines = Int.MAX_VALUE,
                        icon = Icons.Outlined.Download,
                        showIconPlate = false,
                        contentPadding = insets
                    )
                }
                HostPermission.LEGACY_STORAGE -> WtaSettingRow(
                    title = Strings.permissionSharedFiles,
                    subtitle = permission.permissionSummary.ifDescriptionsShown(),
                    subtitleMaxLines = Int.MAX_VALUE,
                    icon = Icons.Outlined.Folder,
                    showIconPlate = false,
                    contentPadding = insets
                )
            }
        }
    }

    Text(
        text = when (permission) {
            HostPermission.NOTIFICATIONS -> Strings.permissionWithoutNotifications
            HostPermission.LEGACY_STORAGE -> Strings.permissionWithoutStorage
        },
        style = MaterialTheme.typography.bodyMedium,
        color = colors.onSurface
    )
    if (LocalShowDescriptions.current) {
        Text(
            Strings.startupPermissionManageLater,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant
        )
    }
}
