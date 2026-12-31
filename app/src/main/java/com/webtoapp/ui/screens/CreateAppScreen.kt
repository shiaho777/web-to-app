package com.webtoapp.ui.screens

import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import com.webtoapp.data.model.withNotificationAccess
import com.webtoapp.data.model.withSmartNotifications
import com.webtoapp.data.model.withoutLegacyNotifications
import com.webtoapp.data.model.awakeMode
import com.webtoapp.data.model.withAwakeMode
import com.webtoapp.core.kernel.selectBrowser
import com.webtoapp.core.kernel.KernelFlavor
import com.webtoapp.data.model.needsNotificationService
import com.webtoapp.data.model.supportsNotificationDiscovery
import com.webtoapp.data.model.featurePermissionReasons

import com.webtoapp.data.model.WebViewConfig

import com.webtoapp.data.model.AutoStartConfig

import androidx.lifecycle.compose.collectAsStateWithLifecycle

import android.net.Uri
import java.io.File
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import com.webtoapp.ui.animation.projectCardBounds
import com.webtoapp.ui.animation.projectIconBounds
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.ui.animation.WtaPersistentExpandedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListPrefetchScope
import androidx.compose.foundation.lazy.LazyListPrefetchStrategy
import androidx.compose.foundation.lazy.layout.NestedPrefetchScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.*
import com.webtoapp.ui.components.ActivationCodeCard
import com.webtoapp.ui.components.AppNameTextField
import com.webtoapp.ui.design.WtaLoadingIndicator
import com.webtoapp.ui.components.AutoStartCard
import com.webtoapp.ui.components.BgmCard
import com.webtoapp.ui.components.*
import com.webtoapp.ui.viewmodel.EditState
import com.webtoapp.ui.viewmodel.hasPreviewableContent
import com.webtoapp.ui.viewmodel.MainViewModel
import com.webtoapp.ui.viewmodel.UiState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import android.content.Context
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import com.webtoapp.ui.viewmodel.EditControls
import com.webtoapp.ui.viewmodel.editorWebUrl
import com.webtoapp.util.FaviconFetcher
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.Color
import com.webtoapp.ui.design.*
import com.webtoapp.ui.design.WtaExpandIn
import com.webtoapp.ui.design.WtaShrinkOut
import com.webtoapp.core.pwa.PwaAnalysisResult
import com.webtoapp.core.pwa.PwaAnalysisState
import com.webtoapp.core.pwa.PwaDataSource

