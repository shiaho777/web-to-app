package com.webtoapp.ui.screens

import com.webtoapp.core.errorpage.ErrorPageStyle
import com.webtoapp.core.errorpage.MiniGameType
import com.webtoapp.core.errorpage.ErrorPageMode
import com.webtoapp.core.kernel.projectUserAgent
import com.webtoapp.core.kernel.browserIdentity
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.draw.rotate
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ListAlt
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.webtoapp.BuildConfig
import com.webtoapp.core.i18n.Strings
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.webtoapp.ui.theme.LocalIsDarkTheme
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.ifDescriptionsShown
import com.webtoapp.data.model.*
import com.webtoapp.ui.components.*
import com.webtoapp.ui.design.*
import com.webtoapp.ui.viewmodel.EditState
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.util.MediaStorage
import kotlinx.coroutines.launch
import com.webtoapp.core.webview.LongPressHandler.LongPressResult
import com.webtoapp.ui.components.PressMenu

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LongPressMenuCard(
    style: LongPressMenuStyle,
    hapticOnActionOnly: Boolean,
    onStyleChange: (LongPressMenuStyle) -> Unit,
    onHapticOnActionOnlyChange: (Boolean) -> Unit
) {
    val enabled = style != LongPressMenuStyle.DISABLED

    val options = listOf(
        Triple(LongPressMenuStyle.FULL, Strings.longPressMenuStyleFull, Strings.longPressMenuStyleFullDesc),
        Triple(LongPressMenuStyle.SIMPLE, Strings.longPressMenuStyleSimple, Strings.longPressMenuStyleSimpleDesc),
        Triple(LongPressMenuStyle.IOS, Strings.longPressMenuStyleIos, Strings.longPressMenuStyleIosDesc),
        Triple(LongPressMenuStyle.FLOATING, Strings.longPressMenuStyleFloating, Strings.longPressMenuStyleFloatingDesc),
        Triple(LongPressMenuStyle.CONTEXT, Strings.longPressMenuStyleContext, Strings.longPressMenuStyleContextDesc)
    )
    var last by rememberSaveable { mutableStateOf(LongPressMenuStyle.FULL) }
    var sample by remember { mutableStateOf<Int?>(null) }
    sample?.let { target ->
        val result = when (target) {
            0 -> LongPressResult.ImageLink("https://example.org/coast.jpg", "https://example.org/gallery")
            1 -> LongPressResult.Link("https://example.org/journal", Strings.playerSampleTitle)
            else -> LongPressResult.Video("https://example.org/coast.mp4")
        }
        PressMenu(style, result, { sample = null }, {}, {}, {}, {}, sample = true)
    }
    WtaSettingCard {
        WtaToggleRow(
            icon = Icons.AutoMirrored.Outlined.ListAlt, title = Strings.longPressMenuSettings, checked = enabled,
            onCheckedChange = {
                if (enabled) last = style
                onStyleChange(if (it) last else LongPressMenuStyle.DISABLED)
            }
        )
        AnimatedVisibility(
            visible = wtaSettingChildrenVisible(Strings.longPressMenuSettings, enabled),
            enter = CardExpandTransition, exit = CardCollapseTransition
        ) {
            Column {
                Column(Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal),
                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                    WtaCategoryTabs(
                        labels = options.map { it.second },
                        index = options.indexOfFirst { it.first == style }.coerceAtLeast(0),
                        embedded = true,
                        enabled = enabled
                    ) { onStyleChange(options[it].first) }
                    if (enabled && LocalShowDescriptions.current) {
                        WtaSwap(options.first { it.first == style }.third) { hint ->
                            Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Text(Strings.announcementSample, Modifier.padding(top = WtaSpacing.Tiny).wtaSettingAnchor(Strings.preview),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    FlowRow(
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLowest, MaterialTheme.shapes.large),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        listOf(Strings.longPressMenuImage to Icons.Outlined.Image, Strings.longPressMenuLink to Icons.Outlined.Link,
                            Strings.longPressMenuVideo to Icons.Outlined.VideoFile).forEachIndexed { index, (label, icon) ->
                            TextButton(onClick = { sample = index }, enabled = enabled, modifier = Modifier.wtaSettingAnchor(label)) {
                                Icon(icon, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(label)
                            }
                        }
                    }
                }
                WtaToggleRow(
                    title = Strings.longPressHapticOnActionOnly,
                    subtitle = Strings.longPressHapticOnActionOnlyDesc.ifDescriptionsShown(),
                    checked = hapticOnActionOnly, enabled = enabled,
                    onCheckedChange = onHapticOnActionOnlyChange
                )
            }
        }
    }
}

@Composable
fun AdBlockCard(
    editState: EditState,
    onEnabledChange: (Boolean) -> Unit,
    onRulesChange: (List<String>) -> Unit,
    onSubscriptionsChange: (List<String>) -> Unit
) {
    var newRule by remember { mutableStateOf("") }
    var showSubscriptionDialog by remember { mutableStateOf(false) }
    var showLibrary by remember { mutableStateOf(false) }
    var libraryOpened by remember { mutableStateOf(false) }
    val library = if (libraryOpened) androidx.lifecycle.viewmodel.compose.viewModel<HostsLibraryModel>() else null
    fun openLibrary() {
        libraryOpened = true
        showLibrary = true
    }
    val enabled = editState.adBlockEnabled
    val rules = editState.adBlockRules
    val subscriptions = editState.adBlockSubscriptions
    val context = LocalContext.current
    val adBlocker = remember { com.webtoapp.WebToAppApplication.adBlock }
    var hostsEpoch by remember { mutableStateOf(0) }
    val allSources = remember(hostsEpoch) {
        com.webtoapp.core.adblock.AdBlocker.getPopularHostsSources() + adBlocker.getCustomHostsSources()
    }
    LaunchedEffect(Unit) {
        adBlocker.hydrateSourcesMetadata(context)
        hostsEpoch += 1
    }
    val downloadedSources = library?.takeIf { it.loaded }?.lists?.map { it.source } ?: remember(allSources, hostsEpoch) {
        allSources.filter { adBlocker.isHostsSourceDownloaded(it.url) }
    }
    val validSubscriptions = subscriptions.filter { url -> downloadedSources.any { it.url == url } }

    WtaSettingCard {
        Column {
            WtaToggleRow(
                icon = Icons.Outlined.Shield,
                title = Strings.adBlocking,
                subtitle = if (enabled) listOfNotNull(
                    Strings.adBlockSubscriptionsCount.format(validSubscriptions.size).takeIf { validSubscriptions.isNotEmpty() },
                    Strings.rulesCount.format(rules.size).takeIf { rules.isNotEmpty() }
                ).joinToString("  ·  ").ifBlank { null } else null,
                checked = enabled,
                onCheckedChange = onEnabledChange
            )
            AnimatedVisibility(
                visible = wtaSettingChildrenVisible(Strings.adBlocking, enabled),
                enter = CardExpandTransition,
                exit = CardCollapseTransition
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = WtaSpacing.RowHorizontal).padding(bottom = WtaSpacing.RowHorizontal),
                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
                ) {
                    val names = downloadedSources.filter { it.url in validSubscriptions }.map { it.name }
                    val summary = when {
                        downloadedSources.isEmpty() -> Strings.adBlockAddMoreSources
                        names.isEmpty() -> Strings.adBlockNoSubscriptionSelected
                        else -> Strings.adBlockSubscriptionsCount.format(names.size)
                    }
                    Surface(
                        enabled = enabled,
                        onClick = { if (downloadedSources.isEmpty()) openLibrary() else showSubscriptionDialog = true },
                        shape = RoundedCornerShape(WtaRadius.Control),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth().wtaSettingAnchor(Strings.adBlockSelectSubscriptions)
                            .wtaSettingAnchor(Strings.adBlockEnabledSourcesLabel)
                    ) {
                        Row(
                            Modifier.padding(WtaSpacing.ContentGap),
                            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer) {
                                Icon(Icons.Outlined.FilterList, null, Modifier.padding(10.dp).size(22.dp),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(Strings.adBlockSubscriptions, style = MaterialTheme.typography.titleSmall)
                                Text(summary, style = MaterialTheme.typography.bodySmall, maxLines = 2,
                                    overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (downloadedSources.isEmpty()) {
                                Icon(Icons.Outlined.AddCircleOutline, Strings.adBlockAddMoreSources, Modifier.size(24.dp),
                                    tint = MaterialTheme.colorScheme.primary)
                            } else {
                                Icon(Icons.Outlined.Tune, Strings.adBlockSelectSubscriptions, Modifier.size(20.dp))
                            }
                        }
                    }
                    if (downloadedSources.isNotEmpty()) {
                        TextButton(onClick = ::openLibrary, enabled = enabled, modifier = Modifier.align(Alignment.End)) {
                            Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
                            Text(Strings.adBlockAddMoreSources)
                        }
                    }
                    if (validSubscriptions.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(Strings.adBlockEnabledSourcesLabel, Modifier.weight(1f),
                                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            TextButton(onClick = { onSubscriptionsChange(emptyList()) }) { Text(Strings.clearAll) }
                        }
                        WtaPagedItems(validSubscriptions, 3, { url ->
                            (downloadedSources.firstOrNull { it.url == url }?.name ?: "") + " " + url
                        }) { _, url ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(downloadedSources.firstOrNull { it.url == url }?.name ?: url,
                                    Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                IconButton(onClick = { onSubscriptionsChange(subscriptions.filter { it != url }) }) {
                                    Icon(Icons.Outlined.RemoveCircleOutline, Strings.delete)
                                }
                            }
                        }
                    }
                    CustomRulesSection(
                        rules = rules,
                        enabled = enabled,
                        newRule = newRule,
                        onNewRuleChange = { newRule = it },
                        onRulesChange = onRulesChange
                    )
                }
            }
        }
    }

    if (showLibrary) {
        WtaWindowDialog(onDismissRequest = { showLibrary = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            val view = LocalView.current
            val dark = LocalIsDarkTheme.current
            SideEffect {
                (view.parent as? DialogWindowProvider)?.window?.let { window ->
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = !dark
                    controller.isAppearanceLightNavigationBars = !dark
                }
            }
            CompositionLocalProvider(LocalSettingGroupShape provides null) {
                Surface(Modifier.fillMaxSize()) {
                    HostsAdBlockScreen(onBack = { showLibrary = false })
                }
            }
        }
    }
    if (showSubscriptionDialog) {
        AdBlockSubscriptionSelectorDialog(
            allSources = downloadedSources,
            selectedUrls = subscriptions.toSet(),
            onSelectionChange = { newSelection ->
                onSubscriptionsChange(newSelection.toList())
            },
            onDismiss = { showSubscriptionDialog = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdBlockSubscriptionSelectorDialog(
    allSources: List<com.webtoapp.core.adblock.HostsSource>,
    selectedUrls: Set<String>,
    onSelectionChange: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    WtaSelectionSheet(
        title = Strings.adBlockSelectSubscriptions,
        searchable = true,
        onDismiss = onDismiss,
        confirm = Strings.doneWithCount.format(selectedUrls.size)
    ) { query ->
        val term = query.trim()
        val matches = allSources.filter {
            it.name.contains(term, true) || it.description.contains(term, true) || it.url.contains(term, true)
        }
        if (matches.isEmpty()) {
            Text(Strings.hostsNoMatch, Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            val urls = matches.mapTo(mutableSetOf()) { it.url }
            val allSelected = selectedUrls.containsAll(urls)
            TextButton(
                onClick = { onSelectionChange(if (allSelected) selectedUrls - urls else selectedUrls + urls) },
                modifier = Modifier.align(Alignment.End).padding(end = 12.dp)
            ) { Text(if (allSelected) Strings.clearAll else Strings.selectAll) }
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).padding(horizontal = 8.dp)) {
            items(matches, key = { it.url }) { source ->
                val checked = source.url in selectedUrls
                val host = android.net.Uri.parse(source.url).host ?: source.url
                val detail = source.description.takeIf { it.isNotBlank() }?.ifDescriptionsShown()
                WtaSelectableRow(
                    modifier = Modifier.clip(MaterialTheme.shapes.large),
                    title = source.name, subtitle = listOfNotNull(host, detail).joinToString("  ·  "),
                    selected = checked, multiple = true,
                    onClick = { onSelectionChange(if (checked) selectedUrls - source.url else selectedUrls + source.url) }
                )
            }
        }
    }
}

@Composable
private fun CustomRulesSection(
    rules: List<String>,
    enabled: Boolean,
    newRule: String,
    onNewRuleChange: (String) -> Unit,
    onRulesChange: (List<String>) -> Unit
) {
    var clear by remember { mutableStateOf(false) }
    var editing by remember(rules) { mutableStateOf<Int?>(null) }
    var draft by remember { mutableStateOf("") }
    var exceptionsOnly by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val codeStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
    val exceptions = remember(rules) { rules.indices.filter { rules[it].startsWith("@@") || "#@#" in rules[it] } }
    val additions = remember(newRule, rules) {
        val existing = rules.toHashSet()
        newRule.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && existing.add(it) }.toList()
    }
    Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(Strings.customBlockRules, Modifier.weight(1f).wtaSettingAnchor(Strings.customBlockRules),
                style = MaterialTheme.typography.titleSmall)
            if (rules.isNotEmpty()) WtaBadge(text = Strings.rulesCount.format(rules.size), compact = true)
        }
        WtaTextField(newRule, onNewRuleChange, Modifier.fillMaxWidth().wtaSettingAnchor(Strings.ruleListInput),
            label = Strings.ruleListInput, placeholder = Strings.adBlockRuleHint, minLines = 2, maxLines = 6,
            enabled = enabled, textStyle = codeStyle)
        AnimatedVisibility(
            visible = rules.isNotEmpty() || newRule.isNotBlank(),
            enter = CardExpandTransition, exit = CardCollapseTransition
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (rules.isNotEmpty()) {
                    TextButton(onClick = { clear = true }, enabled = enabled) {
                        Text(Strings.clearAll, color = colors.error)
                    }
                }
                Spacer(Modifier.weight(1f))
                FilledTonalButton(enabled = enabled && additions.isNotEmpty(), onClick = {
                    onRulesChange(rules + additions)
                    exceptionsOnly = false
                    onNewRuleChange("")
                }) {
                    Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (newRule.isBlank()) Strings.add else Strings.add + " · " + additions.size)
                }
            }
        }
        if (rules.isNotEmpty()) {
            val only = exceptionsOnly && exceptions.isNotEmpty()
            if (exceptions.isNotEmpty()) {
                WtaCategoryTabs(listOf(Strings.all, Strings.ruleExceptions),
                    if (only) 1 else 0, embedded = true, counts = listOf(rules.size, exceptions.size)) { exceptionsOnly = it == 1 }
            }
            val indices = remember(rules, only) { if (only) exceptions else rules.indices.toList() }
            WtaPagedItems(indices.map { it to rules[it] }, 5, { it.second }, group = only) { _, entry ->
                val (index, rule) = entry
                val allowed = index in exceptions
                Surface(onClick = { draft = rule; editing = index }, enabled = enabled,
                    shape = RoundedCornerShape(15.dp), color = if (allowed) colors.optionSurface else colors.surfaceContainerLow) {
                    Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        WtaChangingIcon(if (allowed) Icons.Outlined.CheckCircle else Icons.Outlined.Block,
                            if (allowed) Strings.ruleExceptions else Strings.customBlockRules, size = 18.dp,
                            tint = if (allowed) colors.primary else colors.onSurfaceVariant)
                        Text(rule, Modifier.weight(1f), style = codeStyle, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        IconButton(onClick = { draft = rule; editing = index }, enabled = enabled) {
                            Icon(Icons.Outlined.Edit, Strings.edit, Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
    editing?.let { index ->
        WtaAlertDialog(onDismissRequest = { editing = null }, title = Strings.edit, icon = Icons.Outlined.Edit, content = {
            Column {
                WtaTextField(draft, { draft = it }, label = Strings.customBlockRules, textStyle = codeStyle,
                    minLines = 3, maxLines = 7)
                TextButton(onClick = { editing = null; onRulesChange(rules.filterIndexed { i, _ -> i != index }) }) {
                    Icon(Icons.Outlined.Delete, null, tint = colors.error)
                    Text(Strings.delete, color = colors.error)
                }
            }
        }, confirmButton = {
            Button(onClick = {
                editing = null
                onRulesChange(rules.toMutableList().apply { set(index, draft.trim()) })
            }, enabled = draft.isNotBlank() && draft.trim().lines().size == 1 && draft.trim() !in rules) { Text(Strings.save) }
        }, dismissButton = { TextButton(onClick = { editing = null }) { Text(Strings.btnCancel) } })
    }
    if (clear) {
        WtaAlertDialog(onDismissRequest = { clear = false }, title = Strings.clearAll,
            icon = Icons.Outlined.Delete, iconTint = colors.error,
            text = Strings.customBlockRules + " · " + Strings.rulesCount.format(rules.size),
            confirmButton = { TextButton(onClick = { clear = false; onRulesChange(emptyList()) }) {
                Text(Strings.clearAll, color = colors.error)
            } }, dismissButton = { TextButton(onClick = { clear = false }) { Text(Strings.btnCancel) } })
    }
}

internal enum class LinkOpeningMode {
    IN_APP, EXTERNAL_ONLY, ALL_TAPPED;

    val title: String
        get() = when (this) {
            IN_APP -> Strings.openLinksInApp
            EXTERNAL_ONLY -> Strings.externalLinksOnlyInBrowser
            ALL_TAPPED -> Strings.openAllTappedLinks
        }
}

internal val WebViewConfig.linkOpeningMode: LinkOpeningMode
    get() = when {
        openTappedLinksInBrowser -> LinkOpeningMode.ALL_TAPPED
        openExternalLinks -> LinkOpeningMode.EXTERNAL_ONLY
        else -> LinkOpeningMode.IN_APP
    }

internal fun WebViewConfig.withLinkOpeningMode(mode: LinkOpeningMode): WebViewConfig = copy(
    openExternalLinks = mode == LinkOpeningMode.EXTERNAL_ONLY,
    openTappedLinksInBrowser = mode == LinkOpeningMode.ALL_TAPPED
)

@Composable
private fun LinkOpeningRow(config: WebViewConfig, onConfigChange: (WebViewConfig) -> Unit) {
    val selected = config.linkOpeningMode
    val titles = listOf(Strings.editorLinkLocal, Strings.editorLinkOutside, Strings.editorLinkBrowser)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap)
            .wtaSettingAnchor(Strings.linkOpeningMode),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
    ) {
        WtaLabeledChoices(Strings.linkOpeningMode, titles, selected.ordinal) {
            onConfigChange(config.withLinkOpeningMode(LinkOpeningMode.entries[it]))
        }
        if (LocalShowDescriptions.current) {
            Text(selected.title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
fun BrowserAdvancedConfigCard(
    browserEngine: com.webtoapp.core.engine.EngineType?,
    architecture: com.webtoapp.data.model.ApkArchitecture,
    onBrowserEngineSelected: (com.webtoapp.core.engine.EngineType) -> Unit,
    onOpenBrowserKernel: () -> Unit,
    supportsReadingResume: Boolean,
    device: com.webtoapp.core.appearance.DeviceDisguiseConfig,
    isolation: com.webtoapp.core.privacy.IsolationConfig,
    onIdentityChange: (WebViewConfig, com.webtoapp.core.appearance.DeviceDisguiseConfig?) -> Unit,
    config: WebViewConfig,
    onConfigChange: (WebViewConfig) -> Unit
) {
    var expanded by rememberWtaSettingExpansion(Strings.advancedSettings)

    WtaSettingCard {
        Column {
            WtaChoiceRow(
                title = Strings.advancedSettings,
                subtitle = null,
                icon = Icons.Outlined.SettingsApplications,
                value = "",
                isExpanded = expanded,
                onClick = { expanded = !expanded }
            )

            AnimatedVisibility(
                visible = expanded,
                enter = CardExpandTransition,
                exit = CardCollapseTransition
            ) {
                Column(Modifier.fillMaxWidth()) {
                    val identity = remember(config, device, isolation) {
                        config.browserIdentity(device, isolation.projectUserAgent())
                    }
                    val offline = config.offlinePolicy(bundleAllowed = supportsReadingResume)
                    WtaSection(
                        title = Strings.sectionBrowserIdentity,
                        icon = Icons.Outlined.Fingerprint,
                        summary = identitySummary(config, identity),
                        headerStyle = WtaSectionHeaderStyle.Quiet,
                        collapsible = true,
                        initiallyExpanded = false
                    ) {
                        Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap)) {
                            BrowserIdentityRows(config, device, isolation, true, false, onIdentityChange)
                        }
                    }

                    WtaSection(
                        title = Strings.sectionWebEngine,
                        icon = Icons.Outlined.Web,
                        summary = when (browserEngine) {
                            null -> config.layoutLabel
                            com.webtoapp.core.engine.EngineType.GECKOVIEW -> "GeckoView"
                            else -> Strings.engineSystemWebView
                        },
                        headerStyle = WtaSectionHeaderStyle.Quiet,
                        collapsible = true,
                        initiallyExpanded = false
                    ) {
                        WtaEditorPanels(
                            listOf(Strings.menuBrowserKernel, pageLayoutTitle()),
                            listOf(
                                listOf(Strings.engineSelectTitle, "JavaScript", Strings.domStorageSetting, Strings.crossOriginIsolationSetting),
                                listOf(pageLayoutTitle(), manualZoomTitle(), Strings.webTextSize)
                            )
                        ) { page ->
                            if (page == 0) {
                                Column(Modifier.fillMaxWidth()) {
                                    if (browserEngine != null) {
                                        ProjectEngineRow(browserEngine, architecture, onBrowserEngineSelected, onOpenBrowserKernel)
                                    }
                                    BrowserContentRows(config, true, onConfigChange)
                                    WtaToggleRow(
                                        title = Strings.crossOriginIsolationSetting,
                                        subtitle = Strings.crossOriginIsolationSettingHint.ifDescriptionsShown(),
                                        checked = config.enableCrossOriginIsolation,
                                        onCheckedChange = { onConfigChange(config.copy(enableCrossOriginIsolation = it)) }
                                    )
                                }
                            } else {
                                Column(Modifier.fillMaxWidth()) {
                                    BrowserDisplayRows(config, true, onConfigChange)
                                }
                            }
                        }
                    }

                    WtaSection(
                        title = Strings.sectionNavigation,
                        icon = Icons.Outlined.Explore,
                        summary = when (config.linkOpeningMode) {
                            LinkOpeningMode.IN_APP -> Strings.openLinksInApp
                            LinkOpeningMode.EXTERNAL_ONLY -> Strings.externalLinksOnlyInBrowser
                            LinkOpeningMode.ALL_TAPPED -> Strings.openInBrowser
                        },
                        headerStyle = WtaSectionHeaderStyle.Quiet,
                        collapsible = true,
                        initiallyExpanded = false
                    ) {
                        WtaEditorPanels(
                            listOf(Strings.editorRefreshControls, Strings.editorPopupControls, Strings.editorActionControls),
                            listOf(
                                listOf(Strings.swipeRefreshSetting, Strings.autoRefreshSettingLabel, Strings.overscrollEffectSetting),
                                listOf(Strings.linkOpeningMode, Strings.jsCanOpenWindowsTitle, Strings.popupDestination, Strings.popupBlockerSetting),
                                listOf(Strings.backButtonBehaviorLabel, Strings.backStatePreservationTitle, Strings.volumeKeyRouting)
                            )
                        ) { panel ->
                            when (panel) {
                                0 -> Column(Modifier.fillMaxWidth()) {
                                    RefreshRows(config, true, onConfigChange, showOverscroll = true)
                                }
                                1 -> Column(Modifier.fillMaxWidth()) {
                                    LinkOpeningRow(config, onConfigChange)
                                    PopupPolicyRows(config, true, onConfigChange)
                                }
                                2 -> Column(Modifier.fillMaxWidth()) {
                                    BackNavigationRows(config, true, onConfigChange)
                                    VolumeKeyRow(config, true, false, onConfigChange)
                                }
                            }
                        }
                    }

                    BrowserDownloads(
                        config, desktop = false, javaScript = config.javaScriptEnabled,
                        enabled = true, indexed = true, change = onConfigChange
                    )

                    WtaSection(
                        title = Strings.sectionOfflineCache,
                        icon = Icons.Outlined.Storage,
                        summary = when {
                            config.clearBrowsingDataOnLaunch -> Strings.freshSessionModeTitle
                            offline.mode == OfflineMode.BOTH -> Strings.offlineBoth
                            offline.mode == OfflineMode.BUNDLED -> Strings.offlineBundled
                            offline.mode == OfflineMode.VISITED -> Strings.offlineVisited
                            else -> Strings.cache + " · " + if (config.cacheEnabled) Strings.editorOn else Strings.editorOff
                        },
                        headerStyle = WtaSectionHeaderStyle.Quiet,
                        collapsible = true,
                        initiallyExpanded = false
                    ) {
                        WtaEditorPanels(
                            listOf(Strings.editorSessions, Strings.editorOffline, Strings.editorOfflinePage),
                            listOf(
                                listOf(Strings.freshSessionModeTitle, Strings.cookiePersistenceTitle, Strings.cache, readingPositionTitle()),
                                listOf(Strings.offlineResources, Strings.pwaOfflineStrategyLabel, Strings.offlineLimits),
                                listOf(Strings.errorPageTitle, Strings.errorPageStyleLabel, Strings.errorPageMiniGameLabel)
                            )
                        ) { page ->
                            when (page) {
                                0 -> BrowserStorageRows(
                                    web = config, policy = offline, showResume = supportsReadingResume,
                                    includeOffline = false, change = onConfigChange
                                )
                                1 -> BrowserOfflineRows(config, offline, true, onConfigChange)
                                2 -> ErrorPageConfigCard(
                                    config = config.errorPageConfig,
                                    onConfigChange = { onConfigChange(config.copy(errorPageConfig = it)) }
                                )
                            }
                        }
                    }

                    WtaSection(
                        title = Strings.sectionNetworkAccess,
                        icon = Icons.Outlined.Language,
                        summary = when (config.projectProxyMode) {
                            ProjectProxyMode.NONE -> Strings.proxyModeNone
                            ProjectProxyMode.STATIC -> Strings.proxyModeStatic + " · " + config.projectProxyType
                            ProjectProxyMode.PAC -> Strings.proxyModePac
                        },
                        headerStyle = WtaSectionHeaderStyle.Quiet,
                        collapsible = true,
                        initiallyExpanded = false
                    ) {
                        WtaEditorPanels(
                            listOf(Strings.editorProxy, "Hosts", Strings.editorTransport),
                            listOf(
                                listOf(Strings.proxyModeLabel, Strings.proxyTypeLabel, Strings.proxyAuthLabel, Strings.proxyBypassLabel, Strings.pacUrlLabel),
                                listOf(Strings.hostsMappingTitle),
                                listOf(Strings.tlsFingerprintTitle, Strings.forceHttp3Title)
                            )
                        ) { panel ->
                            when (panel) {
                                0 -> Column(Modifier.fillMaxWidth()) {
                                    ProjectProxyRows(config, true, false, onConfigChange)
                                }
                                1 -> Column(Modifier.fillMaxWidth()) {
                                    ProjectHostsRows(config, true, onConfigChange)
                                }
                                2 -> Column(Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        WtaToggleRow(
                                            title = Strings.tlsFingerprintTitle,
                                            subtitle = if (config.canUseTlsFingerprint) Strings.tlsFingerprintDescription.ifDescriptionsShown()
                                                else Strings.proxyPriorityHint,
                                            icon = Icons.Outlined.Security,
                                            checked = config.activeTlsFingerprint,
                                            enabled = config.canUseTlsFingerprint,
                                            onCheckedChange = { onConfigChange(config.copy(tlsFingerprintEnabled = it)) }
                                        )

                                        AnimatedVisibility(
                                            visible = wtaSettingChildrenVisible(Strings.tlsFingerprintTitle, config.activeTlsFingerprint),
                                            enter = CardExpandTransition,
                                            exit = CardCollapseTransition
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = WtaSpacing.RowHorizontal),
                                                verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
                                            ) {
                                                WtaSectionDivider()

                                                Text(
                                                    text = Strings.tlsFingerprintTemplateLabel,
                                                    modifier = Modifier.wtaSettingAnchor(Strings.tlsFingerprintTemplateLabel),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.primary
                                                )

                                                val templates = listOf(
                                                    "CHROME_131" to "Chrome 131", "FIREFOX_133" to "Firefox 133",
                                                    "SAFARI_18" to "Safari 18", "CUSTOM" to Strings.customOption
                                                )
                                                WtaOptionGrid(templates.map { (id, label) ->
                                                    WtaOption(label, config.tlsFingerprintTemplate == id, enabled = config.activeTlsFingerprint) {
                                                        onConfigChange(config.copy(tlsFingerprintTemplate = id))
                                                    }
                                                }, 2, singleChoice = true)

                                                AnimatedVisibility(
                                                    visible = config.tlsFingerprintTemplate == "CUSTOM" ||
                                                        wtaSettingRequested(Strings.tlsFingerprintCustomCiphersLabel),
                                                    enter = CardExpandTransition,
                                                    exit = CardCollapseTransition
                                                ) {
                                                    var customCiphersText by rememberSaveable {
                                                        mutableStateOf(config.tlsFingerprintCustomCiphers.joinToString("\n"))
                                                    }
                                                    LaunchedEffect(config.tlsFingerprintCustomCiphers) {
                                                        val edited = customCiphersText.lines().map { it.trim() }.filter { it.isNotBlank() }
                                                        if (edited != config.tlsFingerprintCustomCiphers) {
                                                            customCiphersText = config.tlsFingerprintCustomCiphers.joinToString("\n")
                                                        }
                                                    }
                                                    Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
                                                        Text(
                                                            text = Strings.tlsFingerprintCustomCiphersLabel,
                                                            modifier = Modifier.wtaSettingAnchor(Strings.tlsFingerprintCustomCiphersLabel),
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = MaterialTheme.colorScheme.primary
                                                        )
                                                        WtaTextField(
                                                            label = null,
                                                            value = customCiphersText,
                                                            enabled = config.activeTlsFingerprint && config.tlsFingerprintTemplate == "CUSTOM",
                                                            onValueChange = { newText ->
                                                                customCiphersText = newText
                                                                val parsed = newText.lineSequence()
                                                                    .map { it.trim() }
                                                                    .filter { it.isNotBlank() }
                                                                    .toList()
                                                                onConfigChange(config.copy(tlsFingerprintCustomCiphers = parsed))
                                                            },
                                                            modifier = Modifier.fillMaxWidth(),
                                                            placeholder = { Text(Strings.tlsFingerprintCustomCiphersHint) },
                                                        minLines = 2, maxLines = 5,
                                                            textStyle = MaterialTheme.typography.bodySmall
                                                        )
                                                    }
                                                }

                                                if (config.hasProjectProxy && config.canUseTlsFingerprint && LocalShowDescriptions.current) {
                                                    Text(
                                                        text = Strings.tlsFingerprintProxyIntegration,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    WtaSectionDivider()
                                    ProjectHttp3Row(config, true, Strings.forceHttp3Description, onConfigChange)
                                }
                            }
                        }
                    }

                    WtaSection(
                        title = Strings.sectionDeveloper,
                        icon = Icons.Outlined.Code,
                        summary = Strings.agentKindUserScript + " · " + config.injectScripts.size,
                        headerStyle = WtaSectionHeaderStyle.Quiet,
                        collapsible = true,
                        initiallyExpanded = false
                    ) {
                        KeyboardAdjustModeCard(
                            mode = config.keyboardAdjustMode,
                            onModeChange = { onConfigChange(config.copy(keyboardAdjustMode = it)) }
                        )

                        UserScriptsSection(
                            scripts = config.injectScripts,
                            onScriptsChange = { onConfigChange(config.copy(injectScripts = it)) },
                            useCard = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FullscreenModeCard(
    enabled: Boolean,
    showStatusBar: Boolean = false,
    showNavigationBar: Boolean = false,
    webViewConfig: WebViewConfig = WebViewConfig(),
    onEnabledChange: (Boolean) -> Unit,
    onShowStatusBarChange: (Boolean) -> Unit = {},
    onShowNavigationBarChange: (Boolean) -> Unit = {},
    onWebViewConfigChange: (WebViewConfig) -> Unit = {}
) {
    var statusBarConfigExpanded by rememberWtaSettingExpansion(Strings.statusBarCustomizeLabel)
    var statusBarModeTab by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    val reveal = LocalWtaSettingReveal.current
    LaunchedEffect(reveal) {
        when {
            reveal?.contains(Strings.statusBarDarkModeLabel) == true -> statusBarModeTab = 1
            reveal?.contains(Strings.statusBarLightModeLabel) == true -> statusBarModeTab = 0
        }
    }

    WtaSettingCard {
        WtaToggleRow(
                icon = Icons.Outlined.Fullscreen,
                title = Strings.fullscreenMode,
                checked = enabled,
                onCheckedChange = onEnabledChange
        )

            AnimatedVisibility(
                visible = wtaSettingChildrenVisible(Strings.fullscreenMode, enabled),
                enter = CardExpandTransition,
                exit = CardCollapseTransition
            ) {
              Column {
                Column(
                    modifier = Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap),
                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
                ) {
                    Text(Strings.editorScreenBars, style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary)
                    WtaOptionGrid(
                        listOf(
                            WtaOption(Strings.showStatusBar, showStatusBar, Icons.Outlined.SignalCellularAlt,
                                Strings.editorStatusBar, enabled, onShowStatusBarChange),
                            WtaOption(Strings.showNavigationBar, showNavigationBar, Icons.Outlined.HorizontalRule,
                                Strings.editorNavBar, enabled, onShowNavigationBarChange)
                        ), 2
                    )
                    val modes = listOf(DisplayCutoutMode.SHORT_EDGES, DisplayCutoutMode.DEFAULT, DisplayCutoutMode.NEVER)
                    Text(Strings.displayCutoutModeLabel, Modifier.wtaSettingAnchor(Strings.displayCutoutModeLabel),
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    WtaAdaptiveChoices(
                        listOf(Strings.editorCutoutCover, Strings.defaultLabel, Strings.editorCutoutAvoid),
                        modes.indexOf(webViewConfig.displayCutoutMode), enabled
                    ) { onWebViewConfigChange(webViewConfig.copy(displayCutoutMode = modes[it])) }
                    if (LocalShowDescriptions.current) {
                        val detail = when (webViewConfig.displayCutoutMode) {
                            DisplayCutoutMode.SHORT_EDGES -> Strings.displayCutoutModeShortEdgesDesc
                            DisplayCutoutMode.NEVER -> Strings.displayCutoutModeNeverDesc
                            else -> Strings.displayCutoutModeDefaultDesc
                        }
                        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                FullscreenPaddingRows(webViewConfig, enabled, onWebViewConfigChange)

                AnimatedVisibility(
                    visible = wtaSettingChildrenVisible(Strings.showStatusBar, showStatusBar),
                    enter = CardExpandTransition,
                    exit = CardCollapseTransition
                ) {
                    Column {
                        WtaSectionDivider()

                        WtaChoiceRow(
                            title = Strings.statusBarCustomizeLabel,
                            icon = Icons.Outlined.Tune,
                            value = if (statusBarModeTab == 0) Strings.statusBarLightModeLabel else Strings.statusBarDarkModeLabel,
                            isExpanded = statusBarConfigExpanded,
                            onClick = { statusBarConfigExpanded = !statusBarConfigExpanded }
                        )

                        AnimatedVisibility(
                            visible = statusBarConfigExpanded,
                            enter = CardExpandTransition,
                            exit = CardCollapseTransition
                        ) {
                            Column(
                                modifier = Modifier.padding(
                                    horizontal = WtaSpacing.RowHorizontal,
                                    vertical = WtaSpacing.ContentGap
                                ),
                                verticalArrangement = Arrangement.spacedBy(WtaSpacing.SectionGap)
                            ) {
                                WtaAdaptiveChoices(
                                    listOf(Strings.statusBarLightModeLabel, Strings.statusBarDarkModeLabel),
                                    statusBarModeTab, enabled
                                ) { statusBarModeTab = it }
                                Box(Modifier.fillMaxWidth().animateContentSize(MaterialTheme.motionScheme.fastSpatialSpec())
                                    .wtaPageChange(statusBarModeTab, statusBarModeTab)) {
                                    if (statusBarModeTab == 0) {
                                        StatusBarConfigCard(
                                            previewDark = false,
                                            config = webViewConfig,
                                            onConfigChange = onWebViewConfigChange
                                        )
                                    } else {

                                        StatusBarConfigCard(
                                            previewDark = true,
                                            config = webViewConfig.copy(
                                                statusBarColorMode = webViewConfig.statusBarColorModeDark,
                                                statusBarColor = webViewConfig.statusBarColorDark,
                                                statusBarDarkIcons = webViewConfig.statusBarDarkIconsDark,
                                                statusBarBackgroundType = webViewConfig.statusBarBackgroundTypeDark,
                                                statusBarBackgroundImage = webViewConfig.statusBarBackgroundImageDark,
                                                statusBarBackgroundAlpha = webViewConfig.statusBarBackgroundAlphaDark
                                            ),
                                            onConfigChange = { newConfig ->
                                                onWebViewConfigChange(
                                                    webViewConfig.copy(
                                                        statusBarColorModeDark = newConfig.statusBarColorMode,
                                                        statusBarColorDark = newConfig.statusBarColor,
                                                        statusBarDarkIconsDark = newConfig.statusBarDarkIcons,
                                                        statusBarBackgroundTypeDark = newConfig.statusBarBackgroundType,
                                                        statusBarBackgroundImageDark = newConfig.statusBarBackgroundImage,
                                                        statusBarBackgroundAlphaDark = newConfig.statusBarBackgroundAlpha,
                                                        statusBarHeightDp = newConfig.statusBarHeightDp
                                                    )
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
              }
            }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LandscapeModeCard(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    orientationMode: com.webtoapp.data.model.OrientationMode = if (enabled) com.webtoapp.data.model.OrientationMode.LANDSCAPE else com.webtoapp.data.model.OrientationMode.PORTRAIT,
    onOrientationModeChange: (com.webtoapp.data.model.OrientationMode) -> Unit = { mode ->
        onEnabledChange(mode == com.webtoapp.data.model.OrientationMode.LANDSCAPE)
    }
) {
    val active = orientationMode != OrientationMode.PORTRAIT
    var previousMode by rememberSaveable { mutableStateOf(OrientationMode.LANDSCAPE) }
    val modes = listOf(
        Triple(OrientationMode.LANDSCAPE, Strings.orientationLandscape, Strings.orientationLandscapeDesc),
        Triple(OrientationMode.AUTO, Strings.orientationAuto, Strings.orientationAutoDesc),
        Triple(OrientationMode.REVERSE_PORTRAIT, Strings.orientationReversePortrait, Strings.orientationReversePortraitDesc),
        Triple(OrientationMode.REVERSE_LANDSCAPE, Strings.orientationReverseLandscape, Strings.orientationReverseLandscapeDesc),
        Triple(OrientationMode.SENSOR_PORTRAIT, Strings.orientationSensorPortrait, Strings.orientationSensorPortraitDesc),
        Triple(OrientationMode.SENSOR_LANDSCAPE, Strings.orientationSensorLandscape, Strings.orientationSensorLandscapeDesc)
    )
    WtaSettingCard {
        WtaToggleRow(
            icon = Icons.Outlined.ScreenRotation,
            title = Strings.orientationModeLabel,
            checked = active,
            onCheckedChange = {
                if (active) previousMode = orientationMode
                onOrientationModeChange(if (it) previousMode else OrientationMode.PORTRAIT)
            }
        )
        AnimatedVisibility(
            visible = wtaSettingChildrenVisible(Strings.orientationModeLabel, active),
            enter = CardExpandTransition,
            exit = CardCollapseTransition
        ) {
            Column(
                Modifier.padding(horizontal = WtaSpacing.RowHorizontal).padding(bottom = WtaSpacing.RowHorizontal)
                    .selectableGroup().wtaSettingAnchor(Strings.orientationAdvancedLabel),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
            ) {
                val groups = listOf(Strings.orientationBasicLabel, Strings.orientationReversedLabel, Strings.orientationSensorLabel)
                modes.chunked(2).forEachIndexed { index, pair ->
                    WtaVisualChoices(
                        labels = pair.map { it.second },
                        selected = pair.indexOfFirst { it.first == orientationMode },
                        onSelect = { onOrientationModeChange(pair[it].first) },
                        modifier = Modifier.wtaSettingAnchor(groups[index]),
                        columns = 2,
                        enabled = active
                    ) { choice, tint ->
                        Box(Modifier.wtaSettingAnchor(pair[choice].second)) { OrientationSymbol(pair[choice].first, tint) }
                    }
                }
                if (LocalShowDescriptions.current) {
                    modes.firstOrNull { it.first == orientationMode }?.let { current ->
                        Text(current.third, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun OrientationSymbol(mode: OrientationMode, tint: Color) {
    val angle = when (mode) {
        OrientationMode.LANDSCAPE, OrientationMode.SENSOR_LANDSCAPE -> -90f
        OrientationMode.REVERSE_LANDSCAPE -> 90f
        OrientationMode.REVERSE_PORTRAIT -> 180f
        else -> 0f
    }
    Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
        if (mode == OrientationMode.AUTO) {
            Icon(Icons.Outlined.ScreenRotation, null, Modifier.size(24.dp), tint)
        } else {
            Box(
                Modifier.rotate(angle).size(16.dp, 26.dp)
                    .border(1.5.dp, tint, RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center
            ) {
                Box(Modifier.align(Alignment.TopCenter).padding(top = 3.dp).size(5.dp, 2.dp).background(tint, CircleShape))
                if (mode == OrientationMode.SENSOR_LANDSCAPE || mode == OrientationMode.SENSOR_PORTRAIT) {
                    Icon(Icons.Outlined.Sync, null, Modifier.size(12.dp), tint)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KeepScreenOnCard(
    screenAwakeMode: com.webtoapp.data.model.ScreenAwakeMode,
    onScreenAwakeModeChange: (com.webtoapp.data.model.ScreenAwakeMode) -> Unit,
    screenAwakeTimeoutMinutes: Int,
    onScreenAwakeTimeoutChange: (Int) -> Unit,
    screenBrightness: Int,
    onScreenBrightnessChange: (Int) -> Unit
) {
    val active = screenAwakeMode != ScreenAwakeMode.OFF
    val timed = screenAwakeMode == ScreenAwakeMode.TIMED
    val manual = screenBrightness >= 0
    var lastBrightness by rememberSaveable { mutableIntStateOf(if (manual) screenBrightness else 80) }
    WtaSettingCard {
        WtaToggleRow(
            title = Strings.keepScreenOnLabel,
            icon = Icons.Outlined.Lightbulb,
            checked = active,
            onCheckedChange = { onScreenAwakeModeChange(if (it) ScreenAwakeMode.ALWAYS else ScreenAwakeMode.OFF) }
        )
        AnimatedVisibility(
            visible = wtaSettingChildrenVisible(Strings.keepScreenOnLabel, active),
            enter = CardExpandTransition, exit = CardCollapseTransition
        ) {
            Column(
                Modifier.padding(horizontal = WtaSpacing.RowHorizontal).padding(bottom = WtaSpacing.RowHorizontal),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
            ) {
                WtaLabeledChoices(
                    title = Strings.screenAwakeModeLabel,
                    labels = listOf(Strings.screenAwakeAlways, Strings.screenAwakeTimed),
                    selected = if (timed) 1 else 0, enabled = active
                ) { onScreenAwakeModeChange(if (it == 0) ScreenAwakeMode.ALWAYS else ScreenAwakeMode.TIMED) }
                if (LocalShowDescriptions.current && active) {
                    Text(
                        if (timed) Strings.screenAwakeTimedDesc else Strings.screenAwakeAlwaysDesc,
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                WtaReveal(timed || wtaSettingRequested(Strings.screenAwakeTimeoutLabel)) {
                    Column(Modifier.wtaSettingAnchor(Strings.screenAwakeTimeoutLabel)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Timer, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(Strings.screenAwakeTimeoutLabel, Modifier.weight(1f).padding(start = WtaSpacing.Small),
                                style = MaterialTheme.typography.labelLarge)
                            Text(Strings.screenAwakeTimeoutValue(screenAwakeTimeoutMinutes),
                                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                        Slider(value = screenAwakeTimeoutMinutes.coerceIn(5, 120).toFloat(), enabled = timed,
                            onValueChange = { onScreenAwakeTimeoutChange(it.toInt()) }, valueRange = 5f..120f)
                        val presets = listOf(10, 30, 60, 120)
                        Row(horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)) {
                            presets.forEach { minutes ->
                                WtaChip(label = Strings.screenAwakeTimeoutValue(minutes),
                                    selected = screenAwakeTimeoutMinutes == minutes, enabled = timed, showSelectedCheck = false,
                                    onClick = { onScreenAwakeTimeoutChange(minutes) }, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
                WtaLabeledChoices(
                    title = Strings.screenBrightnessLabel,
                    labels = listOf(Strings.screenBrightnessAuto, Strings.screenBrightnessManual),
                    selected = if (manual) 1 else 0, enabled = active
                ) { index ->
                    if (manual) lastBrightness = screenBrightness
                    onScreenBrightnessChange(if (index == 0) -1 else lastBrightness)
                }
                if (manual) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                        Icon(Icons.Outlined.BrightnessLow, null, Modifier.size(18.dp))
                        Slider(value = screenBrightness.coerceIn(5, 100).toFloat(), enabled = active,
                            onValueChange = { onScreenBrightnessChange(it.toInt()) },
                            valueRange = 5f..100f, modifier = Modifier.weight(1f))
                        Text(screenBrightness.toString() + "%", style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KeyboardAdjustModeCard(
    mode: com.webtoapp.data.model.KeyboardAdjustMode,
    onModeChange: (com.webtoapp.data.model.KeyboardAdjustMode) -> Unit
) {
    val modes = listOf(
        com.webtoapp.data.model.KeyboardAdjustMode.RESIZE to Strings.keyboardAdjustResize,
        com.webtoapp.data.model.KeyboardAdjustMode.NOTHING to Strings.keyboardAdjustNothing
    )
    Column(
        Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
    ) {
        WtaLabeledChoices(Strings.keyboardAdjustModeLabel, modes.map { it.second }, modes.indexOfFirst { it.first == mode }) {
            onModeChange(modes[it].first)
        }
        if (LocalShowDescriptions.current) Text(Strings.keyboardAdjustModeHint,
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    WtaSectionDivider()
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ErrorPageConfigCard(
    config: com.webtoapp.core.errorpage.ErrorPageConfig,
    onConfigChange: (com.webtoapp.core.errorpage.ErrorPageConfig) -> Unit
) {
    val customized = config.mode != ErrorPageMode.DEFAULT
    var lastMode by rememberSaveable { mutableStateOf(ErrorPageMode.BUILTIN_STYLE) }
    var lastRetry by rememberSaveable { mutableIntStateOf(15) }
    val modes = listOf(ErrorPageMode.BUILTIN_STYLE, ErrorPageMode.CUSTOM_HTML, ErrorPageMode.CUSTOM_MEDIA, ErrorPageMode.SUPPRESSED)
    Column {
        WtaToggleRow(
            title = Strings.errorPageTitle,
            checked = customized, onCheckedChange = {
                if (customized) lastMode = config.mode
                onConfigChange(config.copy(mode = if (it) lastMode else ErrorPageMode.DEFAULT))
            }
        )
        AnimatedVisibility(
            visible = wtaSettingChildrenVisible(Strings.errorPageTitle, customized),
            enter = CardExpandTransition, exit = CardCollapseTransition
        ) {
            Column {
                Column(
                    Modifier.animateContentSize(MaterialTheme.motionScheme.fastSpatialSpec()).wtaPageChange(config.mode, modes.indexOf(config.mode)).padding(horizontal = WtaSpacing.RowHorizontal).padding(bottom = WtaSpacing.Small),
                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
                ) {
                    WtaCategoryTabs(
                        labels = listOf(Strings.editorBuiltIn, "HTML", Strings.editorMedia, Strings.editorQuietPage),
                        index = modes.indexOf(config.mode).coerceAtLeast(0), embedded = true, enabled = customized
                    ) { onConfigChange(config.copy(mode = modes[it])) }
                    val builtIn = config.mode == ErrorPageMode.BUILTIN_STYLE
                    WtaReveal(builtIn || wtaSettingRequested(Strings.errorPageStyleLabel) || wtaSettingRequested(Strings.errorPageMiniGameLabel)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(Strings.errorPageStyleLabel, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                            if (builtIn) ErrorPagePreview(config)
                        }
                        ErrorStyleGallery(config.builtInStyle, builtIn) {
                            onConfigChange(config.copy(builtInStyle = it))
                        }
                        val games = listOf(
                            MiniGameType.RANDOM to Strings.errorPageGameRandom,
                            MiniGameType.BREAKOUT to Strings.errorPageGameBreakout,
                            MiniGameType.MAZE to Strings.errorPageGameMaze,
                            MiniGameType.STAR_CATCH to Strings.errorPageGameStarCatch,
                            MiniGameType.INK_ZEN to Strings.errorPageGameInkZen
                        )
                        val options = listOf(WtaPreset(Strings.screenAwakeOff)) + games.map { WtaPreset(it.second) }
                        val index = if (!config.showMiniGame) 0 else games.indexOfFirst { it.first == config.miniGameType } + 1
                        WtaPresetField(
                            title = Strings.errorPageMiniGameLabel,
                            value = WtaPreset(Strings.errorPageMiniGameLabel, options[index].title),
                            icon = Icons.Outlined.SportsEsports, options = options, selected = index, enabled = builtIn
                        ) {
                            onConfigChange(config.copy(showMiniGame = it != 0, miniGameType = games.getOrNull(it - 1)?.first ?: config.miniGameType))
                        }
                    }
                    if (config.mode == ErrorPageMode.CUSTOM_HTML) {
                        CustomHtmlEditorRow(config.customHtml) { onConfigChange(config.copy(customHtml = it)) }
                    }
                    if (config.mode == ErrorPageMode.CUSTOM_MEDIA) {
                        CustomMediaPickerRow(config.customMediaPath) { onConfigChange(config.copy(customMediaPath = it)) }
                    }
                }
                WtaReveal(config.mode == ErrorPageMode.BUILTIN_STYLE || wtaSettingRequested(Strings.errorPageAutoRetryLabel)) {
                    WtaToggleRow(
                        title = Strings.errorPageAutoRetryLabel,
                        checked = config.autoRetrySeconds > 0, enabled = config.mode == ErrorPageMode.BUILTIN_STYLE,
                        onCheckedChange = {
                            if (config.autoRetrySeconds > 0) lastRetry = config.autoRetrySeconds
                            onConfigChange(config.copy(autoRetrySeconds = if (it) lastRetry else 0))
                        }
                    )
                    if (config.autoRetrySeconds > 0) {
                        Row(
                            Modifier.padding(horizontal = WtaSpacing.RowHorizontal),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
                        ) {
                            Slider(
                                value = config.autoRetrySeconds.coerceIn(5, 60).toFloat(),
                                onValueChange = { onConfigChange(config.copy(autoRetrySeconds = it.toInt())) },
                                valueRange = 5f..60f, steps = 10, enabled = config.mode == ErrorPageMode.BUILTIN_STYLE, modifier = Modifier.weight(1f)
                            )
                            Text(config.autoRetrySeconds.toString() + Strings.seconds,
                                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ErrorPagePreview(config: com.webtoapp.core.errorpage.ErrorPageConfig) {
    var visible by rememberSaveable { mutableStateOf(false) }
    FilledTonalButton(onClick = { visible = true }, modifier = Modifier.wtaSettingAnchor(Strings.preview)) {
        Icon(Icons.Outlined.Visibility, null, Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(Strings.preview)
    }
    if (!visible) return
    val colors = MaterialTheme.colorScheme
    val language = Strings.lang.name
    val page = remember(config, colors, language) {
        com.webtoapp.core.errorpage.ErrorPageManager(config.copy(
            language = language, autoRetrySeconds = 0
        ), colors).generateErrorPage(-2, "ERR_NAME_NOT_RESOLVED", null).orEmpty()
    }
    WtaWindowDialog(onDismissRequest = { visible = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.widthIn(max = 520.dp).fillMaxWidth(.94f).fillMaxHeight(.78f), shape = RoundedCornerShape(24.dp)) {
            Column {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(Strings.errorPageTitle, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = { visible = false }) { Icon(Icons.Filled.Close, Strings.close) }
                }
                androidx.compose.runtime.key(page) {
                    androidx.compose.ui.viewinterop.AndroidView(
                        factory = { context ->
                            android.webkit.WebView(context).apply {
                                setBackgroundColor(colors.surface.toArgb())
                                settings.allowFileAccess = false
                                settings.allowContentAccess = false
                                settings.blockNetworkLoads = true
                                settings.javaScriptEnabled = true
                                webViewClient = android.webkit.WebViewClient()
                                loadDataWithBaseURL(null, page, "text/html", "UTF-8", null)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        onRelease = { it.destroy() }
                    )
                }
            }
        }
    }
}

@Composable
private fun ErrorStyleGallery(current: ErrorPageStyle, enabled: Boolean, select: (ErrorPageStyle) -> Unit) {
    data class Tile(val style: ErrorPageStyle, val title: String, val symbol: ImageVector)
    val tiles = listOf(
        Tile(ErrorPageStyle.MATERIAL, Strings.errorPageStyleMaterial, Icons.Outlined.WifiOff),
        Tile(ErrorPageStyle.SATELLITE, Strings.errorPageStyleSatellite, Icons.Outlined.ViewSidebar),
        Tile(ErrorPageStyle.OCEAN, Strings.errorPageStyleOcean, Icons.Outlined.CropSquare),
        Tile(ErrorPageStyle.FOREST, Strings.errorPageStyleForest, Icons.Outlined.MenuBook),
        Tile(ErrorPageStyle.MINIMAL, Strings.errorPageStyleMinimal, Icons.Outlined.Remove),
        Tile(ErrorPageStyle.NEON, Strings.errorPageStyleNeon, Icons.Outlined.FormatBold)
    )
    val colors = MaterialTheme.colorScheme
    val selected = tiles.indexOfFirst { it.style == current }
    Column(Modifier.fillMaxWidth().wtaSettingAnchor(Strings.errorPageStyleLabel),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        tiles.indices.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { i ->
                    val tile = tiles[i]
                    Surface(
                        selected = i == selected, onClick = { select(tile.style) }, enabled = enabled,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.weight(1f),
                        color = if (i == selected) colors.primaryContainer else Color.Transparent,
                        contentColor = if (i == selected) colors.onPrimaryContainer else colors.onSurfaceVariant
                    ) {
                        Column(
                            Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(tile.symbol, null, Modifier.size(20.dp))
                            Text(tile.title, style = MaterialTheme.typography.labelMedium,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpecialSettingsCard(
    project: com.webtoapp.data.model.WebApp?,
    config: com.webtoapp.data.model.WebViewConfig,
    onConfigChange: (com.webtoapp.data.model.WebViewConfig) -> Unit,
    runtimePermissions: com.webtoapp.data.model.ApkRuntimePermissions,
    onRuntimePermissionsTransform: ((com.webtoapp.data.model.ApkRuntimePermissions) -> com.webtoapp.data.model.ApkRuntimePermissions) -> Unit,
) {
    var expanded by rememberWtaSettingExpansion(Strings.specialSettingsTitle)
    WtaSettingCard {
        Column {
            WtaChoiceRow(
                title = Strings.specialSettingsTitle,
                subtitle = null,
                icon = Icons.Outlined.Science,
                value = "",
                isExpanded = expanded,
                onClick = { expanded = !expanded }
            )

            AnimatedVisibility(
                visible = expanded,
                enter = CardExpandTransition,
                exit = CardCollapseTransition
            ) {
                Column(Modifier.fillMaxWidth()) {
                    WtaSection(
                        title = Strings.specialBrowsingSectionTitle,
                        icon = Icons.Outlined.TravelExplore,
                        headerStyle = WtaSectionHeaderStyle.Quiet,
                        collapsible = true,
                        initiallyExpanded = false
                    ) {
                        WtaEditorPanels(
                            listOf(Strings.editorLook, Strings.editorAccounts, Strings.editorBrowserData),
                            listOf(
                                listOf(Strings.imageRepairTitle, Strings.followSystemDarkModeTitle),
                                listOf(Strings.systemAutofillTitle, Strings.webViewLogins, Strings.geckoLogins, Strings.manageGeckoLogins),
                                listOf(Strings.databaseStorageTitle, Strings.thirdPartyCookiesTitle, Strings.antiCaptureTitle)
                            )
                        ) { panel ->
                            when (panel) {
                                0 -> Column(Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.Small),
                                        verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
                                        WtaOptionGrid(listOf(
                                            WtaOption(Strings.imageRepairTitle, config.enableImageRepair, Icons.Outlined.Image) {
                                                onConfigChange(config.copy(enableImageRepair = it))
                                            },
                                            WtaOption(Strings.followSystemDarkModeTitle, config.followSystemDarkMode, Icons.Outlined.DarkMode) {
                                                onConfigChange(config.copy(followSystemDarkMode = it))
                                            }
                                        ), 2)
                                        if (LocalShowDescriptions.current) {
                                            if (config.enableImageRepair) Text(Strings.imageRepairDesc, style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            if (config.followSystemDarkMode) Text(Strings.followSystemDarkModeDesc, style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                                1 -> Column(Modifier.fillMaxWidth()) {
                                    SystemAutofillRow(config.systemAutofillEnabled) {
                                        onConfigChange(config.copy(systemAutofillEnabled = it))
                                    }
                                    LoginRows(
                                        project, config.webViewLoginsEnabled, config.geckoLoginsEnabled,
                                        onWebViewChange = { onConfigChange(config.copy(webViewLoginsEnabled = it)) },
                                        onGeckoChange = { onConfigChange(config.copy(geckoLoginsEnabled = it)) }
                                    )
                                }
                                2 -> Column(Modifier.fillMaxWidth()) {
                                    WtaToggleRow(
                                        title = Strings.databaseStorageTitle,
                                        subtitle = Strings.databaseStorageDesc.ifDescriptionsShown(),
                                        icon = Icons.Outlined.Storage,
                                        checked = config.databaseEnabled,
                                        onCheckedChange = { onConfigChange(config.copy(databaseEnabled = it)) }
                                    )
                                    WtaSectionDivider()
                                    CookiePolicyRow(config, true, onConfigChange)

                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        WtaSectionDivider()
                                        WtaToggleRow(
                                            title = Strings.antiCaptureTitle,
                                            subtitle = Strings.antiCaptureDesc.ifDescriptionsShown(),
                                            icon = Icons.Outlined.Shield,
                                            checked = config.antiCapture,
                                            onCheckedChange = { onConfigChange(config.copy(antiCapture = it)) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    WtaSection(
                        title = Strings.specialMediaSectionTitle,
                        icon = Icons.Outlined.PlayCircle,
                        summary = config.playbackMode.label,
                        headerStyle = WtaSectionHeaderStyle.Quiet,
                        collapsible = true,
                        initiallyExpanded = false
                    ) {
                        WtaEditorPanels(
                            listOf(Strings.editorMediaPlayback, Strings.editorMediaVideo, Strings.editorMediaGesture),
                            listOf(
                                listOf(Strings.mediaAutoplayTitle, Strings.playbackMode),
                                listOf(Strings.fullscreenVideoSetting),
                                listOf(Strings.primeUserActivationTitle)
                            )
                        ) { panel ->
                            when (panel) {
                                0 -> Column(Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        WtaToggleRow(
                                            title = Strings.mediaAutoplayTitle,
                                            subtitle = Strings.mediaAutoplayDesc.ifDescriptionsShown(),
                                            icon = Icons.Outlined.PlayCircle,
                                            checked = config.mediaAutoplayEnabled,
                                            onCheckedChange = { onConfigChange(config.copy(mediaAutoplayEnabled = it)) }
                                        )
                                        WtaSectionDivider()
                                        PlaybackRow(config, true, onConfigChange)

                                    }
                                }
                                1 -> Column(Modifier.fillMaxWidth()) {
                                    VideoFullscreenRows(config, true, true, onConfigChange)
                                }
                                2 -> Column(Modifier.fillMaxWidth()) {
                                    SpecialAdvancedRow(
                                        title = Strings.primeUserActivationTitle,
                                        subtitle = Strings.primeUserActivationDesc.ifDescriptionsShown(),
                                        icon = Icons.Outlined.TouchApp,
                                        checked = config.primeUserActivation,
                                        onCheckedChange = { onConfigChange(config.copy(primeUserActivation = it)) }
                                    ) {
                                        ChoiceChipRow(
                                            label = Strings.primeActivationModeLabel,
                                            options = listOf(
                                                com.webtoapp.data.model.PrimeUserActivationMode.SYNTHETIC_TAP to Strings.primeActivationModeTap,
                                                com.webtoapp.data.model.PrimeUserActivationMode.DPAD_OK to Strings.primeActivationModeDpad,
                                                com.webtoapp.data.model.PrimeUserActivationMode.BOTH to Strings.primeActivationModeBoth
                                            ),
                                            selected = config.primeUserActivationMode,
                                            onSelect = { onConfigChange(config.copy(primeUserActivationMode = it)) }
                                        )
                                        ChoiceChipRow(
                                            label = Strings.primeActivationTimingLabel,
                                            options = listOf(
                                                com.webtoapp.data.model.PrimeUserActivationTiming.ON_PAGE_FINISHED to Strings.primeActivationTimingFinished,
                                                com.webtoapp.data.model.PrimeUserActivationTiming.ON_FIRST_VISIBLE to Strings.primeActivationTimingVisible
                                            ),
                                            selected = config.primeUserActivationTiming,
                                            onSelect = { onConfigChange(config.copy(primeUserActivationTiming = it)) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    WtaSection(
                        title = Strings.specialSystemBridgeSectionTitle,
                        icon = Icons.Outlined.Devices,
                        summary = "NativeBridge · " + if (config.enableNativeBridge) Strings.editorOn else Strings.editorOff,
                        headerStyle = WtaSectionHeaderStyle.Quiet,
                        collapsible = true,
                        initiallyExpanded = false
                    ) {
                        WtaEditorPanels(
                            listOf(Strings.editorBridgeDevice, Strings.editorBridgeWeb, Strings.editorBridgeAccess),
                            listOf(
                                listOf(Strings.nativeBridgeTitle),
                                listOf(Strings.compatPolyfillsTitle, Strings.nativeBridgeCapsClipboard, Strings.nativeBridgeCapsOrientation, Strings.nativeBridgeCapsPrint),
                                listOf(Strings.cameraAccessTitle, Strings.microphoneAccessTitle, Strings.geolocationTitle)
                            )
                        ) { panel ->
                            when (panel) {
                                0 -> Column(Modifier.fillMaxWidth()) {
                                    SpecialAdvancedRow(
                                        title = Strings.nativeBridgeTitle,
                                        subtitle = Strings.nativeBridgeDesc.ifDescriptionsShown(),
                                        icon = Icons.Outlined.Api,
                                        checked = config.enableNativeBridge,
                                        onCheckedChange = { onConfigChange(config.copy(enableNativeBridge = it)) }
                                    ) {
                                        val caps = config.nativeBridgeCapabilities
                                        BridgeCapabilityOptions(caps, config.enableNativeBridge) {
                                            onConfigChange(config.copy(nativeBridgeCapabilities = it))
                                        }
                                        AnimatedVisibility(
                                            visible = caps.directory && LocalShowDescriptions.current,
                                            enter = CardExpandTransition,
                                            exit = CardCollapseTransition
                                        ) {
                                            Text(
                                                text = Strings.nativeBridgeDirectoryHint,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        if (!BuildConfig.FDROID) {
                                            AnimatedVisibility(
                                                visible = wtaSettingChildrenVisible(Strings.nativeBridgeCapsGoogleSignIn, caps.googleSignIn),
                                                enter = CardExpandTransition,
                                                exit = CardCollapseTransition
                                            ) {
                                                Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                                                    if (LocalShowDescriptions.current) Text(
                                                        text = Strings.googleSignInHint,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    WtaTextField(
                                                        value = caps.googleSignInClientId, enabled = config.enableNativeBridge && caps.googleSignIn,
                                                        onValueChange = { onConfigChange(config.copy(nativeBridgeCapabilities = caps.copy(googleSignInClientId = it))) },
                                                        label = { Text(Strings.googleSignInClientIdLabel, modifier = Modifier.wtaSettingAnchor(Strings.googleSignInClientIdLabel)) },
                                                        placeholder = { Text(Strings.googleSignInClientIdPlaceholder) },
                                                        modifier = Modifier.fillMaxWidth(),
                                                        singleLine = true
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                1 -> Column(Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        WtaToggleRow(
                                            title = Strings.compatPolyfillsTitle,
                                            subtitle = Strings.compatPolyfillsDesc.ifDescriptionsShown(),
                                            icon = Icons.Outlined.Build,
                                            checked = config.enableCompatPolyfills,
                                            onCheckedChange = { onConfigChange(config.copy(enableCompatPolyfills = it)) }
                                        )
                                    }
                                    BrowserBridgeRows(config, true, onConfigChange)
                                }
                                2 -> Column(Modifier.fillMaxWidth()) {
                                    WtaOptionGrid(
                                        listOf(
                                            WtaOption(Strings.cameraAccessTitle, runtimePermissions.camera, Icons.Outlined.PhotoCamera) { selected ->
                                                onRuntimePermissionsTransform { it.copy(camera = selected) }
                                            },
                                            WtaOption(Strings.microphoneAccessTitle, runtimePermissions.microphone, Icons.Outlined.Mic) { selected ->
                                                onRuntimePermissionsTransform { it.copy(microphone = selected) }
                                            }
                                        ), 2, Modifier.padding(horizontal = WtaSpacing.RowHorizontal).padding(bottom = WtaSpacing.ContentGap)
                                    )
                                    WtaSectionDivider()
                                    BrowserLocationRows(config, true, onConfigChange)
                                }
                            }
                        }
                    }

                    WtaSection(
                        title = Strings.specialLinksSectionTitle,
                        icon = Icons.Outlined.Link,
                        headerStyle = WtaSectionHeaderStyle.Quiet,
                        collapsible = true,
                        initiallyExpanded = false
                    ) {
                        WtaEditorPanels(
                            listOf(Strings.editorLinkActions, Strings.editorShareActions),
                            listOf(
                                listOf(Strings.appReturnTitle, Strings.decodeBase64DeepLinksTitle),
                                listOf(Strings.outboundShareTitle, Strings.receiveShare, Strings.openWithTitle, Strings.receiveShareDeliveryMode)
                            )
                        ) { panel ->
                            when (panel) {
                                0 -> Column(Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        WtaToggleRow(
                                            title = Strings.appReturnTitle,
                                            subtitle = Strings.appReturnDesc.ifDescriptionsShown(),
                                            icon = Icons.Outlined.Link,
                                            checked = config.enableAppReturn,
                                            onCheckedChange = { onConfigChange(config.copy(enableAppReturn = it)) }
                                        )

                                        AnimatedVisibility(
                                            visible = wtaSettingChildrenVisible(Strings.appReturnTitle, config.enableAppReturn),
                                            enter = CardExpandTransition,
                                            exit = CardCollapseTransition
                                        ) {
                                            var customSchemesText by rememberSaveable {
                                                mutableStateOf(config.customAppReturnSchemes.joinToString("\n"))
                                            }
                                            Column(
                                                modifier = Modifier.padding(
                                                    horizontal = WtaSpacing.RowHorizontal,
                                                    vertical = WtaSpacing.ContentGap
                                                )
                                            ) {
                                                Text(
                                                    text = Strings.appReturnCustomSchemesLabel,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.padding(bottom = 4.dp).wtaSettingAnchor(Strings.appReturnCustomSchemesLabel)
                                                )
                                                AnimatedVisibility(
                                                    visible = LocalShowDescriptions.current,
                                                    enter = CardExpandTransition,
                                                    exit = CardCollapseTransition
                                                ) {
                                                    Text(
                                                        text = Strings.appReturnCustomSchemesHint,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.padding(bottom = 4.dp)
                                                    )
                                                }
                                                WtaTextField(
                                                    value = customSchemesText,
                                                    onValueChange = { newText ->
                                                        customSchemesText = newText
                                                        val schemes = newText.split("\n", ",", " ")
                                                            .map { it.trim() }
                                                            .filter { it.isNotBlank() }
                                                        onConfigChange(config.copy(customAppReturnSchemes = schemes))
                                                    },
                                                    modifier = Modifier.fillMaxWidth(),
                                                    singleLine = false,
                                                    minLines = 2,
                                                    maxLines = 4
                                                )
                                            }
                                        }
                                    }
                                    SpecialAdvancedRow(
                                        title = Strings.decodeBase64DeepLinksTitle,
                                        subtitle = Strings.decodeBase64DeepLinksDesc.ifDescriptionsShown(),
                                        icon = Icons.Outlined.Link,
                                        checked = config.decodeBase64DeepLinks,
                                        onCheckedChange = { onConfigChange(config.copy(decodeBase64DeepLinks = it)) }
                                    ) {
                                        ChoiceChipRow(
                                            label = Strings.base64ModeLabel,
                                            options = listOf(
                                                com.webtoapp.data.model.Base64DeepLinkMode.GESTURE_ONLY to Strings.base64ModeGesture,
                                                com.webtoapp.data.model.Base64DeepLinkMode.ALWAYS to Strings.base64ModeAlways
                                            ),
                                            selected = config.decodeBase64Mode,
                                            onSelect = { onConfigChange(config.copy(decodeBase64Mode = it)) }
                                        )
                                    }
                                }
                                1 -> Column(Modifier.fillMaxWidth()) {
                                    WtaToggleRow(
                                        title = Strings.outboundShareTitle,
                                        subtitle = Strings.outboundShareDesc.ifDescriptionsShown(),
                                        icon = Icons.Outlined.Share,
                                        checked = config.enableShareBridge,
                                        onCheckedChange = { onConfigChange(config.copy(enableShareBridge = it)) }
                                    )
                                    WtaSectionDivider()
                                    ShareReceiveRows(config, true, false, onConfigChange)
                                }
                            }
                        }
                    }

                    WtaSection(
                        title = Strings.specialSiteCompatSectionTitle,
                        icon = Icons.Outlined.Language,
                        headerStyle = WtaSectionHeaderStyle.Quiet,
                        collapsible = true,
                        initiallyExpanded = false
                    ) {
                        WtaEditorPanels(
                            listOf(Strings.editorSiteLoading, Strings.editorWebAccess, Strings.editorBackupSites),
                            listOf(
                                listOf(Strings.cloudflareCompatTitle, Strings.mixedContentTitle),
                                listOf(Strings.privateNetworkBridgeTitle, Strings.corsBypassTitle),
                                listOf(Strings.failoverTitle)
                            )
                        ) { panel ->
                            when (panel) {
                                0 -> Column(Modifier.fillMaxWidth()) {
                                    SpecialAdvancedRow(
                                        title = Strings.cloudflareCompatTitle,
                                        subtitle = Strings.cloudflareCompatDesc.ifDescriptionsShown(),
                                        icon = Icons.Outlined.VerifiedUser,
                                        checked = config.enableCloudflareCompat,
                                        onCheckedChange = { onConfigChange(config.copy(enableCloudflareCompat = it)) }
                                    ) {
                                        ChoiceChipRow(
                                            label = Strings.cloudflareCompatModeLabel,
                                            options = listOf(
                                                com.webtoapp.data.model.CloudflareCompatMode.AUTO_DETECT to Strings.cloudflareCompatModeAuto,
                                                com.webtoapp.data.model.CloudflareCompatMode.ALWAYS_ON to Strings.cloudflareCompatModeAlways
                                            ),
                                            selected = config.cloudflareCompatMode,
                                            onSelect = { onConfigChange(config.copy(cloudflareCompatMode = it)) }
                                        )
                                    }

                                    MixedContentPolicyRow(config, true, onConfigChange)
                                }
                                1 -> Column(Modifier.fillMaxWidth()) {
                                    SpecialAdvancedRow(
                                        title = Strings.privateNetworkBridgeTitle,
                                        subtitle = Strings.privateNetworkBridgeDesc.ifDescriptionsShown(),
                                        icon = Icons.Outlined.Lan,
                                        checked = config.enablePrivateNetworkBridge,
                                        onCheckedChange = { onConfigChange(config.copy(enablePrivateNetworkBridge = it)) }
                                    ) {
                                        ChoiceChipRow(
                                            label = Strings.privateNetworkScopeLabel,
                                            options = listOf(
                                                com.webtoapp.data.model.PrivateNetworkScope.LOCAL_ONLY to Strings.privateNetworkScopeLocal,
                                                com.webtoapp.data.model.PrivateNetworkScope.ALL to Strings.privateNetworkScopeAll
                                            ),
                                            selected = config.privateNetworkScope,
                                            onSelect = { onConfigChange(config.copy(privateNetworkScope = it)) }
                                        )
                                    }

                                    WtaToggleRow(
                                        title = Strings.corsBypassTitle,
                                        subtitle = Strings.corsBypassDesc.ifDescriptionsShown(),
                                        icon = Icons.Outlined.Security,
                                        checked = config.enableCorsBypass,
                                        onCheckedChange = { onConfigChange(config.copy(enableCorsBypass = it)) }
                                    )
                                }
                                2 -> Column(Modifier.fillMaxWidth()) {
                                    FailoverAdvancedRow(
                                        config = config,
                                        onConfigChange = onConfigChange
                                    )
                                }
                            }
                        }
                    }

                    WtaSection(
                        title = Strings.errorUiSectionTitle,
                        icon = Icons.Outlined.ErrorOutline,
                        headerStyle = WtaSectionHeaderStyle.Quiet,
                        collapsible = true,
                        initiallyExpanded = false
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            val errors = config.errorPageConfig
                            Column(
                                Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap),
                                verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                            ) {
                                if (LocalShowDescriptions.current) {
                                    Text(Strings.errorTypesHint, style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                WtaOptionGrid(listOf(
                                    WtaOption(Strings.showHttp4xxErrorUiTitle, errors.showHttp4xxErrorUi, label = "HTTP 4xx") {
                                        onConfigChange(config.copy(errorPageConfig = errors.copy(showHttp4xxErrorUi = it)))
                                    },
                                    WtaOption(Strings.showHttp5xxErrorUiTitle, errors.showHttp5xxErrorUi, label = "HTTP 5xx") {
                                        onConfigChange(config.copy(errorPageConfig = errors.copy(showHttp5xxErrorUi = it)))
                                    }
                                ), 2)
                                WtaOptionGrid(listOf(
                                    WtaOption(Strings.showNetworkErrorUiTitle, errors.showNetworkErrorUi,
                                        Icons.Outlined.WifiOff, Strings.errorNetworkOption) {
                                        onConfigChange(config.copy(errorPageConfig = errors.copy(showNetworkErrorUi = it)))
                                    },
                                    WtaOption(Strings.showSslErrorUiTitle, errors.showSslErrorUi,
                                        Icons.Outlined.Lock, Strings.errorSslOption) {
                                        onConfigChange(config.copy(errorPageConfig = errors.copy(showSslErrorUi = it)))
                                    },
                                    WtaOption(Strings.showRenderCrashErrorUiTitle, errors.showRenderCrashErrorUi,
                                        Icons.Outlined.BrokenImage, Strings.errorCrashOption) {
                                        onConfigChange(config.copy(errorPageConfig = errors.copy(showRenderCrashErrorUi = it)))
                                    }
                                ), 3)
                            }
                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.ignoreSslErrorsTitle,
                                icon = Icons.Outlined.GppBad,
                                checked = errors.ignoreSslErrors,
                                onCheckedChange = { onConfigChange(config.copy(errorPageConfig = errors.copy(ignoreSslErrors = it))) }
                            )
                            if (LocalShowDescriptions.current || errors.ignoreSslErrors) {
                                Text(
                                    Strings.ignoreSslErrorsDesc,
                                    Modifier.padding(horizontal = WtaSpacing.RowHorizontal).padding(bottom = WtaSpacing.ContentGap),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (errors.ignoreSslErrors) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AndroidDownloadRows(config: WebViewConfig, onConfigChange: (WebViewConfig) -> Unit, enabled: Boolean = true) {
    val available = enabled && config.downloadEnabled
    val context = LocalContext.current
    val downloadFolderPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri?.let { treeUri ->
            com.webtoapp.util.DownloadSavePrompter.retain(context, treeUri)
            onConfigChange(config.copy(downloadLocationMode = DownloadLocationMode.CUSTOM, customDownloadDirUri = treeUri.toString()))
        }
    }

    Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal)) {
        WtaReveal(config.downloadLocationMode == DownloadLocationMode.SYSTEM_DOWNLOAD || wtaSettingRequested(Strings.mediaAlbumNameLabel)) {
            WtaTextField(
                value = config.mediaAlbumName,
                onValueChange = { raw ->
                    val cleaned = raw.replace(Regex("""[\\/:*?"<>|]"""), "").take(64)
                    onConfigChange(config.copy(mediaAlbumName = cleaned))
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = available && config.downloadLocationMode == DownloadLocationMode.SYSTEM_DOWNLOAD,
                singleLine = true,
                label = { Text(Strings.mediaAlbumNameLabel, modifier = Modifier.wtaSettingAnchor(Strings.mediaAlbumNameLabel)) },
                placeholder = { Text("WebToApp") },
                supportingText = if (LocalShowDescriptions.current) {
                    { Text(Strings.mediaAlbumNameHint) }
                } else {
                    null
                }
            )
        }
        WtaReveal(config.downloadLocationMode == DownloadLocationMode.CUSTOM || wtaSettingRequested(Strings.downloadLocationCustomPick)) {
            WtaChoiceRow(
                title = Strings.downloadLocationCustomPick,
                icon = Icons.Outlined.FolderOpen,
                value = displayDownloadDir(config.customDownloadDirUri).ifEmpty { Strings.downloadLocationCustomEmpty },
                enabled = available && config.downloadLocationMode == DownloadLocationMode.CUSTOM,
                onClick = { downloadFolderPickerLauncher.launch(null) }
            )
        }
    }
    WtaToggleRow(
        title = Strings.openDownloadedApks,
        enabled = available,
        icon = Icons.Outlined.InstallMobile,
        checked = config.downloadEnabled && config.openDownloadedApks,
        onCheckedChange = { onConfigChange(config.copy(openDownloadedApks = it)) }
    )
}

@Composable
private fun BridgeCapabilityOptions(
    caps: NativeBridgeCapabilities,
    enabled: Boolean,
    change: (NativeBridgeCapabilities) -> Unit
) {
    fun item(title: String, checked: Boolean, update: (Boolean) -> NativeBridgeCapabilities) =
        WtaOption(title, checked, enabled = enabled) { change(update(it)) }

    val options = buildList {
        add(item(Strings.nativeBridgeCapsVibration, caps.vibration) { caps.copy(vibration = it) })
        add(item(Strings.nativeBridgeCapsBrightness, caps.brightness) { caps.copy(brightness = it) })
        add(item(Strings.nativeBridgeCapsScreenWake, caps.screenWake) { caps.copy(screenWake = it) })
        add(item(Strings.nativeBridgeCapsFullscreen, caps.fullscreen) { caps.copy(fullscreen = it) })
        add(item(Strings.nativeBridgeCapsFindInPage, caps.findInPage) { caps.copy(findInPage = it) })
        add(item(Strings.nativeBridgeCapsToast, caps.toast) { caps.copy(toast = it) })
        add(item(Strings.nativeBridgeCapsDeviceInfo, caps.deviceInfo) { caps.copy(deviceInfo = it) })
        add(item(Strings.nativeBridgeCapsNetworkInfo, caps.networkInfo) { caps.copy(networkInfo = it) })
        add(item(Strings.nativeBridgeCapsSecurityInfo, caps.securityInfo) { caps.copy(securityInfo = it) })
        add(item(Strings.nativeBridgeCapsLogging, caps.logging) { caps.copy(logging = it) })
        add(item(Strings.nativeBridgeCapsPrivateNetwork, caps.privateNetwork) { caps.copy(privateNetwork = it) })
        add(item(Strings.nativeBridgeCapsOpenExternal, caps.openExternal) { caps.copy(openExternal = it) })
        add(item(Strings.nativeBridgeCapsDirectory, caps.directory) { caps.copy(directory = it) })
        if (!BuildConfig.FDROID) {
            add(item(Strings.nativeBridgeCapsGoogleSignIn, caps.googleSignIn) { caps.copy(googleSignIn = it) })
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(Strings.nativeBridgeCapabilitiesTitle, Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text(options.count { it.checked }.toString() + " / " + options.size,
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        WtaOptionGrid(options.take(12), 3)
        WtaOptionGrid(options.drop(12), 2)
    }
}

@Composable
private fun SpecialAdvancedRow(
    title: String,
    subtitle: String?,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        WtaToggleRow(
            title = title,
            subtitle = subtitle,
            icon = icon,
            checked = checked,
            onCheckedChange = onCheckedChange
        )
        AnimatedVisibility(
            visible = wtaSettingChildrenVisible(title, checked),
            enter = CardExpandTransition,
            exit = CardCollapseTransition
        ) {
            Column(
                modifier = Modifier.padding(
                    horizontal = WtaSpacing.RowHorizontal,
                    vertical = WtaSpacing.ContentGap
                ),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.SectionGap),
                content = content
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChoiceChipRow(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
        Text(label, Modifier.wtaSettingAnchor(label), style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary)
        WtaAdaptiveChoices(options.map { it.second }, options.indexOfFirst { it.first == selected }, true) {
            onSelect(options[it].first)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FailoverAdvancedRow(
    config: com.webtoapp.data.model.WebViewConfig,
    onConfigChange: (com.webtoapp.data.model.WebViewConfig) -> Unit,
) {
    var showAddDialog by remember { mutableStateOf(false) }

    SpecialAdvancedRow(
        title = Strings.failoverTitle,
        subtitle = Strings.failoverDesc.ifDescriptionsShown(),
        icon = Icons.Outlined.SwapHoriz,
        checked = config.failoverEnabled,
        onCheckedChange = { onConfigChange(config.copy(failoverEnabled = it)) }
    ) {
        Text(
            text = Strings.failoverUrlsLabel,
            modifier = Modifier.wtaSettingAnchor(Strings.failoverUrlsLabel),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )

        com.webtoapp.ui.components.WtaReorderableUrlList(
            items = config.failoverUrls,
            onItemsChange = { onConfigChange(config.copy(failoverUrls = it)) },
            onAddRequest = { showAddDialog = true },
            emptyHint = Strings.failoverEmptyHint,
            addButtonText = Strings.failoverAddUrl,
        )

        Text(
            text = Strings.failoverTriggersLabel,
            modifier = Modifier.wtaSettingAnchor(Strings.failoverTriggersLabel),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        val triggers = config.failoverTriggers
        val active = config.failoverEnabled
        WtaOptionGrid(listOf(
            WtaOption(Strings.failoverTriggerNetworkError, triggers.networkError, enabled = active) {
                onConfigChange(config.copy(failoverTriggers = triggers.copy(networkError = it)))
            },
            WtaOption(Strings.failoverTriggerTimeout, triggers.timeout, enabled = active) {
                onConfigChange(config.copy(failoverTriggers = triggers.copy(timeout = it)))
            },
            WtaOption(Strings.failoverTriggerHttp4xx, triggers.http4xx, enabled = active) {
                onConfigChange(config.copy(failoverTriggers = triggers.copy(http4xx = it)))
            },
            WtaOption(Strings.failoverTriggerHttp5xx, triggers.http5xx, enabled = active) {
                onConfigChange(config.copy(failoverTriggers = triggers.copy(http5xx = it)))
            }
        ), 2)

        AnimatedVisibility(
            visible = config.failoverTriggers.timeout || wtaSettingRequested(Strings.failoverTimeoutSecondsLabel),
            enter = CardExpandTransition,
            exit = CardCollapseTransition
        ) {
            val seconds = config.failoverTimeoutSeconds.coerceIn(5, 60)
            Row(Modifier.fillMaxWidth().wtaSettingAnchor(Strings.failoverTimeoutSecondsLabel),
                verticalAlignment = Alignment.CenterVertically) {
                Text(Strings.failoverTimeoutSecondsLabel, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                Slider(seconds.toFloat(), { onConfigChange(config.copy(failoverTimeoutSeconds = kotlin.math.round(it).toInt())) },
                    Modifier.weight(1.4f), enabled = active && triggers.timeout, valueRange = 5f..60f)
                Text(seconds.toString(), Modifier.padding(start = WtaSpacing.Small), style = MaterialTheme.typography.labelLarge)
            }
        }
    }

    if (showAddDialog) {
        FailoverAddUrlDialog(
            existingUrls = config.failoverUrls,
            onDismiss = { showAddDialog = false },
            onConfirm = { url ->
                onConfigChange(config.copy(failoverUrls = config.failoverUrls + url))
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun FailoverAddUrlDialog(
    existingUrls: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var input by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    com.webtoapp.ui.design.WtaAlertDialog(
        onDismissRequest = onDismiss,
        title = Strings.failoverAddUrl,
        content = {
            com.webtoapp.ui.design.WtaTextField(
                value = input,
                onValueChange = {
                    input = it
                    errorText = null
                },
                placeholder = Strings.failoverUrlInputHint,
                isError = errorText != null,
                supportingText = errorText,
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri,
                    autoCorrect = false
                )
            )
        },
        confirmButton = {
            TextButton(onClick = {
                val trimmed = input.trim()
                val lower = trimmed.lowercase()
                when {
                    !(lower.startsWith("http://") || lower.startsWith("https://")) -> {
                        errorText = Strings.failoverUrlInvalid
                    }
                    existingUrls.any { it.equals(trimmed, ignoreCase = true) } -> {
                        errorText = Strings.failoverUrlDuplicate
                    }
                    else -> onConfirm(trimmed)
                }
            }) { Text(Strings.confirm) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(Strings.cancel) }
        }
    )
}

@Composable
private fun CustomHtmlEditorRow(
    customHtml: String?,
    onCustomHtmlChange: (String?) -> Unit,
) {
    var showEditor by remember { mutableStateOf(false) }
    val hasContent = !customHtml.isNullOrBlank()
    val lineCount = customHtml?.count { it == '\n' }?.plus(1) ?: 0

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (hasContent) {

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(WtaRadius.Card))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Outlined.Code,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(WtaSize.Icon)
                )
                Spacer(Modifier.width(WtaSpacing.Small))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = Strings.errorPageHtmlSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$lineCount ${if (lineCount == 1) "line" else "lines"}, ${customHtml?.length ?: 0} chars",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { onCustomHtmlChange(null) }) {
                    Icon(
                        Icons.Outlined.Close,
                        contentDescription = Strings.errorPageClearMedia,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(WtaSize.IconSmall)
                    )
                }
            }
        } else {
            Text(
                text = Strings.errorPageHtmlEmpty,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        WtaCard(
            onClick = { showEditor = true },
            tone = WtaCardTone.Surface,
            contentPadding = PaddingValues(vertical = WtaSpacing.Medium, horizontal = WtaSpacing.Large),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Outlined.Code,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(WtaSize.IconSmall)
                )
                Spacer(Modifier.width(WtaSpacing.Small))
                Text(
                    text = if (hasContent) Strings.errorPageEditCodeAgain else Strings.errorPageOpenCodeEditor,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }

    if (showEditor) {
        WtaCodeEditorDialog(
            language = "HTML",
            initialContent = customHtml ?: "",
            placeholder = Strings.errorPageCustomHtmlHint,

            canSaveEmpty = true,
            onSave = { content ->
                onCustomHtmlChange(content.takeIf { it.isNotBlank() })
                showEditor = false
            },
            onDismiss = { showEditor = false }
        )
    }
}

@Composable
private fun CustomMediaPickerRow(
    customMediaPath: String?,
    onCustomMediaPathChange: (String?) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hasContent = !customMediaPath.isNullOrBlank()

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {

            val mimeType = context.contentResolver.getType(uri) ?: ""
            val isVideo = mimeType.startsWith("video/")
            val savedPath = MediaStorage.saveMedia(context, uri, isVideo = isVideo)
            if (savedPath != null) {

                if (hasContent) MediaStorage.deleteMedia(customMediaPath)
                onCustomMediaPathChange(savedPath)
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (hasContent) {

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(WtaRadius.Card))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)
            ) {
                AsyncImage(
                    model = customMediaPath,
                    contentDescription = null,
                    modifier = Modifier
                        .size(width = 80.dp, height = 56.dp)
                        .clip(RoundedCornerShape(WtaRadius.Chip)),
                    contentScale = ContentScale.Crop
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = Strings.errorPageMediaSelected,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = customMediaPath?.substringAfterLast('/') ?: "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { mediaPickerLauncher.launch("*/*") }) {
                    Icon(
                        Icons.Outlined.Edit,
                        contentDescription = Strings.errorPageReplaceMedia,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(WtaSize.IconSmall)
                    )
                }
                IconButton(onClick = {
                    MediaStorage.deleteMedia(customMediaPath)
                    onCustomMediaPathChange(null)
                }) {
                    Icon(
                        Icons.Outlined.Close,
                        contentDescription = Strings.errorPageClearMedia,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(WtaSize.IconSmall)
                    )
                }
            }
        } else {
            Text(
                text = Strings.errorPageMediaEmpty,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            WtaCard(
                onClick = { mediaPickerLauncher.launch("*/*") },
                tone = WtaCardTone.Surface,
                contentPadding = PaddingValues(vertical = WtaSpacing.Medium, horizontal = WtaSpacing.Large),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        Icons.Outlined.Image,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(WtaSize.IconSmall)
                    )
                    Spacer(Modifier.width(WtaSpacing.Small))
                    Text(
                        text = Strings.errorPagePickMedia,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

internal fun displayDownloadDir(raw: String): String {
    if (raw.isBlank()) return ""
    if (!raw.startsWith("content://")) return raw
    return try {
        val docId = android.provider.DocumentsContract.getTreeDocumentId(Uri.parse(raw))
        val parts = docId.split(":")
        val label = if (parts.size > 1) parts[1] else parts[0]
        label.ifBlank { raw }
    } catch (_: Exception) {
        raw
    }
}

@Composable
internal fun LoginRows(
    project: com.webtoapp.data.model.WebApp?,
    webViewEnabled: Boolean,
    geckoEnabled: Boolean,
    onWebViewChange: (Boolean) -> Unit,
    onGeckoChange: (Boolean) -> Unit
) {
    WtaSectionDivider()
    WtaToggleRow(
        title = Strings.webViewLogins,
        subtitle = Strings.webViewLoginsHint.ifDescriptionsShown(),
        icon = Icons.Outlined.Key,
        checked = webViewEnabled,
        onCheckedChange = onWebViewChange
    )
    if (com.webtoapp.core.engine.EngineType.GECKOVIEW.supported) {
        WtaSectionDivider()
        WtaToggleRow(
            title = Strings.geckoLogins,
            subtitle = Strings.geckoLoginsHint.ifDescriptionsShown(),
            icon = Icons.Outlined.Key,
            checked = geckoEnabled,
            onCheckedChange = onGeckoChange
        )
    }
    val owner = project?.let { com.webtoapp.core.engine.LoginOwner.project(it.id, it.createdAt) }
    val context = LocalContext.current
    WtaSectionDivider()
    WtaSettingRow(
        title = Strings.manageGeckoLogins,
        icon = Icons.Outlined.ManageAccounts,
        enabled = owner != null,
        onClick = { owner?.let { com.webtoapp.core.engine.GeckoLoginDialogs.manage(context, it) } }
    )
}

@Composable
internal fun SystemAutofillRow(enabled: Boolean, onChange: (Boolean) -> Unit) {
    WtaToggleRow(
        title = Strings.systemAutofillTitle,
        subtitle = Strings.systemAutofillHint.ifDescriptionsShown(),
        icon = Icons.Outlined.Lock,
        checked = enabled,
        onCheckedChange = onChange
    )
}
