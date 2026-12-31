package com.webtoapp.ui.screens

import com.webtoapp.ui.screens.create.CreateAction
import androidx.compose.ui.platform.LocalFocusManager
import com.webtoapp.ui.design.WtaTabRow
import com.webtoapp.ui.design.WtaTab
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.ifDescriptionsShown
import com.webtoapp.ui.design.WtaChoiceRow
import com.webtoapp.ui.design.WtaToggleRow
import com.webtoapp.ui.design.WtaFineSlider
import androidx.compose.animation.*
import com.webtoapp.ui.design.WtaExpandIn
import com.webtoapp.ui.design.WtaSettingCard
import com.webtoapp.ui.design.WtaShrinkOut
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.scraper.WebsiteScraper
import androidx.compose.runtime.saveable.rememberSaveable
import com.webtoapp.ui.viewmodel.OfflinePackDraft
import com.webtoapp.ui.viewmodel.OfflinePackDraftState
import com.webtoapp.ui.design.WtaAlertDialog
import com.webtoapp.ui.design.WtaTextField
import com.webtoapp.ui.components.*
import com.webtoapp.ui.screens.create.WtaCreateFlowScaffold
import com.webtoapp.ui.screens.create.WtaCreateFlowSection

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CreateOfflinePackScreen(
    state: OfflinePackDraftState,
    onBack: () -> Unit,
    onStartScrape: (name: String, config: WebsiteScraper.ScrapeConfig) -> Unit,
    onClosePreview: () -> Unit,
    onDismissError: () -> Unit,
    onSavePack: (OfflinePackDraft) -> Unit
) {
    var url by rememberSaveable { mutableStateOf("") }
    var customName by rememberSaveable { mutableStateOf<String?>(null) }
    val appName = customName ?: offlinePackName(url)
    var maxDepth by rememberSaveable { mutableIntStateOf(3) }
    var downloadCdn by rememberSaveable { mutableStateOf(true) }
    var followLinks by rememberSaveable { mutableStateOf(true) }
    var maxFiles by rememberSaveable { mutableIntStateOf(500) }
    var maxTotalSizeMb by rememberSaveable { mutableIntStateOf(200) }
    var skipPatterns by rememberSaveable { mutableStateOf("") }
    var timeoutSeconds by rememberSaveable { mutableIntStateOf(30) }
    var showAdvanced by rememberSaveable { mutableStateOf(false) }

    val isScraping = state is OfflinePackDraftState.Scraping
    val scrapeProgress = (state as? OfflinePackDraftState.Scraping)?.progress
    if (state is OfflinePackDraftState.Ready) {
        OfflinePackPreviewScreen(state.draft, onClosePreview) { onSavePack(state.draft) }
        return
    }
    if (state is OfflinePackDraftState.Failed) {
        WtaAlertDialog(
            onDismissRequest = onDismissError,
            title = Strings.failed,
            text = state.message,
            confirmButton = { TextButton(onClick = onDismissError) { Text(Strings.close) } }
        )
    }
    val focus = LocalFocusManager.current
    val startScrape = {
        if (url.isNotBlank() && !isScraping) {
            focus.clearFocus()
            val input = url.trim()
            val finalUrl = if (input.startsWith("http://", true) || input.startsWith("https://", true)) input else "https://$input"
            onStartScrape(
                appName,
                WebsiteScraper.ScrapeConfig(
                    url = finalUrl,
                    maxDepth = maxDepth,
                    downloadCdnResources = downloadCdn,
                    followLinks = followLinks,
                    maxFiles = maxFiles,
                    maxTotalSize = maxTotalSizeMb * 1024L * 1024L,
                    skipPatterns = skipPatterns.split(',', ' ', ';', '\n', '\r', '\t').map(String::trim).filter(String::isNotEmpty),
                    timeoutSeconds = timeoutSeconds
                )
            )
        }
    }

    WtaCreateFlowScaffold(
        title = Strings.websiteOfflinePackTitle,
        onBack = onBack,
        bottomBar = {
            if (!isScraping) {
                CreateAction(Strings.startScraping, url.isNotBlank(), startScrape,
                    Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 16.dp, vertical = 10.dp),
                    icon = Icons.Outlined.CloudDownload)
            }
        }
    ) {
        WtaCreateFlowSection(title = Strings.labelBasicInfo) {
            WtaSettingCard(contentPadding = PaddingValues(0.dp)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    WtaTextField(
                        value = url,
                        onValueChange = {
                            url = it
                            if (customName.isNullOrBlank()) customName = null
                        },
                        label = { Text(Strings.websiteUrl) },
                        placeholder = { Text("https://example.com") },
                        leadingIcon = { Icon(Icons.Outlined.Link, null) },
                        singleLine = true,
                        enabled = !isScraping,
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Next
                        )
                    )

                    WtaTextField(
                        value = appName,
                        onValueChange = { customName = it },
                        label = { Text(Strings.labelAppName) },
                        placeholder = { Text(Strings.myOfflineApp) },
                        leadingIcon = { Icon(Icons.Outlined.Label, null) },
                        singleLine = true,
                        enabled = !isScraping,
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done)
                    )
                }
            }
        }

        WtaCreateFlowSection(title = Strings.scrapeStrategy) {
            WtaSettingCard {
                WtaToggleRow(Strings.followLinks, followLinks, { followLinks = it },
                    subtitle = Strings.followLinksDesc.ifDescriptionsShown(), enabled = !isScraping,
                    icon = Icons.Outlined.Link)
                AnimatedVisibility(followLinks, enter = WtaExpandIn, exit = WtaShrinkOut) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(Strings.crawlDepth, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        if (isScraping) Text(Strings.depthLayers.format(maxDepth))
                        else WtaTabRow((1..5).map { WtaTab(Strings.depthLayers.format(it)) }, maxDepth - 1, { maxDepth = it + 1 })
                    }
                }
                WtaToggleRow(Strings.downloadCdnResources, downloadCdn, { downloadCdn = it },
                    subtitle = Strings.downloadCdnDesc.ifDescriptionsShown(), enabled = !isScraping,
                    icon = Icons.Outlined.CloudDownload)
            }
        }

        WtaSettingCard {
            WtaChoiceRow(Strings.advancedConfig, "$maxFiles · $maxTotalSizeMb MB · ${timeoutSeconds}s",
                icon = Icons.Outlined.Tune, isExpanded = showAdvanced) { showAdvanced = !showAdvanced }
            AnimatedVisibility(showAdvanced, enter = WtaExpandIn, exit = WtaShrinkOut) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    WtaFineSlider(Strings.maxFiles, maxFiles, 50..1000, step = 50,
                        enabled = !isScraping) { maxFiles = it }
                    WtaFineSlider(Strings.maxTotalSize, maxTotalSizeMb, 50..500, step = 50,
                        enabled = !isScraping, display = "$maxTotalSizeMb MB") { maxTotalSizeMb = it }
                    WtaTextField(
                        value = skipPatterns,
                        onValueChange = { skipPatterns = it },
                        label = { Text(Strings.skipPatterns) },
                        placeholder = { Text(Strings.skipPatternsHint) },
                        leadingIcon = { Icon(Icons.Outlined.FilterAlt, null) },
                        minLines = 1, maxLines = 3,
                        enabled = !isScraping,
                        modifier = Modifier.fillMaxWidth()
                    )
                    WtaFineSlider(Strings.scrapeTimeout, timeoutSeconds, 10..300, step = 5,
                        enabled = !isScraping, display = "${timeoutSeconds}s") { timeoutSeconds = it }
                    if (LocalShowDescriptions.current) Text(Strings.scrapeTimeoutDesc,
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        if (isScraping && scrapeProgress == null) {
            Text(Strings.preparing, modifier = Modifier.padding(16.dp))
        }
        if (isScraping && scrapeProgress != null) {
            val progress = scrapeProgress

            val animatedFileCount by animateIntAsState(
                targetValue = progress.downloadedFiles,
                animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                label = "fileCount"
            )

            WtaSettingCard(contentPadding = PaddingValues(0.dp)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val phaseIcon = when (progress.phase) {
                            WebsiteScraper.ScrapeProgress.Phase.ANALYZING -> Icons.Outlined.Search
                            WebsiteScraper.ScrapeProgress.Phase.DOWNLOADING -> Icons.Outlined.CloudDownload
                            WebsiteScraper.ScrapeProgress.Phase.REWRITING -> Icons.Outlined.AutoFixHigh
                            WebsiteScraper.ScrapeProgress.Phase.COMPLETE -> Icons.Outlined.CheckCircle
                            WebsiteScraper.ScrapeProgress.Phase.ERROR -> Icons.Outlined.Error
                        }
                        val phaseColor = when (progress.phase) {
                            WebsiteScraper.ScrapeProgress.Phase.COMPLETE -> MaterialTheme.colorScheme.primary
                            WebsiteScraper.ScrapeProgress.Phase.ERROR -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.primary
                        }

                        Icon(phaseIcon, null, modifier = Modifier.size(20.dp), tint = phaseColor)
                        Text(
                            progress.message,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        StatChip(
                            label = Strings.statFiles,
                            value = "$animatedFileCount",
                            color = MaterialTheme.colorScheme.primary
                        )
                        StatChip(
                            label = Strings.statSize,
                            value = formatBytes(progress.downloadedBytes),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (progress.phase != WebsiteScraper.ScrapeProgress.Phase.COMPLETE &&
                        progress.phase != WebsiteScraper.ScrapeProgress.Phase.ERROR
                    ) {
                        TaskProgressBar(null)
                    }

                    if (progress.currentFile.isNotBlank()) {
                        Text(
                            progress.currentFile,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun StatChip(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.08f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = color
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatBytes(bytes: Long): String {
    return when {
        bytes < 1024 -> "${bytes} B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        else -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    }
}

internal fun offlinePackName(input: String): String {
    val value = input.trim()
    if ("https://".startsWith(value, true) || "http://".startsWith(value, true)) return ""
    val address = when {
        value.startsWith("//") -> "https:$value"
        value.contains("://") -> value
        else -> "https://$value"
    }
    return try {
        java.net.URL(address).host.replaceFirst(Regex("^www\\.", RegexOption.IGNORE_CASE), "")
    } catch (_: java.net.MalformedURLException) {
        ""
    }
}
