package com.webtoapp.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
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
    hint: String? = null,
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
        modifier = Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap)
            .wtaSettingAnchor(label).onFocusChanged { if (!it.isFocused) draft = value.toString() },
        label = label,
        placeholder = "${range.first}–${range.last}",
        supportingText = hint.ifDescriptionsShown(),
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
    change: (WebViewConfig) -> Unit
) {
    WtaSection(
        title = Strings.download, headerStyle = WtaSectionHeaderStyle.Quiet,
        collapsible = true, initiallyExpanded = false
    ) {
        WtaToggleRow(
            title = Strings.allowWebsiteDownloads, checked = web.downloadEnabled, enabled = enabled,
            onCheckedChange = { change(web.copy(downloadEnabled = it)) }
        )
        if (wtaSettingChildrenVisible(Strings.allowWebsiteDownloads, web.downloadEnabled)) {
            val location = web.downloadLocationMode
            val choices = DownloadLocationMode.entries.map { it to it.locationLabel }
            val detail = when {
                desktop && location == DownloadLocationMode.CUSTOM -> location.desktopHint
                location == DownloadLocationMode.ASK -> Strings.downloadLocationAskHint
                else -> null
            }
            BrowserPolicyRow(Strings.downloadLocationLabel, location, choices, enabled && web.downloadEnabled, detail) {
                change(web.copy(downloadLocationMode = it))
            }
            if (!desktop) AndroidDownloadRows(web, change)
            WtaSectionDivider()
            DownloadHandlingRows(web, enabled && javaScript, change)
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
    if (wtaSettingChildrenVisible(Strings.blobDownloadTitle, web.blobHandling == BlobHandling.LARGE)) {
        ResourceLimit(Strings.blobInterceptThresholdLabel, web.blobInterceptThresholdMb.coerceIn(1, 1024),
            1..1024, available && web.blobHandling == BlobHandling.LARGE) {
            change(web.copy(blobInterceptThresholdMb = it))
        }
    }
    if (web.enableNativeBridge || wtaSettingRequested(Strings.downloadBridgeLabel)) {
        WtaSectionDivider()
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
    BrowserPolicyRow(
        readingPositionTitle(), policy.mode,
        if (choices.size > 1) choices else choices + (ReadingMode.RETURN to onPageReturn()),
        enabled && choices.size > 1, hint
    ) {
        change(policy.applyTo(web, it))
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
    WtaSectionDivider()
    WtaToggleRow(
        title = Strings.cookiePersistenceTitle,
        subtitle = Strings.cookiePersistenceDesc.ifDescriptionsShown(),
        enabled = enabled && persistent,
        checked = persistent && web.enableCookiePersistence,
        onCheckedChange = { change(web.copy(enableCookiePersistence = it)) }
    )
    WtaSectionDivider()
    ReadingPositionRow(web, web.readingPolicy(showResume, desktop, scripts, storage), enabled, change)
    WtaSectionDivider()
    WtaToggleRow(
        title = Strings.cache,
        enabled = enabled && persistent,
        checked = persistent && web.cacheEnabled,
        onCheckedChange = { change(web.copy(cacheEnabled = it)) }
    )
    val modes = buildList<Pair<OfflineMode, String>> {
        add(OfflineMode.OFF to Strings.offlineDisabled)
        if (policy.runtimeAvailable) add(OfflineMode.VISITED to Strings.offlineVisited)
        if (policy.bundleAvailable) add(OfflineMode.BUNDLED to Strings.offlineBundled)
        if (policy.runtimeAvailable && policy.bundleAvailable) add(OfflineMode.BOTH to Strings.offlineBoth)
    }
    val editing = enabled && modes.size > 1
    WtaSectionDivider()
    BrowserPolicyRow(
        Strings.offlineResources, policy.mode,
        if (modes.size > 1) modes else modes + (OfflineMode.VISITED to Strings.offlineVisited),
        editing
    ) { change(policy.applyTo(web, it)) }
    if (policy.mode.runtime || wtaSettingRequested(Strings.pwaOfflineStrategyLabel)) {
        BrowserPolicyRow(
            Strings.pwaOfflineStrategyLabel, policy.strategy, listOf(
                OfflineStrategy.NETWORK_FIRST to Strings.pwaStrategyNetworkFirst,
                OfflineStrategy.CACHE_FIRST to Strings.pwaStrategyCacheFirst,
                OfflineStrategy.STALE_WHILE_REVALIDATE to Strings.pwaStrategyStaleWhileRevalidate
            ), enabled && policy.mode.runtime, Strings.offlineVisitedHint
        ) { change(web.copy(pwaOfflineStrategy = it.name)) }
    }
    if (wtaSettingChildrenVisible(Strings.offlineResources, policy.mode != OfflineMode.OFF)) {
        val active = editing && policy.mode != OfflineMode.OFF
        ResourceLimit(Strings.staticAssetPackMaxAgeLabel, policy.maxDays, 0..365, active, Strings.offlineAgeHint) {
            change(web.copy(staticAssetPackMaxAgeDays = it))
        }
        ResourceLimit(Strings.offlineLimits, policy.megabytes, 1..512, active) {
            change(web.copy(staticAssetPackMaxTotalSizeMb = it))
        }
    }
    if (policy.mode.bundled || wtaSettingRequested(Strings.staticAssetPackIncludeImagesTitle) ||
        wtaSettingRequested(Strings.staticAssetPackIncludeCdnTitle)) {
        WtaToggleRow(
            title = Strings.staticAssetPackIncludeImagesTitle,
            subtitle = Strings.offlineBundledHint.ifDescriptionsShown(),
            enabled = enabled && policy.mode.bundled,
            checked = web.staticAssetPackIncludeImages,
            onCheckedChange = { change(web.copy(staticAssetPackIncludeImages = it)) }
        )
        WtaSectionDivider()
        WtaToggleRow(
            title = Strings.staticAssetPackIncludeCdnTitle,
            enabled = enabled && policy.mode.bundled,
            checked = web.staticAssetPackIncludeCdn,
            onCheckedChange = { change(web.copy(staticAssetPackIncludeCdn = it)) }
        )
    }
}
