package com.webtoapp.ui.screens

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
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.ifDescriptionsShown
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
import androidx.compose.ui.graphics.SolidColor
import com.webtoapp.ui.design.*
import com.webtoapp.ui.design.WtaExpandIn
import com.webtoapp.ui.design.WtaShrinkOut
import com.webtoapp.core.pwa.PwaAnalysisResult
import com.webtoapp.core.pwa.PwaAnalysisState
import com.webtoapp.core.pwa.PwaDataSource

@Composable
private fun EditorSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmallEmphasized,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = WtaSpacing.Small, start = WtaSpacing.Tiny)
    )
}

@Composable
private fun EditorSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(WtaRadius.Control))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = WtaSpacing.Small),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.width(WtaSpacing.Small))
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.weight(1f),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                decorationBox = { innerTextField ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                text = Strings.editorSearchPlaceholder,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        innerTextField()
                    }
                }
            )
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = Strings.clear,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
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
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val commonProject = current?.takeUnless { it.appType == AppType.WEB }
    val previewIssue = commonProject?.let { commonPreviewIssue(it) }
    var findSettings by rememberSaveable { mutableStateOf(false) }
    var reviewChanges by remember { mutableStateOf(false) }
    val searching = findSettings || searchQuery.isNotBlank()
    val scope = rememberCoroutineScope()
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
        val index = section.headerIndex(appType, hasError)
        if (section == EditorConfigSection.EXPORT) {
            selection = EditorSearchSelection(EditorSetting(EditorConfigCard.EXPORT, listOf(Strings.apkExportConfig)))
        }
        scope.launch { listState.animateScrollToItem(index) }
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

    WtaScreen(
        title = when {
            commonProject != null -> Strings.editCommonConfig
            isEdit || current != null -> Strings.editApp
            else -> Strings.createApp
        },
        subtitle = commonProject?.let { editState.name.ifBlank { it.name } },
        snackbarHostState = snackbarHostState,
        onBack = ::leaveEditor,
        actions = {
            if (commonProject != null && !searching) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = controls.changed,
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
            }
            if (commonProject == null || !searching) {
                ConfigTemplateMenuButton(
                    config = editState.webViewConfig,
                    snackbarHostState = snackbarHostState,
                    onApplyConfig = { templateConfig ->
                        viewModel.updateEditState { copy(webViewConfig = templateConfig) }
                    }
                )
            }
        },
        titleContent = when {
            commonProject == null -> ({
                EditorSearchField(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    onSearch = ::submitSearch,
                    modifier = Modifier.fillMaxWidth()
                )
            })
            searching -> ({ CommonSearchField(searchQuery, { searchQuery = it }, ::submitSearch) })
            else -> null
        },
        bottomBar = {
            val motion = MaterialTheme.motionScheme
            AnimatedVisibility(
                visible = !searching,
                enter = slideInVertically(motion.fastSpatialSpec()) { it / 3 } + fadeIn(motion.fastEffectsSpec()),
                exit = slideOutVertically(motion.fastSpatialSpec()) { it / 3 } + fadeOut(motion.fastEffectsSpec())
            ) {
                CreateAppBottomBar(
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
    ) { _ ->
        EditorSettingsContent(
            query = searchQuery.takeIf { searching },
            sectionJump = if (commonProject != null) ::jump else null,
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
                if (commonProject != null) CommonProjectHeading(commonProject, previewIssue)
                else EditorSectionHeader(Strings.editorSectionBasic)
            }

            editorCard(EditorConfigCard.BASIC_INFO, selection, external) {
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
                editorCard(EditorConfigCard.PWA, selection, external) {
                    PwaAnalysisSection(
                        viewModel = viewModel,
                        editState = editState
                    )
                }
            }

            if (appType == AppType.WEB) {
                editorCard(EditorConfigCard.WEB_LAUNCH, selection, external) {
                    BrowserLaunchCard(editState, current) { next ->
                        viewModel.updateEditState { copy(webViewConfig = webViewConfig.copy(browserLaunch = next)) }
                    }
                }
            }

            item(key = EditorConfigSection.BROWSING) { EditorSectionHeader(Strings.editorSectionBrowsing) }

            editorCard(EditorConfigCard.BROWSER_TOOLBAR, selection, external) {
                BrowserToolbarCard(editState.webViewConfig, editable = true) { next ->
                    viewModel.updateEditState { copy(webViewConfig = next) }
                }
            }

            editorCard(EditorConfigCard.FULLSCREEN, selection, external) {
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

            editorCard(EditorConfigCard.ORIENTATION, selection, external) {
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

            editorCard(EditorConfigCard.KEEP_SCREEN_ON, selection, external) {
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

            editorCard(EditorConfigCard.CONTROL_ACCENT, selection, external) {
                ControlAccentCard(editState.webViewConfig.controlAccent) { accent ->
                    viewModel.updateEditState { copy(webViewConfig = webViewConfig.copy(controlAccent = accent)) }
                }
            }
            editorCard(EditorConfigCard.CONTROLLER, selection, external) {
                VirtualControllerCard(editState.webViewConfig.virtualController) { controller ->
                    viewModel.updateEditState { copy(webViewConfig = webViewConfig.copy(virtualController = controller)) }
                }
            }

            editorCard(EditorConfigCard.FLOATING_WINDOW, selection, external) {
                FloatingWindowConfigCard(
                    config = editState.webViewConfig.floatingWindowConfig,
                    onConfigChange = { newConfig ->
                        viewModel.updateEditState {
                            copy(webViewConfig = webViewConfig.copy(floatingWindowConfig = newConfig))
                        }
                    }
                )
            }

            editorCard(EditorConfigCard.LONG_PRESS_MENU, selection, external) {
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

            editorCard(EditorConfigCard.SPLASH, selection, external) {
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

            editorCard(EditorConfigCard.MUSIC, selection, external) {
                BgmCard(
                    enabled = editState.bgmEnabled,
                    config = editState.bgmConfig,
                    onEnabledChange = { viewModel.updateEditState { copy(bgmEnabled = it) } },
                    onConfigChange = { viewModel.updateEditState { copy(bgmConfig = it) } }
                )
            }

            editorCard(EditorConfigCard.ANNOUNCEMENT, selection, external) {
                AnnouncementCard(
                    editState = editState,
                    onEnabledChange = { viewModel.updateEditState { copy(announcementEnabled = it) } },
                    onAnnouncementChange = { viewModel.updateEditState { copy(announcement = it) } }
                )
            }

            editorCard(EditorConfigCard.TRANSLATION, selection, external) {
                TranslateCard(
                    enabled = editState.translateEnabled,
                    config = editState.translateConfig,
                    onEnabledChange = { viewModel.updateEditState { copy(translateEnabled = it) } },
                    onConfigChange = { viewModel.updateEditState { copy(translateConfig = it) } }
                )
            }

            item(key = EditorConfigSection.EXTENSIONS) { EditorSectionHeader(Strings.editorSectionExtensions) }

            editorCard(EditorConfigCard.PLUGINS, selection, external) {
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

            editorCard(EditorConfigCard.AD_BLOCK, selection, external) {
                AdBlockCard(
                    editState = editState,
                    onEnabledChange = { viewModel.updateEditState { copy(adBlockEnabled = it) } },
                    onRulesChange = { viewModel.updateEditState { copy(adBlockRules = it) } },
                    onSubscriptionsChange = { viewModel.updateEditState { copy(adBlockSubscriptions = it) } }
                )
            }

            editorCard(EditorConfigCard.ACTIVATION, selection, external) {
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

            editorCard(EditorConfigCard.DNS, selection, external) {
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

            editorCard(EditorConfigCard.DEVICE_DISGUISE, selection, external) {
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

            editorCard(EditorConfigCard.AUTO_START, selection, external) {
                AutoStartCard(
                    config = editState.autoStartConfig,
                    onConfigChange = { viewModel.updateEditState { copy(autoStartConfig = it) } }
                )
            }

            editorCard(EditorConfigCard.BROWSER_ADVANCED, selection, external) {
                BrowserAdvancedConfigCard(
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

            editorCard(EditorConfigCard.SPECIAL, selection, external) {
                Column(verticalArrangement = Arrangement.spacedBy(com.webtoapp.ui.design.WtaSpacing.SectionGap)) {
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
                        browserEngine = if (canSelectBrowser) com.webtoapp.core.engine.EngineType.fromString(options.engineType) else null,
                        architecture = options.architecture,
                        onBrowserEngineSelected = { engine ->
                            viewModel.updateEditState {
                                copy(apkExportConfig = apkExportConfig.copy(engineType = engine.name))
                            }
                        },
                        onOpenBrowserKernel = onOpenBrowserKernel
                    )
                }
            }

            item(key = EditorConfigSection.EXPORT) { EditorSectionHeader(Strings.editorSectionExport) }

            editorCard(EditorConfigCard.EXPORT, selection, external) {
                val discovery = supportsNotificationDiscovery(editState.appType, editState.url)
                ExportAndPermissionDrawer(
                    listState = listState,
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

private fun LazyListScope.editorCard(
    card: EditorConfigCard,
    selection: EditorSearchSelection?,
    external: Boolean,
    content: @Composable () -> Unit
) {
    if (external && !card.isVisible(AppType.WEB, external = true)) return
    item(key = card) {
        val reveal = selection?.takeIf { it.setting.card == card }?.reveal
        CompositionLocalProvider(LocalWtaSettingReveal provides reveal, content = content)
    }
}

@Composable
private fun EditorSettingsContent(
    query: String?,
    sectionJump: ((EditorConfigSection) -> Unit)?,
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
                modifier = modifier,
                onSelect = onSelect
            )
        } else {
            holder.SaveableStateProvider("editorCards") {
                Column(modifier.fillMaxSize()) {
                    if (sectionJump != null) CommonSectionBar(listState, sectionJump)
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(
                                start = WtaSpacing.ScreenHorizontal,
                                end = WtaSpacing.ScreenHorizontal,
                                top = WtaSpacing.Small,
                                bottom = WtaSpacing.ScreenVertical
                            ),
                        verticalArrangement = Arrangement.spacedBy(if (sectionJump != null) WtaSpacing.CardGap else WtaSpacing.SectionGap),
                        content = cards
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorSettingsResults(
    results: List<EditorSetting>,
    state: LazyListState,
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
            horizontal = WtaSpacing.ScreenHorizontal,
            vertical = WtaSpacing.Small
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
    listState: LazyListState,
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
    var expanded by rememberWtaSettingExpansion(Strings.apkExportConfig)
    var bodyHeight by remember { mutableIntStateOf(0) }
    var openingHeight by remember { mutableIntStateOf(0) }
    val motion = MaterialTheme.motionScheme

    fun drawerItem() = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == EditorConfigCard.EXPORT }

    LaunchedEffect(expanded) {
        val initialHeight = openingHeight
        openingHeight = 0
        if (!expanded || initialHeight == 0 || bodyHeight == 0) return@LaunchedEffect
        val item = snapshotFlow { drawerItem() }.first { it == null || it.size > initialHeight }
            ?: return@LaunchedEffect
        val viewport = listState.layoutInfo
        val overflow = item.offset + initialHeight + bodyHeight - viewport.viewportEndOffset
        val roomAbove = item.offset - viewport.viewportStartOffset
        val distance = minOf(overflow, roomAbove)
        if (distance > 0) listState.animateScrollBy(distance.toFloat(), motion.defaultSpatialSpec())
    }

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

    WtaSettingCard {
        Column {
            WtaChoiceRow(
                title = Strings.apkExportConfig,
                subtitle = null,
                icon = Icons.Outlined.SettingsApplications,
                value = "",
                isExpanded = expanded,
                onClick = {
                    if (!expanded) openingHeight = drawerItem()?.size ?: 0
                    expanded = !expanded
                }
            )

            WtaPersistentExpandedContent(expanded = expanded) {
                Column(
                    modifier = Modifier
                        .onSizeChanged { bodyHeight = it.height }
                        .padding(
                            horizontal = WtaSpacing.RowHorizontal,
                            vertical = WtaSpacing.ContentGap
                        ),
                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.SectionGap)
                ) {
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
                        change = onOptimizationChange
                    )
                    if (!externalBrowser) WtaSection(
                        title = Strings.capabilityPermissions,
                        headerStyle = WtaSectionHeaderStyle.Quiet,
                        collapsible = true,
                        initiallyExpanded = false
                    ) {
                        PermissionConfigPanel(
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
}

@Composable
private fun CreateAppBottomBar(
    controls: EditControls,
    busy: Boolean,
    canPreview: Boolean,
    savesBeforePreview: Boolean,
    onRestore: (Boolean) -> Unit,
    onPreview: () -> Unit,
    onSave: () -> Unit
) {
    val compact = LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale < 340f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .navigationBarsPadding()
            .padding(horizontal = WtaSpacing.Medium, vertical = WtaSpacing.Small),
        verticalAlignment = Alignment.CenterVertically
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
            variant = WtaButtonVariant.Outlined,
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

        val common = editState.appType != AppType.WEB
        val hasUrl = !common || editState.appType == AppType.MULTI_WEB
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
            modifier = Modifier.padding(
                horizontal = if (common) 0.dp else WtaSpacing.RowHorizontal,
                vertical = WtaSpacing.ContentGap
            ),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.SectionGap)
        ) {
            IconPickerWithLibrary(
                appName = editState.name,
                iconModifier = Modifier.projectIconBounds(sourceId, editState.savedIconPath),
                iconUri = editState.iconUri,
                identityField = nameField.takeIf { common },
                iconPath = editState.savedIconPath,
                iconDiscovery = iconDiscovery,
                iconBackgroundColor = editState.apkExportConfig.iconBackgroundColor,
                onIconBackgroundColorChange = onIconBackgroundColorChange,
                preserveIconShape = editState.apkExportConfig.preserveIconShape,
                onPreserveIconShapeChange = onPreserveIconShapeChange,
                onSelectFromLibrary = onSelectIconFromLibrary
            )
            if (!common) nameField()
            if (hasUrl) {
                WtaTextField(
                    value = editState.url,
                    onValueChange = onUrlChange,
                    label = { Text(Strings.labelUrl, modifier = Modifier.wtaSettingAnchor(Strings.labelUrl)) },
                    placeholder = { Text("https://example.com") },
                    leadingIcon = { Icon(Icons.Outlined.Link, null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (common) WtaSpacing.RowHorizontal else 0.dp)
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
            }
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

        FilledTonalButton(
            onClick = {
                showResultCard = false
                viewModel.analyzePwa(editState.url)
            },
            enabled = editState.url.isNotBlank() && !isAnalyzing,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(WtaRadius.Button)
        ) {
            if (isAnalyzing) {
                WtaLoadingIndicator(size = 18.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Text(Strings.pwaAnalyzing)
            } else {
                Icon(Icons.Outlined.TravelExplore, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(Strings.pwaAnalyzeButton, modifier = Modifier.wtaSettingAnchor(Strings.pwaAnalyzeButton))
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
        Column(
            modifier = Modifier.padding(
                horizontal = WtaSpacing.RowHorizontal,
                vertical = WtaSpacing.RowVertical
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (result.isPwa) Icons.Filled.CheckCircle else Icons.Outlined.Info,
                        contentDescription = null,
                        tint = if (result.isPwa)
                            MaterialTheme.colorScheme.primary
                        else
                            MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (result.isPwa) Strings.pwaDetected else Strings.pwaNoneDetected,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (result.isPwa)
                            MaterialTheme.colorScheme.primary
                        else
                            MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Text(
                text = when (result.source) {
                    PwaDataSource.MANIFEST -> Strings.pwaSourceManifest
                    PwaDataSource.META_TAGS -> Strings.pwaSourceMeta
                    PwaDataSource.NONE -> ""
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            WtaSectionDivider(modifier = Modifier.padding(horizontal = 0.dp))

            result.suggestedName?.let { name ->
                PwaInfoRow(label = Strings.pwaName, value = name)
            }

            result.suggestedIconUrl?.let { url ->
                PwaInfoRow(label = Strings.pwaIcon, value = if (url.startsWith("data:", true)) url.substringBefore(',').take(40) else url.takeLast(60))
            }

            result.suggestedThemeColor?.let { color ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${Strings.pwaThemeColor}: ",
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
                PwaInfoRow(label = Strings.pwaStartUrl, value = url.takeLast(80))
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
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = "$label: ",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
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
    var langExpanded by remember { mutableStateOf(false) }
    var engineExpanded by remember { mutableStateOf(false) }

    val languageOptions = TranslateLanguage.entries.toList()

    val engineOptions = TranslateEngine.entries.toList()

    WtaSettingCard(modifier = Modifier.fillMaxWidth()) {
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
            Column {
                WtaSectionDivider()
                Column(
                    modifier = Modifier.padding(
                        horizontal = WtaSpacing.RowHorizontal,
                        vertical = WtaSpacing.ContentGap
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                if (LocalShowDescriptions.current) {
                    Text(
                        text = Strings.autoTranslateHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                ExposedDropdownMenuBox(
                    expanded = langExpanded,
                    onExpandedChange = { langExpanded = it }
                ) {
                    WtaTextField(
                        value = "${config.targetLanguage.displayName} (${config.targetLanguage.code})",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(Strings.translateTargetLanguage, modifier = Modifier.wtaSettingAnchor(Strings.translateTargetLanguage)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = langExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    )

                    ExposedDropdownMenu(
                        expanded = langExpanded,
                        onDismissRequest = { langExpanded = false }
                    ) {
                        languageOptions.forEach { language ->
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(language.displayName)
                                        Text(
                                            text = language.code,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                onClick = {
                                    onConfigChange(config.copy(targetLanguage = language))
                                    langExpanded = false
                                },
                                leadingIcon = {
                                    if (language == config.targetLanguage) {
                                        Icon(
                                            Icons.Default.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            )
                        }
                    }
                }

                ExposedDropdownMenuBox(
                    expanded = engineExpanded,
                    onExpandedChange = { engineExpanded = it }
                ) {
                    WtaTextField(
                        value = config.preferredEngine.displayName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(Strings.translateEngine, modifier = Modifier.wtaSettingAnchor(Strings.translateEngine)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = engineExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    )

                    ExposedDropdownMenu(
                        expanded = engineExpanded,
                        onDismissRequest = { engineExpanded = false }
                    ) {
                        engineOptions.forEach { engine ->
                            DropdownMenuItem(
                                text = { Text(engine.displayName) },
                                onClick = {
                                    onConfigChange(config.copy(preferredEngine = engine))
                                    engineExpanded = false
                                },
                                leadingIcon = {
                                    if (engine == config.preferredEngine) {
                                        Icon(
                                            Icons.Default.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            )
                        }
                    }
                }

                }
                WtaSectionDivider()

                WtaToggleRow(
                    icon = Icons.Outlined.SmartButton,
                    title = Strings.showTranslateButton,
                    subtitle = Strings.showTranslateButtonHint.ifDescriptionsShown(),
                    checked = config.showFloatingButton,
                    onCheckedChange = { onConfigChange(config.copy(showFloatingButton = it)) }
                )
                WtaSectionDivider()

                WtaToggleRow(
                    icon = Icons.Outlined.Sync,
                    title = Strings.autoTranslateOnLoad,
                    subtitle = Strings.autoTranslateOnLoadHint.ifDescriptionsShown(),
                    checked = config.autoTranslateOnLoad,
                    onCheckedChange = { onConfigChange(config.copy(autoTranslateOnLoad = it)) }
                )
            }
        }
    }
}
