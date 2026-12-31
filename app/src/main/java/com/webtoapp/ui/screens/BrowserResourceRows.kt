package com.webtoapp.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.KeyboardType
import com.webtoapp.core.i18n.AppLanguage
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.*
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.ifDescriptionsShown

@Composable
private fun ResourceLimit(
    label: String,
    value: Int,
    range: IntRange,
    enabled: Boolean,
    modifier: Modifier = Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap),
    displayLabel: String = label,
    update: (Int) -> Unit
) {
    var draft by remember(value) { mutableStateOf(value.toString()) }
    WtaTextField(
        value = draft,
        onValueChange = { raw ->
            if (raw.length <= range.last.toString().length && raw.all(Char::isDigit)) {
                draft = raw
                raw.toIntOrNull()?.takeIf { it in range }?.let(update)
            }
        },
        modifier = modifier.fillMaxWidth().wtaSettingAnchor(label).onFocusChanged { if (!it.isFocused) draft = value.toString() },
        label = displayLabel,
        placeholder = "${range.first}–${range.last}",
        isError = draft.toIntOrNull()?.let { it !in range } == true,
        enabled = enabled,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
    )
}

internal val DownloadLocationMode.locationLabel: String
    get() = when (this) {
        DownloadLocationMode.SYSTEM_DOWNLOAD -> Strings.downloadLocationSystem
        DownloadLocationMode.APP_PRIVATE -> Strings.downloadLocationAppPrivate
        DownloadLocationMode.CUSTOM -> Strings.downloadLocationCustom
        DownloadLocationMode.ASK -> Strings.downloadLocationAsk
    }

internal val DownloadLocationMode.desktopHint: String
    get() = when (this) {
        DownloadLocationMode.SYSTEM_DOWNLOAD -> Strings.desktopInteractionHint
        DownloadLocationMode.APP_PRIVATE -> Strings.downloadLocationAppPrivate
        DownloadLocationMode.CUSTOM -> Strings.desktopDownloadFolderMapping
        DownloadLocationMode.ASK -> Strings.downloadLocationAskHint
    }