@Composable
private fun EditorSectionHeader(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLargeEmphasized,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(top = WtaSpacing.ScreenVertical, start = WtaSpacing.Small)
    )
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private object EditorCardPrefetch : LazyListPrefetchStrategy {
    override fun LazyListPrefetchScope.onScroll(delta: Float, layoutInfo: LazyListLayoutInfo) = Unit
    override fun LazyListPrefetchScope.onVisibleItemsUpdated(layoutInfo: LazyListLayoutInfo) = Unit
    override fun NestedPrefetchScope.onNestedPrefetch(firstVisibleItemIndex: Int) = Unit
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun CreateAppScreen(
    viewModel: MainViewModel,
    isEdit: Boolean,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    onPreview: (Context, Long) -> Unit,
    onOpenBrowserKernel: () -> Unit,
    initialSettingKey: String? = null
) {
    val context = LocalContext.current
    val editState by viewModel.editState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val controls by viewModel.editControls.collectAsStateWithLifecycle()
    val preparing by viewModel.preparingEdit.collectAsStateWithLifecycle()
    val previewId by viewModel.previewId.collectAsStateWithLifecycle()
    val current by viewModel.currentApp.collectAsStateWithLifecycle()
    val saving = uiState == UiState.Loading
    val busy = saving || preparing || previewId != null
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState(prefetchStrategy = EditorCardPrefetch)
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val commonProject = current?.takeUnless { it.appType == AppType.WEB }
    val previewIssue = commonProject?.let { commonPreviewIssue(it) }
    var findSettings by rememberSaveable { mutableStateOf(false) }
    var reviewChanges by remember { mutableStateOf(false) }
    val searching = findSettings || searchQuery.isNotBlank()
    val language = Strings.lang
    val appType = editState.appType
    val iconDiscovery = if (appType == AppType.WEB) {
        val address = editState.url
        val source = remember(address) { editorWebUrl(address)?.let(FaviconFetcher::website) }
        rememberAppIconDiscovery(source, editState.savedIconPath ?: editState.iconUri?.toString(), !isEdit) { path ->
            viewModel.updateEditState {
                if (url != address) this else copy(iconUri = null, savedIconPath = path)
            }
        }
    } else null
    val canSelectBrowser = appType.usesWebView && com.webtoapp.core.engine.EngineType.GECKOVIEW.supported &&
        editState.apkExportConfig.engineType != com.webtoapp.core.shell.GodotAndroidRuntime.engineType
    val launch = editState.webViewConfig.browserLaunch
    val external = appType == AppType.WEB && launch.external
    val search = remember(language, appType, canSelectBrowser, launch.mode) {
        lazy(LazyThreadSafetyMode.NONE) { EditorSettingsSearch(editorSettingsCatalog(appType, canSelectBrowser, launch.mode)) }
    }
    var selection by remember { mutableStateOf<EditorSearchSelection?>(null) }
    var exportExpanded by rememberSaveable { mutableStateOf(false) }
    var exportHeaderHeight by remember { mutableIntStateOf(0) }
    val hasError = uiState is UiState.Error
    val normalizesUrl = remember(appType, editState.url) {
        appType == AppType.WEB && editorWebUrl(editState.url)?.let { it != editState.url } == true
    }

    fun closeSearch() {
        findSettings = false
        searchQuery = ""
        focusManager.clearFocus()
        keyboard?.hide()
    }

    fun revealSetting(setting: EditorSetting) {
        if (!setting.card.isVisible(appType, external)) return
        if (setting.card == EditorConfigCard.EXPORT) exportExpanded = true
        listState.requestScrollToItem(setting.card.listIndex(appType, hasError, external))
        selection = EditorSearchSelection(setting)
        closeSearch()
    }

    fun selectSetting(setting: EditorSetting) {
        if (searching) revealSetting(setting)
    }

    var pendingSetting by rememberSaveable { mutableStateOf(initialSettingKey) }
    LaunchedEffect(pendingSetting) {
        val target = pendingSetting ?: return@LaunchedEffect
        pendingSetting = null
        editorSettingsCatalog(appType, canSelectBrowser, launch.mode).firstOrNull { it.key == target }?.let(::revealSetting)
    }

    fun submitSearch() {
        val result = if (searchQuery.isNotBlank()) search.value.find(searchQuery).singleOrNull() else null
        if (result != null) selectSetting(result) else {
            focusManager.clearFocus()
            keyboard?.hide()
        }
    }

    fun jump(section: EditorConfigSection) {
        closeSearch()
        selection = null
        val index = section.headerIndex(appType, hasError, external)
        if (section == EditorConfigSection.EXPORT) exportExpanded = true
        listState.requestScrollToItem(index)
    }

    LaunchedEffect(selection) {
        selection?.reveal?.followAnchors()
    }

    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
    var showProgress by remember { mutableStateOf(false) }
    LaunchedEffect(busy) {
        if (busy) delay(350)
        showProgress = busy
    }
    LaunchedEffect(previewId) {
        val id = previewId ?: return@LaunchedEffect
        val failure = lifecycle.withResumed {
            if (viewModel.consumePreview(id)) {
                try {
                    onPreview(context, id)
                    null
                } catch (e: android.content.ActivityNotFoundException) {
                    Strings.previewStartupFailedBadge
                } catch (e: SecurityException) {
                    Strings.previewStartupFailedBadge
                }
            } else null
        }
        if (failure != null) snackbarHostState.showSnackbar(failure)
    }
    LaunchedEffect(uiState) {
        when (uiState) {
            is UiState.Success -> lifecycle.withResumed { onSaved() }
            is UiState.Error -> {
                selection = null
                closeSearch()
                listState.scrollToItem(0)
            }
            else -> Unit
        }
    }

    fun leaveEditor() {
        when {
            busy -> Unit
            searching -> closeSearch()
            controls.changed -> showDiscardDialog = true
            else -> onBack()
        }
    }

    BackHandler(enabled = busy || searching || controls.changed, onBack = ::leaveEditor)

    val splashImagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            viewModel.handleSplashMediaSelected(it, SplashType.IMAGE)
        }
    }

    val splashVideoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            viewModel.handleSplashMediaSelected(it, SplashType.VIDEO)
        }
    }

    fun save(preview: Boolean) {
        if (busy) return
        focusManager.clearFocus()
        keyboard?.hide()
        if (hasError) {
            selection = null
            listState.requestScrollToItem(0)
        }
        if (preview) viewModel.requestPreview() else viewModel.saveApp()
    }

    EditorFrame(
        title = when {
            commonProject != null -> Strings.editCommonConfig
            isEdit || current != null -> Strings.editApp
            else -> Strings.createApp
        },
        subtitle = current?.let { editState.name.ifBlank { it.name } },
        snackbarHostState = snackbarHostState,
        onBack = ::leaveEditor,
        actions = {
            if (!searching) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = commonProject != null && controls.changed,
                    enter = WtaExpandIn,
                    exit = WtaShrinkOut
                ) {
                    WtaIconButton(
                        onClick = { closeSearch(); reviewChanges = true },
                        icon = Icons.AutoMirrored.Outlined.FactCheck,
                        contentDescription = Strings.unsavedChangesTitle,
                        enabled = !busy,
                        tonal = true
                    )
                }
                WtaIconButton({ findSettings = true }, Icons.Outlined.Search, Strings.editorSearchPlaceholder)
                ConfigTemplateMenuButton(
                    config = editState.webViewConfig,
                    snackbarHostState = snackbarHostState,
                    onApplyConfig = { templateConfig ->
                        viewModel.updateEditState { copy(webViewConfig = templateConfig) }
                    }
                )
            }
        },
        titleContent = if (searching) {
            { CommonSearchField(searchQuery, { searchQuery = it }, ::submitSearch) }
        } else null,
        sections = {
            if (!searching) CommonSectionBar(listState, ::jump)
        },
        bottomBar = { floatingColor ->
            val motion = MaterialTheme.motionScheme
            AnimatedVisibility(
                visible = !searching,
                enter = slideInVertically(motion.fastSpatialSpec()) { it / 3 } + fadeIn(motion.fastEffectsSpec()),
                exit = slideOutVertically(motion.fastSpatialSpec()) { it / 3 } + fadeOut(motion.fastEffectsSpec())
            ) {
                CreateAppBottomBar(
                    containerColor = floatingColor,
                    controls = controls,
                    busy = busy || searching,
                    canPreview = if (commonProject == null) editState.hasPreviewableContent() else previewIssue == null,
                    savesBeforePreview = controls.changed || current == null || normalizesUrl,
                    onRestore = {
                        focusManager.clearFocus()
                        viewModel.restoreEdit(it)
                    },
                    onPreview = { save(true) },
                    onSave = { save(false) }
                )
            }
        }
    ) { bottomClearance ->
        EditorSettingsContent(
            query = searchQuery.takeIf { searching },
            bottomClearance = bottomClearance,
            search = search,
            listState = listState,
            onSelect = ::selectSetting
        ) {
            if (uiState is UiState.Error) {
                item {
                    Text((uiState as UiState.Error).message, color = MaterialTheme.colorScheme.error)
                }
            }

            item(key = EditorConfigSection.BASIC) {
                Column(Modifier.padding(top = WtaSpacing.Tiny)) {
                    if (commonProject != null) CommonProjectHeading(commonProject, previewIssue)
                    else Spacer(Modifier.height(1.dp))
                }
            }

            editorCard(EditorConfigCard.BASIC_INFO, selection, appType, external) {
                BasicInfoCard(
                    iconDiscovery = iconDiscovery,
                    editState = editState,
                    projectId = current?.id,
                    onNameChange = { viewModel.updateEditState { copy(name = it) } },
                    onUrlChange = { viewModel.updateEditState { copy(url = it) } },
                    onSelectIconFromLibrary = { path ->
                        viewModel.handleIconSelected(Uri.fromFile(File(path)))
                    },
                    onIconBackgroundColorChange = { color ->
                        viewModel.updateEditState {
                            copy(apkExportConfig = apkExportConfig.copy(iconBackgroundColor = color))
                        }
                    },
                    onPreserveIconShapeChange = { preserve ->
                        viewModel.updateEditState {
                            copy(apkExportConfig = apkExportConfig.copy(preserveIconShape = preserve))
                        }
                    }
                )
            }

            if (EditorConfigCard.PWA.isVisible(appType)) {
                editorCard(EditorConfigCard.PWA, selection, appType, external) {
                    PwaAnalysisSection(
                        viewModel = viewModel,
                        editState = editState
                    )
                }
            }

            if (appType == AppType.WEB) {
                editorCard(EditorConfigCard.WEB_LAUNCH, selection, appType, external) {
                    BrowserLaunchCard(editState, current) { next ->
                        viewModel.updateEditState { copy(webViewConfig = webViewConfig.copy(browserLaunch = next)) }
                    }
                }
            }

            item(key = EditorConfigSection.BROWSING) { EditorSectionHeader(Strings.editorSectionBrowsing) }

            editorCard(EditorConfigCard.BROWSER_TOOLBAR, selection, appType, external) {
                BrowserToolbarCard(editState.webViewConfig, editable = true) { next ->
                    viewModel.updateEditState { copy(webViewConfig = next) }
                }
            }

            editorCard(EditorConfigCard.FULLSCREEN, selection, appType, external) {
                FullscreenModeCard(
                    enabled = editState.webViewConfig.hideToolbar,
                    showStatusBar = editState.webViewConfig.showStatusBarInFullscreen,
                    showNavigationBar = editState.webViewConfig.showNavigationBarInFullscreen,
                    webViewConfig = editState.webViewConfig,
                    onEnabledChange = {
                        viewModel.updateEditState {
                            copy(
                                webViewConfig = webViewConfig.copy(
                                    hideToolbar = it
                                )
                            )
                        }
                    },
                    onShowStatusBarChange = {
                        viewModel.updateEditState {
                            copy(webViewConfig = webViewConfig.copy(showStatusBarInFullscreen = it))
                        }
                    },
                    onShowNavigationBarChange = {
                        viewModel.updateEditState {
                            copy(webViewConfig = webViewConfig.copy(showNavigationBarInFullscreen = it))
                        }
                    },
                    onWebViewConfigChange = { newConfig ->
                        viewModel.updateEditState {
                            copy(webViewConfig = newConfig)
                        }
                    }
                )
            }

            editorCard(EditorConfigCard.ORIENTATION, selection, appType, external) {
                LandscapeModeCard(
                    enabled = editState.webViewConfig.landscapeMode,
                    onEnabledChange = { enabled ->
                        viewModel.updateEditState {
                            copy(webViewConfig = webViewConfig.copy(
                                landscapeMode = enabled,
                                orientationMode = if (enabled) com.webtoapp.data.model.OrientationMode.LANDSCAPE
                                else com.webtoapp.data.model.OrientationMode.PORTRAIT
                            ))
                        }
                    },
                    orientationMode = editState.webViewConfig.orientationMode,
                    onOrientationModeChange = { mode ->
                        viewModel.updateEditState {
                            copy(webViewConfig = webViewConfig.copy(
                                orientationMode = mode,
                                landscapeMode = mode in listOf(
                                    com.webtoapp.data.model.OrientationMode.LANDSCAPE,
                                    com.webtoapp.data.model.OrientationMode.REVERSE_LANDSCAPE,
                                    com.webtoapp.data.model.OrientationMode.SENSOR_LANDSCAPE
                                )
                            ))
                        }
                    }
                )
            }

            editorCard(EditorConfigCard.KEEP_SCREEN_ON, selection, appType, external) {
                KeepScreenOnCard(
                    screenAwakeMode = editState.webViewConfig.awakeMode,
                    onScreenAwakeModeChange = { mode ->
                        viewModel.updateEditState {
                            copy(webViewConfig = webViewConfig.withAwakeMode(mode))
                        }
                    },
                    screenAwakeTimeoutMinutes = editState.webViewConfig.screenAwakeTimeoutMinutes,
                    onScreenAwakeTimeoutChange = { minutes ->
                        viewModel.updateEditState {
                            copy(webViewConfig = webViewConfig.copy(screenAwakeTimeoutMinutes = minutes))
                        }
                    },
                    screenBrightness = editState.webViewConfig.screenBrightness,
                    onScreenBrightnessChange = { brightness ->
                        viewModel.updateEditState {
                            copy(webViewConfig = webViewConfig.copy(screenBrightness = brightness))
                        }
                    }
                )
            }

            editorCard(EditorConfigCard.CONTROL_ACCENT, selection, appType, external) {
                ControlAccentCard(editState.webViewConfig.controlAccent) { accent ->
                    viewModel.updateEditState { copy(webViewConfig = webViewConfig.copy(controlAccent = accent)) }
                }
            }
            editorCard(EditorConfigCard.CONTROLLER, selection, appType, external) {
                VirtualControllerCard(editState.webViewConfig.virtualController) { controller ->
                    viewModel.updateEditState { copy(webViewConfig = webViewConfig.copy(virtualController = controller)) }
                }
            }

            editorCard(EditorConfigCard.FLOATING_WINDOW, selection, appType, external) {
                FloatingWindowConfigCard(
                    config = editState.webViewConfig.floatingWindowConfig,
                    onConfigChange = { newConfig ->
                        viewModel.updateEditState {
                            copy(webViewConfig = webViewConfig.copy(floatingWindowConfig = newConfig))
                        }
                    }
                )
            }

            editorCard(EditorConfigCard.LONG_PRESS_MENU, selection, appType, external) {
                LongPressMenuCard(
                    style = editState.webViewConfig.longPressMenuStyle,
                    hapticOnActionOnly = editState.webViewConfig.longPressHapticOnActionOnly,
                    onStyleChange = {
                        viewModel.updateEditState {
                            copy(webViewConfig = webViewConfig.copy(
                                longPressMenuEnabled = it != LongPressMenuStyle.DISABLED,
                                longPressMenuStyle = it
                            ))
                        }
                    },
                    onHapticOnActionOnlyChange = { enabled ->
                        viewModel.updateEditState {
                            copy(webViewConfig = webViewConfig.copy(
                                longPressHapticOnActionOnly = enabled
                            ))
                        }
                    }
                )
            }

            item(key = EditorConfigSection.CONTENT) { EditorSectionHeader(Strings.editorSectionContent) }

            editorCard(EditorConfigCard.SPLASH, selection, appType, external) {
                SplashScreenCard(
                    editState = editState,
                    onEnabledChange = { viewModel.updateEditState { copy(splashEnabled = it) } },
                    onSelectImage = { splashImagePickerLauncher.launch("image/*") },
                    onSelectVideo = { splashVideoPickerLauncher.launch("video/*") },
                    onSelectLottie = { viewModel.handleSplashMediaSelected(it, SplashType.LOTTIE) },
                    onLottieChange = { options -> viewModel.updateEditState { copy(splashConfig = splashConfig.copy(lottie = options)) } },
                    onDurationChange = {
                        viewModel.updateEditState {
                            copy(splashConfig = splashConfig.copy(duration = it))
                        }
                    },
                    onClickToSkipChange = {
                        viewModel.updateEditState {
                            copy(splashConfig = splashConfig.copy(clickToSkip = it))
                        }
                    },
                    onShowCountdownChange = {
                        viewModel.updateEditState {
                            copy(splashConfig = splashConfig.copy(showCountdown = it))
                        }
                    },
                    onOrientationChange = {
                        viewModel.updateEditState {
                            copy(splashConfig = splashConfig.copy(orientation = it))
                        }
                    },
                    onFillScreenChange = {
                        viewModel.updateEditState {
                            copy(splashConfig = splashConfig.copy(fillScreen = it))
                        }
                    },
                    onEnableAudioChange = {
                        viewModel.updateEditState {
                            copy(splashConfig = splashConfig.copy(enableAudio = it))
                        }
                    },
                    onVideoTrimChange = { startMs, endMs, totalDurationMs ->
                        viewModel.updateEditState {
                            copy(splashConfig = splashConfig.copy(
                                videoStartMs = startMs,
                                videoEndMs = endMs,
                                videoDurationMs = totalDurationMs
                            ))
                        }
                    },
                    onClearMedia = { viewModel.clearSplashMedia() }
                )
            }

            editorCard(EditorConfigCard.MUSIC, selection, appType, external) {
                BgmCard(
                    enabled = editState.bgmEnabled,
                    config = editState.bgmConfig,
                    onEnabledChange = { viewModel.updateEditState { copy(bgmEnabled = it) } },
                    onConfigChange = { viewModel.updateEditState { copy(bgmConfig = it) } }
                )
            }

            editorCard(EditorConfigCard.ANNOUNCEMENT, selection, appType, external) {
                AnnouncementCard(
                    editState = editState,
                    onEnabledChange = { viewModel.updateEditState { copy(announcementEnabled = it) } },
                    onAnnouncementChange = { viewModel.updateEditState { copy(announcement = it) } }
                )
            }

            editorCard(EditorConfigCard.TRANSLATION, selection, appType, external) {
                TranslateCard(
                    enabled = editState.translateEnabled,
                    config = editState.translateConfig,
                    onEnabledChange = { viewModel.updateEditState { copy(translateEnabled = it) } },
                    onConfigChange = { viewModel.updateEditState { copy(translateConfig = it) } }
                )
            }

            item(key = EditorConfigSection.EXTENSIONS) { EditorSectionHeader(Strings.editorSectionExtensions) }

            editorCard(EditorConfigCard.PLUGINS, selection, appType, external) {
                com.webtoapp.ui.components.PluginPickerCard(
                    enabled = editState.pluginsEnabled,
                    selectedPluginIds = editState.pluginIds,
                    onEnabledChange = { viewModel.updateEditState { copy(pluginsEnabled = it) } },
                    onPluginIdsChange = { viewModel.updateEditState { copy(pluginIds = it) } },
                    hidePluginFloatingButton = editState.webViewConfig.hidePluginFloatingButton,
                    onHidePluginFloatingButtonChange = { hidden ->
                        viewModel.updateEditState {
                            copy(webViewConfig = webViewConfig.copy(hidePluginFloatingButton = hidden))
                        }
                    }
                )
            }

            editorCard(EditorConfigCard.AD_BLOCK, selection, appType, external) {
                AdBlockCard(
                    editState = editState,
                    onEnabledChange = { viewModel.updateEditState { copy(adBlockEnabled = it) } },
                    onRulesChange = { viewModel.updateEditState { copy(adBlockRules = it) } },
                    onSubscriptionsChange = { viewModel.updateEditState { copy(adBlockSubscriptions = it) } }
                )
            }

            editorCard(EditorConfigCard.ACTIVATION, selection, appType, external) {
                ActivationCodeCard(
                    enabled = editState.activationEnabled,
                    activationCodes = editState.activationCodeList,
                    requireEveryTime = editState.activationRequireEveryTime,
                    dialogConfig = editState.activationDialogConfig,
                    remoteConfig = editState.activationRemoteConfig ?: com.webtoapp.data.model.RemoteActivationConfig(),
                    onEnabledChange = { viewModel.updateEditState { copy(activationEnabled = it) } },
                    onCodesChange = { viewModel.updateEditState { copy(activationCodeList = it) } },
                    onRequireEveryTimeChange = { viewModel.updateEditState { copy(activationRequireEveryTime = it) } },
                    onDialogConfigChange = { viewModel.updateEditState { copy(activationDialogConfig = it) } },
                    onRemoteConfigChange = { viewModel.updateEditState { copy(activationRemoteConfig = it) } }
                )
            }

            editorCard(EditorConfigCard.DNS, selection, appType, external) {
                com.webtoapp.ui.components.DnsConfigCard(
                    dnsMode = editState.webViewConfig.dnsMode,
                    dnsConfig = editState.webViewConfig.dnsConfig,
                    onDnsModeChange = { mode ->
                        viewModel.updateEditState {
                            copy(webViewConfig = webViewConfig.copy(dnsMode = mode))
                        }
                    },
                    onDnsConfigChange = { config ->
                        viewModel.updateEditState {
                            copy(webViewConfig = webViewConfig.copy(dnsConfig = config))
                        }
                    }
                )
            }

            editorCard(EditorConfigCard.DEVICE_DISGUISE, selection, appType, external) {
                DeviceDisguiseCard(
                    config = editState.deviceDisguiseConfig,
                    onConfigChange = { newConfig ->
                        viewModel.updateEditState {
                            val web = if (newConfig.enabled && !deviceDisguiseConfig.enabled) {
                                webViewConfig.selectBrowser(KernelFlavor.SYSTEM_DEFAULT)
                            } else webViewConfig
                            copy(deviceDisguiseConfig = newConfig, webViewConfig = web)
                        }
                    }
                )
            }

            editorCard(EditorConfigCard.AUTO_START, selection, appType, external) {
                AutoStartCard(
                    config = editState.autoStartConfig,
                    onConfigChange = { viewModel.updateEditState { copy(autoStartConfig = it) } }
                )
            }

            editorCard(EditorConfigCard.BROWSER_ADVANCED, selection, appType, external) {
                BrowserAdvancedConfigCard(
                    browserEngine = if (canSelectBrowser) com.webtoapp.core.engine.EngineType.fromString(editState.apkExportConfig.engineType) else null,
                    architecture = editState.apkExportConfig.architecture,
                    onBrowserEngineSelected = { engine ->
                        viewModel.updateEditState {
                            copy(apkExportConfig = apkExportConfig.copy(engineType = engine.name))
                        }
                    },
                    onOpenBrowserKernel = onOpenBrowserKernel,
                    supportsReadingResume = editState.appType == AppType.WEB,
                    device = editState.deviceDisguiseConfig,
                    isolation = editState.apkExportConfig.isolationConfig,
                    onIdentityChange = { browser, device ->
                        viewModel.updateEditState {
                            copy(webViewConfig = browser, deviceDisguiseConfig = device ?: deviceDisguiseConfig)
                        }
                    },
                    config = editState.webViewConfig,
                    onConfigChange = { viewModel.updateEditState { copy(webViewConfig = it) } }
                )
            }

            editorCard(EditorConfigCard.SPECIAL, selection, appType, external) {
                Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.CardGap)) {
                    val options = editState.apkExportConfig.withSmartNotifications(editState.webViewConfig)
                    var details by rememberSaveable { mutableStateOf(false) }
                    com.webtoapp.ui.components.NotificationConfigCard(
                        enabled = options.notificationEnabled,
                        config = options.notificationConfig,
                        onEnabledChange = { enabled ->
                            viewModel.updateEditState {
                                copy(
                                    webViewConfig = webViewConfig.withoutLegacyNotifications(),
                                    apkExportConfig = options.copy(notificationEnabled = enabled)
                                )
                            }
                        },
                        onConfigChange = { value -> viewModel.updateEditState {
                            copy(webViewConfig = webViewConfig.withoutLegacyNotifications(),
                                apkExportConfig = options.copy(notificationConfig = value))
                        } },
                        web = editState.webViewConfig,
                        onAccessChange = { access ->
                            viewModel.updateEditState {
                                copy(webViewConfig = webViewConfig.withNotificationAccess(access))
                            }
                        },
                        showAdvanced = details,
                        onShowAdvancedChange = { details = it }
                    )
                    SpecialSettingsCard(
                        project = current,
                        config = editState.webViewConfig,
                        onConfigChange = { viewModel.updateEditState { copy(webViewConfig = it) } },
                        runtimePermissions = editState.apkExportConfig?.runtimePermissions
                            ?: com.webtoapp.data.model.ApkRuntimePermissions(),
                        onRuntimePermissionsTransform = viewModel::updateRuntimePermissions,
                    )
                }
            }

            item(key = EditorConfigSection.EXPORT) {
                EditorSectionHeader(Strings.editorSectionExport, Modifier.onSizeChanged { exportHeaderHeight = it.height })
            }

            editorCard(EditorConfigCard.EXPORT, selection, appType, external) {
                val discovery = supportsNotificationDiscovery(editState.appType, editState.url)
                val viewportHeight by remember(listState) {
                    derivedStateOf {
                        val layout = listState.layoutInfo
                        layout.viewportSize.height - layout.afterContentPadding
                    }
                }
                val minHeight = with(LocalDensity.current) {
                    ((viewportHeight - exportHeaderHeight).toDp() - WtaSpacing.CardGap).coerceAtLeast(0.dp)
                }
                ExportAndPermissionDrawer(
                    expanded = exportExpanded,
                    onExpand = { show ->
                        if (show) jump(EditorConfigSection.EXPORT) else exportExpanded = false
                    },
                    modifier = if (exportExpanded) Modifier.heightIn(min = minHeight) else Modifier,
                    notificationDiscovery = discovery,
                    exportConfig = editState.apkExportConfig,
                    onExportConfigChange = { viewModel.updateEditState { copy(apkExportConfig = it) } },
                    onOptimizationChange = { web, export ->
                        viewModel.updateEditState { copy(webViewConfig = web, apkExportConfig = export) }
                    },
                    onRuntimePermissionsTransform = viewModel::updateRuntimePermissions,
                    webViewConfig = editState.webViewConfig,
                    onClientCertificateAuthEnabledChange = { enabled ->
                        viewModel.updateEditState {
                            copy(webViewConfig = webViewConfig.copy(clientCertificateAuthEnabled = enabled))
                        }
                    },
                    autoStartConfig = editState.autoStartConfig,
                    bgmEnabled = editState.bgmEnabled,
                    appType = editState.appType,
                    featureDefaults = permissionFeatureDefaults(
                        appType = editState.appType,
                        htmlLoadMode = editState.htmlConfig?.loadMode,
                        enableMediaSession = editState.webViewConfig.enableMediaSession,
                        backgroundRunEnabled = editState.apkExportConfig?.backgroundRunEnabled == true,
                        notificationEnabled = editState.apkExportConfig.needsNotificationService(editState.webViewConfig, discovery),
                        floatingWindowEnabled = editState.webViewConfig.floatingWindowConfig.enabled,
                        scheduledStartEnabled = editState.autoStartConfig?.scheduledStartEnabled == true,
                        activationEnabled = editState.activationEnabled,
                        savedLogins = editState.webViewConfig.webViewLoginsEnabled || editState.webViewConfig.geckoLoginsEnabled
                    )
                )
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (reviewChanges && commonProject != null && controls.changed && !busy) {
        CommonChangesSheet(
            saved = viewModel.savedEditState,
            draft = editState,
            onDismiss = { reviewChanges = false },
            onRestore = { change -> viewModel.revertToSaved(change?.restore) }
        )
    }

    if (busy && showProgress) {
        WtaAlertDialog(
            onDismissRequest = {},
            title = if (preparing) Strings.loading else Strings.saving,
            content = { WtaLoadingIndicator() },
            confirmButton = {}
        )
    }
    if (showDiscardDialog && controls.changed && !busy) {
        WtaAlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            icon = Icons.Outlined.Save,
            title = Strings.unsavedChangesTitle,
            text = Strings.editorLeavePrompt,
            confirmButton = {
                WtaButton(
                    text = Strings.btnSave,
                    size = WtaButtonSize.Small,
                    onClick = {
                        showDiscardDialog = false
                        save(false)
                    }
                )
            },
            dismissButton = {
                FlowRow(horizontalArrangement = Arrangement.End) {
                    TextButton(
                        onClick = {
                            showDiscardDialog = false
                            onBack()
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text(Strings.discardChanges)
                    }
                    TextButton(onClick = { showDiscardDialog = false }) {
                        Text(Strings.keepEditing)
                    }
                }
            }
        )
    }
}

