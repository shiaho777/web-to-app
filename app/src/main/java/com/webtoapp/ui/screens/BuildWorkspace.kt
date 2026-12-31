package com.webtoapp.ui.screens

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webtoapp.core.apkbuilder.ApkAnalyzer
import com.webtoapp.core.apkbuilder.ApkBuilder
import com.webtoapp.core.apkbuilder.ApkExportPreflight
import com.webtoapp.core.apkbuilder.ApkExportPreflightIssue
import com.webtoapp.core.apkbuilder.ApkExportPreflightReport
import com.webtoapp.core.apkbuilder.ApkExportPreflightSeverity
import com.webtoapp.core.apkbuilder.GeneratedSdkLevels
import com.webtoapp.core.download.DependencyDownloadEngine
import com.webtoapp.core.host.files.DocumentSource
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.shell.GodotAndroidRuntime
import com.webtoapp.data.database.AppDatabase
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.WebApp
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.animation.projectIconBounds
import com.webtoapp.ui.components.WtaAppIcon
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.ifDescriptionsShown

internal class BuildInspection(val version: String, val report: ApkExportPreflightReport)

internal suspend fun inspectBuild(context: Context, request: WebApp, engineError: String?): BuildInspection {
    val app = request.prepareBuild(context)
    val config = requireNotNull(app.apkExportConfig)
    val version = config.customVersionName?.takeIf { it.isNotBlank() } ?: "1.0.0"
    val issues = ApkExportPreflight.check(context, app).issues.toMutableList()
    val packageName = ApkBuilder.resolvePackageName(app)
    val conflict = AppDatabase.getInstance(context).projectPackageDao()
        .candidates(app.id, packageName).firstOrNull { it.matches(packageName) }
    if (conflict != null) {
        issues += ApkExportPreflightIssue(
            ApkExportPreflightSeverity.Warning, "packageConflict", Strings.preflightPackageConflict,
            Strings.preflightPackageConflictMessage.format(conflict.name), packageName
        )
    }
    if (engineError != null) {
        issues += ApkExportPreflightIssue(
            ApkExportPreflightSeverity.Error, "engine", Strings.apkRuntimeTitle, engineError
        )
    }
    config.notificationWarning()?.let {
        issues += ApkExportPreflightIssue(
            ApkExportPreflightSeverity.Warning, "notification", Strings.notificationConfigTitle, it
        )
    }
    return BuildInspection("$version (${config.customVersionCode ?: 1})", ApkExportPreflightReport(issues))
}

internal fun ApkExportConfig.buildTargets(requiresProcessExec: Boolean): GeneratedSdkLevels.Resolved =
    GeneratedSdkLevels.resolve(
        requiresProcessExec = requiresProcessExec,
        minSdkOverride = if (engineType == GodotAndroidRuntime.engineType) {
            maxOf(minSdk ?: 0, GodotAndroidRuntime.minSdk)
        } else minSdk,
        targetSdkOverride = targetSdk
    )

private fun ApkExportPreflightReport?.checkLabel(failed: Boolean) = when {
    failed -> Strings.buildChecksFailed
    this == null -> Strings.buildChecksRunning
    hasErrors -> Strings.buildChecksErrors.format(errors.size)
    warnings.isNotEmpty() -> Strings.buildChecksNotes.format(warnings.size)
    else -> Strings.buildChecksReady
}

