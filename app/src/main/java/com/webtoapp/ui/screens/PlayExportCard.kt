package com.webtoapp.ui.screens

import android.text.format.Formatter
import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.webtoapp.core.host.files.DocumentSource
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.playstore.PlayPolicyChecker
import com.webtoapp.core.playstore.PlayPolicyChecker.Severity
import com.webtoapp.core.playstore.aab.AabExporter
import com.webtoapp.core.playstore.aab.FailureStage
import com.webtoapp.core.playstore.aab.axml.ProtoManifestRewriter
import com.webtoapp.ui.animation.projectCardBounds
import com.webtoapp.ui.animation.projectIconBounds
import com.webtoapp.ui.components.WtaAppIcon
import com.webtoapp.ui.components.WtaErrorDetailsSection
import com.webtoapp.ui.components.buildErrorReport
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions
import java.text.DateFormat
import java.util.Date

@Composable
internal fun PlayProjectCard(
    review: PlayReview,
    sourceId: Long?,
    count: Int,
    state: ExportState,
    cancelling: Boolean,
    pick: () -> Unit,
    edit: () -> Unit,
    configure: () -> Unit,
    about: () -> Unit,
    export: () -> Unit,
    cancel: () -> Unit,
    inspect: (DocumentSource) -> Unit,
    save: (DocumentSource) -> Unit,
    share: (DocumentSource) -> Unit
) {
    val motion = MaterialTheme.motionScheme
    val busy = state is ExportState.Running
    WtaCard(
        modifier = Modifier.fillMaxWidth().projectCardBounds(sourceId, review.app.iconPath),
        contentPadding = PaddingValues(0.dp)
    ) {
        AnimatedContent(
            targetState = review,
            contentKey = { it.app.id },
            transitionSpec = { (fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec())).using(null) },
            label = "playProject"
        ) { project ->
            val app = project.app
            Column {
                WtaSettingRow(
                    title = app.name,
                    titleStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    subtitle = project.packageName,
                    iconContent = {
                        WtaAppIcon(app, Modifier.projectIconBounds(sourceId?.takeIf { it == app.id }, app.iconPath),
                            size = WtaSize.IconPlateLarge)
                    },
                    showIconPlate = false,
                    onClick = if (count > 1 && !busy) pick else null
                ) {
                    if (count > 1 && !busy) {
                        Text(Strings.playStoreAppCount(count), style = MaterialTheme.typography.labelMedium)
                        Icon(Icons.Outlined.UnfoldMore, Strings.playStoreChangeApp, Modifier.size(WtaSize.IconSmall))
                    } else WtaBadge("AAB")
                }
                Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.Medium),
                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                    PlayValue(Strings.buildSummaryVersion, "${project.version} (${project.versionCode})")
                    PlayValue(Strings.playTarget, ProtoManifestRewriter.DEFAULT_PLAY_TARGET_SDK.toString())
                    PlayValue(Strings.buildSummarySignature,
                        if (app.apkExportConfig?.perAppSigningEnabled == true) Strings.playKeySeparate else Strings.playKeyShared)
                    Row(Modifier.fillMaxWidth().padding(top = WtaSpacing.Tiny),
                        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                        ToolSecondary(edit, Strings.editApp, Modifier.weight(1f),
                            enabled = !busy, leadingIcon = Icons.Outlined.Edit, contentPadding = PaddingValues(WtaSpacing.Small))
                        ToolSecondary(configure, Strings.buildOptionsSection, Modifier.weight(1f),
                            enabled = !busy, leadingIcon = Icons.Outlined.Tune, contentPadding = PaddingValues(WtaSpacing.Small))
                    }
                }
            }
        }
        PlayChecks(review, busy, edit, configure, about)
        Column(Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal).padding(bottom = WtaSpacing.Large)) {
            AnimatedContent(
                targetState = state,
                contentKey = { it.javaClass },
                transitionSpec = { fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) },
                label = "playExport"
            ) { shown ->
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
                    when (shown) {
                        is ExportState.Running -> ExportProgress(shown, cancelling, cancel)
                        is ExportState.Success -> ExportComplete(shown.source, save, share) { inspect(shown.source) }
                        is ExportState.Failed -> ExportFailure(shown)
                        ExportState.Cancelled -> Text(Strings.playStoreExportCancelled, style = MaterialTheme.typography.bodyMedium)
                        ExportState.Idle -> Unit
                    }
                    if (shown !is ExportState.Running && review.canExport) {
                        WtaButton(
                            onClick = export,
                            text = when (shown) {
                                is ExportState.Failed -> Strings.retry
                                is ExportState.Success -> Strings.buildAgain
                                else -> Strings.playStoreExportAabButton
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !busy,
                            variant = if (shown is ExportState.Success) WtaButtonVariant.Text else WtaButtonVariant.Primary,
                            leadingIcon = if (shown is ExportState.Failed) Icons.Outlined.Refresh else Icons.Outlined.Inventory2
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayValue(title: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.widthIn(max = 140.dp))
        Spacer(Modifier.width(WtaSpacing.Medium))
        SelectionContainer(Modifier.weight(1f)) {
            Text(value, Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.End)
        }
    }
}

@Composable
private fun PlayChecks(review: PlayReview, busy: Boolean, edit: () -> Unit, configure: () -> Unit, about: () -> Unit) {
    val report = review.report
    val colors = WtaColors.semantic
    val blockers = report.blockerCount + if (review.usable) 0 else 1
    var expanded by rememberSaveable(review.app.id, blockers) { mutableStateOf(blockers > 0) }
    val summary = buildList {
        if (blockers > 0) add("${Strings.playBlock} $blockers")
        if (report.warningCount > 0) add("${Strings.playReview} ${report.warningCount}")
        if (report.infoCount > 0) add("${Strings.playNote} ${report.infoCount}")
    }
    val tint = when {
        blockers > 0 -> colors.error
        report.warningCount > 0 -> colors.warning
        else -> colors.success
    }
    WtaSettingRow(
        title = Strings.apkExportPreflightTitle,
        subtitle = summary.takeIf { it.isNotEmpty() }?.joinToString(" · "),
        iconContent = { Icon(Icons.AutoMirrored.Outlined.FactCheck, null, tint = tint) },
        showIconPlate = false,
        onClick = { expanded = !expanded }
    ) {
        when {
            blockers > 0 -> WtaBadge(Strings.playBlock, containerColor = colors.errorContainer, contentColor = colors.onErrorContainer)
            report.warningCount > 0 -> WtaBadge(Strings.playReview, containerColor = colors.warningContainer, contentColor = colors.onWarningContainer)
            else -> WtaBadge(Strings.playReady, containerColor = colors.successContainer, contentColor = colors.onSuccessContainer)
        }
        Icon(Icons.Outlined.ExpandMore, if (expanded) Strings.collapse else Strings.expand,
            Modifier.size(WtaSize.IconSmall).disclosureRotation(expanded))
    }
    AnimatedVisibility(expanded, enter = WtaExpandIn, exit = WtaShrinkOut) {
        Column(Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal).padding(bottom = WtaSpacing.Medium),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
            if (!review.usable) {
                Text(Strings.advancedFeaturesOff, style = MaterialTheme.typography.bodyMedium, color = colors.error)
                TextButton(about, enabled = !busy) { Text(Strings.menuAbout) }
            }
            if (report.isClean && review.usable) ToolStatus(Strings.playClean, Icons.Outlined.CheckCircle)
            for (item in report.violations.sortedBy { it.severity }) {
                val violation = PlayPolicyChecker.resolveViolation(item)
                val (label, color) = when (item.severity) {
                    Severity.BLOCKER -> Strings.playBlock to colors.error
                    Severity.WARNING -> Strings.playReview to colors.warning
                    Severity.INFO -> Strings.playNote to colors.info
                }
                val action = item.ruleId in setOf("APK_ENCRYPTION_ENABLED", "PACKAGE_NAME_IMPERSONATION", "SERVER_RUNTIME_APP_TYPE")
                WtaSettingRow(
                    title = violation.featurePath,
                    titleMaxLines = Int.MAX_VALUE,
                    subtitle = violation.fixHint.takeIf { item.severity == Severity.BLOCKER || LocalShowDescriptions.current },
                    subtitleMaxLines = Int.MAX_VALUE,
                    titleStyle = MaterialTheme.typography.titleSmall,
                    enabled = !busy,
                    contentPadding = PaddingValues(vertical = WtaSpacing.Small),
                    onClick = if (action) configure else edit
                ) {
                    Text(label, color = color, style = MaterialTheme.typography.labelMedium)
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        if (action) Strings.buildOptionsSection else Strings.editApp, Modifier.size(WtaSize.IconSmall))
                }
            }
            if (LocalShowDescriptions.current) {
                Text(Strings.playLocalHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ExportProgress(state: ExportState.Running, cancelling: Boolean, cancel: () -> Unit) {
    val label = when (state.stage) {
        AabExporter.Stage.STARTING -> Strings.playStoreExportStageStarting
        AabExporter.Stage.BUILDING_APK -> Strings.playStoreExportStageBuildingApk
        AabExporter.Stage.ASSEMBLING -> Strings.playStoreExportStageAssembling
        AabExporter.Stage.ASSEMBLED -> Strings.playStoreExportStageAssembled
        AabExporter.Stage.SIGNING -> Strings.playStoreExportStageSigning
        AabExporter.Stage.VALIDATING -> Strings.playVerify
        AabExporter.Stage.SIGNED -> Strings.playStoreExportStageSigned
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AnimatedContent(if (cancelling) Strings.playStopping else label, Modifier.weight(1f), label = "aabStage") {
                Text(it, style = MaterialTheme.typography.titleSmall)
            }
            if (!cancelling && state.percent != null) Text("${state.percent}%", style = MaterialTheme.typography.labelMedium)
            TextButton(cancel, enabled = !cancelling) { Text(Strings.cancel) }
        }
        if (cancelling || state.percent == null) TaskProgressBar(null)
        else TaskProgressBar(state.percent / 100f)
    }
}

@Composable
private fun ExportFailure(state: ExportState.Failed) {
    val title = when (state.failureStage) {
        FailureStage.BUILD_APK -> Strings.playStoreExportFailureBuildApk
        FailureStage.ASSEMBLE -> Strings.playStoreExportFailureAssemble
        FailureStage.SIGN -> Strings.playStoreExportFailureSign
        FailureStage.VALIDATE -> Strings.playInvalid
        FailureStage.SAVE -> Strings.saveFailed
        FailureStage.UNKNOWN -> Strings.playStoreExportFailureUnknown
    }
    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
    val report = remember(state) {
        buildErrorReport(scope = "AAB export", message = state.technicalDetails, throwable = state.throwable,
            contextLines = listOf("failureStage=${state.failureStage.name}"))
    }
    WtaErrorDetailsSection(report, Modifier.fillMaxWidth())
}

@Composable
private fun fileInfo(source: DocumentSource): String {
    val context = LocalContext.current
    return remember(source, Strings.lang) {
        val timestamp = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Strings.lang.locale)
        "${Formatter.formatShortFileSize(context, source.bytes)} · ${timestamp.format(Date(source.modified))}"
    }
}

@Composable
private fun ExportComplete(file: DocumentSource, save: (DocumentSource) -> Unit, share: (DocumentSource) -> Unit, inspect: () -> Unit) {
    val palette = MaterialTheme.colorScheme
    Surface(onClick = inspect, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
        color = palette.surfaceContainerHigh, contentColor = palette.onSurface) {
        Column(Modifier.padding(WtaSpacing.Medium), verticalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.CheckCircle, null, Modifier.size(WtaSize.IconSmall), tint = palette.primary)
                Spacer(Modifier.width(WtaSpacing.Small))
                Text(Strings.playStoreExportSuccess, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, Strings.viewDetails, Modifier.size(WtaSize.IconSmall))
            }
            Text(file.file.name, style = MaterialTheme.typography.bodyMedium)
            Text(fileInfo(file), style = MaterialTheme.typography.bodySmall, color = palette.onSurfaceVariant)
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
        WtaButton({ save(file) }, Strings.fileLibrarySaveAs, Modifier.weight(1f), leadingIcon = Icons.Outlined.SaveAlt,
            contentPadding = PaddingValues(WtaSpacing.Small))
        ToolSecondary({ share(file) }, Strings.share, Modifier.weight(1f),
            leadingIcon = Icons.Outlined.Share, contentPadding = PaddingValues(WtaSpacing.Small))
    }
}

@Composable
internal fun PlayFileRow(file: DocumentSource, save: (DocumentSource) -> Unit, share: (DocumentSource) -> Unit, inspect: () -> Unit) {
    WtaSettingRow(title = file.file.name, subtitle = fileInfo(file), onClick = inspect, trailingMaxWidth = 112.dp) {
        ToolIconButton({ save(file) }, Icons.Outlined.SaveAlt, Strings.fileLibrarySaveAs)
        ToolIconButton({ share(file) }, Icons.Outlined.Share, Strings.share)
    }
}