private class EditorSearchSelection(val setting: EditorSetting) {
    val reveal = WtaSettingReveal(setting.path)
}

private val editorGroups = listOf(
    listOf(EditorConfigCard.FULLSCREEN, EditorConfigCard.ORIENTATION, EditorConfigCard.KEEP_SCREEN_ON),
    listOf(EditorConfigCard.CONTROLLER, EditorConfigCard.FLOATING_WINDOW, EditorConfigCard.LONG_PRESS_MENU),
    listOf(EditorConfigCard.SPLASH, EditorConfigCard.MUSIC, EditorConfigCard.ANNOUNCEMENT, EditorConfigCard.TRANSLATION),
    listOf(EditorConfigCard.PLUGINS, EditorConfigCard.AD_BLOCK, EditorConfigCard.ACTIVATION),
    listOf(EditorConfigCard.DNS, EditorConfigCard.DEVICE_DISGUISE, EditorConfigCard.AUTO_START)
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun LazyListScope.editorCard(
    card: EditorConfigCard,
    selection: EditorSearchSelection?,
    appType: AppType,
    external: Boolean,
    content: @Composable () -> Unit
) {
    if (!card.isVisible(appType, external)) return
    item(key = card, contentType = card) {
        val reveal = selection?.takeIf { it.setting.card == card }?.reveal
        val group = editorGroups.firstOrNull { card in it }
            ?.filter { it.isVisible(appType, external) }
            ?.takeIf { it.size > 1 }
        val joined = group != null && card != group.first()
        val shape = group?.let {
            ListItemDefaults.segmentedShapes(it.indexOf(card), it.size).shape
        }
        Column(Modifier.padding(top = if (joined) ListItemDefaults.SegmentedGap else WtaSpacing.CardGap)) {
            CompositionLocalProvider(
                LocalSettingGroupShape provides shape,
                LocalWtaSettingReveal provides reveal,
                content = content
            )
        }
    }
}

@Composable
private fun EditorSettingsContent(
    query: String?,
    bottomClearance: Dp,
    search: Lazy<EditorSettingsSearch>,
    listState: LazyListState,
    onSelect: (EditorSetting) -> Unit,
    cards: LazyListScope.() -> Unit
) {
    val holder = rememberSaveableStateHolder()
    val motion = MaterialTheme.motionScheme
    val distance = with(LocalDensity.current) { WtaSpacing.Medium.roundToPx() }
    AnimatedContent(
        targetState = query,
        contentKey = { it != null },
        transitionSpec = {
            val offset = if (targetState == null) -distance else distance
            val enter = fadeIn(motion.fastEffectsSpec()) +
                slideInVertically(motion.fastSpatialSpec()) { offset }
            val exit = fadeOut(motion.fastEffectsSpec()) +
                slideOutVertically(motion.fastSpatialSpec()) { -offset }
            (enter togetherWith exit).using(null)
        },
        label = "editorSettingsSearch"
    ) { term ->
        val outgoing = (term == null) != (query == null)
        val modifier = if (outgoing) Modifier.clearAndSetSemantics {} else Modifier
        if (term != null) {
            val results = remember(search, term) {
                if (term.isBlank()) search.value.directory else search.value.find(term)
            }
            val resultsState = rememberLazyListState()
            LaunchedEffect(term) { resultsState.requestScrollToItem(0) }
            EditorSettingsResults(
                results = results,
                state = resultsState,
                bottomClearance = bottomClearance,
                modifier = modifier,
                onSelect = onSelect
            )
        } else {
            holder.SaveableStateProvider("editorCards") {
                LazyColumn(
                    state = listState,
                    modifier = modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = WtaSpacing.ScreenHorizontal, end = WtaSpacing.ScreenHorizontal,
                        bottom = bottomClearance + WtaSpacing.ScreenVertical
                    ),
                    content = cards
                )
            }
        }
    }
}

