package com.webtoapp.ui.screens

import com.webtoapp.ui.design.wtaFlingBehavior
import com.webtoapp.ui.design.wtaPageChange
import com.webtoapp.ui.design.WtaChangingIcon
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.webtoapp.core.apkbuilder.ApkBuilder
import com.webtoapp.core.host.HostRuntimePrefs
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.stats.projectHealth
import com.webtoapp.data.dao.WebAppSummary
import com.webtoapp.data.home.HomeProjects
import com.webtoapp.data.home.HomeSelection
import com.webtoapp.data.home.ProjectFilter
import com.webtoapp.data.home.inCategory
import com.webtoapp.data.home.sortedForHome
import com.webtoapp.data.home.toggleVisible
import com.webtoapp.ui.animation.ProjectLayoutTransition
import com.webtoapp.ui.animation.reorderLift
import com.webtoapp.ui.design.WtaDefaults
import com.webtoapp.ui.design.WtaExpandIn
import com.webtoapp.ui.design.WtaShrinkOut
import com.webtoapp.ui.theme.LocalAnimationSettings
import com.webtoapp.ui.design.WtaButton
import com.webtoapp.ui.design.WtaButtonSize
import com.webtoapp.ui.design.WtaButtonVariant
import com.webtoapp.data.home.HomeDragSlot
import com.webtoapp.data.home.stepCustomDrag
import com.webtoapp.data.model.AppCategory
import com.webtoapp.data.model.WebApp
import com.webtoapp.ui.components.CategoryEditorDialog
import com.webtoapp.ui.components.CategoryTabRow
import com.webtoapp.ui.components.LanguageSelectorButton
import com.webtoapp.ui.components.MoveToCategoryDialog
import com.webtoapp.ui.design.WtaFullEmptyState
import com.webtoapp.ui.design.WtaIconButton
import com.webtoapp.ui.design.WtaScreen
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.design.WtaTextField
import com.webtoapp.ui.design.progressMotionEnabled
import com.webtoapp.ui.design.rememberHapticClick
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.ThemeManager
import com.webtoapp.ui.viewmodel.MainViewModel
import com.webtoapp.ui.viewmodel.UiState
import java.util.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val HomeCreateButtonBottomSpace = 88.dp

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    snackbarHostState: SnackbarHostState,
    onCreateApp: () -> Unit,
    onCreateWidget: () -> Unit = {},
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
    onOpenBackup: () -> Unit,
    onOpenAbout: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenMore: () -> Unit = {},
    onOpenPlayStore: () -> Unit = {},
    onOpenFileManager: () -> Unit = {},
    onBuildApk: (WebApp) -> Unit = {},
    onSearchNavigate: (String, String) -> Unit = { _, _ -> },
) {
    val library by viewModel.webAppSummaries.collectAsStateWithLifecycle()
    val summaries = library.orEmpty()
    val deletion = viewModel.homeDeletion
    val deleteReview by deletion.review.collectAsStateWithLifecycle()
    val appListSort by viewModel.appListSort.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val selectedCategoryId by viewModel.selectedCategoryId.collectAsStateWithLifecycle()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val categoryNames = remember(categories) { categories.associate { it.id to it.name } }
    val sorted = remember(summaries, appListSort) { summaries.sortedForHome(appListSort) }
    var filter by rememberSaveable { mutableStateOf(ProjectFilter()) }
    var showFilters by rememberSaveable { mutableStateOf(false) }
    var reviewSelection by rememberSaveable { mutableStateOf(false) }
    var isSearchActive by rememberSaveable { mutableStateOf(searchQuery.isNotEmpty()) }
    var searchScope by rememberSaveable { mutableStateOf(SearchScope.ALL) }
    val pinyin = if (isSearchActive) rememberSearchPinyin() else null
    val index = rememberProjectIndex(sorted, categories, pinyin)
    val matches = remember(index, searchQuery) { index.search(searchQuery) }
    val projects = remember(matches, filter) { HomeProjects(matches, filter) }
    val hasCriteria = searchQuery.isNotBlank() || filter.active
    val listDrag = remember(selectedCategoryId) { HomeListDragState() }
    val positions = rememberSaveable { Bundle() }
    val (homeList, homeGrid) = key(selectedCategoryId) {
        val name = selectedCategoryId.toString()
        val saved = remember { positions.getIntArray(name) }
        val list = rememberLazyListState(saved?.get(0) ?: 0, saved?.get(1) ?: 0)
        val grid = rememberLazyGridState(saved?.get(2) ?: 0, saved?.get(3) ?: 0)
        DisposableEffect(list, grid) {
            onDispose {
                positions.putIntArray(name, intArrayOf(
                    list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset,
                    grid.firstVisibleItemIndex, grid.firstVisibleItemScrollOffset
                ))
            }
        }
        list to grid
    }
    val listState = if (!hasCriteria) homeList else key(searchQuery.trim(), filter, selectedCategoryId) { rememberLazyListState() }
    val gridState = if (!hasCriteria) homeGrid else key(searchQuery.trim(), filter, selectedCategoryId) { rememberLazyGridState() }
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

    val resetSearch = {
        searchQuery = ""
        filter = ProjectFilter()
    }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val closeSearch = {
        focusManager.clearFocus()
        keyboard?.hide()
        isSearchActive = false
        searchScope = SearchScope.ALL
        searchQuery = ""
    }
    BackHandler(enabled = isSearchActive, onBack = closeSearch)
    BackHandler(enabled = selecting && !isSearchActive) { selection = null }

    var showSortMenu by rememberSaveable { mutableStateOf(false) }
    var showCategories by rememberSaveable { mutableStateOf(false) }
    var actionAppId by rememberSaveable { mutableStateOf<Long?>(null) }
    val shareModel = androidx.lifecycle.viewmodel.compose.viewModel<HomeApkShareViewModel>()
    val appContext = LocalContext.current.applicationContext
    val sharedApkBuilder = remember(appContext) { lazy { ApkBuilder(appContext) } }
    var backupIds by rememberSaveable { mutableStateOf<LongArray?>(null) }
    var showToolbox by rememberSaveable { mutableStateOf(false) }
    var showFabMenu by rememberSaveable { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val homeThemeManager = remember { ThemeManager.getInstance(context) }
    val showListThumbnails by homeThemeManager.showListThumbnailsFlow.collectAsStateWithLifecycle(initialValue = false)
    val savedMode by homeThemeManager.homeViewModeFlow.collectAsStateWithLifecycle()
    var pendingMode by rememberSaveable { mutableStateOf<ThemeManager.HomeViewMode?>(null) }
    val homeViewMode = pendingMode ?: savedMode
    val isList = homeViewMode == ThemeManager.HomeViewMode.LIST
    val scrolled by remember(listState, gridState, isList) {
        derivedStateOf { if (isList) listState.firstVisibleItemIndex > 0 else gridState.firstVisibleItemIndex > 0 }
    }
    val animate = LocalAnimationSettings.current.enabled
    val scrollTop: () -> Unit = {
        scope.launch {
            if (isList) {
                if (animate) listState.animateScrollToItem(0) else listState.scrollToItem(0)
            } else {
                if (animate) gridState.animateScrollToItem(0) else gridState.scrollToItem(0)
            }
        }
        Unit
    }
    val addCategory: () -> Unit = {
        editingCategory = null
        showCategoryEditor = true
    }
    val toggleSelection: () -> Unit = {
        selection = if (selecting) null else longArrayOf()
    }
    LaunchedEffect(pendingMode) {
        val requested = pendingMode ?: return@LaunchedEffect
        homeThemeManager.setHomeViewMode(requested)
        snapshotFlow { savedMode }.first { it == requested }
        if (pendingMode == requested) pendingMode = null
    }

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

    fun toolGroups() = listOf(
        null to listOf(
            HomeTool(Strings.menuAgent, Icons.Rounded.SmartToy, onOpenAgent),
            HomeTool(Strings.menuAiSettings, Icons.Rounded.AutoAwesome, onOpenAiSettings)
        ),
        Strings.homeAppsPublishing to listOf(
            HomeTool(Strings.pluginsManageTitle, Icons.Rounded.Extension, onOpenPlugins),
            HomeTool(Strings.menuAppModifier, Icons.Rounded.AppShortcut, onOpenAppModifier),
            HomeTool(Strings.menuStats, Icons.Rounded.Analytics, onOpenStats),
            HomeTool(Strings.menuGooglePlay, Icons.Rounded.Shop, onOpenPlayStore)
        ),
        Strings.homeBrowserRuntime to buildList {
            add(HomeTool(Strings.menuBrowserKernel, Icons.Rounded.Public, onOpenBrowserKernel))
            add(HomeTool(Strings.menuHostsAdBlock, Icons.Rounded.Shield, onOpenHostsAdBlock))
            if (advancedFeatures) {
                add(HomeTool(Strings.menuRuntimeDeps, Icons.Rounded.Memory, onOpenRuntimeDeps))
                add(HomeTool(Strings.menuPortManager, Icons.Rounded.Router, onOpenPortManager))
                add(HomeTool(Strings.menuLinuxEnvironment, Icons.Rounded.Terminal, onOpenLinuxEnvironment))
            }
        },
        Strings.homeDataSettings to listOf(
            HomeTool(Strings.menuFileManager, Icons.Rounded.Folder, onOpenFileManager),
            HomeTool(Strings.dataBackupTitle, Icons.Rounded.Backup, onOpenBackup),
            HomeTool(Strings.multiWebAppearance, Icons.Rounded.Palette, onOpenSettings),
            HomeTool(Strings.menuAbout, Icons.Rounded.Info, onOpenAbout)
        )
    )

    fun create(route: CreateRoute) {
        when (route) {
            CreateRoute.Web -> onCreateApp()
            CreateRoute.MultiWeb -> onCreateMultiWebApp()
            CreateRoute.Offline -> onCreateOfflinePack()
            CreateRoute.Html -> onCreateHtmlApp()
            CreateRoute.Frontend -> onCreateFrontendApp()
            CreateRoute.Gallery -> onCreateGalleryApp()
            CreateRoute.Widget -> onCreateWidget()
            CreateRoute.Php -> onCreatePhpApp()
            CreateRoute.WordPress -> onCreateWordPressApp()
            CreateRoute.Node -> onCreateNodeJsApp()
            CreateRoute.Python -> onCreatePythonApp()
            CreateRoute.Go -> onCreateGoApp()
        }
    }

    val showLibrary = summaries.isNotEmpty() && !selecting && !isSearchActive
    val projectInsets = PaddingValues(
        start = WtaSpacing.ScreenHorizontal,
        end = WtaSpacing.ScreenHorizontal,
        top = WtaSpacing.Small,
        bottom = if (showLibrary) HomeCreateButtonBottomSpace else WtaSpacing.Small
    )
    WtaScreen(
        title = Strings.myApps,
        titleContent = {
            HomeToolbar(
                searching = isSearchActive,
                search = {
                    HomeSearchField(
                        active = isSearchActive,
                        query = searchQuery,
                        onQueryChange = { if (isSearchActive) searchQuery = it },
                        onClose = closeSearch,
                        filtered = filter.active,
                        appsOnly = selecting || searchScope == SearchScope.APPS,
                        onSubmit = { saveSearchQuery(context, searchQuery) },
                        onFilter = {
                            searchScope = SearchScope.APPS
                            showFilters = true
                        }
                    )
                }
            ) {
                LanguageSelectorButton(
                    buttonSize = 40.dp,
                    onLanguageChanged = {
                        scope.launch {
                            snackbarHostState.showSnackbar(Strings.msgLanguageChanged)
                        }
                    }
                )

                val modeLabel = if (homeViewMode == ThemeManager.HomeViewMode.GRID) Strings.homeViewList else Strings.homeViewGrid
                HomeHint(modeLabel, !isSearchActive && listDrag.id == null) {
                    IconButton(
                        enabled = !isSearchActive && listDrag.id == null,
                        shapes = IconButtonDefaults.shapes(),
                        onClick = {
                            val next = if ((pendingMode ?: savedMode) == ThemeManager.HomeViewMode.LIST) {
                                ThemeManager.HomeViewMode.GRID
                            } else {
                                ThemeManager.HomeViewMode.LIST
                            }
                            if (apps.isNotEmpty() && next != homeViewMode) {
                                val listIndex = listState.firstVisibleItemIndex.coerceAtMost(apps.lastIndex)
                                val gridIndex = gridState.firstVisibleItemIndex.coerceAtMost(apps.lastIndex)
                                val gridItems = gridState.layoutInfo.visibleItemsInfo
                                val firstRow = gridItems.firstOrNull { it.index == gridIndex }?.row
                                val aligned = listIndex == gridIndex || firstRow != null &&
                                    gridItems.any { it.index == listIndex && it.row == firstRow }
                                if (!aligned) {
                                    if (next == ThemeManager.HomeViewMode.GRID) gridState.requestScrollToItem(listIndex)
                                    else listState.requestScrollToItem(gridIndex)
                                }
                            }
                            pendingMode = next
                        },
                        modifier = Modifier.size(40.dp)
                    ) {
                        WtaChangingIcon(
                            if (homeViewMode == ThemeManager.HomeViewMode.GRID) Icons.AutoMirrored.Outlined.ViewList
                            else Icons.Outlined.GridView,
                            modeLabel, 22.dp
                        )
                    }
                }
                HomeActionIcon(
                    enabled = !isSearchActive,
                    onClick = { isSearchActive = true },
                    icon = Icons.Outlined.Search,
                    label = Strings.search,
                    modifier = Modifier.size(40.dp)
                )
                HomeActionIcon(
                    enabled = !isSearchActive,
                    onClick = { showToolbox = true },
                    icon = Icons.Outlined.HomeRepairService,
                    label = Strings.homeToolbox,
                    modifier = Modifier.size(40.dp)
                )
            }
        },
        snackbarHostState = snackbarHostState,
        floatingActionButtonPosition = if (showLibrary) FabPosition.Center else FabPosition.End,
        floatingActionButton = {
            if (showLibrary) {
                HomeLibraryBar(
                    sort = appListSort,
                    filtered = filter.active,
                    scrolled = scrolled,
                    enabled = listDrag.id == null,
                    onTop = scrollTop,
                    onSort = { showSortMenu = true },
                    onFilter = { showFilters = true },
                    onSelect = toggleSelection,
                    onCreate = { showFabMenu = true }
                )
            }
            val visible = library?.isEmpty() == true && !selecting && !isSearchActive
            val motion = MaterialTheme.motionScheme
            val createAppLabel = Strings.createApp
            AnimatedVisibility(
                visible = visible,
                enter = scaleIn(motion.fastSpatialSpec(), initialScale = 0.86f) + fadeIn(motion.fastEffectsSpec()),
                exit = scaleOut(motion.fastSpatialSpec(), targetScale = 0.86f) + fadeOut(motion.fastEffectsSpec()),
                modifier = if (visible) Modifier else Modifier.clearAndSetSemantics {}
            ) {
                val create = rememberHapticClick { showFabMenu = true }
                ExtendedFloatingActionButton(
                    onClick = { if (visible) create() },
                    modifier = Modifier.semantics { contentDescription = createAppLabel },
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text(createAppLabel, style = MaterialTheme.typography.labelLargeEmphasized) },
                    containerColor = WtaDefaults.primaryActionContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .wtaPageChange(isSearchActive && !selecting)
        ) {

            val libraryMotion = Modifier.wtaPageChange(
                selectedCategoryId to (isSearchActive && searchScope == SearchScope.APPS),
                if (isSearchActive) searchScope.ordinal else 0
            )
            if (isSearchActive && !selecting) {
                GlobalSearchContent(
                    query = searchQuery,
                    scope = searchScope,
                    onQuery = { searchQuery = it },
                    onScope = { searchScope = it },
                    appMatches = matches,
                    advanced = advancedFeatures,
                    tools = toolGroups().flatMap { it.second },
                    pinyin = pinyin,
                    viewModel = viewModel,
                    onPreview = onPreviewApp,
                    onNavigate = onSearchNavigate,
                    onCreate = ::create,
                    onCreateMenu = { showFabMenu = true }
                )
                if (searchScope != SearchScope.APPS) return@Column
            }

            CategoryTabRow(
                categories = categories,
                selectedCategoryId = selectedCategoryId,
                onCategorySelected = viewModel::selectCategory,
                onAddCategory = addCategory,
                onEditCategory = { category ->
                    editingCategory = category
                    showCategoryEditor = true
                },
                onDeleteCategory = { viewModel.deleteCategory(it) },
                onMoveCategory = { category, delta -> viewModel.moveCategory(category, delta) },
                counts = projects.counts,
                trailingContent = {
                    if (categories.isNotEmpty()) {
                        WtaIconButton(
                            onClick = {
                                keyboard?.hide()
                                showCategories = true
                            },
                            icon = Icons.Outlined.ExpandMore,
                            contentDescription = Strings.selectCategory
                        )
                    }
                    if (isSearchActive || selecting) {
                        WtaIconButton(
                            onClick = {
                                keyboard?.hide()
                                showSortMenu = true
                            },
                            icon = Icons.AutoMirrored.Outlined.Sort,
                            contentDescription = Strings.appListSort
                        )
                        WtaIconButton(
                            onClick = toggleSelection,
                            icon = if (selecting) Icons.Outlined.Close else Icons.Outlined.LibraryAddCheck,
                            contentDescription = if (selecting) Strings.btnCancel else Strings.selectProjects,
                            enabled = selecting || summaries.isNotEmpty(),
                            tonal = selecting
                        )
                    }
                }
            )

            HomeActiveFilters(filter) { filter = it }

            AnimatedVisibility(
                visible = selecting,
                enter = WtaExpandIn,
                exit = WtaShrinkOut,
                label = "homeSelection"
            ) {
                HomeSelectionBar(
                    count = picked.apps.size,
                    outside = picked.outside.size,
                    onReview = { reviewSelection = true },
                    onDelete = { deletion.review(picked) },
                    onBackup = { backupIds = picked.apps.map { it.id }.toLongArray() },
                    visible = apps.size,
                    allSelected = picked.allVisibleSelected,
                    moving = moving || !selecting,
                    toggleVisible = { selection = selectedIds.toggleVisible(apps).toLongArray() },
                    onMove = { moveIds = picked.apps.map { it.id }.toLongArray() }
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(weight = 1f, fill = true)
                    .then(libraryMotion)
                    .imePadding()
            ) {
                if (library == null) return@Box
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
                    )
                } else {

                    val listContext = LocalContext.current
                    val sharedExporter = remember { com.webtoapp.core.export.AppExporter(listContext) }
                    val sharedScope = rememberCoroutineScope()

                    val healthMonitor: com.webtoapp.core.stats.AppHealthMonitor? = remember {
                        try { org.koin.java.KoinJavaComponent.get(com.webtoapp.core.stats.AppHealthMonitor::class.java) }
                        catch (e: Exception) { null }
                    }
                    val sites = healthMonitor?.homeSites?.collectAsStateWithLifecycle(initialValue = emptyList())?.value.orEmpty()
                    val healthMap = remember(sites) {
                        sites.groupBy { it.key.appId }.mapValues { it.value.projectHealth() }
                    }
                    val healthTargets = remember(sites) { sites.associate { it.key to it.target } }
                    val lifecycle = LocalLifecycleOwner.current.lifecycle
                    LaunchedEffect(healthTargets, healthMonitor, lifecycle) {
                        if (healthMonitor != null && healthTargets.isNotEmpty()) {
                            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                                delay(800)
                                healthMonitor.checkHomeUrls(healthTargets)
                            }
                        }
                    }

                    val thumbnails = rememberHomeThumbnails(
                        enabled = showListThumbnails && isList && !selecting,
                        context = listContext.applicationContext,
                        getApp = viewModel::getWebApp
                    )

                    fun openOrSelect(app: WebAppSummary) {
                        if (selecting) {
                            selection = selectedIds.toggleVisible(listOf(app)).toLongArray()
                        } else {
                            if (isSearchActive) saveSearchQuery(context, searchQuery)
                            onPreviewApp(app)
                        }
                    }

                    fun openProject(id: Long, open: (WebApp) -> Unit) {
                        scope.launch {
                            val project = viewModel.getWebApp(id)
                            if (project == null) snackbarHostState.showSnackbar(Strings.appNotFound)
                            else open(project)
                        }
                    }

                    fun actionsFor(app: WebAppSummary): HomeAppActions = HomeAppActions(
                        onPreview = { onPreviewApp(app) },
                        onEdit = { openProject(app.id, onEditApp) },
                        onEditCore = { openProject(app.id, onEditAppCore) },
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
                        onBuildApk = { openProject(app.id, onBuildApk) },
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
                            val details by key(app.id, app.updatedAt, Strings.lang) {
                                produceState(emptyList<Pair<String, String>>()) {
                                    if (app.appType.requiresProcessExec) {
                                        value = withContext(Dispatchers.IO) {
                                            viewModel.getWebApp(app.id)?.let {
                                                resolveAppPreviewSpec(listContext.applicationContext, it).details
                                            }.orEmpty()
                                        }
                                    }
                                }
                            }
                            HomeProjectSheet(
                                app = app,
                                details = listOfNotNull(
                                    categoryNames[app.categoryId]?.let { Strings.category to it }
                                ) + details,
                                actions = actionsFor(app),
                                health = healthMap[id],
                                onDismiss = { actionAppId = null }
                            )
                        }
                    }

                    val latestApps = rememberUpdatedState(apps)
                    val haptic = LocalHapticFeedback.current
                    val feedback by rememberUpdatedState(LocalAnimationSettings.current.hapticsEnabled)
                    val settle by rememberUpdatedState(MaterialTheme.motionScheme.defaultSpatialSpec<Float>())
                    val density = LocalDensity.current
                    val displayedApps = listDrag.order ?: apps

                    fun stepDrag() {
                        val id = listDrag.id ?: return
                        val current = listDrag.order ?: return
                        val visible = listState.layoutInfo.visibleItemsInfo
                        val row = visible.firstOrNull { it.key == id } ?: return
                        if (current.getOrNull(row.index)?.id != id) return
                        val next = if (listDrag.dy > 0f) row.index + 1 else row.index - 1
                        val other = visible.firstOrNull { it.index == next } ?: return
                        if (current.getOrNull(next)?.id != other.key) return
                        val step = stepCustomDrag(
                            order = current,
                            dragged = HomeDragSlot(row.index, row.offset, row.size),
                            neighbor = HomeDragSlot(other.index, other.offset, other.size),
                            dragDy = listDrag.dy
                        ) ?: return
                        listDrag.order = step.order
                        listDrag.dy = step.dragDy
                        if (feedback) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }

                    LaunchedEffect(apps, listDrag.id) {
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

                    val currentStep by rememberUpdatedState { stepDrag() }
                    LaunchedEffect(listDrag.tracking, listState, density) {
                        if (!listDrag.tracking) return@LaunchedEffect
                        val edge = with(density) { 56.dp.toPx() }
                        val maxSpeed = with(density) { 820.dp.toPx() }
                        var previous = withFrameNanos { it }
                        while (isActive && listDrag.tracking) {
                            val now = withFrameNanos { it }
                            if (!listDrag.moved) {
                                previous = now
                                continue
                            }
                            val elapsed = (now - previous).coerceAtMost(32_000_000L) / 1_000_000_000f
                            previous = now
                            val info = listState.layoutInfo
                            val row = info.visibleItemsInfo.firstOrNull { it.key == listDrag.id } ?: continue
                            val top = row.offset + listDrag.dy
                            val bottom = top + row.size
                            val start = info.viewportStartOffset + edge
                            val end = info.viewportEndOffset - edge
                            val amount = when {
                                top < start -> top - start
                                bottom > end -> bottom - end
                                else -> continue
                            }
                            val ratio = (amount / edge).coerceIn(-1f, 1f)
                            val consumed = listState.scrollBy(maxSpeed * ratio * abs(ratio) * elapsed)
                            if (consumed != 0f && listDrag.tracking) {
                                listDrag.dy += consumed
                                currentStep()
                            }
                        }
                    }

                    ProjectLayoutTransition(homeViewMode) { layout ->
                        val motion = MaterialTheme.motionScheme
                        val fade = motion.fastEffectsSpec<Float>()
                        val placement = motion.defaultSpatialSpec<IntOffset>()
                        if (layout == ThemeManager.HomeViewMode.GRID) {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 150.dp),
                                state = gridState,
                                flingBehavior = wtaFlingBehavior(),
                                contentPadding = projectInsets,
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
                                        category = categoryNames[app.categoryId],
                                        showFeatures = hasCriteria,
                                        onMore = { actionAppId = app.id },
                                        healthStatus = healthMap[app.id],
                                        modifier = Modifier.fillMaxWidth().animateItem(fade, placement, fade)
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                state = listState,
                                flingBehavior = wtaFlingBehavior(),
                                userScrollEnabled = listDrag.id == null,
                                contentPadding = projectInsets,
                                verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                            ) {
                                itemsIndexed(
                                    displayedApps,
                                    key = { _, app -> app.id },
                                    contentType = { _, _ -> "AppCard" }
                                ) { index, app ->
                                    val scope = sharedScope
                                    val thumbnail = thumbnails?.thumbnail(app)
                                    val currentApp by rememberUpdatedState(app)
                                    val dismissState = rememberSwipeToDismissBoxState(
                                        confirmValueChange = { value ->
                                            if (value == SwipeToDismissBoxValue.EndToStart) {
                                                deletion.review(currentApp)
                                                false
                                            } else false
                                        }
                                    )

                                    val dragged = app.id == listDrag.id
                                    val reorderHandle = Modifier.homeReorderDrag(
                                        enabled = reorderEnabled &&
                                            (listDrag.id == null || listDrag.id == app.id),
                                        onStart = {
                                            if (!listDrag.tracking) {
                                                listDrag.settleJob?.cancel()
                                                if (feedback) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                val visible = listDrag.order ?: latestApps.value
                                                listDrag.order = visible
                                                if (listDrag.id != app.id) listDrag.dy = 0f
                                                listDrag.id = app.id
                                                listDrag.moved = false
                                                listDrag.tracking = true
                                            }
                                        },
                                        onDrag = { delta ->
                                            if (listDrag.id == app.id) {
                                                listDrag.dy += delta
                                                if (abs(listDrag.dy) >= with(density) { 4.dp.toPx() }) listDrag.moved = true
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
                                                    val ids = finalOrder.map { it.id }
                                                    viewModel.switchToCustomOrder(ids)
                                                }
                                                listDrag.settleJob = scope.launch {
                                                    val anim = Animatable(listDrag.dy)
                                                    anim.animateTo(
                                                        targetValue = 0f,
                                                        animationSpec = settle,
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
                                    )
                                    SwipeToDismissBox(
                                        modifier = Modifier
                                            .animateItem(fade, placement.takeUnless { dragged }, fade)
                                            .reorderLift(raised = dragged && listDrag.tracking, foreground = dragged) {
                                                if (dragged) listDrag.dy else 0f
                                            },
                                        state = dismissState,
                                        backgroundContent = {
                                            val reveal by remember(dismissState, density) {
                                                val distance = with(density) { 56.dp.toPx() }
                                                derivedStateOf {
                                                    if (dismissState.dismissDirection == SwipeToDismissBoxValue.Settled) {
                                                        0f
                                                    } else {
                                                        (abs(dismissState.requireOffset()) / distance).coerceIn(0f, 1f)
                                                    }
                                                }
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .graphicsLayer { alpha = reveal }
                                                    .clip(MaterialTheme.shapes.extraLarge)
                                                    .background(MaterialTheme.colorScheme.errorContainer)
                                                    .padding(end = 24.dp),
                                                contentAlignment = Alignment.CenterEnd
                                            ) {
                                                Icon(
                                                    Icons.Outlined.DeleteOutline,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                                    modifier = Modifier.size(28.dp).graphicsLayer {
                                                        scaleX = 0.7f + 0.3f * reveal
                                                        scaleY = scaleX
                                                    }
                                                )
                                            }
                                        },
                                        enableDismissFromStartToEnd = false,
                                        enableDismissFromEndToStart = !selecting && listDrag.id == null
                                    ) {
                                        AppCard(
                                            app = app,
                                            onClick = { openOrSelect(app) },
                                            checked = if (selecting) app.id in selectedIds else null,
                                            category = categoryNames[app.categoryId],
                                            showFeatures = hasCriteria,
                                            onMore = { actionAppId = app.id },
                                            onEdit = { openProject(app.id, onEditAppCore) },
                                            healthStatus = healthMap[app.id],
                                            reorderHandle = reorderHandle,
                                            thumbnail = thumbnail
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

    HomeOverlay({ showToolbox }) {
        val groups = toolGroups()
        HomeActionSheet(Strings.homeToolbox, onDismiss = { showToolbox = false }) { columns, runAction ->
            groups.forEach { (title, tools) ->
                HomeToolGroup(tools, columns, runAction, title)
            }
        }
    }

    HomeOverlay({ showFabMenu }) {
        CreateAppSheet(
            advanced = advancedFeatures,
            onDismiss = { showFabMenu = false },
            onOpenRuntimeDeps = onOpenRuntimeDeps,
            onSelect = ::create
        )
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

    HomeOverlay({ showCategoryEditor }) {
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

    HomeOverlay({ showCategoryManager }) {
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

    HomeOverlay({ showCategories }) {
        HomeCategorySheet(
            categories = categories,
            selectedId = selectedCategoryId,
            counts = projects.counts,
            onSelect = viewModel::selectCategory,
            onAdd = addCategory,
            onManage = { showCategoryManager = true },
            onDismiss = { showCategories = false }
        )
    }

    HomeOverlay({ showSortMenu }) {
        HomeSortSheet(
            sort = appListSort,
            canReorder = isList && reorderEnabled && apps.size > 1,
            onSelect = {
                if (it != appListSort) {
                    listDrag.clear()
                    viewModel.setAppListSort(it)
                    listState.requestScrollToItem(0)
                    gridState.requestScrollToItem(0)
                }
            },
            onDismiss = { showSortMenu = false }
        )
    }

    HomeOverlay({ showFilters }) {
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

}

@Composable
private fun HomeOverlay(visible: () -> Boolean, content: @Composable () -> Unit) {
    if (visible()) content()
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
            variant = WtaButtonVariant.Outlined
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
    val typography = MaterialTheme.typography
    val motion = MaterialTheme.motionScheme
    val animate = progressMotionEnabled()
    val entrance = remember { MutableTransitionState(!animate).apply { targetState = true } }
    val offset = with(LocalDensity.current) { WtaSpacing.Medium.roundToPx() }
    AnimatedVisibility(
        visibleState = entrance,
        modifier = modifier,
        enter = fadeIn(motion.defaultEffectsSpec()) +
            slideInVertically(motion.defaultSpatialSpec()) { offset },
        label = "homeEmptyEntrance"
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 416.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = WtaSpacing.ExtraLarge, vertical = WtaSpacing.ScreenVertical),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = Strings.homeFirstApp,
                modifier = Modifier.semantics { heading() },
                style = typography.headlineSmallEmphasized.copy(lineBreak = LineBreak.Heading),
                color = colors.onSurface,
                textAlign = TextAlign.Center
            )
            if (LocalShowDescriptions.current) {
                Spacer(Modifier.height(WtaSpacing.ContentGap))
                Text(
                    text = Strings.emptyStateHint,
                    style = typography.bodyLarge.copy(lineBreak = LineBreak.Heading),
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HomeToolbar(
    searching: Boolean,
    search: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit
) {
    val motion = MaterialTheme.motionScheme
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    AnimatedContent(
        targetState = searching,
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.CenterStart,
        transitionSpec = {
            val sign = if (targetState) direction else -direction
            val enter = slideInHorizontally(motion.fastSpatialSpec()) { sign * it / 14 } +
                fadeIn(motion.fastEffectsSpec())
            val exit = slideOutHorizontally(motion.fastSpatialSpec()) { -sign * it / 14 } +
                fadeOut(motion.fastEffectsSpec())
            (enter togetherWith exit).using(null)
        },
        label = "homeToolbar"
    ) { showSearch ->
        val layer = if (showSearch == searching) Modifier else Modifier.clearAndSetSemantics {}
        Row(modifier = layer.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (showSearch) {
                search()
            } else {
                Text(
                    text = Strings.myApps,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                actions()
            }
        }
    }
}

@Composable
private fun HomeSearchField(
    active: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    filtered: Boolean,
    appsOnly: Boolean,
    onSubmit: () -> Unit,
    onFilter: () -> Unit
) {
    val focus = remember { FocusRequester() }
    var autoFocus by rememberSaveable { mutableStateOf(true) }
    val keyboard = LocalSoftwareKeyboardController.current
    val measure = rememberTextMeasurer()
    val style = MaterialTheme.typography.bodyLarge
    val padding = with(LocalDensity.current) { 32.dp.roundToPx() }
    var width by remember { mutableIntStateOf(0) }
    val hint = remember(width, padding, style, measure, Strings.lang, appsOnly) {
        val hints = if (appsOnly) listOf(Strings.projectSearchHint, Strings.searchApps) else listOf(Strings.globalSearchHint)
        hints.firstOrNull {
            measure.measure(it, style, maxLines = 1).size.width + padding <= width
        } ?: Strings.search
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(end = WtaSpacing.Small),
        verticalAlignment = Alignment.CenterVertically
    ) {
        WtaIconButton(enabled = active, onClick = onClose, icon = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = Strings.back)
        WtaTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.weight(1f).focusRequester(focus).onSizeChanged { width = it.width },
            enabled = active,
            placeholder = hint,
            singleLine = true,
            textStyle = style,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                keyboard?.hide()
                onSubmit()
            }),
            trailingIcon = if (query.isEmpty()) null else {
                {
                    WtaIconButton(
                        enabled = active,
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
            enabled = active,
            onClick = {
                keyboard?.hide()
                onFilter()
            },
            icon = Icons.Outlined.FilterList,
            contentDescription = Strings.projectFilters,
            tonal = filtered
        )
    }
    LaunchedEffect(focus, active) {
        if (!active) {
            autoFocus = true
        } else if (autoFocus) {
            autoFocus = false
            focus.requestFocus()
        }
    }
}
