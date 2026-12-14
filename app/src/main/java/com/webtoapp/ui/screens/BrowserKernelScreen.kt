package com.webtoapp.ui.screens

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.webtoapp.core.engine.EngineType
import com.webtoapp.core.engine.download.DownloadState
import com.webtoapp.core.engine.download.GeckoEngineDownloader
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions
import java.text.DateFormat
import java.util.Date

@Composable
fun BrowserKernelScreen(onBack: () -> Unit) {
    val model: BrowserKernelModel = viewModel()
    val context = LocalContext.current
    val report = model.report
    val transfer by model.downloadState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var delete by rememberSaveable { mutableStateOf(false) }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, model) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) model.refresh()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(model.message) {
        model.message?.let {
            snackbar.showSnackbar(it)
            if (model.message == it) model.message = null
        }
    }
    fun openSettings(intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (error: ActivityNotFoundException) {
            model.message = Strings.kernelSettingsError
        } catch (error: SecurityException) {
            model.message = Strings.kernelSettingsError
        }
    }
    fun appDetails(name: String) {
        openSettings(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", name, null)))
    }
    WtaScreen(title = Strings.browserKernelTitle, onBack = onBack, snackbarHostState = snackbar, actions = {
        WtaIconButton({
            if (report != null) {
                val clipboard = context.getSystemService(ClipboardManager::class.java)
                clipboard.setPrimaryClip(ClipData.newPlainText(Strings.browserKernelTitle, report.describe()))
                if (Build.VERSION.SDK_INT < 33) model.message = Strings.copiedToClipboard
            }
        }, Icons.Outlined.ContentCopy, Strings.kernelCopyReport, enabled = report != null && !model.busy)
        if (model.refreshing) {
            Box(Modifier.size(WtaSize.TouchTarget), contentAlignment = Alignment.Center) {
                WtaLoadingIndicator(size = WtaSize.Icon)
            }
        } else {
            WtaIconButton(model::refresh, Icons.Outlined.Refresh, Strings.refresh, enabled = !model.busy)
        }
    }) {
        when {
            report == null && model.refreshing -> WtaLoadingState()
            report == null -> WtaFullEmptyState(Strings.loadFailed, icon = Icons.Outlined.ErrorOutline,
                action = { WtaButton(model::refresh, Strings.retry) })
            else -> LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = WtaSpacing.ScreenHorizontal, vertical = WtaSpacing.Medium),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.CardGap)
            ) {
                item("current") {
                    SystemKernel(
                        provider = report.current,
                        details = ::appDetails,
                        developerOptions = { openSettings(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) },
                        deviceInfo = { openSettings(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)) }
                    )
                }
                report.gecko?.let { storage ->
                    item("gecko") {
                        GeckoKernel(storage, transfer, model.target, model.busy, !model.refreshing && !model.busy,
                            model::download, model::cancel, { delete = true })
                    }
                }
                item("checks") { WebViewChecks(report) }
                if (report.others.isNotEmpty()) {
                    item("others") {
                        WtaSettingCard {
                            WtaSettingRow(title = Strings.kernelComponents, icon = Icons.Outlined.Apps)
                            report.others.forEach { other ->
                                WtaSectionDivider()
                                WtaSettingRow(
                                    title = other.name, subtitle = listOfNotNull(other.version, other.packageName).joinToString(" · "),
                                    iconContent = { ProviderLogo(other) }, showIconPlate = false,
                                    onClick = { appDetails(other.packageName) }
                                ) { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.size(WtaSize.IconSmall)) }
                            }
                        }
                    }
                }
            }
        }
    }
    if (delete) WtaAlertDialog(
        onDismissRequest = { delete = false }, icon = Icons.Outlined.DeleteOutline,
        iconTint = MaterialTheme.colorScheme.error, title = Strings.engineDeleteBtn,
        text = Strings.kernelRemoveAll,
        confirmButton = {
            TextButton({ delete = false; model.remove() }, enabled = !model.busy && !model.refreshing) {
                Text(Strings.delete, color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton({ delete = false }) { Text(Strings.cancel) } }
    )
}

@Composable
private fun ProviderLogo(provider: KernelProvider?) {
    val logo = provider?.icon
    if (logo != null) Image(logo, null, Modifier.size(WtaSize.IconPlateLarge))
    else KernelIcon(Icons.Outlined.WebAsset, WtaColors.semantic.info)
}

@Composable
private fun KernelIcon(icon: ImageVector, tint: Color) {
    WtaIconPlate(Modifier.size(WtaSize.IconPlateLarge), containerColor = tint.copy(alpha = .13f)) {
        Icon(icon, null, Modifier.size(WtaSize.IconLarge), tint = tint)
    }
}

@Composable
private fun KernelHeader(
    title: String, subtitle: String, status: String, ready: Boolean,
    logo: @Composable () -> Unit
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        logo()
        Spacer(Modifier.width(WtaSpacing.IconTextGap))
        Column(Modifier.weight(1f).padding(end = WtaSpacing.Small)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val palette = WtaColors.semantic
        WtaBadge(
            text = status, modifier = Modifier.widthIn(max = 112.dp),
            containerColor = if (ready) palette.successContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = if (ready) palette.onSuccessContainer else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SystemKernel(
    provider: KernelProvider?,
    details: (String) -> Unit,
    developerOptions: () -> Unit,
    deviceInfo: () -> Unit
) {
    var guide by rememberSaveable { mutableStateOf(false) }
    WtaCard(Modifier.fillMaxWidth()) {
        KernelHeader(Strings.engineSystemWebView, provider?.name ?: Strings.kernelProviderUnknown,
            if (provider != null) Strings.engineDefault else Strings.healthUnknown, provider != null) { ProviderLogo(provider) }
        Spacer(Modifier.height(WtaSpacing.Medium))
        if (provider != null) {
            SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                    KernelValue(Strings.webViewVersion, provider.version ?: Strings.healthUnknown)
                    KernelValue(Strings.webViewPackage, provider.packageName)
                    if (provider.updated > 0L) KernelValue(Strings.kernelUpdated, kernelDate(provider.updated))
                }
            }
        }
        if (LocalShowDescriptions.current) {
            Spacer(Modifier.height(WtaSpacing.Small))
            Text(Strings.engineSystemWebViewDesc, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(WtaSpacing.Large))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
            if (provider != null) WtaButton({ details(provider.packageName) }, Strings.labelAppInfo,
                Modifier.weight(1f), variant = WtaButtonVariant.Tonal, leadingIcon = Icons.Outlined.Info,
                contentPadding = PaddingValues(WtaSpacing.Small))
            WtaButton({ guide = !guide }, Strings.kernelSwitchHelp, Modifier.weight(1f),
                variant = WtaButtonVariant.Tonal,
                trailingIcon = if (guide) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentPadding = PaddingValues(WtaSpacing.Small))
        }
        AnimatedVisibility(guide, enter = WtaExpandIn, exit = WtaShrinkOut) {
            Column(Modifier.fillMaxWidth().padding(top = WtaSpacing.Large)) {
                WtaSectionDivider()
                Spacer(Modifier.height(WtaSpacing.Medium))
                KernelGuideStep(Strings.changeWebViewProvider, Strings.kernelSwitchGuide,
                    Strings.kernelDeveloperSettings, developerOptions)
                Spacer(Modifier.height(WtaSpacing.Small))
                KernelGuideStep(Strings.howToEnableDeveloperOptions, Strings.developerOptionsSteps,
                    Strings.nativeBridgeCapsDeviceInfo, deviceInfo)
            }
        }
    }
}

@Composable
private fun KernelGuideStep(title: String, instruction: String, action: String, open: () -> Unit) {
    Text(title, style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(WtaSpacing.Small))
    Text(instruction, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    TextButton(open, contentPadding = PaddingValues(horizontal = WtaSpacing.Small)) {
        Text(action)
        Spacer(Modifier.width(WtaSpacing.Small))
        Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.size(WtaSize.IconSmall))
    }
}

@Composable
private fun kernelDate(millis: Long) = remember(millis, Strings.lang) {
    DateFormat.getDateInstance(DateFormat.MEDIUM, Strings.lang.locale).format(Date(millis))
}

@Composable
private fun KernelValue(label: String, value: String, tint: Color = MaterialTheme.colorScheme.onSurface) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.widthIn(max = 140.dp))
        Spacer(Modifier.width(WtaSpacing.Medium))
        Text(value, Modifier.weight(1f), textAlign = TextAlign.End, style = MaterialTheme.typography.labelLarge, color = tint)
    }
}