@Composable
private fun EditorSettingsResults(
    results: List<EditorSetting>,
    state: LazyListState,
    bottomClearance: Dp,
    modifier: Modifier,
    onSelect: (EditorSetting) -> Unit
) {
    val motion = MaterialTheme.motionScheme
    val fade = motion.fastEffectsSpec<Float>()
    val placement = motion.fastSpatialSpec<IntOffset>()
    LazyColumn(
        state = state,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = WtaSpacing.ScreenHorizontal, end = WtaSpacing.ScreenHorizontal,
            top = WtaSpacing.Medium, bottom = bottomClearance + WtaSpacing.Medium
        ),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)
    ) {
        if (results.isEmpty()) {
            item {
                WtaFullEmptyState(
                    title = Strings.editorSearchNoResults,
                    message = Strings.editorSearchNoResultsHint,
                    art = { WtaIdleFloat { WtaKawaiiCloud(modifier = Modifier.size(96.dp)) } },
                    fillMaxSize = false
                )
            }
        }
        items(results, key = { it.key }) { setting ->
            WtaSettingCard(modifier = Modifier.animateItem(fade, placement, fade)) {
                WtaSettingRow(
                    title = setting.title,
                    subtitle = (listOf(setting.card.section.title) + setting.path.dropLast(1)).joinToString(" › "),
                    icon = setting.card.commonIcon(),
                    onClick = { onSelect(setting) }
                )
            }
        }
    }
}

