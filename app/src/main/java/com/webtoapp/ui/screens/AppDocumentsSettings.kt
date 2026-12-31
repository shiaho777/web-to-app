package com.webtoapp.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderShared
import androidx.compose.material.icons.outlined.LockReset
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.shell.GodotAndroidRuntime
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.AppDocumentsConfig
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.DiagnosticLogMode
import com.webtoapp.data.model.diagnosticLogMode
import com.webtoapp.data.model.withDiagnosticLogMode
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.ifDescriptionsShown

@Composable
internal fun DiagnosticLogRow(
    options: ApkExportConfig,
    editable: Boolean = true,
    desktop: Boolean = false,
    documentAccess: Boolean = false,
    logsOnly: Boolean = false,
    change: (ApkExportConfig) -> Unit
) {
    val mode = options.diagnosticLogMode
    val access = documentAccess && !desktop
    val choices = buildList {
        if (!access || !logsOnly) {
            add(DiagnosticLogMode.OFF to Strings.screenAwakeOff)
            add(DiagnosticLogMode.SAVE to if (access) Strings.logsSaveOnly else Strings.enable)
        }
        if (access) {
            add(DiagnosticLogMode.EXISTING to Strings.logsExisting)
            add(DiagnosticLogMode.SAVE_AND_READ to Strings.logsSaveAndRead)
        }
    }
    val selected = if (access) mode else if (mode.record) DiagnosticLogMode.SAVE else DiagnosticLogMode.OFF
    val description = buildList {
        if (desktop) add(Strings.logsDesktopHint)
        if (access || desktop && mode.readable) {
            add(Strings.logsReadHint + " " + Strings.documentsSensitive)
        } else if (!desktop) {
            add(Strings.apkLoggingHint)
        }
    }.joinToString("\n")
    BrowserPolicyRow(Strings.apkLoggingTitle, selected, choices, editable, description) {
        change(if (access) options.withDiagnosticLogMode(it) else options.copy(loggingEnabled = it.record))
    }
}

@Composable
internal fun AppDocumentsSettings(
    options: ApkExportConfig,
    type: AppType,
    installedPackage: String? = null,
    change: (ApkExportConfig) -> Unit
) {
    val context = LocalContext.current
    val config = options.appDocuments
    fun update(documents: AppDocumentsConfig) = change(options.copy(appDocuments = documents))
    val supported = type != AppType.FRONTEND || options.engineType != GodotAndroidRuntime.engineType
    val enabled = supported && config.enabled
    val runtime = AppDocumentsConfig.runtimeProject(type.name) != null
    val count = listOf(config.shared, config.downloads, runtime && config.runtimeData, config.logs).count { it }
    val canWrite = config.shared || config.downloads || runtime && config.runtimeData
    WtaToggleRow(
        title = Strings.documentsProvider,
        subtitle = if (supported) Strings.documentsHint.ifDescriptionsShown() else Strings.godotNativeEngine,
        icon = Icons.Outlined.FolderShared,
        enabled = supported,
        checked = enabled,
        onCheckedChange = { update(config.withEnabled(it).copy(shared = config.shared || it && count == 0)) }
    )
    AnimatedVisibility(
        visible = wtaSettingChildrenVisible(Strings.documentsProvider, enabled),
        enter = CardExpandTransition,
        exit = CardCollapseTransition
    ) {
        Column(Modifier.animateContentSize(MaterialTheme.motionScheme.fastSpatialSpec())) {
            Column(
                modifier = Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
            ) {
                WtaTextField(
                    value = config.title,
                    label = Strings.documentsTitle,
                    onValueChange = { update(config.copy(title = it.filterNot(Char::isISOControl).take(64))) },
                    enabled = enabled,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().wtaSettingAnchor(Strings.documentsTitle)
                )
                WtaLabeledChoices(
                    title = Strings.documentsMode,
                    labels = listOf(Strings.agentToolReadOnly, Strings.documentsWrite),
                    selected = if (canWrite && config.writable) 1 else 0,
                    enabled = enabled && canWrite,
                    onSelect = { update(config.copy(writable = it == 1)) }
                )
                if (canWrite && config.writable && LocalShowDescriptions.current) {
                    Text(Strings.documentsWriteHint, style = MaterialTheme.typography.bodySmall)
                }
            }
            Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.Small),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                WtaOptionGrid(buildList {
                    add(WtaOption(Strings.permissionSharedFiles, config.shared, Icons.Outlined.FolderShared,
                        enabled = enabled && (!config.shared || count > 1)) { update(config.copy(shared = it)) })
                    add(WtaOption(Strings.documentsDownloads, config.downloads, Icons.Outlined.Download,
                        enabled = enabled && (!config.downloads || count > 1)) { update(config.copy(downloads = it)) })
                    if (runtime) add(WtaOption(Strings.documentsData, config.runtimeData, Icons.Outlined.Storage,
                        enabled = enabled && (!config.runtimeData || count > 1)) { update(config.copy(runtimeData = it)) })
                }, if (runtime) 3 else 2)
                if (runtime && LocalShowDescriptions.current) {
                    if (config.shared) Text("WTA_SHARED_DIR", style = MaterialTheme.typography.bodySmall)
                    if (config.runtimeData) Text("WTA_DATA_DIR · " + Strings.documentsSensitive,
                        style = MaterialTheme.typography.bodySmall)
                }
            }
            if (installedPackage != null) {
                WtaSettingRow(
                    title = Strings.documentsRevoke,
                    icon = Icons.Outlined.LockReset,
                    onClick = {
                        val intent = Intent(Intent.ACTION_APPLICATION_PREFERENCES)
                            .setClassName(installedPackage, "com.webtoapp.core.shell.AppDocumentsSettingsActivity")
                        try {
                            context.startActivity(intent)
                        } catch (_: ActivityNotFoundException) {
                            Toast.makeText(context, Strings.documentsInstall, Toast.LENGTH_LONG).show()
                        }
                    }
                )
            }
        }
    }
    DiagnosticLogRow(options, documentAccess = enabled, logsOnly = config.logs && !canWrite, change = change)
}