@Composable
private fun WebViewChecks(report: KernelReport) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val checks = report.checks
    val count = checks.values.count { it == true }
    WtaSettingCard {
        WtaChoiceRow(Strings.kernelCapabilities, if (checks.values.all { it == null }) Strings.healthUnknown else "$count / ${checks.size}",
            icon = Icons.AutoMirrored.Outlined.FactCheck, isExpanded = expanded, onClick = { expanded = !expanded })
        AnimatedVisibility(expanded, enter = WtaExpandIn, exit = WtaShrinkOut) {
            Column {
                WtaSectionDivider()
                Column(Modifier.padding(WtaSpacing.RowHorizontal), verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
                    checks.forEach { (feature, available) ->
                        KernelValue(feature.label, available.featureStatus(),
                            if (available == true) WtaColors.semantic.success else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (LocalShowDescriptions.current) Text(Strings.kernelChecksHint, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun GeckoKernel(
    storage: GeckoStorage,
    state: DownloadState,
    target: String?,
    busy: Boolean,
    enabled: Boolean,
    download: (String) -> Unit,
    cancel: () -> Unit,
    remove: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val type = EngineType.GECKOVIEW
    val context = LocalContext.current
    val enoughSpace = storage.free >= type.estimatedSizeMb * 1024L * 1024L
    var extras by rememberSaveable { mutableStateOf(false) }
    val canDownload = enabled && enoughSpace && storage.supported
    val status = when {
        !busy || target == null || storage.ready -> storage.status
        state is DownloadState.Extracting -> Strings.depDownloadExtracting
        state is DownloadState.Completed -> Strings.engineDownloaded
        else -> Strings.downloading
    }
    WtaCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
        Column(Modifier.padding(WtaSpacing.Large)) {
            KernelHeader(Strings.engineGeckoView, GeckoEngineDownloader.DEFAULT_VERSION, status,
                storage.ready) { KernelIcon(Icons.Outlined.LocalFireDepartment, WtaColors.semantic.warning) }
            Spacer(Modifier.height(WtaSpacing.Medium))
            Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                KernelValue(Strings.kernelDevice, storage.abi)
                if (storage.hasFiles) {
                    if (storage.version != null && storage.version != GeckoEngineDownloader.DEFAULT_VERSION) {
                        KernelValue(Strings.engineDownloaded, storage.version)
                    }
                    KernelValue(Strings.engineCurrentSize, Formatter.formatShortFileSize(context, storage.size))
                    storage.downloadedAt?.let { KernelValue(Strings.kernelUpdated, kernelDate(it)) }
                }
                if (!storage.ready && storage.supported) {
                    KernelValue(Strings.engineEstimatedSize, "≈ ${type.estimatedSizeMb} MB")
                }
                KernelValue(Strings.kernelFree, Formatter.formatShortFileSize(context, storage.free))
            }
            if (LocalShowDescriptions.current) {
                Spacer(Modifier.height(WtaSpacing.Medium))
                Text(Strings.kernelGeckoHint, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            if (!enoughSpace && !busy && storage.supported && (!storage.ready || extras)) {
                Spacer(Modifier.height(WtaSpacing.Medium))
                Text(Strings.kernelMissingSpace, style = MaterialTheme.typography.bodySmall, color = colors.error)
            }
            if (busy) {
                Spacer(Modifier.height(WtaSpacing.Large))
                if (target != null) GeckoProgress(target, state, cancel)
                else LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                if (state is DownloadState.Error) {
                    Spacer(Modifier.height(WtaSpacing.Medium))
                    SelectionContainer {
                        Text(Strings.downloadFailedWithReason.format("${target ?: storage.abi} · ${state.message}"),
                            style = MaterialTheme.typography.bodySmall, color = colors.error)
                    }
                }
                if (!storage.ready && storage.supported || state is DownloadState.Error || storage.hasFiles) {
                    Spacer(Modifier.height(WtaSpacing.Large))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                        if (storage.supported && (!storage.ready || state is DownloadState.Error)) {
                            WtaButton({ download(target ?: storage.abi) },
                                if (state is DownloadState.Error) "${Strings.engineRetry} · ${target ?: storage.abi}" else Strings.engineDownloadBtn,
                                modifier = Modifier.weight(1f), enabled = canDownload,
                                leadingIcon = if (state is DownloadState.Error) Icons.Outlined.Refresh else Icons.Outlined.Download)
                        }
                        if (storage.ready && state !is DownloadState.Error) {
                            WtaButton(remove, modifier = Modifier.weight(1f), enabled = enabled,
                                variant = WtaButtonVariant.Outlined, colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error)) {
                                Icon(Icons.Outlined.DeleteOutline, null, Modifier.size(WtaSize.IconSmall))
                                Spacer(Modifier.width(WtaSpacing.Small))
                                Text(Strings.engineDeleteBtn)
                            }
                        } else if (storage.hasFiles) {
                            WtaIconButton(remove, Icons.Outlined.DeleteOutline, Strings.engineDeleteBtn, enabled = enabled,
                                colors = IconButtonDefaults.iconButtonColors(contentColor = colors.error))
                        }
                    }
                }
            }
        }
        if (storage.ready) {
            WtaSectionDivider()
            val others = GeckoEngineDownloader.SUPPORTED_ABIS.filterNot { it == storage.abi }
            WtaChoiceRow(Strings.kernelExtraAbis, "${others.count { it in storage.installed }} / ${others.size}",
                icon = Icons.Outlined.Memory, isExpanded = extras, onClick = { extras = !extras })
            AnimatedVisibility(extras, enter = WtaExpandIn, exit = WtaShrinkOut) {
                Column(Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal).padding(bottom = WtaSpacing.Small)) {
                    if (LocalShowDescriptions.current) {
                        Text(Strings.kernelAbiHint, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        Spacer(Modifier.height(WtaSpacing.Small))
                    }
                    others.forEach { abi ->
                        Row(Modifier.fillMaxWidth().heightIn(min = WtaSize.TouchTarget), verticalAlignment = Alignment.CenterVertically) {
                            Text(abi, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                            when {
                                abi in storage.installed -> Text(Strings.engineDownloaded, color = WtaColors.semantic.success,
                                    style = MaterialTheme.typography.labelMedium)
                                target == abi && busy -> WtaLoadingIndicator(size = WtaSize.IconSmall)
                                else -> WtaIconButton({ download(abi) }, Icons.Outlined.Download,
                                    Strings.engineDownloadBtn + " · " + abi, enabled = canDownload, tonal = true)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GeckoProgress(abi: String, state: DownloadState, cancel: () -> Unit) {
    val context = LocalContext.current
    val transfer = state as? DownloadState.Downloading
    val fraction = transfer?.takeIf { it.total > 0L }?.let { (it.received.toFloat() / it.total).coerceIn(0f, 1f) }
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val status = when (state) {
                is DownloadState.Downloading -> Strings.engineDownloading
                DownloadState.Extracting -> Strings.depDownloadExtracting
                DownloadState.Completed -> Strings.done
                is DownloadState.Error -> Strings.failed
                DownloadState.Idle -> Strings.preparing
            }
            Text("$status · $abi", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            if (state is DownloadState.Downloading || state is DownloadState.Extracting) {
                TextButton(cancel) { Text(Strings.engineCancelDownload) }
            }
        }
        if (fraction == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        else LinearProgressIndicator({ fraction }, Modifier.fillMaxWidth())
        if (transfer != null && transfer.received > 0) {
            val stats = buildList {
                if (fraction != null) add("${(fraction * 100).toInt()}%")
                val size = Formatter.formatShortFileSize(context, transfer.received)
                add(if (fraction == null) size else "$size / ${Formatter.formatShortFileSize(context, transfer.total)}")
                if (transfer.bytesPerSecond > 0) add("${Formatter.formatShortFileSize(context, transfer.bytesPerSecond)}/s")
            }
            Text(stats.joinToString(" · "), Modifier.padding(top = WtaSpacing.Small), style = MaterialTheme.typography.bodySmall)
        }
    }
}