@Composable
private fun ExportAndPermissionDrawer(
    expanded: Boolean,
    onExpand: (Boolean) -> Unit,
    modifier: Modifier,
    notificationDiscovery: Boolean,
    exportConfig: ApkExportConfig,
    onExportConfigChange: (ApkExportConfig) -> Unit,
    onOptimizationChange: (WebViewConfig, ApkExportConfig) -> Unit,
    onRuntimePermissionsTransform: ((ApkRuntimePermissions) -> ApkRuntimePermissions) -> Unit,
    webViewConfig: WebViewConfig,
    onClientCertificateAuthEnabledChange: (Boolean) -> Unit,
    autoStartConfig: AutoStartConfig?,
    bgmEnabled: Boolean,
    appType: AppType,
    featureDefaults: PermissionFeatureDefaults
) {
    val externalBrowser = appType == AppType.WEB && webViewConfig.browserLaunch.external
    val featureReasons = remember(
        notificationDiscovery,
        exportConfig,
        webViewConfig,
        autoStartConfig,
        bgmEnabled
    ) {
        featurePermissionReasons(
            notificationDiscovery = notificationDiscovery,
            apkExportConfig = exportConfig,
            webViewConfig = webViewConfig,
            autoStartConfig = autoStartConfig,
            bgmEnabled = bgmEnabled
        )
    }

    Box(modifier) {
        WtaSettingCard {
            WtaChoiceRow(
                title = Strings.apkExportConfig,
                subtitle = null,
                icon = Icons.Outlined.SettingsApplications,
                value = "",
                isExpanded = expanded,
                onClick = { onExpand(!expanded) }
            )

            WtaPersistentExpandedContent(expanded = expanded) {
                ApkExportSection(
                    config = exportConfig,
                    antiCapture = webViewConfig.antiCapture,
                    onConfigChange = onExportConfigChange,
                    clientCertificateAuthEnabled = webViewConfig.clientCertificateAuthEnabled,
                    onClientCertificateAuthEnabledChange = onClientCertificateAuthEnabledChange,
                    appType = appType,
                    externalBrowser = externalBrowser
                )

                if (!externalBrowser) OptimizationSettings(
                    webViewConfig, exportConfig,
                    page = appType.usesWebView && webViewConfig.javaScriptEnabled,
                    indexed = true,
                    change = onOptimizationChange
                )
                if (!externalBrowser) WtaSection(
                    title = Strings.capabilityPermissions,
                    icon = Icons.Outlined.AdminPanelSettings,
                    summary = Strings.permissionEnabledCount.format(
                        ExportPermissionCatalog.entries.count { exportConfig.runtimePermissions.exportGranted(it, featureDefaults) }
                    ),
                    headerStyle = WtaSectionHeaderStyle.Quiet,
                    collapsible = true,
                    initiallyExpanded = false
                ) {
                    PermissionConfigPanel(
                        modifier = Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap),
                        editor = true,
                        permissions = exportConfig.runtimePermissions,
                        onPermissionsTransform = onRuntimePermissionsTransform,
                        featureReasons = featureReasons,
                        featureDefaults = featureDefaults
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CreateAppBottomBar(
    containerColor: Color,
    controls: EditControls,
    busy: Boolean,
    canPreview: Boolean,
    savesBeforePreview: Boolean,
    onRestore: (Boolean) -> Unit,
    onPreview: () -> Unit,
    onSave: () -> Unit
) {
    val compact = LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale < 340f
    HorizontalFloatingToolbar(
        expanded = true,
        modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .padding(horizontal = WtaSpacing.ScreenHorizontal, vertical = WtaSpacing.Medium)
            .widthIn(max = 520.dp).fillMaxWidth(),
        colors = FloatingToolbarDefaults.standardFloatingToolbarColors(
            toolbarContainerColor = containerColor,
            toolbarContentColor = MaterialTheme.colorScheme.onSurface
        ),
        expandedShadowElevation = 5.dp,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
    ) {
        WtaIconButton(
            icon = Icons.AutoMirrored.Outlined.Undo,
            contentDescription = Strings.undo,
            enabled = controls.canUndo && !busy,
            onClick = { onRestore(false) }
        )
        WtaIconButton(
            icon = Icons.AutoMirrored.Outlined.Redo,
            contentDescription = Strings.redo,
            enabled = controls.canRedo && !busy,
            onClick = { onRestore(true) }
        )
        Spacer(Modifier.width(WtaSpacing.Small))
        WtaButton(
            variant = WtaButtonVariant.Text,
            modifier = Modifier.weight(if (savesBeforePreview) 1.45f else 1f),
            contentPadding = PaddingValues(horizontal = WtaSpacing.Small, vertical = WtaSpacing.Small),
            enabled = canPreview && !busy,
            onClick = onPreview
        ) {
            if (!compact) {
                Icon(Icons.Filled.PlayArrow, null, Modifier.size(WtaSize.IconSmall))
                Spacer(Modifier.width(WtaSpacing.Small))
            }
            Text(
                if (savesBeforePreview) Strings.editorSavePreview else Strings.btnPreview,
                textAlign = TextAlign.Center
            )
        }
        Spacer(Modifier.width(WtaSpacing.Small))
        WtaButton(
            text = Strings.btnSave,
            leadingIcon = if (compact) null else Icons.Outlined.Save,
            contentPadding = PaddingValues(horizontal = WtaSpacing.Small, vertical = WtaSpacing.Small),
            modifier = Modifier.weight(1f),
            enabled = !busy,
            onClick = onSave
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun BasicInfoCard(
    iconDiscovery: AppIconDiscovery? = null,
    editState: EditState,
    projectId: Long?,
    onNameChange: (String) -> Unit,
    onUrlChange: (String) -> Unit,
    onSelectIconFromLibrary: (String) -> Unit = {},
    onIconBackgroundColorChange: (String?) -> Unit = {},
    onPreserveIconShapeChange: (Boolean) -> Unit = {}
) {
    val originalIcon = editState.iconUri == null || editState.iconUri.toString() == editState.savedIconPath
    val sourceId = projectId.takeIf { originalIcon }
    WtaSettingCard(modifier = Modifier.projectCardBounds(sourceId, editState.savedIconPath)) {
        val coroutineScope = rememberCoroutineScope()
        val appNameBringIntoViewRequester = remember { BringIntoViewRequester() }
        val urlBringIntoViewRequester = remember { BringIntoViewRequester() }

        val hasUrl = editState.appType == AppType.WEB || editState.appType == AppType.MULTI_WEB
        val nameField: @Composable () -> Unit = {
            AppNameTextField(
                value = editState.name,
                imeAction = if (hasUrl) ImeAction.Next else ImeAction.Done,
                onValueChange = onNameChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .wtaSettingAnchor(Strings.labelAppName)
                    .bringIntoViewRequester(appNameBringIntoViewRequester)
                    .onFocusEvent { focusState ->
                        if (focusState.isFocused) {
                            coroutineScope.launch {
                                appNameBringIntoViewRequester.bringIntoView()
                            }
                        }
                    }
            )
        }
        Column(
            modifier = Modifier.padding(top = WtaSpacing.Small)
        ) {
            IconPickerWithLibrary(
                appName = editState.name,
                iconModifier = Modifier.projectIconBounds(sourceId, editState.savedIconPath),
                iconUri = editState.iconUri,
                identityField = nameField,
                addressField = if (hasUrl) ({
                    WtaTextField(
                        value = editState.url,
                        onValueChange = onUrlChange,
                        label = { Text(Strings.labelUrl, modifier = Modifier.wtaSettingAnchor(Strings.labelUrl)) },
                        placeholder = { Text("https://example.com") },
                        leadingIcon = { Icon(Icons.Outlined.Link, null) },
                        trailingIcon = if (editState.url.isNotEmpty()) ({
                            ToolIconButton({ onUrlChange("") }, Icons.Outlined.Close, Strings.clear)
                        }) else null,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = WtaSpacing.RowHorizontal)
                            .padding(top = WtaSpacing.Medium)
                            .bringIntoViewRequester(urlBringIntoViewRequester)
                            .onFocusEvent { focusState ->
                                if (focusState.isFocused) {
                                    coroutineScope.launch {
                                        urlBringIntoViewRequester.bringIntoView()
                                    }
                                }
                            },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Done
                        )
                    )
                }) else null,
                iconPath = editState.savedIconPath,
                iconDiscovery = iconDiscovery,
                iconBackgroundColor = editState.apkExportConfig.iconBackgroundColor,
                onIconBackgroundColorChange = onIconBackgroundColorChange,
                preserveIconShape = editState.apkExportConfig.preserveIconShape,
                onPreserveIconShapeChange = onPreserveIconShapeChange,
                onSelectFromLibrary = onSelectIconFromLibrary
            )
        }
    }
}

@Composable
fun PwaAnalysisSection(
    viewModel: MainViewModel,
    editState: EditState
) {
    val pwaState by viewModel.pwaAnalysisState.collectAsStateWithLifecycle()
    var showResultCard by remember { mutableStateOf(false) }

    LaunchedEffect(pwaState) {
        if (pwaState is PwaAnalysisState.Success) {
            showResultCard = true
        }
    }

    Column {

        val isAnalyzing = pwaState is PwaAnalysisState.Analyzing

        val isReady = editState.url.isNotBlank()
        WtaSettingCard {
            WtaSettingRow(
                title = if (isAnalyzing) Strings.pwaAnalyzing else Strings.pwaAnalyzeButton,
                iconContent = { ToolGlyph(Icons.Outlined.TravelExplore) },
                showIconPlate = false,
                modifier = Modifier.wtaSettingAnchor(Strings.pwaAnalyzeButton),
                enabled = isReady && !isAnalyzing,
                onClick = {
                    showResultCard = false
                    viewModel.analyzePwa(editState.url)
                }
            ) {
                if (isAnalyzing) WtaLoadingIndicator(size = WtaSize.IconSmall)
                else Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null,
                    tint = if (isReady) MaterialTheme.colorScheme.primary else LocalContentColor.current)
            }
        }

        AnimatedVisibility(
            visible = pwaState is PwaAnalysisState.Error,
            enter = WtaExpandIn,
            exit = WtaShrinkOut
        ) {
            Column {
                Spacer(Modifier.height(8.dp))
                val error = (pwaState as? PwaAnalysisState.Error)?.message ?: ""
                Text(Strings.pwaAnalysisFailed, style = MaterialTheme.typography.titleSmall)
                Text(error, color = MaterialTheme.colorScheme.error)
            }
        }

        AnimatedVisibility(
            visible = showResultCard && pwaState is PwaAnalysisState.Success,
            enter = CardExpandTransition,
            exit = CardCollapseTransition
        ) {
            Column {
                Spacer(Modifier.height(8.dp))
                val result = (pwaState as? PwaAnalysisState.Success)?.result
                if (result != null) {
                    PwaResultCard(
                        result = result,
                        onApply = {
                            viewModel.applyPwaResult(result)
                            showResultCard = false
                            viewModel.resetPwaState()
                        },
                        onDismiss = {
                            showResultCard = false
                            viewModel.resetPwaState()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PwaResultCard(
    result: PwaAnalysisResult,
    onApply: () -> Unit,
    onDismiss: () -> Unit
) {
    WtaSettingCard {
        WtaSettingRow(
            title = if (result.isPwa) Strings.pwaDetected else Strings.pwaNoneDetected,
            icon = if (result.isPwa) Icons.Filled.CheckCircle else Icons.Outlined.Info,
            subtitle = when (result.source) {
                PwaDataSource.MANIFEST -> Strings.pwaSourceManifest
                PwaDataSource.META_TAGS -> Strings.pwaSourceMeta
                PwaDataSource.NONE -> null
            }
        ) {
            ToolIconButton(onDismiss, Icons.Outlined.Close, Strings.close)
        }
        Column(
            Modifier.padding(horizontal = WtaSpacing.RowHorizontal).padding(bottom = WtaSpacing.ContentGap),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
        ) {
            result.suggestedName?.let { PwaInfoRow(Strings.pwaName, it) }
            result.suggestedIconUrl?.let { url ->
                PwaInfoRow(Strings.pwaIcon, if (url.startsWith("data:", true)) url.substringBefore(',').take(40) else url)
            }

            result.suggestedThemeColor?.let { color ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = Strings.pwaThemeColor,
                        modifier = Modifier.padding(end = WtaSpacing.Small),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    val parsedColor = try {
                        Color(android.graphics.Color.parseColor(color))
                    } catch (e: Exception) {
                        MaterialTheme.colorScheme.primary
                    }
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(RoundedCornerShape(WtaRadius.Button))
                            .background(parsedColor)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = color,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            result.suggestedDisplay?.let { display ->
                PwaInfoRow(label = Strings.pwaDisplayMode, value = display)
            }

            result.suggestedOrientation?.let { orientation ->
                PwaInfoRow(label = Strings.pwaOrientation, value = orientation)
            }

            result.startUrl?.let { url ->
                PwaInfoRow(label = Strings.pwaStartUrl, value = url)
            }

            Spacer(modifier = Modifier.height(4.dp))

            FilledTonalButton(
                onClick = onApply,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(WtaRadius.Button)
            ) {
                Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(Strings.pwaApplyAll, modifier = Modifier.wtaSettingAnchor(Strings.pwaApplyAll))
            }
        }
    }
}

@Composable
private fun PwaInfoRow(label: String, value: String) {
    Column(Modifier.fillMaxWidth().wtaSettingAnchor(label)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        androidx.compose.foundation.text.selection.SelectionContainer {
            Text(value, style = MaterialTheme.typography.bodySmall, maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslateCard(
    enabled: Boolean,
    config: TranslateConfig,
    onEnabledChange: (Boolean) -> Unit,
    onConfigChange: (TranslateConfig) -> Unit
) {
    WtaSettingCard {
        WtaToggleRow(
            icon = Icons.Outlined.Translate,
            title = Strings.autoTranslate,
            checked = enabled,
            onCheckedChange = onEnabledChange
        )
        AnimatedVisibility(
            visible = wtaSettingChildrenVisible(Strings.autoTranslate, enabled),
            enter = CardExpandTransition,
            exit = CardCollapseTransition
        ) {
            Column(
                modifier = Modifier.padding(horizontal = WtaSpacing.RowHorizontal).padding(bottom = WtaSpacing.ContentGap),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
            ) {
                val language: @Composable (Modifier) -> Unit = { modifier ->
                    TranslationSelector(
                        Strings.translateTargetLanguage, config.targetLanguage.displayName, enabled,
                        TranslateLanguage.entries.map { it.displayName },
                        config.targetLanguage.ordinal, modifier, TranslateLanguage.entries.map { it.code }
                    ) { onConfigChange(config.copy(targetLanguage = TranslateLanguage.entries[it])) }
                }
                val engine: @Composable (Modifier) -> Unit = { modifier ->
                    TranslationSelector(
                        Strings.translateEngine, config.preferredEngine.displayName, enabled,
                        TranslateEngine.entries.map { it.displayName },
                        config.preferredEngine.ordinal, modifier
                    ) { onConfigChange(config.copy(preferredEngine = TranslateEngine.entries[it])) }
                }
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    if (maxWidth < 286.dp * LocalDensity.current.fontScale) {
                        Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                            language(Modifier.fillMaxWidth())
                            engine(Modifier.fillMaxWidth())
                        }
                    } else {
                        Row(
                            modifier = Modifier.height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                        ) {
                            language(Modifier.weight(1f).fillMaxHeight())
                            engine(Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                }
                if (enabled) TranslationSample(config)
                WtaOptionGrid(
                    listOf(
                        WtaOption(Strings.showTranslateButton, config.showFloatingButton, Icons.Outlined.SmartButton,
                            Strings.translateFloatOption, enabled) { onConfigChange(config.copy(showFloatingButton = it)) },
                        WtaOption(Strings.autoTranslateOnLoad, config.autoTranslateOnLoad, Icons.Outlined.Sync,
                            Strings.translateLoadOption, enabled) { onConfigChange(config.copy(autoTranslateOnLoad = it)) }
                    ), 2
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TranslationSelector(
    title: String,
    value: String,
    enabled: Boolean,
    items: List<String>,
    selected: Int,
    modifier: Modifier,
    codes: List<String>? = null,
    onSelect: (Int) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = { open = true }, enabled = enabled,
        modifier = modifier.wtaSettingAnchor(title).heightIn(min = 56.dp),
        shape = MaterialTheme.shapes.medium, color = Color.Transparent
    ) {
        Row(Modifier.padding(vertical = WtaSpacing.Tiny), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.labelMedium, color = colors.primary)
                Text(value, style = MaterialTheme.typography.titleSmall)
            }
            Icon(Icons.Outlined.KeyboardArrowDown, null, Modifier.size(20.dp))
        }
    }
    if (!open) return
    HostModalSheet(onDismiss = { open = false }) {
        var query by rememberSaveable { mutableStateOf("") }
        val term = query.trim()
        val matches = items.indices.filter { items[it].contains(term, true) || codes?.get(it)?.contains(term, true) == true }
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 20.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            if (codes != null) {
                WtaSearchField(query, { query = it })
            }
            if (matches.isEmpty()) Text(Strings.noSearchResult, color = colors.onSurfaceVariant)
            key(term) {
                val state = rememberLazyListState(initialFirstVisibleItemIndex = if (term.isBlank()) (selected - 2).coerceAtLeast(0) else 0)
                LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false), state = state) {
                    items(matches, key = { it }) { index ->
                        WtaSelectableRow(title = items[index], subtitle = codes?.get(index), selected = index == selected,
                            onClick = {
                                open = false
                                onSelect(index)
                            })
                    }
                }
            }
        }
    }
}
