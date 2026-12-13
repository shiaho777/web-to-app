package com.webtoapp.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.webtoapp.core.apkbuilder.ApkBuilder
import com.webtoapp.core.host.HostRuntimePrefs
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.data.dao.WebAppSummary
import com.webtoapp.data.home.AppListSort
import com.webtoapp.data.home.HomeProjects
import com.webtoapp.data.home.HomeSelection
import com.webtoapp.data.home.ProjectFilter
import com.webtoapp.data.home.inCategory
import com.webtoapp.data.home.sortedForHome
import com.webtoapp.data.home.toggleVisible
import com.webtoapp.ui.design.WtaButton
import com.webtoapp.ui.design.WtaButtonSize
import com.webtoapp.ui.design.WtaButtonVariant
import com.webtoapp.data.home.HomeDragSlot
import com.webtoapp.data.home.stepCustomDrag
import com.webtoapp.data.model.AppCategory
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.WebApp
import com.webtoapp.ui.components.CategoryEditorDialog
import com.webtoapp.ui.components.CategoryTabRow
import com.webtoapp.ui.components.DataBackupDialog
import com.webtoapp.ui.components.LanguageSelectorButton
import com.webtoapp.ui.components.MoveToCategoryDialog
import com.webtoapp.ui.design.WtaAlpha
import com.webtoapp.ui.design.WtaCard
import com.webtoapp.ui.design.WtaFullEmptyState
import com.webtoapp.ui.design.WtaIconButton
import com.webtoapp.ui.design.WtaIconPlate
import com.webtoapp.ui.design.WtaMorphingShape
import com.webtoapp.ui.design.WtaRadius
import com.webtoapp.ui.design.WtaScreen
import com.webtoapp.ui.design.WtaSize
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.design.WtaTextField
import com.webtoapp.ui.design.rememberHapticClick
import com.webtoapp.ui.icons.WtaAppTypeIcon
import com.webtoapp.ui.icons.WtaOfflinePackTypeIcon
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.ThemeManager
import com.webtoapp.ui.viewmodel.MainViewModel
import com.webtoapp.ui.viewmodel.UiState
import java.util.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val HomeCreateButtonBottomSpace = 88.dp

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onCreateApp: () -> Unit,
    onCreateMediaApp: () -> Unit = {},
    onCreateGalleryApp: () -> Unit = {},
    onCreateHtmlApp: () -> Unit = {},
    onCreateFrontendApp: () -> Unit = {},
    onCreateNodeJsApp: () -> Unit = {},
    onCreateWordPressApp: () -> Unit = {},
    onCreatePhpApp: () -> Unit = {},
    onCreatePythonApp: () -> Unit = {},
    onCreateGoApp: () -> Unit = {},
    onCreateMultiWebApp: () -> Unit = {},
    onCreateOfflinePack: () -> Unit = {},
    onEditApp: (WebApp) -> Unit,
    onEditAppCore: (WebApp) -> Unit = {},
    onPreviewApp: (WebAppSummary) -> Unit,
    onOpenAppModifier: () -> Unit = {},
    onOpenAiSettings: () -> Unit = {},
    onOpenAgent: () -> Unit = {},
    onOpenPlugins: () -> Unit = {},
    onOpenLinuxEnvironment: () -> Unit = {},
    onOpenBrowserKernel: () -> Unit = {},
    onOpenHostsAdBlock: () -> Unit = {},
    onOpenRuntimeDeps: () -> Unit = {},
    onOpenPortManager: () -> Unit = {},
    onOpenStats: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenMore: () -> Unit = {},
    onOpenPlayStore: () -> Unit = {},
    onExportAabForApp: (Long) -> Unit = {},
    onOpenFileManager: () -> Unit = {},
    onBuildApk: (Long) -> Unit = {},
) {
    val summaries by viewModel.webAppSummaries.collectAsStateWithLifecycle()
    val deletion = viewModel.homeDeletion
    val deleteReview by deletion.review.collectAsStateWithLifecycle()
    val appListSort by viewModel.appListSort.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val selectedCategoryId by viewModel.selectedCategoryId.collectAsStateWithLifecycle()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val sorted = remember(summaries, appListSort) { summaries.sortedForHome(appListSort) }
    var filter by rememberSaveable { mutableStateOf(ProjectFilter()) }
    var showFilters by rememberSaveable { mutableStateOf(false) }
    var reviewSelection by rememberSaveable { mutableStateOf(false) }
    val index = rememberProjectIndex(sorted, categories)
    val matches = remember(index, searchQuery) { index.search(searchQuery) }
    val projects = remember(matches, filter) { HomeProjects(matches, filter) }
    val hasCriteria = searchQuery.isNotBlank() || filter.active
    val homeList = rememberLazyListState()
    val homeGrid = rememberLazyGridState()
    val listState = if (!hasCriteria) homeList else key(searchQuery, filter, selectedCategoryId) { rememberLazyListState() }
    val gridState = if (!hasCriteria) homeGrid else key(searchQuery, filter, selectedCategoryId) { rememberLazyGridState() }
    val apps = remember(projects, selectedCategoryId) { projects.visible(selectedCategoryId) }
    var selection by rememberSaveable { mutableStateOf<LongArray?>(null) }
    val selecting = selection != null
    val selectedIds = remember(selection) { selection?.toSet().orEmpty() }
    val picked = remember(sorted, selectedIds, apps) { HomeSelection(sorted, selectedIds, apps) }
    val moving by viewModel.moving.collectAsStateWithLifecycle()
    val move by viewModel.categoryMove.collectAsStateWithLifecycle()
    val reorderEnabled = !hasCriteria && !selecting
    var showCategoryEditor by remember { mutableStateOf(false) }
    var showCategoryManager by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<AppCategory?>(null) }
    var moveIds by rememberSaveable { mutableStateOf<LongArray?>(null) }
    var movingSelection by rememberSaveable { mutableStateOf(false) }
    var appToClearCache by remember { mutableStateOf<WebAppSummary?>(null) }

    var isSearchActive by rememberSaveable { mutableStateOf(searchQuery.isNotEmpty()) }
    val resetSearch = {
        searchQuery = ""
        filter = ProjectFilter()
    }
    val closeSearch = {
        isSearchActive = false
        resetSearch()
    }
    BackHandler(enabled = isSearchActive, onBack = closeSearch)
    BackHandler(enabled = selecting && !isSearchActive) { selection = null }

    var showSortMenu by remember { mutableStateOf(false) }
    var actionAppId by rememberSaveable { mutableStateOf<Long?>(null) }
    val shareModel = androidx.lifecycle.viewmodel.compose.viewModel<HomeApkShareViewModel>()
    val appContext = LocalContext.current.applicationContext
    val sharedApkBuilder = remember(appContext) { lazy { ApkBuilder(appContext) } }
    var showDataBackupDialog by rememberSaveable { mutableStateOf(false) }
    var backupIds by rememberSaveable { mutableStateOf<LongArray?>(null) }
    var showToolbox by rememberSaveable { mutableStateOf(false) }
    var showFabMenu by rememberSaveable { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val homeThemeManager = remember { ThemeManager.getInstance(context) }
    val homeViewMode by homeThemeManager.homeViewModeFlow.collectAsStateWithLifecycle()
    LaunchedEffect(move) {
        val result = move ?: return@LaunchedEffect
        if (movingSelection) {
            selection = null
            movingSelection = false
        }
        val response = snackbarHostState.showSnackbar(
            message = Strings.categoryMoved.format(result.previous.size, result.name ?: Strings.uncategorized),
            actionLabel = Strings.undo,
            duration = SnackbarDuration.Long
        )
        viewModel.finishMove(result, response == SnackbarResult.ActionPerformed)
    }
    LaunchedEffect(uiState) {
        when (uiState) {
            is UiState.Success -> {
                snackbarHostState.showSnackbar((uiState as UiState.Success).message)
                viewModel.resetUiState()
            }
            is UiState.Error -> {
                snackbarHostState.showSnackbar((uiState as UiState.Error).message)
                viewModel.resetUiState()
            }
            else -> {}
        }
    }

    val advancedFeatures by HostRuntimePrefs.getInstance(context)
        .advancedFeaturesFlow
        .collectAsStateWithLifecycle()

    WtaScreen(
        title = Strings.myApps,
        titleContent = {
            if (isSearchActive) {
                HomeSearchField(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    onClose = closeSearch,
                    filtered = filter.active,
                    onFilter = { showFilters = true }
                )
            } else {
                HomeTitle()
            }
        },
        snackbarHostState = snackbarHostState,
        floatingActionButton = {
            if (selecting || isSearchActive) return@WtaScreen
            val createAppLabel = Strings.createApp
            ExtendedFloatingActionButton(
                onClick = rememberHapticClick { showFabMenu = true },
                modifier = Modifier.semantics { contentDescription = createAppLabel },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text(createAppLabel, style = MaterialTheme.typography.labelLargeEmphasized) },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
        },

        actions = {
            if (!isSearchActive) {
                LanguageSelectorButton(
                    buttonSize = 40.dp,
                    onLanguageChanged = {
                        scope.launch {
                            snackbarHostState.showSnackbar(Strings.msgLanguageChanged)
                        }
                    }
                )

                IconButton(
                    onClick = {
                        val next = if (homeViewMode == ThemeManager.HomeViewMode.LIST) {
                            ThemeManager.HomeViewMode.GRID
                        } else {
                            ThemeManager.HomeViewMode.LIST
                        }
                        scope.launch { homeThemeManager.setHomeViewMode(next) }
                    },
                    modifier = Modifier.size(40.dp)
                ) {
                    Crossfade(
                        targetState = homeViewMode,
                        animationSpec = com.webtoapp.ui.design.WtaMotion.standardTween(),
                        label = "homeViewModeIcon"
                    ) { mode ->
                        Icon(
                            imageVector = if (mode == ThemeManager.HomeViewMode.GRID) {
                                Icons.AutoMirrored.Outlined.ViewList
                            } else {
                                Icons.Outlined.GridView
                            },
                            contentDescription = if (mode == ThemeManager.HomeViewMode.GRID) {
                                Strings.homeViewList
                            } else {
                                Strings.homeViewGrid
                            },
                            modifier = Modifier.size(22.dp),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                IconButton(
                    onClick = { isSearchActive = true },
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = Strings.search,
                        modifier = Modifier.size(22.dp),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                WtaIconButton(
                    onClick = { showToolbox = true },
                    icon = Icons.Outlined.MoreVert,
                    contentDescription = Strings.homeToolbox,
                    modifier = Modifier.size(40.dp)
                )
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
        ) {

            CategoryTabRow(
                categories = categories,
                selectedCategoryId = selectedCategoryId,
                onCategorySelected = viewModel::selectCategory,
                onAddCategory = {
                    editingCategory = null
                    showCategoryEditor = true
                },
                onEditCategory = { category ->
                    editingCategory = category
                    showCategoryEditor = true
                },
                onDeleteCategory = { viewModel.deleteCategory(it) },
                onMoveCategory = { category, delta -> viewModel.moveCategory(category, delta) },
                counts = projects.counts,
                trailingContent = {
                    Box {
                        WtaIconButton(
                            onClick = { showSortMenu = true },
                            icon = Icons.AutoMirrored.Outlined.Sort,
                            contentDescription = "${Strings.appListSort} · ${Strings.manageCategories}",
                            modifier = Modifier.size(40.dp)
                        )
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            AppListSort.entries.forEach { mode ->
                                DropdownMenuItem(
                                    text = { Text(mode.homeMenuLabel()) },
                                    onClick = {
                                        showSortMenu = false
                                        viewModel.setAppListSort(mode)
                                    },
                                    leadingIcon = {
                                        if (appListSort == mode) {
                                            Icon(
                                                Icons.Outlined.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        } else {
                                            Spacer(Modifier.size(18.dp))
                                        }
                                    }
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text(Strings.manageCategories) },
                                leadingIcon = { Icon(Icons.Outlined.Tune, null) },
                                onClick = {
                                    showSortMenu = false
                                    showCategoryManager = true
                                }
                            )
                        }
                    }
                    WtaIconButton(
                        onClick = { selection = if (selecting) null else longArrayOf() },
                        icon = if (selecting) Icons.Outlined.Close else Icons.Outlined.Checklist,
                        contentDescription = if (selecting) Strings.btnCancel else Strings.selectProjects,
                        modifier = Modifier.size(40.dp),
                        enabled = selecting || summaries.isNotEmpty(),
                        tonal = selecting
                    )
                }
            )

            if (filter.active) HomeActiveFilters(filter) { filter = it }

            if (selecting) {
                HomeSelectionBar(
                    count = picked.apps.size,
                    outside = picked.outside.size,
                    onReview = { reviewSelection = true },
                    onDelete = { deletion.review(picked) },
                    onBackup = { backupIds = picked.apps.map { it.id }.toLongArray() },
                    visible = apps.size,
                    allSelected = picked.allVisibleSelected,
                    moving = moving,
                    toggleVisible = { selection = selectedIds.toggleVisible(apps).toLongArray() },
                    onMove = { moveIds = picked.apps.map { it.id }.toLongArray() }
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(weight = 1f, fill = true)
                    .imePadding()
            ) {
                if (apps.isEmpty() && (hasCriteria || selectedCategoryId != null)) {
                    val expandCategory = selectedCategoryId != null && (!hasCriteria || projects.counts.getValue(0L) > 0)
                    WtaFullEmptyState(
                        title = if (hasCriteria) Strings.statsNoMatch else Strings.categoryEmpty,
                        icon = if (hasCriteria) Icons.Outlined.SearchOff else Icons.Outlined.FolderOpen,
                        action = {
                            WtaButton(
                                text = if (expandCategory) Strings.allApps else Strings.projectResetSearch,
                                onClick = { if (expandCategory) viewModel.selectCategory(null) else resetSearch() },
                                variant = WtaButtonVariant.Tonal
                            )
                        },
                        fillMaxSize = false,
                        modifier = Modifier.align(Alignment.Center).verticalScroll(rememberScrollState())
                    )
                } else if (apps.isEmpty()) {
                    HomeEmptyState(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(bottom = HomeCreateButtonBottomSpace)
                            .verticalScroll(rememberScrollState())
                    )
                } else {

                    val listContext = LocalContext.current
                    val sharedExporter = remember { com.webtoapp.core.export.AppExporter(listContext) }
                    val sharedScope = rememberCoroutineScope()

                    val healthMonitor: com.webtoapp.core.stats.AppHealthMonitor? = remember {
                        try { org.koin.java.KoinJavaComponent.get(com.webtoapp.core.stats.AppHealthMonitor::class.java) }
                        catch (e: Exception) { null }
                    }
                    val healthRecordsState = healthMonitor?.allHealthRecords?.collectAsState(initial = emptyList<com.webtoapp.core.stats.AppHealthRecord>())
                    val healthRecords: List<com.webtoapp.core.stats.AppHealthRecord> = healthRecordsState?.value ?: emptyList()
                    val healthMap = remember(healthRecords) { healthRecords.associateBy { it.appId } }

                    val healthUrls = remember(apps) {
                        apps.filter { it.appType == AppType.WEB && it.url.startsWith("http") }
                            .associate { it.id to it.url }
                    }
                    LaunchedEffect(healthUrls, healthMonitor) {
                        if (healthMonitor != null && healthUrls.isNotEmpty()) {
                            delay(800)
                            healthMonitor.checkHomeUrls(healthUrls)
                        }
                    }

                    fun resolveScreenshotService(): com.webtoapp.core.stats.WebsiteScreenshotService? {
                        return try {
                            org.koin.java.KoinJavaComponent.get(com.webtoapp.core.stats.WebsiteScreenshotService::class.java)
                        } catch (e: Exception) {
                            val resolveMessage = "service resolve failed: ${e.message}"
                            com.webtoapp.core.logging.AppLogger.w("ScreenshotFlow", resolveMessage)
                            android.util.Log.w("ScreenshotFlow", resolveMessage, e)
                            null
                        }
                    }
                    val screenshotService = remember { resolveScreenshotService() }

                    val previewImageLoader = remember(listContext) {
                        coil.Coil.imageLoader(listContext)
                    }

                    val screenshotVersions = remember { mutableStateMapOf<Long, Int>() }
                    val screenshotLoadingStates = remember { mutableStateMapOf<Long, Boolean>() }
                    val autoCaptureAttempted = remember { mutableSetOf<Long>() }

                    val runCapture: (WebAppSummary, AppPreviewSpec) -> Unit = { cardApp, spec ->
                        val resolvedService = screenshotService ?: resolveScreenshotService()
                        if (resolvedService == null) {
                            val unavailableMessage = "capture aborted: service unavailable, appId=${cardApp.id}, name=${cardApp.name}"
                            com.webtoapp.core.logging.AppLogger.i("ScreenshotFlow", unavailableMessage)
                            android.util.Log.i("ScreenshotFlow", unavailableMessage)
                        } else {
                            sharedScope.launch {
                                screenshotLoadingStates[cardApp.id] = true
                                try {
                                    val fullApp = viewModel.getWebApp(cardApp.id)
                                    if (fullApp != null) {
                                        com.webtoapp.ui.screens.captureAppThumbnail(
                                            context = listContext.applicationContext,
                                            screenshotService = resolvedService,
                                            app = fullApp,
                                            spec = spec,
                                        )
                                    } else {
                                        spec.captureUrl?.let { resolvedService.captureScreenshot(cardApp.id, it) }
                                    }
                                } catch (e: Exception) {
                                    val errorMessage = "capture exception: appId=${cardApp.id}, error=${e.message}"
                                    com.webtoapp.core.logging.AppLogger.e("ScreenshotFlow", errorMessage, e)
                                    android.util.Log.e("ScreenshotFlow", errorMessage, e)
                                } finally {
                                    screenshotLoadingStates[cardApp.id] = false
                                    screenshotVersions[cardApp.id] = (screenshotVersions[cardApp.id] ?: 0) + 1
                                }
                            }
                        }
                    }

                    fun openOrSelect(app: WebAppSummary) {
                        if (selecting) {
                            selection = selectedIds.toggleVisible(listOf(app)).toLongArray()
                        } else {
                            onPreviewApp(app)
                        }
                    }

                    fun actionsFor(app: WebAppSummary): HomeAppActions = HomeAppActions(
                        onPreview = { onPreviewApp(app) },
                        onEdit = {
                            scope.launch {
                                viewModel.getWebApp(app.id)?.let(onEditApp)
                            }
                        },
                        onEditCore = {
                            scope.launch {
                                viewModel.getWebApp(app.id)?.let(onEditAppCore)
                            }
                        },
                        onDelete = { deletion.review(app) },
                        onCreateShortcut = {
                            scope.launch {
                                val fullApp = viewModel.getWebApp(app.id) ?: return@launch
                                when (val result = sharedExporter.createShortcut(fullApp)) {
                                    is com.webtoapp.core.export.ShortcutResult.Success -> {
                                        snackbarHostState.showSnackbar(Strings.shortcutCreatedSuccess)
                                    }
                                    is com.webtoapp.core.export.ShortcutResult.Pending -> {
                                        snackbarHostState.showSnackbar(result.message)
                                    }
                                    is com.webtoapp.core.export.ShortcutResult.PermissionRequired -> {
                                        snackbarHostState.showSnackbar(
                                            message = result.message,
                                            duration = SnackbarDuration.Long
                                        )
                                    }
                                    is com.webtoapp.core.export.ShortcutResult.Error -> {
                                        snackbarHostState.showSnackbar(result.message)
                                    }
                                }
                            }
                        },
                        onExport = {
                            scope.launch {
                                val fullApp = viewModel.getWebApp(app.id) ?: return@launch
                                val packed = withContext(Dispatchers.IO) {
                                    runCatching {
                                        com.webtoapp.core.export.AppSourcePackager(listContext).pack(fullApp)
                                    }
                                }
                                val file = packed.getOrNull()
                                val shared = file != null &&
                                    com.webtoapp.core.export.AppSourcePackager(listContext).share(file)
                                if (!shared) {
                                    packed.exceptionOrNull()?.let {
                                        AppLogger.e("HomeScreen", "Source export failed", it)
                                    }
                                    snackbarHostState.showSnackbar(Strings.exportAppSourceFailed)
                                }
                            }
                        },
                        onBuildApk = {
                            onBuildApk(app.id)
                        },
                        onShareApk = {
                            scope.launch {
                                val fullApp = viewModel.getWebApp(app.id)
                                if (fullApp == null) {
                                    snackbarHostState.showSnackbar(Strings.appNotFound)
                                    return@launch
                                }
                                shareModel.start(fullApp) { progress ->
                                    val builder = withContext(Dispatchers.IO) { sharedApkBuilder.value }
                                    builder.buildApk(fullApp, onProgress = progress)
                                }
                            }
                        },
                        onDuplicate = { viewModel.projectNames.start(app, true, summaries) },
                        onRename = { viewModel.projectNames.start(app, false, summaries) },
                        onMoveToCategory = {
                            moveIds = longArrayOf(app.id)
                        },
                        onClearCache = { appToClearCache = app },
                        onOpenInBrowser = {
                            if (isExternalBrowserUrl(app.url)) {
                                try {
                                    val viewIntent = Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse(app.url.trim())
                                    ).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    listContext.startActivity(
                                        Intent.createChooser(viewIntent, Strings.chooseBrowser)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                } catch (e: Exception) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            "${Strings.cannotOpenInBrowser}: ${e.message ?: Strings.failed}"
                                        )
                                    }
                                }
                            }
                        }
                    )

                    actionAppId?.let { id ->
                        val app = apps.firstOrNull { it.id == id }
                        if (app != null) {
                            HomeProjectSheet(
                                app = app,
                                actions = actionsFor(app),
                                health = healthMap[id]?.status,
                                onDismiss = { actionAppId = null }
                            )
                        }
                    }

                    val listDrag = remember { HomeListDragState() }
                    val latestApps = rememberUpdatedState(apps)
                    val latestSort = rememberUpdatedState(appListSort)
                    val haptic = LocalHapticFeedback.current
                    val density = LocalDensity.current
                    val displayedApps = listDrag.order ?: apps
                    val showDragHint = reorderEnabled && !isSearchActive && apps.size > 1 && LocalShowDescriptions.current

                    fun stepDrag() {
                        val id = listDrag.id ?: return
                        val current = listDrag.order ?: return
                        val slots = listState.layoutInfo.visibleItemsInfo.mapNotNull { info ->
                            (info.key as? Long)?.let { key ->
                                HomeDragSlot(id = key, top = info.offset, height = info.size)
                            }
                        }
                        val step = stepCustomDrag(
                            order = current.map { it.id },
                            dragId = id,
                            dragDy = listDrag.dy,
                            slots = slots,
                        ) ?: return
                        val byId = current.associateBy { it.id }
                        listDrag.order = step.order.map { byId.getValue(it) }
                        listDrag.dy = step.dragDy
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }

                    LaunchedEffect(apps.map { it.id }, listDrag.id) {
                        val pending = listDrag.order ?: return@LaunchedEffect
                        if (listDrag.id != null) return@LaunchedEffect
                        val pendingIds = pending.map { it.id }
                        val currentIds = apps.map { it.id }
                        if (pendingIds == currentIds || pendingIds.toSet() != currentIds.toSet()) {
                            listDrag.order = null
                        }
                    }

                    LaunchedEffect(reorderEnabled) {
                        if (!reorderEnabled) listDrag.clear()
                    }

                    LaunchedEffect(listDrag.tracking) {
                        if (!listDrag.tracking) return@LaunchedEffect
                        val edge = with(density) { 56.dp.toPx() }
                        while (isActive && listDrag.tracking) {
                            val id = listDrag.id
                            val info = listState.layoutInfo
                            val dragged = info.visibleItemsInfo.firstOrNull { it.key == id }
                            if (dragged != null) {
                                val top = dragged.offset + listDrag.dy
                                val bottom = top + dragged.size
                                val topLimit = info.viewportStartOffset + edge
                                val bottomLimit = info.viewportEndOffset - edge
                                val delta = when {
                                    top < topLimit -> (top - topLimit).coerceAtLeast(-36f)
                                    bottom > bottomLimit -> (bottom - bottomLimit).coerceAtMost(36f)
                                    else -> 0f
                                }
                                if (delta != 0f) {
                                    listState.scrollBy(delta)
                                    stepDrag()
                                }
                            }
                            withFrameNanos { }
                        }
                    }

                    if (homeViewMode == ThemeManager.HomeViewMode.GRID) {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 150.dp),
                            state = gridState,
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = HomeCreateButtonBottomSpace),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            gridItemsIndexed(
                                displayedApps,
                                key = { _, app -> app.id },
                                contentType = { _, _ -> "AppCard" }
                            ) { _, app ->
                                AppGridTile(
                                    app = app,
                                    onClick = { openOrSelect(app) },
                                    checked = if (selecting) app.id in selectedIds else null,
                                    showFeatures = hasCriteria,
                                    onMore = { actionAppId = app.id },
                                    healthStatus = healthMap[app.id]?.takeIf { it.url == app.url }?.status,
                                    modifier = Modifier.fillMaxWidth().animateItem()
                                )
                            }
                        }
                    } else {
                    LazyColumn(
                    state = listState,
                    userScrollEnabled = listDrag.id == null,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = HomeCreateButtonBottomSpace),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (showDragHint) {
                        item(key = "home-sort-hint", contentType = "hint") {
                            Text(
                                text = Strings.appListSortDragHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                            )
                        }
                    }
                    itemsIndexed(
                        displayedApps,
                        key = { _, app -> app.id },
                        contentType = { _, _ -> "AppCard" }
                    ) { index, app ->
                        val scope = sharedScope
                        val previewSpec = if (selecting) {
                            AppPreviewSpec()
                        } else if (app.appType == AppType.WEB) {
                            AppPreviewSpec(captureUrl = app.url.takeIf { it.startsWith("http") })
                        } else key(app.id, app.updatedAt, app.appType, app.url) {
                            val spec by produceState(AppPreviewSpec()) {
                                value = withContext(Dispatchers.IO) {
                                    val project = viewModel.getWebApp(app.id)
                                    if (project == null) AppPreviewSpec()
                                    else resolveAppPreviewSpec(listContext.applicationContext, project)
                                }
                            }
                            spec
                        }

                        LaunchedEffect(app.id, previewSpec.captureUrl) {
                            if (previewSpec.captureUrl == null || app.id in autoCaptureAttempted) {
                                return@LaunchedEffect
                            }
                            val svc = screenshotService ?: resolveScreenshotService()
                                ?: return@LaunchedEffect
                            autoCaptureAttempted += app.id
                            if (!svc.hasScreenshot(app.id)) {
                                runCapture(app, previewSpec)
                            }
                        }

                        val dismissState = rememberSwipeToDismissBoxState(
                            confirmValueChange = { value ->
                                if (value == SwipeToDismissBoxValue.EndToStart) {
                                    deletion.review(app)
                                    false
                                } else false
                            }
                        )

                        val dragged = app.id == listDrag.id
                        SwipeToDismissBox(
                            modifier = Modifier
                                .zIndex(if (dragged) 1f else 0f)
                                .graphicsLayer {
                                    if (app.id == listDrag.id) {
                                        translationY = listDrag.dy
                                        scaleX = 1.02f
                                        scaleY = 1.02f
                                        shadowElevation = 8.dp.toPx()
                                    }
                                }
                                .homeReorderDrag(
                                    enabled = reorderEnabled &&
                                        (listDrag.id == null || listDrag.id == app.id),
                                    onStart = {
                                        if (!listDrag.tracking) {
                                            listDrag.settleJob?.cancel()
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            val visible = latestApps.value
                                            listDrag.order = visible
                                            listDrag.dy = 0f
                                            listDrag.id = app.id
                                            listDrag.tracking = true
                                            if (latestSort.value != AppListSort.CUSTOM) {
                                                viewModel.switchToCustomOrder(visible.map { it.id })
                                            }
                                        }
                                    },
                                    onDrag = { delta ->
                                        if (listDrag.id == app.id) {
                                            listDrag.dy += delta
                                            stepDrag()
                                        }
                                    },
                                    onEnd = { velocity ->
                                        if (listDrag.id == app.id) {
                                            listDrag.tracking = false
                                            val finalOrder = listDrag.order
                                            val changed = finalOrder != null &&
                                                finalOrder.map { it.id } != latestApps.value.map { it.id }
                                            if (changed) {
                                                viewModel.saveVisibleHomeOrder(finalOrder.map { it.id })
                                            }
                                            listDrag.settleJob = scope.launch {
                                                val anim = Animatable(listDrag.dy)
                                                anim.animateTo(
                                                    targetValue = 0f,
                                                    animationSpec = com.webtoapp.ui.design.WtaMotion.bouncySpring(),
                                                    initialVelocity = velocity,
                                                ) {
                                                    if (!listDrag.tracking) listDrag.dy = value
                                                }
                                                if (!listDrag.tracking && listDrag.id == app.id) {
                                                    listDrag.id = null
                                                    if (!changed) listDrag.order = null
                                                }
                                            }
                                        }
                                    },
                                    onCancel = {
                                        if (listDrag.id == app.id) listDrag.clear()
                                    },
                                ),
                            state = dismissState,
                            backgroundContent = {

                                val bgAlpha by animateFloatAsState(
                                    targetValue = if (dismissState.targetValue == SwipeToDismissBoxValue.EndToStart) 1f else 0f,
                                    label = "dismissBgAlpha"
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(WtaRadius.Card))
                                        .background(
                                            MaterialTheme.colorScheme.error.copy(alpha = 0.15f * bgAlpha)
                                        )
                                        .padding(end = 24.dp),
                                    contentAlignment = Alignment.CenterEnd
                                ) {
                                    Icon(
                                        Icons.Outlined.DeleteOutline,
                                        contentDescription = Strings.btnDelete,
                                        tint = MaterialTheme.colorScheme.error.copy(alpha = bgAlpha),
                                        modifier = Modifier
                                            .size(28.dp)
                                            .graphicsLayer {
                                                scaleX = 0.7f + 0.3f * bgAlpha
                                                scaleY = 0.7f + 0.3f * bgAlpha
                                            }
                                    )
                                }
                            },
                            enableDismissFromStartToEnd = false,
                            enableDismissFromEndToStart = !selecting && listDrag.id == null
                        ) {

                        AppCard(
                            app = app,
                            modifier = if (dragged) {
                                Modifier.animateItem(placementSpec = null)
                            } else {
                                Modifier.animateItem()
                            },
                            onClick = { openOrSelect(app) },
                            checked = if (selecting) app.id in selectedIds else null,
                            showFeatures = hasCriteria,
                            onMore = { actionAppId = app.id },
                            healthStatus = healthMap[app.id]?.takeIf { it.url == app.url }?.status,
                            previewImageLoader = previewImageLoader,
                            screenshotPath = if (previewSpec.captureUrl != null) {
                                screenshotService?.let { svc ->
                                    if (svc.hasScreenshot(app.id)) svc.getScreenshotPath(app.id) else null
                                }
                            } else {
                                previewSpec.previewFilePath
                            },
                            screenshotVersion = screenshotVersions[app.id] ?: 0,
                            isScreenshotLoading = screenshotLoadingStates[app.id] == true,
                            onCaptureScreenshot = if (previewSpec.captureUrl != null) {
                                { runCapture(app, previewSpec) }
                            } else null
                        )
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
                    }
                }
            }

            }
    }

    if (showToolbox) {
        val dismiss = { showToolbox = false }
        HomeActionSheet(Strings.homeToolbox, onDismiss = dismiss) { columns ->
            HomeToolGroup(
                columns = columns,
                onDismiss = dismiss,
                tools = listOf(
                    HomeTool(Strings.menuAgent, Icons.Rounded.SmartToy, onOpenAgent),
                    HomeTool(Strings.menuAiSettings, Icons.Rounded.AutoAwesome, onOpenAiSettings)
                )
            )
            HomeToolGroup(
                title = Strings.homeAppsPublishing,
                columns = columns,
                onDismiss = dismiss,
                tools = listOf(
                    HomeTool(Strings.pluginsManageTitle, Icons.Rounded.Extension, onOpenPlugins),
                    HomeTool(Strings.menuAppModifier, Icons.Rounded.AppShortcut, onOpenAppModifier),
                    HomeTool(Strings.menuStats, Icons.Rounded.Analytics, onOpenStats),
                    HomeTool(Strings.menuGooglePlay, Icons.Rounded.Shop, onOpenPlayStore)
                )
            )
            HomeToolGroup(
                title = Strings.homeBrowserRuntime,
                columns = columns,
                onDismiss = dismiss,
                tools = buildList {
                    add(HomeTool(Strings.menuBrowserKernel, Icons.Rounded.Public, onOpenBrowserKernel))
                    add(HomeTool(Strings.menuHostsAdBlock, Icons.Rounded.Shield, onOpenHostsAdBlock))
                    if (advancedFeatures) {
                        add(HomeTool(Strings.menuRuntimeDeps, Icons.Rounded.Memory, onOpenRuntimeDeps))
                        add(HomeTool(Strings.menuPortManager, Icons.Rounded.Router, onOpenPortManager))
                        add(HomeTool(Strings.menuLinuxEnvironment, Icons.Rounded.Terminal, onOpenLinuxEnvironment))
                    }
                }
            )
            HomeToolGroup(
                title = Strings.homeDataSettings,
                columns = columns,
                onDismiss = dismiss,
                tools = listOf(
                    HomeTool(Strings.menuFileManager, Icons.Rounded.Folder, onOpenFileManager),
                    HomeTool(Strings.dataBackupTitle, Icons.Rounded.Backup, { showDataBackupDialog = true }),
                    HomeTool(Strings.uiConfig, Icons.Rounded.Palette, onOpenSettings),
                    HomeTool(Strings.menuAbout, Icons.Rounded.Info, onOpenAbout)
                )
            )
        }
    }

    if (showFabMenu) {
        val createActionItems = listOf(
            CreateActionItem(Strings.appTypeWeb, Strings.typeDescWeb, false, AppType.WEB, onCreateApp),
            CreateActionItem(Strings.appTypeMultiWeb, Strings.typeDescMultiWeb, false, AppType.MULTI_WEB, onCreateMultiWebApp),
            CreateActionItem(Strings.appTypeHtml, Strings.typeDescHtml, false, AppType.HTML, onCreateHtmlApp),
            CreateActionItem(Strings.websiteOfflinePack, Strings.typeDescOfflinePack, false, null, onCreateOfflinePack),
            CreateActionItem(Strings.appTypeFrontend, Strings.typeDescFrontend, false, AppType.FRONTEND, onCreateFrontendApp),
            CreateActionItem(Strings.appTypeGallery, Strings.typeDescGallery, false, AppType.GALLERY, onCreateGalleryApp),
            CreateActionItem(Strings.appTypePhp, Strings.typeDescPhp, true, AppType.PHP_APP, onCreatePhpApp),
            CreateActionItem(Strings.appTypeWordPress, Strings.typeDescWordPress, true, AppType.WORDPRESS, onCreateWordPressApp),
            CreateActionItem(Strings.appTypeNodeJs, Strings.typeDescNodeJs, true, AppType.NODEJS_APP, onCreateNodeJsApp),
            CreateActionItem(Strings.appTypePython, Strings.typeDescPython, true, AppType.PYTHON_APP, onCreatePythonApp),
            CreateActionItem(Strings.appTypeGo, Strings.typeDescGo, true, AppType.GO_APP, onCreateGoApp),
            CreateActionItem(Strings.createMediaApp, Strings.typeDescMedia, true, AppType.VIDEO, onCreateMediaApp)
        ).filter { advancedFeatures || !it.advanced }
        CreateAppSheet(createActionItems, onDismiss = { showFabMenu = false })
    }

    HomeProjectNameDialog(viewModel.projectNames, summaries, snackbarHostState) { id ->
        val app = viewModel.getWebApp(id)
        if (app == null) snackbarHostState.showSnackbar(Strings.appNotFound) else onEditApp(app)
    }

    HomeApkShareStatus(shareModel, snackbarHostState)

    deleteReview?.let { review ->
        fun delete(ids: Set<Long>) {
            if (deletion.confirm(review, ids) != null) selection = null
        }
        if (review.apps.size == 1 && review.outside.isEmpty()) {
            val target = review.apps.single()
            HomeProjectConfirmation(
                app = target,
                title = Strings.deleteConfirmTitle,
                message = Strings.deleteConfirmMessage,
                confirm = Strings.btnDelete,
                onDismiss = deletion::dismissReview,
                onConfirm = { delete(setOf(target.id)) }
            )
        } else {
            HomeSelectionSheet(
                selection = review,
                categories = categories,
                onDismiss = deletion::dismissReview,
                deleting = true,
                onApply = { delete(it.toSet()) }
            )
        }
    }

    appToClearCache?.let { target ->
        HomeProjectConfirmation(
            app = target,
            title = Strings.clearAppCacheTitle,
            message = Strings.clearAppCacheConfirm,
            confirm = Strings.clearAppCacheMenu,
            onDismiss = { appToClearCache = null },
            onConfirm = {
                scope.launch {
                    val fullApp = viewModel.getWebApp(target.id) ?: return@launch
                    val result = com.webtoapp.core.appcache.AppCacheCleaner.clearForApp(context, fullApp)
                    snackbarHostState.showSnackbar(
                        Strings.clearAppCacheDone.replace("%s", result.freedBytesText)
                    )
                }
            }
        )
    }

    if (showCategoryEditor) {
        CategoryEditorDialog(
            category = editingCategory,
            onDismiss = {
                showCategoryEditor = false
                editingCategory = null
            },
            onSave = { name, icon ->
                if (editingCategory != null) {
                    viewModel.updateCategory(
                        editingCategory!!.copy(name = name, icon = icon)
                    )
                } else {
                    viewModel.createCategory(name, icon)
                }
                showCategoryEditor = false
                editingCategory = null
            }
        )
    }

    if (showCategoryManager) {
        com.webtoapp.ui.components.CategoryManageDialog(
            categories = categories,
            onDismiss = { showCategoryManager = false },
            onMoveCategory = { category, delta -> viewModel.moveCategory(category, delta) },
            onEditCategory = { category ->
                editingCategory = category
                showCategoryEditor = true
            },
            onDeleteCategory = { viewModel.deleteCategory(it) }
        )
    }

    if (showFilters) {
        HomeFilterSheet(
            apps = sorted,
            candidates = remember(matches, selectedCategoryId) { matches.inCategory(selectedCategoryId) },
            filter = filter,
            onDismiss = { showFilters = false },
            onApply = {
                filter = it
                showFilters = false
            }
        )
    }

    if (reviewSelection && selecting) {
        HomeSelectionSheet(
            selection = picked,
            categories = categories,
            onDismiss = { reviewSelection = false },
            onApply = {
                selection = it
                reviewSelection = false
            }
        )
    }

    moveIds?.let { ids ->
        val pending = remember(sorted, ids) {
            val targets = ids.toSet()
            sorted.filter { it.id in targets }
        }
        if (pending.size == ids.size) {
            MoveToCategoryDialog(
                apps = pending,
                categories = categories,
                onDismiss = { moveIds = null },
                onMoveToCategory = { destination ->
                    moveIds = null
                    movingSelection = selecting
                    viewModel.moveApps(pending, destination)
                }
            )
        } else if (summaries.isNotEmpty()) {
            LaunchedEffect(ids) {
                moveIds = null
                snackbarHostState.showSnackbar(Strings.categoryMoveConflict)
            }
        }
    }

    backupIds?.let { ids ->
        HomeSelectedBackup(
            model = viewModel.projectBackup,
            ids = remember(ids) { ids.toSet() },
            apps = sorted,
            onDismiss = { backupIds = null }
        )
    }

    if (showDataBackupDialog) {
        DataBackupDialog(viewModel.backupImport, onDismiss = { showDataBackupDialog = false })
    }

}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeSelectionBar(
    count: Int,
    outside: Int,
    onReview: () -> Unit,
    onDelete: () -> Unit,
    onBackup: () -> Unit,
    visible: Int,
    allSelected: Boolean,
    moving: Boolean,
    toggleVisible: () -> Unit,
    onMove: () -> Unit
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        WtaButton(
            text = Strings.selectedCount2.format(count),
            trailingIcon = Icons.Outlined.ExpandMore,
            onClick = onReview,
            enabled = count > 0 && !moving,
            variant = WtaButtonVariant.Tonal,
            size = WtaButtonSize.Small,
            contentPadding = PaddingValues(horizontal = WtaSpacing.Small)
        )
        WtaButton(
            text = when {
                !allSelected -> "${Strings.selectAll} ($visible)"
                count > visible -> Strings.deselectVisible.format(visible)
                else -> Strings.deselectAll
            },
            onClick = toggleVisible,
            enabled = visible > 0 && !moving,
            contentPadding = PaddingValues(horizontal = WtaSpacing.Small),
            size = WtaButtonSize.Small,
            variant = WtaButtonVariant.Text
        )
        WtaButton(
            text = Strings.selectedBackupAction,
            leadingIcon = Icons.Outlined.Archive,
            variant = WtaButtonVariant.Tonal,
            onClick = onBackup,
            enabled = count > 0 && !moving,
            size = WtaButtonSize.Small,
            contentPadding = PaddingValues(horizontal = WtaSpacing.Small)
        )
        WtaButton(
            text = Strings.projectMoveShort,
            leadingIcon = Icons.AutoMirrored.Outlined.DriveFileMove,
            onClick = onMove,
            contentPadding = PaddingValues(horizontal = WtaSpacing.Small),
            enabled = count > 0 && !moving,
            size = WtaButtonSize.Small
        )
        WtaIconButton(
            onClick = onDelete,
            icon = Icons.Outlined.DeleteOutline,
            contentDescription = Strings.btnDelete,
            enabled = count > 0 && !moving,
            colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.size(40.dp)
        )
        if (outside > 0) {
            Text(
                text = Strings.projectOutsideResults.format(outside),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth().padding(vertical = WtaSpacing.Tiny)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HomeEmptyState(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier.padding(horizontal = 32.dp, vertical = WtaSpacing.ScreenVertical),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(232.dp),
            contentAlignment = Alignment.Center
        ) {
            WtaMorphingShape(
                startPolygon = MaterialShapes.Cookie9Sided,
                endPolygon = MaterialShapes.Sunny,
                color = colors.secondaryContainer,
                modifier = Modifier.size(164.dp)
            )
            Icon(
                imageVector = Icons.Outlined.AppShortcut,
                contentDescription = null,
                modifier = Modifier.size(56.dp),
                tint = colors.onSecondaryContainer
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = Strings.msgNoApps,
            style = MaterialTheme.typography.titleLargeEmphasized,
            color = colors.onSurface,
            textAlign = TextAlign.Center
        )
        if (LocalShowDescriptions.current) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = Strings.emptyStateHint,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HomeTitle() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        WtaIconPlate(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(30.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Apps,
                contentDescription = null,
                modifier = Modifier.size(17.dp),
                tint = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = Strings.myApps,
            style = MaterialTheme.typography.titleLargeEmphasized,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HomeSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    filtered: Boolean,
    onFilter: () -> Unit
) {
    val focus = remember { FocusRequester() }
    var autoFocus by rememberSaveable { mutableStateOf(true) }
    val keyboard = LocalSoftwareKeyboardController.current
    val measure = rememberTextMeasurer()
    val style = MaterialTheme.typography.bodyLarge
    val padding = with(LocalDensity.current) { 32.dp.roundToPx() }
    var width by remember { mutableIntStateOf(0) }
    val hint = remember(width, padding, style, measure, Strings.lang) {
        listOf(Strings.projectSearchHint, Strings.searchApps).firstOrNull {
            measure.measure(it, style, maxLines = 1).size.width + padding <= width
        } ?: Strings.search
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(end = WtaSpacing.Small),
        verticalAlignment = Alignment.CenterVertically
    ) {
        WtaIconButton(onClick = onClose, icon = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = Strings.back)
        WtaTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.weight(1f).focusRequester(focus).onSizeChanged { width = it.width },
            placeholder = hint,
            singleLine = true,
            textStyle = style,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            trailingIcon = if (query.isEmpty()) null else {
                {
                    WtaIconButton(
                        onClick = {
                            onQueryChange("")
                            focus.requestFocus()
                            keyboard?.show()
                        },
                        icon = Icons.Default.Close,
                        contentDescription = Strings.clearText
                    )
                }
            }
        )
        WtaIconButton(
            onClick = {
                keyboard?.hide()
                onFilter()
            },
            icon = Icons.Outlined.FilterList,
            contentDescription = Strings.projectFilters,
            tonal = filtered
        )
    }
    LaunchedEffect(focus) {
        if (autoFocus) {
            autoFocus = false
            focus.requestFocus()
        }
    }
}

private data class CreateActionItem(
    val label: String,
    val description: String,
    val advanced: Boolean,
    val type: AppType?,
    val onClick: () -> Unit
)

@Composable
private fun CreateAppSheet(items: List<CreateActionItem>, onDismiss: () -> Unit) {
    HomeActionSheet(Strings.createApp, onDismiss) { columns ->
        items.chunked(columns).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.CardGap)
            ) {
                row.forEach { item ->
                    CreateActionTile(
                        item = item,
                        onClick = {
                            onDismiss()
                            item.onClick()
                        },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
                if (row.size < columns) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CreateActionTile(
    item: CreateActionItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val accent = when (item.type) {
        AppType.WEB, AppType.MULTI_WEB, null -> colors.primary
        AppType.GALLERY, AppType.VIDEO -> colors.tertiary
        else -> colors.secondary
    }
    WtaCard(
        onClick = onClick,
        modifier = modifier,
        pressScale = 0.97f,
        contentPadding = PaddingValues(WtaSpacing.Medium)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
        ) {
            WtaIconPlate(
                containerColor = accent.copy(alpha = WtaAlpha.MutedContainer),
                modifier = Modifier.size(WtaSize.AvatarSmall)
            ) {
                val iconModifier = Modifier.size(WtaSize.Icon)
                if (item.type == null) {
                    WtaOfflinePackTypeIcon(iconModifier, accent)
                } else {
                    WtaAppTypeIcon(item.type, iconModifier, accent)
                }
            }
            Text(
                text = item.label,
                style = MaterialTheme.typography.titleSmallEmphasized,
                color = colors.onSurface
            )
        }
        if (LocalShowDescriptions.current) {
            Spacer(Modifier.height(WtaSpacing.ContentGap))
            Text(
                text = item.description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
    }
}
