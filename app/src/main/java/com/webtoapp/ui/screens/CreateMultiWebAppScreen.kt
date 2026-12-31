@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.webtoapp.ui.screens

import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.text.input.ImeAction
import com.webtoapp.ui.screens.create.CreateAction
import com.webtoapp.ui.design.WtaTab
import com.webtoapp.ui.design.WtaTabRow
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import com.webtoapp.ui.shell.MULTI_WEB_MAX_CARD_ASPECT
import com.webtoapp.ui.shell.MULTI_WEB_MIN_CARD_ASPECT
import com.webtoapp.ui.design.rememberHapticClick
import com.webtoapp.ui.design.WtaAdaptiveChoices
import com.webtoapp.ui.design.WtaSearchField
import com.webtoapp.ui.design.WtaChoiceRow
import com.webtoapp.ui.design.WtaFineSlider
import com.webtoapp.ui.components.WorkspaceDialog
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyColumn
import com.webtoapp.ui.design.WtaDropdownMenu
import com.webtoapp.ui.animation.projectCardBounds
import com.webtoapp.ui.animation.projectIconBounds
import com.webtoapp.data.model.WebApp
import android.net.Uri
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import com.webtoapp.core.shell.MultiWebShellConfig
import com.webtoapp.data.model.MultiWebAppearance
import com.webtoapp.data.model.MultiWebSiteArtwork
import com.webtoapp.ui.design.WtaSettingCard
import com.webtoapp.ui.design.WtaTextField
import com.webtoapp.ui.design.WtaToggleRow
import com.webtoapp.ui.shell.LocalMultiWebProject
import com.webtoapp.ui.shell.MultiWebImage
import java.io.File
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.shell.MULTI_WEB_DEFAULT_CARD_ASPECT
import com.webtoapp.ui.shell.MULTI_WEB_DEFAULT_CARD_COLUMNS
import com.webtoapp.ui.shell.MULTI_WEB_DEFAULT_DRAWER_COLUMNS
import com.webtoapp.ui.shell.MULTI_WEB_DRAWER_ENTRY_BAR
import com.webtoapp.ui.shell.MULTI_WEB_DRAWER_ENTRY_FLOATING
import com.webtoapp.ui.shell.MULTI_WEB_FAB_ANCHOR_BOTTOM_START
import com.webtoapp.ui.shell.MULTI_WEB_FAB_ANCHOR_TOP_END
import com.webtoapp.ui.shell.MULTI_WEB_MAX_CARD_COLUMNS
import com.webtoapp.ui.shell.MULTI_WEB_MAX_DRAWER_COLUMNS
import com.webtoapp.ui.shell.MULTI_WEB_START_LAST
import com.webtoapp.ui.shell.MULTI_WEB_START_SITE
import com.webtoapp.ui.animation.rememberReorderMotion
import com.webtoapp.ui.shell.moveListItem
import com.webtoapp.ui.shell.resolvedCardAspect
import com.webtoapp.ui.shell.resolvedGridColumns
import com.webtoapp.ui.theme.LocalShowDescriptions
import kotlin.math.roundToInt
import com.webtoapp.data.model.MultiWebConfig
import com.webtoapp.data.model.MultiWebSite
import com.webtoapp.data.model.HtmlFileType
import com.webtoapp.ui.components.PluginPickerCard
import com.webtoapp.ui.components.RuntimeIconPickerCard
import com.webtoapp.ui.design.WtaAlertDialog
import com.webtoapp.ui.design.WtaButton
import com.webtoapp.ui.design.WtaChip
import com.webtoapp.ui.design.WtaSegmentedRow
import com.webtoapp.ui.design.WtaSelectableRow
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.design.WtaLoadingIndicator
import com.webtoapp.util.ensureWebUrlScheme
import com.webtoapp.ui.screens.create.WtaCreateFlowScaffold
import com.webtoapp.ui.screens.create.WtaCreateFlowSection
import com.webtoapp.util.WebsiteIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateMultiWebAppScreen(
    existingApp: WebApp? = null,
    onBack: () -> Unit,
    onCreated: (
        name: String,
        multiWebConfig: MultiWebConfig,
        iconUri: Uri?,
        injectScripts: List<com.webtoapp.data.model.UserScript>,
        themeType: String,
        pluginsEnabled: Boolean,
        pluginIds: Set<String>,
        preserveIconShape: Boolean,
        nativeLaunchSceneJson: String?,
        systemAutofillEnabled: Boolean,
        webViewLoginsEnabled: Boolean,
        geckoLoginsEnabled: Boolean,
        hidePluginFloatingButton: Boolean,
    ) -> Unit
) {
    val isEdit = existingApp != null

    var appName by remember { mutableStateOf(existingApp?.name.orEmpty()) }
    var appIcon by remember { mutableStateOf(existingApp?.iconPath?.let(Uri::parse)) }
    var preserveIconShape by remember { mutableStateOf(false) }
    var nativeLaunchSceneJson by remember { mutableStateOf<String?>(null) }
    var injectScripts by remember { mutableStateOf<List<com.webtoapp.data.model.UserScript>>(emptyList()) }
    var pluginsEnabled by remember { mutableStateOf(false) }
    var hidePluginFloatingButton by remember { mutableStateOf(false) }
    var pluginIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var draftReady by remember { mutableStateOf(existingApp == null) }

    var sites by remember { mutableStateOf<List<MultiWebSite>>(emptyList()) }

    var existingApps by remember { mutableStateOf<List<com.webtoapp.data.model.WebApp>>(emptyList()) }
    LaunchedEffect(Unit) {
        val repo = org.koin.java.KoinJavaComponent.get<com.webtoapp.data.repository.WebAppRepository>(
            com.webtoapp.data.repository.WebAppRepository::class.java
        )
        repo.allWebApps.collect { existingApps = it }
    }

    var refreshInterval by remember { mutableStateOf(30) }
    var refreshIntervalText by remember { mutableStateOf("30") }
    var displayMode by remember { mutableStateOf("TABS") }
    var appearance by remember { mutableStateOf(MultiWebAppearance()) }
    var projectId by remember { mutableStateOf("") }
    var section by rememberSaveable { mutableIntStateOf(0) }
    var showSiteIcons by remember { mutableStateOf(true) }
    var cardColumns by remember { mutableIntStateOf(MULTI_WEB_DEFAULT_CARD_COLUMNS) }
    var drawerColumns by remember { mutableIntStateOf(MULTI_WEB_DEFAULT_DRAWER_COLUMNS) }
    var drawerEntry by remember { mutableStateOf(MULTI_WEB_DRAWER_ENTRY_FLOATING) }
    var drawerFabAnchor by remember { mutableStateOf(MULTI_WEB_FAB_ANCHOR_TOP_END) }
    var cardAspectRatio by remember { mutableFloatStateOf(MULTI_WEB_DEFAULT_CARD_ASPECT) }
    var sitesInheritConfig by remember { mutableStateOf(true) }
    var startTab by remember { mutableStateOf(MULTI_WEB_START_LAST) }
    var startSiteId by remember { mutableStateOf("") }
    var systemAutofillEnabled by remember { mutableStateOf(false) }
    var webViewLoginsEnabled by remember { mutableStateOf(false) }
    var geckoLoginsEnabled by remember { mutableStateOf(false) }
    var independentSessions by remember { mutableStateOf(false) }

    var selectedAppIds by rememberSaveable(stateSaver = androidx.compose.runtime.saveable.Saver<Set<Long>, LongArray>(
        save = { it.toLongArray() }, restore = { it.toSet() }
    )) { mutableStateOf(emptySet<Long>()) }
    var filterType by rememberSaveable { mutableStateOf<String?>(null) }
    var filterCategoryId by rememberSaveable { mutableStateOf<Long?>(null) }
    var siteDialog by remember { mutableStateOf<SiteDialogData?>(null) }
    var categories by remember { mutableStateOf<List<com.webtoapp.data.model.AppCategory>>(emptyList()) }
    LaunchedEffect(Unit) {
        val catRepo = org.koin.java.KoinJavaComponent.get<com.webtoapp.data.repository.AppCategoryRepository>(
            com.webtoapp.data.repository.AppCategoryRepository::class.java
        )
        catRepo.allCategories.collect { categories = it }
    }

    fun snapshot() = MultiWebConfig(
        sites = sites,
        displayMode = displayMode,
        refreshInterval = refreshInterval,
        showSiteIcons = showSiteIcons,
        cardColumns = cardColumns,
        drawerColumns = drawerColumns,
        drawerEntry = drawerEntry,
        drawerFabAnchor = drawerFabAnchor,
        cardAspectRatio = cardAspectRatio,
        sitesUseOwnConfig = !sitesInheritConfig,
        projectId = projectId,
        appearance = appearance,
        startTab = startTab,
        startSiteId = startSiteId,
        independentSessions = independentSessions
    )

    LaunchedEffect(existingApp?.id) {
        val source = existingApp ?: return@LaunchedEffect
        val repo = org.koin.java.KoinJavaComponent.get<com.webtoapp.data.repository.WebAppRepository>(
            com.webtoapp.data.repository.WebAppRepository::class.java
        )
        var baseline: WebApp? = null
        fun accept(app: WebApp) {
            val previous = baseline
            if (app == previous) return
            fun <T> field(local: T, read: (WebApp) -> T): T =
                if (previous == null) read(app) else draftValue(read(previous), local, read(app))
            appName = field(appName) { it.name }
            appIcon = field(appIcon) { it.iconPath?.let(Uri::parse) }
            preserveIconShape = field(preserveIconShape) { it.apkExportConfig?.preserveIconShape == true }
            nativeLaunchSceneJson = field(nativeLaunchSceneJson) { it.apkExportConfig?.nativeLaunchSceneJson }
            app.multiWebConfig?.let { remote ->
                val old = previous?.multiWebConfig
                val config = if (old == null) remote.editorValues() else mergeMultiWebDraft(old, snapshot(), remote)
                projectId = config.projectId
                appearance = config.appearance ?: MultiWebAppearance()
                sites = config.sites
                refreshInterval = config.refreshInterval
                if (previous == null || refreshIntervalText == previous.multiWebConfig?.refreshInterval.toString()) {
                    refreshIntervalText = refreshInterval.toString()
                }
                displayMode = config.displayMode.ifBlank { "TABS" }
                showSiteIcons = config.showSiteIcons
                cardColumns = resolvedGridColumns(
                    config.cardColumns,
                    MULTI_WEB_DEFAULT_CARD_COLUMNS,
                    MULTI_WEB_MAX_CARD_COLUMNS
                )
                drawerColumns = resolvedGridColumns(
                    config.drawerColumns,
                    MULTI_WEB_DEFAULT_DRAWER_COLUMNS,
                    MULTI_WEB_MAX_DRAWER_COLUMNS
                )
                drawerEntry = if (config.drawerEntry == MULTI_WEB_DRAWER_ENTRY_BAR) {
                    MULTI_WEB_DRAWER_ENTRY_BAR
                } else {
                    MULTI_WEB_DRAWER_ENTRY_FLOATING
                }
                drawerFabAnchor = if (config.drawerFabAnchor == MULTI_WEB_FAB_ANCHOR_BOTTOM_START) {
                    MULTI_WEB_FAB_ANCHOR_BOTTOM_START
                } else {
                    MULTI_WEB_FAB_ANCHOR_TOP_END
                }
                cardAspectRatio = resolvedCardAspect(config.cardAspectRatio)
                sitesInheritConfig = !config.sitesUseOwnConfig
                startTab = if (config.startTab == MULTI_WEB_START_SITE) MULTI_WEB_START_SITE else MULTI_WEB_START_LAST
                startSiteId = config.startSiteId
                independentSessions = config.independentSessions
            }
            systemAutofillEnabled = field(systemAutofillEnabled) { it.webViewConfig.systemAutofillEnabled }
            webViewLoginsEnabled = field(webViewLoginsEnabled) { it.webViewConfig.webViewLoginsEnabled }
            geckoLoginsEnabled = field(geckoLoginsEnabled) { it.webViewConfig.geckoLoginsEnabled }
            injectScripts = field(injectScripts) { it.webViewConfig.injectScripts }
            pluginsEnabled = field(pluginsEnabled) { it.pluginsEnabled }
            hidePluginFloatingButton = field(hidePluginFloatingButton) { it.webViewConfig.hidePluginFloatingButton }
            pluginIds = field(pluginIds) { it.pluginIds.toSet() }
            baseline = app
            draftReady = true
        }
        accept(source)
        repo.getWebAppById(source.id).collect { it?.let(::accept) }
    }

    val canCreate = sites.isNotEmpty() && draftReady && (displayMode != "FEED" || refreshIntervalText.toIntOrNull() in 1..1440)
    val accentColor = MaterialTheme.colorScheme.primary

    val context = LocalContext.current
    val iconRequests = rememberSiteIconRequests(context) { request, picture ->
        sites = sites.map { it.withFetchedIcon(request, picture) }
    }
    var automaticIcons by remember { mutableStateOf<Boolean?>(null) }
    var savingAfterIcons by remember { mutableStateOf(false) }
    LaunchedEffect(context) {
        automaticIcons = withContext(Dispatchers.IO) {
            context.getSharedPreferences("multi_web_editor", 0).getBoolean("automatic_icons", true)
        }
    }
    fun saveProject() {
        savingAfterIcons = false
        onCreated(
            appName.ifBlank { "Multi-Site App" },
            snapshot(),
            appIcon,
            injectScripts,
            "AURORA",
            pluginsEnabled,
            pluginIds,
            preserveIconShape,
            nativeLaunchSceneJson,
            systemAutofillEnabled,
            webViewLoginsEnabled,
            geckoLoginsEnabled,
            hidePluginFloatingButton,
        )
    }
    if (savingAfterIcons) {
        LaunchedEffect(iconRequests.remaining) {
            if (iconRequests.remaining == 0 && canCreate) saveProject()
        }
        WtaAlertDialog(
            onDismissRequest = { savingAfterIcons = false },
            title = Strings.multiWebFetchingIcons,
            content = {
                Text(Strings.multiWebSaveAfterIcons)
                TaskProgressBar(null)
            },
            confirmButton = {
                TextButton(onClick = { iconRequests.stop() }, enabled = canCreate) {
                    Text(Strings.skip)
                }
            },
            dismissButton = { TextButton(onClick = { savingAfterIcons = false }) { Text(Strings.cancel) } }
        )
    }
    val projectRoot = remember(projectId, context) {
        projectId.takeIf { it.isNotBlank() && it !in listOf(".", "..") && File(it).name == it }?.let { File(context.filesDir, "html_projects/$it") }
    }
    CompositionLocalProvider(LocalMultiWebProject provides projectRoot) {
        WtaCreateFlowScaffold(
            title = if (isEdit) Strings.editApp else Strings.createMultiWebApp,
            onBack = onBack,
            actions = {
                CreateAction(
                    label = if (isEdit) Strings.btnSave else Strings.btnCreate,
                    small = true,
                    onClick = { if (iconRequests.remaining > 0) savingAfterIcons = true else saveProject() },
                    busy = savingAfterIcons,
                    enabled = canCreate
                )
            }
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                WtaCreateFlowSection(title = Strings.labelBasicInfo) {
                    val source = existingApp?.takeIf { project ->
                        val icon = appIcon
                        icon?.toString() == project.iconPath ||
                            (icon?.scheme == "file" && icon.path == project.iconPath)
                    }
                    RuntimeIconPickerCard(
                        modifier = Modifier.projectCardBounds(source),
                        appName = appName,
                        onNameChange = { appName = it },
                        iconBackgroundColor = existingApp?.apkExportConfig?.iconBackgroundColor,
                        iconModifier = Modifier.projectIconBounds(source?.id, source?.iconPath),
                        appIcon = appIcon,
                        onIconSelected = { appIcon = it },
                        preserveIconShape = preserveIconShape,
                        onPreserveIconShapeChange = { preserveIconShape = it }
                    )
                }

                WtaTabRow(
                    listOf(WtaTab(Strings.multiWebSiteList, sites.size), WtaTab(Strings.multiWebAppearance), WtaTab(Strings.multiWebBehavior)),
                    section, { section = it }
                )
                val motion = MaterialTheme.motionScheme
                AnimatedContent(
                    targetState = section,
                    transitionSpec = { fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) },
                    label = "multiWebSection"
                ) { page ->
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        when (page) {
                            0 -> {
                                WtaSettingCard {
                                    SiteIconControls(automaticIcons, { enabled ->
                                        automaticIcons = enabled
                                        context.getSharedPreferences("multi_web_editor", 0).edit()
                                            .putBoolean("automatic_icons", enabled).apply()
                                    }, sites, iconRequests)
                                }
                                WtaSettingCard {
                                    Column(modifier = Modifier.padding(16.dp)) {

                                        if (sites.isNotEmpty()) {
                                            Text(
                                                Strings.multiWebSiteCount.replace("%d", sites.size.toString()),
                                                style = MaterialTheme.typography.titleMedium
                                            )

                                            if (LocalShowDescriptions.current) {
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    Strings.multiWebDragToReorder,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }

                                            Spacer(modifier = Modifier.height(12.dp))

                                            val reorder = rememberReorderMotion(8.dp)
                                            val siteIds = remember(sites) { sites.map { it.id } }
                                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                sites.forEachIndexed { index, site ->
                                                    key(site.id) {
                                                        SiteItem(
                                                            site = site,
                                                            showFeedConfig = false,
                                                            fetchingIcon = iconRequests.fetching(site),
                                                            failedIcon = iconRequests.failed(site),
                                                            modifier = reorder.row(site.id, index),
                                                            dragHandleModifier = reorder.handle(site.id, siteIds) { from, to ->
                                                                sites = moveListItem(sites, from, to).reindexed()
                                                            },
                                                            onDelete = {
                                                                iconRequests.cancel(site.id)
                                                                sites = sites.toMutableList().also { it.removeAt(index) }.reindexed()
                                                            },
                                                            onToggleEnabled = { enabled ->
                                                                if (!enabled) iconRequests.cancel(site.id)
                                                                sites = sites.toMutableList().also {
                                                                    it[index] = site.copy(enabled = enabled)
                                                                }
                                                            },
                                                            onMoveUp = if (index > 0) {
                                                                { sites = moveListItem(sites, index, index - 1).reindexed() }
                                                            } else null,
                                                            onMoveDown = if (index < sites.size - 1) {
                                                                { sites = moveListItem(sites, index, index + 1).reindexed() }
                                                            } else null,
                                                            onEdit = { siteDialog = SiteDialogData(site.id, site.name, site.url, site.sourceAppId > 0, site.artwork) }
                                                        )
                                                    }
                                                }
                                            }

                                            Spacer(modifier = Modifier.height(16.dp))
                                        }

                                        ExistingAppPicker(
                                            existingApps = existingApps,
                                            categories = categories,
                                            selectedAppIds = selectedAppIds,
                                            addedAppIds = sites.map { it.sourceAppId }.toSet(),
                                            onAddCustomSite = { siteDialog = SiteDialogData(null, "", "") },
                                            filterType = filterType,
                                            filterCategoryId = filterCategoryId,
                                            onFilterTypeChange = { filterType = it },
                                            onFilterCategoryChange = { filterCategoryId = it },
                                            onToggleApp = { appId ->
                                                selectedAppIds = if (appId in selectedAppIds) selectedAppIds - appId else selectedAppIds + appId
                                            },
                                            onSelectionChange = { selectedAppIds = it },
                                            onAddSelected = {
                                                val alreadyAppIds = sites.map { it.sourceAppId }.toSet()
                                                val newSites = existingApps
                                                    .filter { it.id in selectedAppIds && it.id !in alreadyAppIds }
                                                    .mapIndexed { idx, app ->
                                                        var localFilePath = ""
                                                        var sourceProjectId = ""
                                                        if (app.htmlConfig != null && app.htmlConfig!!.projectId.isNotBlank()) {
                                                            val entryFile = app.htmlConfig!!.files.firstOrNull { it.type == HtmlFileType.HTML }
                                                                ?: app.htmlConfig!!.files.firstOrNull()
                                                            localFilePath = entryFile?.name?.takeIf { it.isNotBlank() } ?: "index.html"
                                                            sourceProjectId = app.htmlConfig!!.projectId
                                                        }
                                                        val siteType = if (localFilePath.isNotBlank()) "EXISTING" else "URL"
                                                        MultiWebSite(
                                                            id = UUID.randomUUID().toString(),
                                                            name = app.name,
                                                            artwork = linkedSiteIcon(app.iconPath)?.let { MultiWebSiteArtwork(icon = it) },
                                                            url = app.url,
                                                            type = siteType,
                                                            localFilePath = localFilePath,
                                                            sourceAppId = app.id,
                                                            sourceProjectId = sourceProjectId,
                                                            appType = app.appType.name,
                                                            htmlConfig = app.htmlConfig,
                                                            webViewConfig = app.webViewConfig,
                                                            siteProjectId = sourceProjectId.ifBlank { UUID.randomUUID().toString() },
                                                            enabled = true,
                                                            sortIndex = sites.size + idx
                                                        )
                                                    }
                                                sites = sites + newSites
                                                if (automaticIcons == true) newSites.forEach(iconRequests::request)
                                                selectedAppIds = emptySet()
                                            }
                                        )
                                    }
                                }
                            }
                            1 -> {
                                WtaCreateFlowSection(title = Strings.multiWebDisplayMode) {
                                    WtaSettingCard {
                                        Column(modifier = Modifier.padding(16.dp)) {
                                            DisplayModePicker(
                                                selected = displayMode,
                                                onSelect = { displayMode = it }
                                            )
                                            if (displayMode == "CARDS") {
                                                MultiWebIntSlider(
                                                    label = Strings.multiWebCardColumns,
                                                    hint = Strings.multiWebCardColumnsHint,
                                                    value = cardColumns,
                                                    range = 1..MULTI_WEB_MAX_CARD_COLUMNS,
                                                    onValueChange = { cardColumns = it }
                                                )
                                                MultiWebCardHeightSlider(
                                                    value = cardAspectRatio,
                                                    onValueChange = { cardAspectRatio = it }
                                                )
                                            }
                                            if (displayMode == "DRAWER") {
                                                MultiWebIntSlider(
                                                    label = Strings.multiWebDrawerColumns,
                                                    hint = Strings.multiWebDrawerColumnsHint,
                                                    value = drawerColumns,
                                                    range = 1..MULTI_WEB_MAX_DRAWER_COLUMNS,
                                                    onValueChange = { drawerColumns = it }
                                                )
                                                Spacer(modifier = Modifier.height(12.dp))
                                                Text(
                                                    Strings.multiWebDrawerEntry,
                                                    style = MaterialTheme.typography.bodyMedium
                                                )
                                                MultiWebRadioChoice(
                                                    options = listOf(
                                                        MULTI_WEB_DRAWER_ENTRY_FLOATING to Strings.multiWebDrawerEntryFab,
                                                        MULTI_WEB_DRAWER_ENTRY_BAR to Strings.multiWebDrawerEntryBar
                                                    ),
                                                    selected = drawerEntry,
                                                    onSelect = { drawerEntry = it }
                                                )
                                                if (drawerEntry == MULTI_WEB_DRAWER_ENTRY_FLOATING) {
                                                    Spacer(modifier = Modifier.height(12.dp))
                                                    Text(
                                                        Strings.multiWebFabAnchor,
                                                        style = MaterialTheme.typography.bodyMedium
                                                    )
                                                    MultiWebRadioChoice(
                                                        options = listOf(
                                                            MULTI_WEB_FAB_ANCHOR_TOP_END to Strings.multiWebFabTopEnd,
                                                            MULTI_WEB_FAB_ANCHOR_BOTTOM_START to Strings.multiWebFabBottomStart
                                                        ),
                                                        selected = drawerFabAnchor,
                                                        onSelect = { drawerFabAnchor = it }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                if (displayMode == "TABS" || displayMode == "TOP_TABS") {
                                    MultiWebTabAppearance(displayMode == "TOP_TABS", appearance, showSiteIcons,
                                        { showSiteIcons = it }) { appearance = it }
                                } else {
                                    if (displayMode == "CARDS") MultiWebCardAppearance(appearance) { appearance = it }
                                    if (displayMode == "DRAWER") MultiWebDrawerOptions(appearance) { appearance = it }
                                    WtaSettingCard {
                                        WtaToggleRow(Strings.multiWebShowSiteIcons, showSiteIcons, { showSiteIcons = it })
                                        WtaToggleRow(Strings.multiWebShowDomains, appearance.showDomains,
                                            { appearance = appearance.copy(showDomains = it) })
                                        MultiWebBackgroundFields(appearance) { appearance = it }
                                    }
                                }
                                WtaCreateFlowSection(title = Strings.preview) {
                                    MultiWebLayoutPreview(appName, MultiWebShellConfig(
                                        sites = sites.filter { it.enabled }.map { it.presentationSite() },
                                        appearance = appearance, displayMode = displayMode, cardColumns = cardColumns,
                                        cardAspectRatio = cardAspectRatio, drawerColumns = drawerColumns, showSiteIcons = showSiteIcons
                                    ))
                                }
                            }
                            else -> {
                                if (displayMode == "TABS" || displayMode == "TOP_TABS") {
                                    MultiWebTabBehavior(displayMode == "TOP_TABS", appearance) { appearance = it }
                                }
                                WtaSettingCard {
                                    Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal)) {
                                        if (displayMode != "FEED") {
                                            Spacer(modifier = Modifier.height(12.dp))
                                            Text(
                                                Strings.multiWebStartTab,
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                            if (LocalShowDescriptions.current) {
                                                Text(
                                                    Strings.multiWebStartTabHint,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            StartTabChoice(
                                                selected = startTab,
                                                onSelect = { mode ->
                                                    startTab = mode
                                                    if (mode == MULTI_WEB_START_SITE && sites.none { it.enabled && it.id == startSiteId }) {
                                                        startSiteId = sites.firstOrNull { it.enabled }?.id ?: ""
                                                    }
                                                }
                                            )
                                            if (startTab == MULTI_WEB_START_SITE) {
                                                sites.filter { it.enabled }.forEach { site ->
                                                    WtaSelectableRow(
                                                        title = site.name.ifBlank { site.url },
                                                        selected = startSiteId == site.id,
                                                        onClick = { startSiteId = site.id }
                                                    )
                                                }
                                            }
                                        }
                                        if (displayMode == "FEED") {
                                            WtaTextField(
                                                value = refreshIntervalText,
                                                onValueChange = { input ->
                                                    if (input.all(Char::isDigit) && input.length <= 4) {
                                                        refreshIntervalText = input
                                                        input.toIntOrNull()?.takeIf { it in 1..1440 }?.let { refreshInterval = it }
                                                    }
                                                },
                                                label = { Text(Strings.autoRefreshIntervalLabel) },
                                                suffix = { Text(Strings.minutesShort) },
                                                isError = refreshIntervalText.toIntOrNull() !in 1..1440,
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                singleLine = true
                                            )
                                        }
                                    }
                                    WtaToggleRow(Strings.multiWebSitesInheritConfig, sitesInheritConfig, { sitesInheritConfig = it },
                                        subtitle = Strings.multiWebSitesInheritConfigHint.takeIf { LocalShowDescriptions.current })
                                    WtaToggleRow(Strings.multiWebIndependentSessions, independentSessions, { independentSessions = it },
                                        subtitle = Strings.multiWebIndependentSessionsHint.takeIf { LocalShowDescriptions.current })
                                    SystemAutofillRow(systemAutofillEnabled) { systemAutofillEnabled = it }
                                    LoginRows(
                                        existingApp, webViewLoginsEnabled, geckoLoginsEnabled,
                                        onWebViewChange = { webViewLoginsEnabled = it },
                                        onGeckoChange = { geckoLoginsEnabled = it }
                                    )
                                }
                                PluginPickerCard(
                                    enabled = pluginsEnabled,
                                    selectedPluginIds = pluginIds,
                                    onEnabledChange = { pluginsEnabled = it },
                                    onPluginIdsChange = { pluginIds = it },
                                    hidePluginFloatingButton = hidePluginFloatingButton,
                                    onHidePluginFloatingButtonChange = { hidePluginFloatingButton = it },
                                    sitesUseOwnConfig = !sitesInheritConfig
                                )

                                WtaCreateFlowSection(title = Strings.multiWebCustomCodeSection) {
                                    WtaSettingCard {
                                        Column(modifier = Modifier.padding(16.dp)) {
                                            if (LocalShowDescriptions.current) {
                                                Text(
                                                    Strings.multiWebCustomCodeDesc,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Spacer(modifier = Modifier.height(12.dp))
                                            }
                                            UserScriptsSection(
                                                scripts = injectScripts,
                                                onScriptsChange = { injectScripts = it }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                WtaSettingCard {
                    NativeLaunchScenePicker(nativeLaunchSceneJson) { nativeLaunchSceneJson = it }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        siteDialog?.let { dialog ->
            SiteEditDialog(
                data = dialog,
                requests = iconRequests,
                current = sites.firstOrNull { it.id == dialog.siteId },
                onDismiss = { siteDialog = null },
                onConfirm = { name, url, artwork, fetchMissing ->
                    val normalizedUrl = if (dialog.linked) url else ensureWebUrlScheme(url)
                    val resolvedName = name.ifBlank {
                        runCatching { Uri.parse(normalizedUrl).host }.getOrNull() ?: normalizedUrl
                    }
                    val previous = sites.firstOrNull { it.id == dialog.siteId }
                    val updated = if (previous == null) {
                        MultiWebSite(
                            id = UUID.randomUUID().toString(),
                            name = resolvedName,
                            artwork = artwork,
                            url = normalizedUrl,
                            siteProjectId = UUID.randomUUID().toString(),
                            sortIndex = sites.size
                        )
                    } else {
                        previous.copy(
                            name = resolvedName, url = normalizedUrl, artwork = artwork,
                            faviconUrl = if (previous.url == normalizedUrl) previous.faviconUrl else ""
                        )
                    }
                    val newUrl = previous?.url != normalizedUrl
                    if (newUrl || previous?.artwork?.icon != artwork?.icon) iconRequests.cancel(updated.id)
                    sites = if (previous == null) sites + updated else sites.map { if (it.id == updated.id) updated else it }
                    if (newUrl && automaticIcons == true && fetchMissing && updated.enabled) iconRequests.request(updated)
                    siteDialog = null
                }
            )
        }
    }
}

private data class SiteDialogData(
    val siteId: String?, val name: String, val url: String,
    val linked: Boolean = false, val artwork: MultiWebSiteArtwork? = null
)

@Composable
private fun SiteEditDialog(
    data: SiteDialogData,
    requests: SiteIconRequests,
    current: MultiWebSite?,
    onDismiss: () -> Unit,
    onConfirm: (name: String, url: String, artwork: MultiWebSiteArtwork?, fetchMissing: Boolean) -> Unit
) {
    var name by remember(data.siteId) { mutableStateOf(data.name) }
    var url by remember(data.siteId) { mutableStateOf(data.url) }
    var draft by remember(data.siteId) { mutableStateOf(data.artwork ?: MultiWebSiteArtwork()) }
    var fetching by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var requested by remember { mutableStateOf(false) }
    var iconEdited by remember { mutableStateOf(false) }
    val normalized = ensureWebUrlScheme(url)
    val initialIcon = current?.artwork?.icon?.takeUnless { it.fetched && normalized != data.url }
    val art = if (iconEdited) draft else draft.copy(icon = initialIcon)
    LaunchedEffect(fetching, normalized) {
        if (fetching) {
            val result = requests.fetch(normalized, refresh = true)
            if (!fetching || normalized != ensureWebUrlScheme(url)) return@LaunchedEffect
            if (result != null) {
                iconEdited = true
                draft = draft.copy(icon = result)
            }
            failed = result == null
            fetching = false
        }
    }
    val urlValid = normalized.isNotBlank() &&
        runCatching { Uri.parse(normalized).host?.isNotBlank() == true }.getOrDefault(false)
    val isEdit = data.siteId != null

    WtaAlertDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Outlined.AddLink,
        title = if (isEdit) Strings.multiWebEditSite else Strings.multiWebAddCustomSite,
        content = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
                WtaTextField(
                    value = name,
                    keyboardOptions = KeyboardOptions(imeAction = if (data.linked) ImeAction.Done else ImeAction.Next),
                    onValueChange = { name = it },
                    label = { Text(Strings.name) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                if (data.linked) {
                    Text(url.ifBlank { Strings.multiWebTypeExisting }, style = MaterialTheme.typography.bodySmall)
                } else WtaTextField(
                    value = url,
                    onValueChange = {
                        if (normalized != ensureWebUrlScheme(it)) {
                            fetching = false
                            failed = false
                            requested = false
                            if (art.icon?.fetched == true) iconEdited = false
                        }
                        url = it
                    },
                    label = { Text(Strings.labelUrl) },
                    placeholder = { Text("https://example.com") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    isError = url.isNotBlank() && !urlValid,
                    supportingText = if (url.isNotBlank() && !urlValid) {
                        { Text(Strings.pleaseEnterValidUrl) }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                )
                MultiWebPictureField(Strings.icon, art.icon, square = true) {
                    fetching = false
                    failed = false
                    iconEdited = true
                    draft = draft.copy(icon = it)
                }
                if (urlValid && (art.icon == null || art.icon.fetched) &&
                    (current == null || current.type == "URL" && current.appType == "WEB")) {
                    TextButton(
                        onClick = {
                            failed = false
                            requested = true
                            fetching = !fetching
                        },
                        enabled = WebsiteIcons.pageUrl(normalized) != null
                    ) {
                        Text(if (fetching) Strings.stop else Strings.fetchWebsiteIcon)
                    }
                    if (fetching) TaskProgressBar(null)
                    if (failed) Text(Strings.faviconFetchFailed, color = MaterialTheme.colorScheme.error)
                }
                MultiWebPictureField(Strings.multiWebCover, art.cover) { draft = draft.copy(cover = it) }
                MultiWebColorField(Strings.multiWebAccent, art.accent) { draft = draft.copy(accent = it, legacyPaletteIndex = null) }
                if (art.legacyPaletteIndex != null) {
                    TextButton(onClick = { draft = draft.copy(legacyPaletteIndex = null) }) { Text(Strings.restoreDefault) }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(name.trim(), url.trim(), art.takeUnless { it == MultiWebSiteArtwork() }, !iconEdited && !requested)
                },
                enabled = !fetching && (data.linked || urlValid)
            ) {
                Text(if (isEdit) Strings.btnSave else Strings.add)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(Strings.cancel) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExistingAppPicker(
    existingApps: List<com.webtoapp.data.model.WebApp>,
    categories: List<com.webtoapp.data.model.AppCategory>,
    selectedAppIds: Set<Long>,
    addedAppIds: Set<Long>,
    onAddCustomSite: () -> Unit,
    filterType: String?,
    filterCategoryId: Long?,
    onFilterTypeChange: (String?) -> Unit,
    onFilterCategoryChange: (Long?) -> Unit,
    onToggleApp: (Long) -> Unit,
    onSelectionChange: (Set<Long>) -> Unit,
    onAddSelected: () -> Unit
) {
    var open by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val eligibleApps = remember(existingApps) {
        existingApps.filter { it.appType != com.webtoapp.data.model.AppType.MULTI_WEB && !it.appType.requiresProcessExec }
    }
    val availableTypes = remember(eligibleApps) {
        eligibleApps.map { it.appType.name }.distinct()
    }
    val remaining = eligibleApps.count { it.id !in addedAppIds }
    WtaChoiceRow(Strings.multiWebAddCustomSite, "", icon = Icons.Outlined.AddLink, onClick = onAddCustomSite)
    WtaChoiceRow(Strings.multiWebTypeExisting, if (eligibleApps.isEmpty()) Strings.multiWebNoApps else remaining.toString(),
        enabled = eligibleApps.isNotEmpty(), icon = Icons.Outlined.Apps) { open = true }
    if (!open) return
    fun closePicker() {
        open = false
        query = ""
        onSelectionChange(emptySet())
    }
    val term = query.trim()
    val filteredApps = remember(eligibleApps, filterType, filterCategoryId, term) {
        eligibleApps.filter { app ->
            val typeMatch = filterType == null || app.appType.name == filterType
            val categoryMatch = when {
                filterCategoryId == null -> true
                filterCategoryId == -1L -> app.categoryId == null
                else -> app.categoryId == filterCategoryId
            }
            typeMatch && categoryMatch && (term.isEmpty() || app.name.contains(term, true) || app.url.contains(term, true))
        }
    }
    val selection = MultiWebSelection(filteredApps.map { it.id }, addedAppIds, selectedAppIds)

    val colors = MaterialTheme.colorScheme
    WorkspaceDialog(onDismissRequest = ::closePicker) {
        val list = rememberLazyListState()
        LaunchedEffect(term, filterType, filterCategoryId) { list.scrollToItem(0) }
        Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                ToolIconButton(::closePicker, Icons.Outlined.Close, Strings.close)
                Text(Strings.multiWebTypeExisting, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton(enabled = selection.hasChoices, onClick = { onSelectionChange(selection.toggleAll()) }) {
                    Text(if (selection.allSelected) Strings.deselectAll else Strings.selectAll)
                }
            }
            WtaSearchField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = Strings.searchApps)
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                item {
                    Column {
                        if (availableTypes.size > 1) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                item {
                                    WtaChip(
                                        selected = filterType == null,
                                        onClick = { onFilterTypeChange(null) },
                                        label = Strings.all,
                                        showSelectedCheck = false
                                    )
                                }
                                items(availableTypes, key = { it }) { type ->
                                    val (icon, label) = appTypeFilterInfo(type)
                                    WtaChip(
                                        selected = filterType == type,
                                        onClick = { onFilterTypeChange(if (filterType == type) null else type) },
                                        label = label,
                                        leadingIcon = icon,
                                        showSelectedCheck = false
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(WtaSpacing.Tiny))
                        }

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            item {
                                WtaChip(
                                    selected = filterCategoryId == null,
                                    onClick = { onFilterCategoryChange(null) },
                                    label = Strings.allApps,
                                    showSelectedCheck = false
                                )
                            }
                            item {
                                WtaChip(
                                    selected = filterCategoryId == -1L,
                                    onClick = { onFilterCategoryChange(-1L) },
                                    label = Strings.uncategorized,
                                    showSelectedCheck = false
                                )
                            }
                            items(categories, key = { it.id }) { cat ->
                                WtaChip(
                                    selected = filterCategoryId == cat.id,
                                    onClick = { onFilterCategoryChange(if (filterCategoryId == cat.id) null else cat.id) },
                                    label = cat.name,
                                    leadingIcon = com.webtoapp.util.SvgIconMapper.getIcon(cat.icon),
                                    showSelectedCheck = false
                                )
                            }
                        }
                    }
                }
                if (filteredApps.isEmpty()) item {
                    Text(Strings.noSearchResult, Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
                items(filteredApps, key = { it.id }) { app ->
                    val added = app.id in addedAppIds
                    val selected = app.id in selectedAppIds
                    val fill by animateColorAsState(
                        if (selected) colors.primaryContainer else colors.surfaceContainerLow,
                        MaterialTheme.motionScheme.fastEffectsSpec(), label = "siteChoice"
                    )
                    val toggle = rememberHapticClick { onToggleApp(app.id) }
                    val (icon, type) = appTypeFilterInfo(app.appType.name)
                    Row(
                        Modifier.animateItem().fillMaxWidth().clip(MaterialTheme.shapes.large)
                            .background(fill).toggleable(selected || added, enabled = !added, role = Role.Checkbox) { toggle() }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(icon, type, tint = if (selected) colors.onPrimaryContainer else colors.primary)
                        Column(Modifier.weight(1f)) {
                            Text(app.name, style = MaterialTheme.typography.titleSmall,
                                color = if (selected) colors.onPrimaryContainer else colors.onSurface,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(app.url.ifBlank { type }, style = MaterialTheme.typography.bodySmall,
                                color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (added) Icon(Icons.Outlined.CheckCircle, null, tint = colors.onSurfaceVariant)
                        else Checkbox(checked = selected, onCheckedChange = null)
                    }
                }
            }
            WtaButton(
                onClick = { onAddSelected(); closePicker() },
                text = if (selectedAppIds.isEmpty()) Strings.multiWebAddSite else "${Strings.multiWebAddSite} · ${selectedAppIds.size}",
                leadingIcon = Icons.Outlined.Add, enabled = selectedAppIds.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)
            )
        }
    }
}

internal class MultiWebSelection(visible: List<Long>, added: Set<Long>, private val selected: Set<Long>) {
    private val choices = visible.toSet() - added
    val hasChoices = choices.isNotEmpty()
    val allSelected = hasChoices && selected.containsAll(choices)

    fun toggleAll(): Set<Long> = if (allSelected) selected - choices else selected + choices
}

@Composable
private fun StartTabChoice(
    selected: String,
    onSelect: (String) -> Unit
) {
    WtaSegmentedRow(
        options = listOf(Strings.multiWebStartLast, Strings.multiWebStartSite),
        selectedIndex = if (selected == MULTI_WEB_START_LAST) 0 else 1,
        onSelect = { index ->
            onSelect(if (index == 0) MULTI_WEB_START_LAST else MULTI_WEB_START_SITE)
        }
    )
}

@Composable
private fun MultiWebRadioChoice(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit
) {
    WtaTabRow(
        tabs = options.map { WtaTab(it.second) },
        selectedIndex = options.indexOfFirst { it.first == selected }.coerceAtLeast(0),
        onTabSelected = { index -> onSelect(options[index].first) }
    )
}

private data class DisplayModeOption(
    val mode: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val title: String,
    val desc: String
)

@Composable
private fun DisplayModePicker(
    selected: String,
    onSelect: (String) -> Unit
) {
    val options = listOf(
        DisplayModeOption("TABS", Icons.Outlined.Dock, Strings.multiWebModeTabs, Strings.multiWebModeTabsDesc),
        DisplayModeOption("TOP_TABS", Icons.Outlined.Tab, Strings.multiWebModeTopTabs, Strings.multiWebModeTopTabsDesc),
        DisplayModeOption("CARDS", Icons.Outlined.GridView, Strings.multiWebModeCards, Strings.multiWebModeCardsDesc),
        DisplayModeOption("DRAWER", Icons.Outlined.ViewSidebar, Strings.multiWebModeDrawer, Strings.multiWebModeDrawerDesc),
        DisplayModeOption("FEED", Icons.Outlined.RssFeed, Strings.multiWebModeFeed, Strings.multiWebModeFeedDesc)
    )

    val active = options.indexOfFirst { it.mode == selected }.coerceAtLeast(0)
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { option ->
            WtaChip(selected == option.mode, { onSelect(option.mode) }, option.title,
                leadingIcon = option.icon, showSelectedCheck = false)
        }
    }
    if (LocalShowDescriptions.current) AnimatedContent(options[active].desc, label = "layoutHint") {
        Text(it, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SiteItem(
    site: MultiWebSite,
    showFeedConfig: Boolean,
    fetchingIcon: Boolean,
    failedIcon: Boolean,
    onDelete: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
    dragHandleModifier: Modifier = Modifier
) {
    var showMenu by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    if (deleting) WtaAlertDialog(
        onDismissRequest = { deleting = false },
        icon = Icons.Outlined.Delete, title = Strings.multiWebDeleteSite, text = site.name.ifBlank { site.url },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text(Strings.cancel) } },
        confirmButton = {
            TextButton(onClick = { deleting = false; onDelete() }) { Text(Strings.delete, color = MaterialTheme.colorScheme.error) }
        }
    )
    val colors = MaterialTheme.colorScheme
    val fill by animateColorAsState(if (site.enabled) colors.surfaceContainerLow else colors.surfaceContainer,
        MaterialTheme.motionScheme.fastEffectsSpec(), label = "siteVisibility")
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = fill,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {

            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(colors.primaryContainer)
                    .then(dragHandleModifier),
                contentAlignment = Alignment.Center
            ) {
                when {
                    fetchingIcon -> WtaLoadingIndicator(size = 20.dp)
                    site.artwork?.icon != null -> MultiWebImage(site.artwork.icon, Modifier.fillMaxSize())
                    else -> Icon(
                        Icons.Outlined.Apps,
                        contentDescription = Strings.multiWebDragToReorder,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(Modifier.weight(1f).clip(MaterialTheme.shapes.small).clickable(onClickLabel = Strings.edit, onClick = onEdit)
                .padding(vertical = 5.dp)) {
                Text(
                    site.name.ifBlank { Strings.multiWebTypeExisting },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    site.url.ifBlank { Strings.multiWebTypeExisting },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (failedIcon) Text(
                    Strings.faviconFetchFailed, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error
                )
                if (showFeedConfig && site.cssSelector.isNotBlank()) {
                    Text(
                        "CSS: ${site.cssSelector}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!site.enabled) Icon(Icons.Outlined.VisibilityOff, Strings.multiWebOff,
                tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(
                        Icons.Default.MoreVert, Strings.more,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                WtaDropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(if (site.enabled) Strings.multiWebDisableSite else Strings.multiWebEnableSite) },
                        onClick = { showMenu = false; onToggleEnabled(!site.enabled) },
                        leadingIcon = {
                            Icon(
                                if (site.enabled) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                null, modifier = Modifier.size(18.dp)
                            )
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(Strings.multiWebEditSite) },
                        onClick = { showMenu = false; onEdit() },
                        leadingIcon = {
                            Icon(Icons.Outlined.Edit, null, modifier = Modifier.size(18.dp))
                        }
                    )
                    if (onMoveUp != null || onMoveDown != null) {
                        DropdownMenuItem(
                            text = { Text(Strings.multiWebMoveUp) },
                            onClick = { showMenu = false; onMoveUp?.invoke() },
                            leadingIcon = { Icon(Icons.Outlined.KeyboardArrowUp, null, modifier = Modifier.size(18.dp)) },
                            enabled = onMoveUp != null
                        )
                        DropdownMenuItem(
                            text = { Text(Strings.multiWebMoveDown) },
                            onClick = { showMenu = false; onMoveDown?.invoke() },
                            leadingIcon = { Icon(Icons.Outlined.KeyboardArrowDown, null, modifier = Modifier.size(18.dp)) },
                            enabled = onMoveDown != null
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(Strings.multiWebDeleteSite, color = MaterialTheme.colorScheme.error) },
                        onClick = { showMenu = false; deleting = true },
                        leadingIcon = {
                            Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        }
                    )
                }
            }
        }
    }
}


@Composable
private fun MultiWebIntSlider(
    label: String,
    hint: String,
    value: Int,
    range: IntRange,
    onValueChange: (Int) -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        WtaAdaptiveChoices(range.map { it.toString() }, value.coerceIn(range) - range.first, true) {
            onValueChange(range.first + it)
        }
        if (LocalShowDescriptions.current) Text(hint, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MultiWebCardHeightSlider(value: Float, onValueChange: (Float) -> Unit) {
    val base = MULTI_WEB_DEFAULT_CARD_ASPECT * 100f
    val range = (base / MULTI_WEB_MAX_CARD_ASPECT).roundToInt()..(base / MULTI_WEB_MIN_CARD_ASPECT).roundToInt()
    val percent = (base / resolvedCardAspect(value)).roundToInt().coerceIn(range)
    WtaFineSlider(Strings.multiWebCardHeight, percent, range, Modifier.padding(top = 12.dp), display = "$percent%") {
        onValueChange(resolvedCardAspect(base / it))
    }
    if (LocalShowDescriptions.current) Text(Strings.multiWebCardHeightHint,
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun List<MultiWebSite>.reindexed(): List<MultiWebSite> =
    mapIndexed { index, site -> if (site.sortIndex == index) site else site.copy(sortIndex = index) }

private fun appTypeFilterInfo(typeName: String): Pair<androidx.compose.ui.graphics.vector.ImageVector, String> {
    return when (typeName) {
        "WEB" -> Icons.Outlined.Public to Strings.appTypeWeb
        "IMAGE" -> Icons.Outlined.Image to Strings.appTypeImage
        "VIDEO" -> Icons.Outlined.VideoLibrary to Strings.appTypeVideo
        "HTML" -> Icons.Outlined.Html to Strings.appTypeHtml
        "GALLERY" -> Icons.Outlined.PhotoLibrary to Strings.appTypeGallery
        "FRONTEND" -> Icons.Outlined.Rocket to Strings.appTypeFrontend
        "WORDPRESS" -> Icons.Outlined.Newspaper to Strings.appTypeWordPress
        "NODEJS_APP" -> Icons.Outlined.Terminal to Strings.appTypeNodeJs
        "PHP_APP" -> Icons.Outlined.DataObject to Strings.appTypePhp
        "PYTHON_APP" -> Icons.Outlined.Psychology to Strings.appTypePython
        "GO_APP" -> Icons.Outlined.Speed to Strings.appTypeGo
        "MULTI_WEB" -> Icons.Outlined.Language to Strings.appTypeMultiWeb
        else -> Icons.Outlined.Apps to typeName
    }
}