@Composable
internal fun BuildProjectCard(
    webApp: WebApp,
    options: ApkExportConfig,
    version: String?,
    report: ApkExportPreflightReport? = null,
    failed: Boolean = false,
    onCheck: (() -> Unit)? = null,
    progress: (@Composable () -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val packageName = ApkBuilder.resolvePackageName(webApp)
    val targets = options.buildTargets(webApp.appType.requiresProcessExec)
    val error = failed || report?.hasErrors == true
    WtaSettingCard(contentPadding = PaddingValues(0.dp)) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal).padding(top = WtaSpacing.Medium),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
                WtaAppIcon(
                    app = webApp, size = 42.dp,
                    modifier = Modifier.projectIconBounds(webApp.id, webApp.iconPath).clearAndSetSemantics {}
                )
                Column(Modifier.weight(1f)) {
                    Text(webApp.name, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        packageName, style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
                        color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                }
                WtaIconButton(
                    onClick = {
                        context.copyToClipboard(Strings.agentApkPackage, packageName)
                        if (android.os.Build.VERSION.SDK_INT < 33) {
                            android.widget.Toast.makeText(context, Strings.copiedToClipboard, android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                    icon = Icons.Outlined.ContentCopy,
                    contentDescription = "${Strings.copy} · ${Strings.agentApkPackage}"
                )
            }
            val architecture = if (options.engineType == GodotAndroidRuntime.engineType) GodotAndroidRuntime.abi
                else options.architecture.displayName
            Text(
                listOfNotNull(version?.let { "v$it" }, architecture,
                    "minSdk ${targets.minSdk}", "targetSdk ${targets.targetSdk}").joinToString("   ·   "),
                style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant
            )
        }
        if (progress != null) {
            Box(Modifier.fillMaxWidth().padding(WtaSpacing.RowHorizontal)) { progress() }
        } else {
            WtaSettingRow(
                title = report.checkLabel(failed),
                contentPadding = PaddingValues(horizontal = WtaSpacing.RowHorizontal, vertical = 6.dp),
                titleStyle = MaterialTheme.typography.labelLarge,
                tone = if (error) WtaRowTone.Danger else WtaRowTone.Normal,
                icon = when {
                    error -> Icons.Outlined.ErrorOutline
                    report == null -> Icons.Outlined.HourglassEmpty
                    report.warnings.isNotEmpty() -> Icons.Outlined.Info
                    else -> Icons.Outlined.CheckCircle
                },
                showIconPlate = false,
                onClick = onCheck
            ) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, Strings.apkExportPreflightTitle)
            }
        }
    }
}

@Composable
private fun ColumnScope.BuildSheetHeader(title: String, onClose: () -> Unit, onRefresh: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = WtaSpacing.ScreenHorizontal, end = WtaSpacing.Small),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        WtaIconButton(onRefresh, Icons.Outlined.Refresh, Strings.refresh)
        WtaIconButton(onClose, Icons.Outlined.Close, Strings.close)
    }
}