@Composable
internal fun BrowserDownloads(
    web: WebViewConfig,
    desktop: Boolean,
    javaScript: Boolean,
    enabled: Boolean,
    indexed: Boolean = false,
    change: (WebViewConfig) -> Unit
) {
    WtaSection(
        title = Strings.download, headerStyle = WtaSectionHeaderStyle.Quiet,
        icon = if (indexed) Icons.Outlined.Download else null,
        summary = when {
            !indexed -> null
            web.downloadEnabled -> web.downloadLocationMode.locationLabel
            else -> Strings.editorOff
        },
        collapsible = true, initiallyExpanded = false
    ) {
        WtaToggleRow(
            title = Strings.allowWebsiteDownloads, checked = web.downloadEnabled, enabled = enabled,
            onCheckedChange = { change(web.copy(downloadEnabled = it)) }
        )
        WtaReveal(wtaSettingChildrenVisible(Strings.allowWebsiteDownloads, web.downloadEnabled)) {
            WtaEditorPanels(
                listOf(Strings.editorDownloadFiles, Strings.editorDownloadWeb),
                listOf(
                    listOf(Strings.downloadLocationLabel, Strings.mediaAlbumNameLabel, Strings.downloadLocationCustomPick, Strings.openDownloadedApks),
                    listOf(Strings.blobDownloadTitle, Strings.downloadBridgeLabel)
                )
            ) { panel ->
                when (panel) {
                    0 -> Column(Modifier.fillMaxWidth()) {
                        val location = web.downloadLocationMode
                        val locations = DownloadLocationMode.entries
                        val choices = locations.map { mode ->
                            val symbol = when (mode) {
                                DownloadLocationMode.SYSTEM_DOWNLOAD -> Icons.Outlined.Download
                                DownloadLocationMode.APP_PRIVATE -> Icons.Outlined.Lock
                                DownloadLocationMode.CUSTOM -> Icons.Outlined.Folder
                                DownloadLocationMode.ASK -> Icons.Outlined.EditLocationAlt
                            }
                            val detail = when {
                                desktop && mode == DownloadLocationMode.CUSTOM -> mode.desktopHint
                                mode == DownloadLocationMode.ASK -> Strings.downloadLocationAskHint
                                else -> null
                            }
                            WtaPreset(mode.locationLabel, detail.ifDescriptionsShown(), symbol = symbol)
                        }
                        val selected = locations.indexOf(location)
                        WtaPresetField(
                            Strings.downloadLocationLabel, choices[selected], Icons.Outlined.Download, choices, selected,
                            modifier = Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.Small),
                            enabled = enabled && web.downloadEnabled
                        ) { change(web.copy(downloadLocationMode = locations[it])) }
                        if (!desktop) AndroidDownloadRows(web, change, enabled)
                    }
                    1 -> Column(Modifier.fillMaxWidth()) {
                        DownloadHandlingRows(web, enabled && javaScript, change)
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadHandlingRows(web: WebViewConfig, enabled: Boolean, change: (WebViewConfig) -> Unit) {
    val available = enabled && web.downloadEnabled
    BrowserPolicyRow(
        Strings.blobDownloadTitle, web.blobHandling, listOf(
            BlobHandling.NATIVE to Strings.downloadBrowserDefault,
            BlobHandling.ALL to Strings.blobInterceptScopeAll,
            BlobHandling.LARGE to Strings.blobInterceptScopeOver
        ), available
    ) { change(web.withBlobHandling(it)) }
    WtaReveal(wtaSettingChildrenVisible(Strings.blobDownloadTitle, web.blobHandling == BlobHandling.LARGE)) {
        ResourceLimit(Strings.blobInterceptThresholdLabel, web.blobInterceptThresholdMb.coerceIn(1, 1024),
            1..1024, available && web.blobHandling == BlobHandling.LARGE) {
            change(web.copy(blobInterceptThresholdMb = it))
        }
    }
    WtaReveal(web.enableNativeBridge || wtaSettingRequested(Strings.downloadBridgeLabel)) {
        WtaToggleRow(
            title = Strings.downloadBridgeLabel,
            enabled = available && web.enableNativeBridge,
            checked = web.enableNativeBridge && web.downloadEnabled && web.nativeBridgeCapabilities.download,
            onCheckedChange = { change(web.copy(nativeBridgeCapabilities = web.nativeBridgeCapabilities.copy(download = it))) }
        )
    }
}

internal fun readingPositionTitle(): String = when (Strings.lang) {
    AppLanguage.CHINESE -> "阅读位置"
    AppLanguage.ENGLISH -> "Reading position"
    AppLanguage.ARABIC -> "موضع القراءة"
    AppLanguage.PORTUGUESE -> "Posição de leitura"
    AppLanguage.SPANISH -> "Posición de lectura"
    AppLanguage.FRENCH -> "Position de lecture"
    AppLanguage.GERMAN -> "Leseposition"
    AppLanguage.RUSSIAN -> "Позиция чтения"
    AppLanguage.JAPANESE -> "読書位置"
    AppLanguage.KOREAN -> "읽던 위치"
}

private fun onPageReturn(): String = when (Strings.lang) {
    AppLanguage.CHINESE -> "返回时"
    AppLanguage.ENGLISH -> "On back"
    AppLanguage.ARABIC -> "عند الرجوع"
    AppLanguage.PORTUGUESE -> "Ao voltar"
    AppLanguage.SPANISH -> "Al volver"
    AppLanguage.FRENCH -> "Au retour"
    AppLanguage.GERMAN -> "Zurück"
    AppLanguage.RUSSIAN -> "При возврате"
    AppLanguage.JAPANESE -> "戻る時"
    AppLanguage.KOREAN -> "뒤로 갈 때"
}

private fun onAppReopen(): String = when (Strings.lang) {
    AppLanguage.CHINESE -> "重开时"
    AppLanguage.ENGLISH -> "On launch"
    AppLanguage.ARABIC -> "عند التشغيل"
    AppLanguage.PORTUGUESE -> "Ao abrir"
    AppLanguage.SPANISH -> "Al abrir"
    AppLanguage.FRENCH -> "Au démarrage"
    AppLanguage.GERMAN -> "Beim Start"
    AppLanguage.RUSSIAN -> "При запуске"
    AppLanguage.JAPANESE -> "起動時"
    AppLanguage.KOREAN -> "시작할 때"
}

@Composable
private fun ReadingPositionRow(
    web: WebViewConfig,
    policy: ReadingPolicy,
    enabled: Boolean,
    change: (WebViewConfig) -> Unit
) {
    val choices = buildList {
        add(ReadingMode.OFF to Strings.offlineDisabled)
        if (policy.canReturn) add(ReadingMode.RETURN to onPageReturn())
        if (policy.canLaunch) add(ReadingMode.LAUNCH to onAppReopen())
        if (policy.canReturn && policy.canLaunch) add(ReadingMode.BOTH to Strings.offlineBoth)
    }
    val hint = when (policy.mode) {
        ReadingMode.OFF -> null
        ReadingMode.RETURN -> Strings.scrollMemoryDesc
        ReadingMode.LAUNCH -> Strings.resumeLastPageOnLaunchDesc
        ReadingMode.BOTH -> Strings.scrollMemoryDesc + "\n" + Strings.resumeLastPageOnLaunchDesc
    }
    val modes = if (choices.size > 1) choices else choices + (ReadingMode.RETURN to onPageReturn())
    Column(
        Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.Small),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        WtaLabeledChoices(
            title = readingPositionTitle(), labels = modes.map { it.second },
            selected = modes.indexOfFirst { it.first == policy.mode }, enabled = enabled && choices.size > 1
        ) { change(policy.applyTo(web, modes[it].first)) }
        hint.ifDescriptionsShown()?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun BrowserStorageRows(
    web: WebViewConfig,
    policy: OfflinePolicy,
    showResume: Boolean,
    scripts: Boolean = web.javaScriptEnabled,
    storage: Boolean = web.domStorageEnabled,
    desktop: Boolean = false,
    enabled: Boolean = true,
    includeOffline: Boolean = true,
    change: (WebViewConfig) -> Unit
) {
    val persistent = !web.clearBrowsingDataOnLaunch
    WtaToggleRow(
        title = Strings.freshSessionModeTitle,
        subtitle = if (desktop) null else Strings.freshSessionModeDesc.ifDescriptionsShown(),
        enabled = enabled,
        checked = !persistent,
        onCheckedChange = { change(web.copy(clearBrowsingDataOnLaunch = it)) }
    )
    WtaOptionGrid(
        listOf(
            WtaOption(Strings.cookiePersistenceTitle, persistent && web.enableCookiePersistence, enabled = enabled && persistent) {
                change(web.copy(enableCookiePersistence = it))
            },
            WtaOption(Strings.cache, persistent && web.cacheEnabled, enabled = enabled && persistent) {
                change(web.copy(cacheEnabled = it))
            }
        ), 2, Modifier.padding(horizontal = WtaSpacing.RowHorizontal).padding(bottom = WtaSpacing.ContentGap)
    )
    ReadingPositionRow(web, web.readingPolicy(showResume, desktop, scripts, storage), enabled, change)
    if (includeOffline) {
        BrowserOfflineRows(web, policy, enabled, change)
    }
}

@Composable
internal fun BrowserOfflineRows(
    web: WebViewConfig,
    policy: OfflinePolicy,
    enabled: Boolean,
    change: (WebViewConfig) -> Unit
) {
    val modes = buildList<Pair<OfflineMode, String>> {
        add(OfflineMode.OFF to Strings.offlineDisabled)
        if (policy.runtimeAvailable) add(OfflineMode.VISITED to Strings.offlineVisited)
        if (policy.bundleAvailable) add(OfflineMode.BUNDLED to Strings.offlineBundled)
        if (policy.runtimeAvailable && policy.bundleAvailable) add(OfflineMode.BOTH to Strings.offlineBoth)
    }
    val editing = enabled && modes.size > 1
    val options = if (modes.size > 1) modes else modes + (OfflineMode.VISITED to Strings.offlineVisited)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.Small),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
    ) {
        Box(Modifier.fillMaxWidth().wtaSettingAnchor(Strings.offlineResources)) {
            WtaCategoryTabs(
                labels = options.map { it.second }, index = options.indexOfFirst { it.first == policy.mode }.coerceAtLeast(0),
                embedded = true, enabled = editing
            ) { change(policy.applyTo(web, options[it].first)) }
        }
        if (!policy.runtimeAvailable) {
            val reason = when {
                web.clearBrowsingDataOnLaunch -> Strings.freshSessionModeTitle + " · " + Strings.editorOn
                !web.cacheEnabled -> Strings.cache + " · " + Strings.editorOff
                !web.javaScriptEnabled -> "JavaScript · " + Strings.editorOff
                else -> null
            }
            if (reason != null) Text(reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        WtaReveal(policy.mode.runtime || wtaSettingRequested(Strings.pwaOfflineStrategyLabel)) {
            val strategies = listOf(
                OfflineStrategy.NETWORK_FIRST to WtaPreset(Strings.pwaStrategyNetworkFirst, Strings.offlineVisitedHint.ifDescriptionsShown()),
                OfflineStrategy.CACHE_FIRST to WtaPreset(Strings.pwaStrategyCacheFirst, Strings.offlineCacheFirstHint.ifDescriptionsShown()),
                OfflineStrategy.STALE_WHILE_REVALIDATE to WtaPreset(Strings.pwaStrategyStaleWhileRevalidate, Strings.offlineRefreshHint.ifDescriptionsShown())
            )
            val selected = strategies.indexOfFirst { it.first == policy.strategy }
            WtaPresetField(
                title = Strings.pwaOfflineStrategyLabel, value = strategies[selected].second,
                icon = when (policy.strategy) {
                    OfflineStrategy.NETWORK_FIRST -> Icons.Outlined.Public
                    OfflineStrategy.CACHE_FIRST -> Icons.Outlined.Storage
                    OfflineStrategy.STALE_WHILE_REVALIDATE -> Icons.Outlined.Sync
                },
                options = strategies.map { it.second }, selected = selected,
                enabled = enabled && policy.mode.runtime
            ) { change(web.copy(pwaOfflineStrategy = strategies[it].first.name)) }
        }
    }
    WtaReveal(wtaSettingChildrenVisible(Strings.offlineResources, policy.mode != OfflineMode.OFF)) {
        val active = editing && policy.mode != OfflineMode.OFF
        Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal), verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
            val age: @Composable (Modifier) -> Unit = { modifier ->
                ResourceLimit(Strings.staticAssetPackMaxAgeLabel, policy.maxDays, 0..365, active, modifier, Strings.editorAgeDays) {
                    change(web.copy(staticAssetPackMaxAgeDays = it))
                }
            }
            val size: @Composable (Modifier) -> Unit = { modifier ->
                ResourceLimit(Strings.offlineLimits, policy.megabytes, 1..512, active, modifier, Strings.editorMegabytes) {
                    change(web.copy(staticAssetPackMaxTotalSizeMb = it))
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                if (maxWidth < 284.dp * LocalDensity.current.fontScale) {
                    Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                        age(Modifier)
                        size(Modifier)
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                        age(Modifier.weight(1f))
                        size(Modifier.weight(1f))
                    }
                }
            }
            Strings.offlineAgeHint.ifDescriptionsShown()?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(WtaSpacing.Tiny))
        }
    }
    WtaReveal(policy.mode.bundled || wtaSettingRequested(Strings.staticAssetPackIncludeImagesTitle) ||
        wtaSettingRequested(Strings.staticAssetPackIncludeCdnTitle)) {
        val active = enabled && policy.mode.bundled
        Column(
            Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
        ) {
            WtaOptionGrid(listOf(
                WtaOption(Strings.staticAssetPackIncludeImagesTitle, web.staticAssetPackIncludeImages, enabled = active) {
                    change(web.copy(staticAssetPackIncludeImages = it))
                },
                WtaOption(Strings.staticAssetPackIncludeCdnTitle, web.staticAssetPackIncludeCdn, enabled = active) {
                    change(web.copy(staticAssetPackIncludeCdn = it))
                }
            ), 2)
            Strings.offlineBundledHint.ifDescriptionsShown()?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