@Composable
internal fun BuildChecksSheet(
    report: ApkExportPreflightReport?,
    failed: Boolean,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onSelectTab: (Int) -> Unit
) {
    HostModalSheet(onDismiss) { close ->
        BuildSheetHeader(Strings.apkExportPreflightTitle, { close(onDismiss) }, onRefresh)
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f, false),
            contentPadding = PaddingValues(WtaSpacing.ScreenHorizontal),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)
        ) {
            item {
                val blocked = report?.hasErrors == true || failed
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                    if (report == null && !failed) WtaLoadingIndicator(size = 20.dp)
                    else Icon(when {
                        blocked -> Icons.Outlined.ErrorOutline
                        report?.warnings?.isNotEmpty() == true -> Icons.Outlined.Info
                        else -> Icons.Outlined.CheckCircle
                    }, null, tint = if (blocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                    Text(
                        if (report?.hasErrors == true) Strings.apkExportPreflightBlocked.format(report.errors.size)
                        else report.checkLabel(failed),
                        style = MaterialTheme.typography.titleSmall,
                        color = if (blocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (report != null) {
                items(report.errors + report.warnings) { issue ->
                    val blocking = issue.severity == ApkExportPreflightSeverity.Error
                    val tab = when (issue.key) {
                        "engine" -> 1
                        "notification" -> 0
                        else -> null
                    }
                    WtaSettingCard {
                        WtaSettingRow(
                            title = issue.title,
                            icon = if (blocking) Icons.Outlined.ErrorOutline else Icons.Outlined.Info,
                            tone = if (blocking) WtaRowTone.Danger else WtaRowTone.Normal,
                            subtitle = if (blocking || tab != null) issue.message else issue.message.ifDescriptionsShown(),
                            titleMaxLines = Int.MAX_VALUE,
                            subtitleMaxLines = Int.MAX_VALUE,
                            onClick = tab?.let { index ->
                                {
                                    close {
                                        onDismiss()
                                        onSelectTab(index)
                                    }
                                }
                            }
                        ) {
                            if (tab != null) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                    if (tab == 1) Strings.buildOptionsSection else Strings.buildFeaturesTab
                                )
                            }
                        }
                        issue.path?.takeIf(String::isNotBlank)?.let {
                            Text(
                                it, Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.Small),
                                style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr)
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun List<BuildHistoryItem>.matchingBuilds(query: String, availableOnly: Boolean): List<BuildHistoryItem> {
    val term = query.trim()
    return filter { item ->
        val entry = item.entry
        (!availableOnly || item.document != null) && (
            entry.apkFileName.contains(term, ignoreCase = true) ||
                entry.versionName?.contains(term, ignoreCase = true) == true ||
                entry.versionCode?.toString()?.contains(term) == true
            )
    }
}

@Composable
internal fun BuildHistorySheet(
    entries: List<BuildHistoryItem>,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onInstall: (DocumentSource) -> Unit,
    onShare: (DocumentSource) -> Unit,
    onSave: (DocumentSource) -> Unit,
    onDelete: (BuildHistoryItem) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    var availableOnly by rememberSaveable { mutableStateOf(false) }
    val filtered = remember(entries, query, availableOnly) { entries.matchingBuilds(query, availableOnly) }
    HostModalSheet(onDismiss) { close ->
        BuildSheetHeader("${Strings.buildHistoryTitle} · ${entries.size}", { close(onDismiss) }, onRefresh)
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f, false).imePadding(),
            contentPadding = PaddingValues(WtaSpacing.ScreenHorizontal),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)
        ) {
            if (entries.isNotEmpty()) {
                item(key = "search") {
                    WtaSearchField(query, { query = it }, placeholder = Strings.buildHistorySearch)
                }
                item(key = "filter") {
                    WtaToggleRow(Strings.buildHistoryFilter, availableOnly, { availableOnly = it }, icon = Icons.Outlined.FilterList)
                }
            }
            if (filtered.isEmpty()) {
                item {
                    WtaEmptyState(
                        title = if (entries.isEmpty()) Strings.buildHistoryEmpty else Strings.buildHistoryNoMatch,
                        icon = Icons.Outlined.History
                    )
                }
            }
            items(filtered, key = { it.entry.metadataPath ?: it.entry.apkPath ?: it.entry.apkFileName }) { item ->
                WtaCard(modifier = Modifier.animateItem(), contentPadding = PaddingValues(WtaSpacing.Small)) {
                    BuildHistoryRow(
                        item,
                        onInstall = { document ->
                            close {
                                onDismiss()
                                onInstall(document)
                            }
                        },
                        onShare = onShare,
                        onSave = onSave,
                        onDelete = onDelete
                    )
                }
            }
        }
    }
}

private val ApkAnalyzer.FileCategory.label: String
    get() = when (this) {
        ApkAnalyzer.FileCategory.NATIVE_LIBS -> Strings.buildNativeLibs
        ApkAnalyzer.FileCategory.DEX -> "DEX"
        ApkAnalyzer.FileCategory.ASSETS -> Strings.buildAssets
        ApkAnalyzer.FileCategory.RESOURCES -> Strings.buildResources
        ApkAnalyzer.FileCategory.META_INF -> "META-INF"
        ApkAnalyzer.FileCategory.KOTLIN -> "Kotlin"
        ApkAnalyzer.FileCategory.OTHER -> Strings.catOther
    }

@Composable
internal fun BuildAnalysisCard(report: ApkAnalyzer.AnalysisReport) {
    var expanded by rememberSaveable(report.apkFile.path) { mutableStateOf<String?>(null) }
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    WtaSettingCard {
        WtaSettingRow(
            title = Strings.apkAnalysisTitle,
            subtitle = Strings.totalFiles.format(report.entryCount),
            icon = Icons.Outlined.PieChart
        ) {
            WtaBadge(report.totalSizeFormatted, containerColor = colors.primaryContainer, contentColor = colors.onPrimaryContainer)
        }
        report.categories.forEach { category ->
            val name = category.category.name
            val selected = expanded == name
            val size = DependencyDownloadEngine.formatSize(category.totalCompressedSize)
            val share = String.format("%.1f%%", category.percentage)
            WtaChoiceRow(
                title = category.category.label,
                value = "$size · $share",
                isExpanded = selected,
                onClick = { expanded = if (selected) null else name }
            )
            Box(
                Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal)
                    .padding(bottom = WtaSpacing.ContentGap)
                    .height(4.dp).clip(MaterialTheme.shapes.small).background(colors.surfaceContainerHigh)
            ) {
                val barColor by animateColorAsState(
                    if (selected || expanded == null) colors.primary else colors.onSurfaceVariant.copy(alpha = .42f),
                    MaterialTheme.motionScheme.fastEffectsSpec(), label = "analysisBar"
                )
                Box(Modifier.fillMaxHeight().fillMaxWidth((category.percentage / 100f).coerceIn(0f, 1f)).background(barColor))
            }
            AnimatedVisibility(visible = selected, enter = CardExpandTransition, exit = CardCollapseTransition) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap),
                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
                ) {
                    Text(Strings.buildLargestFiles, style = typography.labelMedium, color = colors.primary)
                    category.largestFiles.forEach { file ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)
                        ) {
                            Text(
                                file.path,
                                Modifier.weight(1f),
                                style = typography.bodySmall.copy(textDirection = TextDirection.Ltr)
                            )
                            Text(
                                DependencyDownloadEngine.formatSize(file.compressedSize),
                                style = typography.labelMedium, color = colors.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun formatBuildDuration(milliseconds: Long): String =
    String.format(java.util.Locale.ROOT, "%02d:%02d.%d", milliseconds / 60000, milliseconds / 1000 % 60, milliseconds / 100 % 10)

@Composable
internal fun BuildStageCard(percent: Int?, startedAtNanos: Long) {
    val current = ApkStage.current(percent)
    val colors = MaterialTheme.colorScheme
    WtaSettingCard {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.RowVertical),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(Strings.buildDuration, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            BuildElapsedTime(startedAtNanos)
        }
        ApkStage.entries.forEach { stage ->
            val title = when (stage) {
                ApkStage.Prepare -> Strings.buildLogPreparingBuildEnv
                ApkStage.Package -> Strings.buildPackStage
                ApkStage.Sign -> Strings.buildSignStage
                ApkStage.Verify -> Strings.buildVerifyStage
                ApkStage.Analyze -> Strings.apkAnalysisTitle
            }
            val active by animateColorAsState(
                if (stage == current) colors.primary.copy(alpha = .1f) else androidx.compose.ui.graphics.Color.Transparent,
                MaterialTheme.motionScheme.fastEffectsSpec(), label = "stageBackground"
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.Small)
                    .background(active, MaterialTheme.shapes.large).padding(WtaSpacing.Medium),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.IconTextGap)
            ) {
                Crossfade(stage.compareTo(current), animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                    label = "stageState") { state ->
                    when {
                        state < 0 -> Icon(Icons.Outlined.CheckCircle, null, tint = colors.primary)
                        state == 0 -> WtaLoadingIndicator(size = 24.dp)
                        else -> Icon(Icons.Outlined.RadioButtonUnchecked, null, tint = colors.onSurfaceVariant)
                    }
                }
                Text(
                    title,
                    color = if (stage == current) colors.primary else colors.onSurfaceVariant,
                    style = if (stage == current) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

@Composable
private fun BuildElapsedTime(startedAtNanos: Long) {
    val seconds by produceState(0L, startedAtNanos) {
        while (true) {
            val elapsed = (System.nanoTime() - startedAtNanos) / 1_000_000
            value = elapsed / 1000
            kotlinx.coroutines.delay(1000 - elapsed % 1000)
        }
    }
    WtaBadge(String.format(java.util.Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60), icon = Icons.Outlined.Timer)
}
