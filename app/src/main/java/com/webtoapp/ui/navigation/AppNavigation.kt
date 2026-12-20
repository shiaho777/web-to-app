package com.webtoapp.ui.navigation

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.withResumed
import androidx.navigation.NavBackStackEntry
import com.webtoapp.ui.design.WtaAlertDialog
import com.webtoapp.ui.design.WtaLoadingIndicator
import com.webtoapp.ui.viewmodel.EditorSaveState
import com.webtoapp.ui.viewmodel.EditorSaveViewModel
import com.webtoapp.ui.viewmodel.OfflinePackDraftViewModel
import androidx.compose.animation.SharedTransitionLayout
import com.webtoapp.ui.animation.ProjectPage
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import com.webtoapp.ui.design.WtaLoadingState
import com.webtoapp.ui.design.WtaErrorState
import com.webtoapp.ui.design.WtaScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import android.widget.Toast
import com.webtoapp.core.host.AdvancedAppTypes
import com.webtoapp.core.host.HostRuntimePrefs
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.HtmlLoadMode
import com.webtoapp.data.model.WebApp
import com.webtoapp.ui.gallery.GalleryPlayerActivity
import com.webtoapp.ui.media.MediaAppActivity
import com.webtoapp.ui.webview.WebViewActivity
import com.webtoapp.ui.agent.AgentScreen
import com.webtoapp.ui.animation.rememberPageTransitions
import com.webtoapp.ui.screens.AboutScreen
import com.webtoapp.ui.screens.DataBackupScreen
import com.webtoapp.ui.screens.SettingsScreen
import com.webtoapp.ui.screens.AiSettingsScreen
import com.webtoapp.ui.screens.AppModifierScreen
import com.webtoapp.ui.screens.AppModifyFullScreen
import com.webtoapp.ui.screens.BrowserKernelScreen
import com.webtoapp.ui.screens.BuildApkScreen
import com.webtoapp.ui.screens.BuildSession
import com.webtoapp.ui.screens.AabExportSession
import com.webtoapp.ui.screens.CreateAppScreen
import com.webtoapp.ui.screens.CreateFrontendAppScreen
import com.webtoapp.ui.screens.CreateGalleryAppScreenV2
import com.webtoapp.ui.screens.CreateGoAppScreen
import com.webtoapp.ui.screens.CreateHtmlAppScreen
import com.webtoapp.ui.screens.CreateMediaAppScreen
import com.webtoapp.ui.screens.CreateMultiWebAppScreen
import com.webtoapp.ui.screens.CreateNodeJsAppScreen
import com.webtoapp.ui.screens.CreateOfflinePackScreen
import com.webtoapp.ui.screens.CreatePhpAppScreen
import com.webtoapp.ui.screens.CreatePythonAppScreen
import com.webtoapp.ui.screens.CreateWordPressAppScreen
import com.webtoapp.ui.screens.PluginManagerScreen
import com.webtoapp.ui.screens.FileManagerScreen
import com.webtoapp.ui.screens.HomeScreen
import com.webtoapp.ui.screens.HostsAdBlockScreen
import com.webtoapp.ui.screens.LinuxEnvironmentScreen
import com.webtoapp.ui.screens.PluginEditorScreen
import com.webtoapp.ui.screens.ModuleMarketScreen
import com.webtoapp.ui.screens.PortManagerScreen
import com.webtoapp.ui.screens.PlayStoreScreen
import com.webtoapp.ui.screens.RuntimeDepsScreen
import com.webtoapp.ui.screens.StatsScreen
import com.webtoapp.ui.viewmodel.MainViewModel
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.currentKoinScope
import org.koin.core.scope.Scope

object Routes {
    const val HOME = "home"

    const val CREATE_APP = "create_app"
    const val CREATE_MEDIA_APP = "create_media_app"
    const val CREATE_GALLERY_APP = "create_gallery_app"
    const val CREATE_HTML_APP = "create_html_app"
    const val CREATE_FRONTEND_APP = "create_frontend_app"
    const val CREATE_NODEJS_APP = "create_nodejs_app"
    const val CREATE_WORDPRESS_APP = "create_wordpress_app"
    const val CREATE_PHP_APP = "create_php_app"
    const val CREATE_PYTHON_APP = "create_python_app"
    const val CREATE_GO_APP = "create_go_app"
    const val CREATE_MULTI_WEB_APP = "create_multi_web_app"
    const val CREATE_OFFLINE_PACK = "create_offline_pack"
    const val LINUX_ENVIRONMENT = "linux_environment"

    const val EDIT_APP = "edit_app/{appId}"
    const val EDIT_WEB_APP = "edit_web_app/{appId}"
    const val EDIT_MEDIA_APP = "edit_media_app/{appId}"
    const val EDIT_GALLERY_APP = "edit_gallery_app/{appId}"
    const val EDIT_HTML_APP = "edit_html_app/{appId}"
    const val EDIT_FRONTEND_APP = "edit_frontend_app/{appId}"
    const val EDIT_NODEJS_APP = "edit_nodejs_app/{appId}"
    const val EDIT_PHP_APP = "edit_php_app/{appId}"
    const val EDIT_PYTHON_APP = "edit_python_app/{appId}"
    const val EDIT_GO_APP = "edit_go_app/{appId}"
    const val EDIT_MULTI_WEB_APP = "edit_multi_web_app/{appId}"

    const val APP_MODIFIER = "app_modifier"
    const val APP_MODIFIER_MODIFY = "app_modifier/modify/{packageName}"
    const val AI_SETTINGS = "ai_settings"
    const val AGENT = "agent"
    const val BROWSER_KERNEL = "browser_kernel"
    const val HOSTS_ADBLOCK = "hosts_adblock"
    const val PLUGINS = "plugins"
    const val PLUGIN_MARKET = "plugin_market"
    const val PLUGIN_MARKET_WITH_TAB = "plugin_market?initialTab={initialTab}"
    const val PLUGIN_EDITOR = "plugin_editor"
    const val PLUGIN_EDITOR_EDIT = "plugin_editor/{pluginId}"
    const val RUNTIME_DEPS = "runtime_deps"
    const val PORT_MANAGER = "port_manager"
    const val STATS = "stats"
    const val BACKUP = "data_backup"
    const val ABOUT = "about"
    const val SETTINGS = "settings"
    const val PLAY_STORE = "play_store?appId={appId}&autoStart={autoStart}"
    const val FILE_MANAGER = "file_manager"
    const val BUILD_APK = "build_apk/{appId}"

    fun playStore(appId: Long? = null, autoStart: Boolean = false): String {
        val id = appId?.toString() ?: ""
        return "play_store?appId=$id&autoStart=$autoStart"
    }

    fun buildApk(appId: Long) = "build_apk/$appId"
    fun pluginMarket(tab: Int = 0) = "plugin_market?initialTab=$tab"

    fun editApp(appId: Long) = "edit_app/$appId"
    fun editWebApp(appId: Long) = "edit_web_app/$appId"
    fun editMediaApp(appId: Long) = "edit_media_app/$appId"
    fun editGalleryApp(appId: Long) = "edit_gallery_app/$appId"
    fun editHtmlApp(appId: Long) = "edit_html_app/$appId"
    fun editFrontendApp(appId: Long) = "edit_frontend_app/$appId"
    fun editNodeJsApp(appId: Long) = "edit_nodejs_app/$appId"
    fun editPhpApp(appId: Long) = "edit_php_app/$appId"
    fun editPythonApp(appId: Long) = "edit_python_app/$appId"
    fun editGoApp(appId: Long) = "edit_go_app/$appId"
    fun editMultiWebApp(appId: Long) = "edit_multi_web_app/$appId"
    fun editPlugin(pluginId: String) = "plugin_editor/$pluginId"
    fun appModifierModify(packageName: String) = "app_modifier/modify/$packageName"
}

private fun NavController.popBackStackSafely(source: NavBackStackEntry? = null): Boolean {
    val entry = currentBackStackEntry ?: return false
    if (source != null && entry !== source) return false
    val required = if (source == null) Lifecycle.State.RESUMED else Lifecycle.State.STARTED
    if (!entry.lifecycle.currentState.isAtLeast(required)) return false
    return popBackStack()
}

@Composable
private fun editorSave(navController: NavController, entry: NavBackStackEntry): EditorSaveViewModel {
    val save = viewModel<EditorSaveViewModel>(viewModelStoreOwner = entry)
    val state by save.state.collectAsStateWithLifecycle()
    val saving = state as? EditorSaveState.Saving
    BackHandler(enabled = saving != null) {}
    LaunchedEffect(state) {
        if (state == EditorSaveState.Saved) {
            entry.lifecycle.withResumed {
                if (navController.currentBackStackEntry == entry) navController.popBackStackSafely()
            }
        }
    }
    if (saving?.showProgress == true) {
        WtaAlertDialog(
            onDismissRequest = {},
            title = Strings.saving,
            confirmButton = {},
            content = { WtaLoadingIndicator() },
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
        )
    }
    (state as? EditorSaveState.Failed)?.let { failure ->
        WtaAlertDialog(
            onDismissRequest = save::dismissError,
            title = Strings.saveFailed,
            text = failure.message.takeUnless { it == Strings.saveFailed },
            confirmButton = {
                TextButton(onClick = save::dismissError) { Text(Strings.close) }
            }
        )
    }
    return save
}

private fun NavBackStackEntry.editor(scope: Scope): MainViewModel {
    val factory = viewModelFactory { initializer { scope.get<MainViewModel>() } }
    return ViewModelProvider.create(this, factory)[MainViewModel::class]
}

private class ProjectEditorSource : ViewModel() {
    var project by mutableStateOf<WebApp?>(null)
}

private fun NavBackStackEntry.projectSource(): ProjectEditorSource {
    val factory = viewModelFactory { initializer { ProjectEditorSource() } }
    return ViewModelProvider.create(this, factory)[ProjectEditorSource::class]
}

@Composable
private fun ProjectEditorDestination(
    entry: NavBackStackEntry,
    navController: NavController,
    projects: MainViewModel,
    content: @Composable (WebApp, EditorSaveViewModel, () -> Unit) -> Unit
) {
    val save = editorSave(navController, entry)
    val back: () -> Unit = { if (!save.isSaving) navController.popBackStackSafely(entry) }
    val source = remember(entry) { entry.projectSource() }
    val app = source.project
    if (app != null) {
        content(app, save, back)
        return
    }
    val id = entry.arguments?.getLong("appId") ?: 0L
    var error by remember(entry) { mutableStateOf<String?>(null) }
    var attempt by remember(entry) { mutableStateOf(0) }
    LaunchedEffect(entry, attempt) {
        error = null
        try {
            source.project = projects.getWebApp(id)
            if (source.project == null) error = Strings.appNotFound
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = failure.message ?: Strings.loadFailed
        }
    }
    WtaScreen(title = Strings.editApp, onBack = back) {
        val message = error
        if (message == null) WtaLoadingState()
        else WtaErrorState(message = message, retryLabel = Strings.retry, onRetry = { attempt++ })
    }
}

@Composable
private fun AppEditorDestination(
    navController: NavController,
    entry: NavBackStackEntry,
    initialCategory: Long? = null
) {
    val scope = currentKoinScope()
    val editor = remember(entry) { entry.editor(scope) }
    val previewScope = rememberCoroutineScope()
    val category = rememberSaveable { initialCategory ?: 0L }
    val id = entry.savedStateHandle.get<Long>("savedEditorId") ?: entry.arguments?.getLong("appId")?.takeIf { it > 0 }
    var ready by remember(editor) { mutableStateOf(editor.currentApp.value != null) }
    var loadError by remember(editor) { mutableStateOf<String?>(null) }
    var attempt by remember { mutableStateOf(0) }
    val back: () -> Unit = { navController.popBackStackSafely(entry) }
    LaunchedEffect(editor, attempt) {
        if (ready) return@LaunchedEffect
        loadError = null
        try {
            ready = editor.openEditor(id, category)
            if (!ready) loadError = Strings.appNotFound
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            loadError = e.message ?: Strings.loadFailed
        }
    }
    if (!ready) {
        WtaScreen(title = if (id == null) Strings.createApp else Strings.editApp, onBack = back) {
            val error = loadError
            if (error == null) WtaLoadingState()
            else WtaErrorState(message = error, retryLabel = Strings.retry, onRetry = { attempt++ })
        }
        return
    }
    CreateAppScreen(
        initialSettingKey = entry.savedStateHandle["searchTarget"],
        viewModel = editor,
        isEdit = id != null,
        onBack = back,
        onSaved = back,
        onPreview = { context, appId ->
            entry.savedStateHandle["savedEditorId"] = appId
            val app = editor.currentApp.value?.takeIf { it.id == appId }
            previewScope.launch {
                when {
                    app == null -> Toast.makeText(context, Strings.appNotFound, Toast.LENGTH_SHORT).show()
                    !AdvancedAppTypes.awaitUsable(context, app.appType) ->
                        Toast.makeText(context, Strings.advancedFeaturesOff, Toast.LENGTH_SHORT).show()
                    app.appType == AppType.GALLERY -> {
                        val gallery = app.galleryConfig
                        if (gallery != null && gallery.hasContent) GalleryPlayerActivity.launch(context, gallery, 0, appId)
                        else Toast.makeText(context, Strings.galleryEmpty, Toast.LENGTH_SHORT).show()
                    }
                    app.appType == AppType.IMAGE || app.appType == AppType.VIDEO -> MediaAppActivity.startForPreview(context, app)
                    else -> WebViewActivity.start(context, appId)
                }
            }
        },
        onOpenBrowserKernel = { navController.navigate(Routes.BROWSER_KERNEL) }
    )
}

@Composable
fun AppNavigation(
    initialEditor: String? = null,
    onEditorOpened: () -> Unit = {},
    startupDialogs: @Composable (SnackbarHostState) -> Unit = {}
) {

    val navController = rememberNavController()
    val transitions = rememberPageTransitions()
    val viewModel: MainViewModel = koinViewModel()
    val context = LocalContext.current
    val previewScope = rememberCoroutineScope()
    val scope = currentKoinScope()

    fun openProject(app: WebApp, route: String, initialize: (NavBackStackEntry) -> Unit) {
        val home = navController.currentBackStackEntry ?: return
        if (home.destination.route != Routes.HOME || home.lifecycle.currentState != Lifecycle.State.RESUMED) return
        navController.navigate(route)
        val entry = navController.currentBackStackEntry ?: return
        if (entry.arguments?.getLong("appId") == app.id) initialize(entry)
    }

    fun openEditor(app: WebApp, route: String) {
        openProject(app, route) { it.editor(scope).initializeFromHome(app) }
    }

    fun openProjectEditor(app: WebApp, route: String) {
        openProject(app, route) { it.projectSource().project = app }
    }

    val homeMessages = remember { SnackbarHostState() }
    var waitingForHome by rememberSaveable { mutableStateOf(initialEditor != null) }
    if (waitingForHome) {
        LaunchedEffect(initialEditor, navController) {
            if (initialEditor != null) {
                if (navController.currentDestination?.route == Routes.HOME) {
                    navController.navigate(initialEditor)
                }
                onEditorOpened()
            } else {
                navController.currentBackStackEntryFlow.first { it.destination.route == Routes.HOME }
                waitingForHome = false
            }
        }
    } else {
        com.webtoapp.ui.components.StartupUpdateCheck(
            onOpenAbout = { navController.navigate(Routes.ABOUT) }
        )
        startupDialogs(homeMessages)
    }

    SharedTransitionLayout(modifier = Modifier.fillMaxSize()) {
        fun NavGraphBuilder.projectEditor(
            route: String,
            content: @Composable (WebApp, EditorSaveViewModel, () -> Unit) -> Unit
        ) {
            composable(
                route = route,
                arguments = listOf(navArgument("appId") { type = NavType.LongType })
            ) { entry ->
                ProjectPage(this) {
                    ProjectEditorDestination(entry, navController, viewModel, content)
                }
            }
        }

        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier.fillMaxSize().edgeBackGesture(navController),
            enterTransition = { transitions.enter },
            exitTransition = { transitions.exit },
            popEnterTransition = { transitions.popEnter },
            popExitTransition = { transitions.popExit }
        ) {
            composable(Routes.HOME) {
                ProjectPage(this) {
                    HomeScreen(
                        viewModel = viewModel,
                        snackbarHostState = homeMessages,
                        onSearchNavigate = { route, target ->
                            if (navController.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED &&
                                navController.currentDestination?.route == Routes.HOME
                            ) {
                                navController.navigate(route)
                                navController.currentBackStackEntry?.savedStateHandle?.set("searchTarget", target)
                            }
                        },
                        onCreateApp = {
                            navController.navigate(Routes.CREATE_APP)
                        },
                        onCreateMediaApp = { navController.navigate(Routes.CREATE_MEDIA_APP) },
                        onCreateGalleryApp = { navController.navigate(Routes.CREATE_GALLERY_APP) },
                        onCreateHtmlApp = { navController.navigate(Routes.CREATE_HTML_APP) },
                        onCreateFrontendApp = { navController.navigate(Routes.CREATE_FRONTEND_APP) },
                        onCreateNodeJsApp = { navController.navigate(Routes.CREATE_NODEJS_APP) },
                        onCreateWordPressApp = { navController.navigate(Routes.CREATE_WORDPRESS_APP) },
                        onCreatePhpApp = { navController.navigate(Routes.CREATE_PHP_APP) },
                        onCreatePythonApp = { navController.navigate(Routes.CREATE_PYTHON_APP) },
                        onCreateGoApp = { navController.navigate(Routes.CREATE_GO_APP) },
                        onCreateMultiWebApp = { navController.navigate(Routes.CREATE_MULTI_WEB_APP) },
                        onCreateOfflinePack = { navController.navigate(Routes.CREATE_OFFLINE_PACK) },
                        onEditApp = { webApp ->
                            openEditor(webApp, Routes.editApp(webApp.id))
                        },
                        onEditAppCore = { webApp ->
                            when (webApp.appType) {
                                com.webtoapp.data.model.AppType.WEB -> {
                                    openEditor(webApp, Routes.editWebApp(webApp.id))
                                }
                                com.webtoapp.data.model.AppType.IMAGE,
                                com.webtoapp.data.model.AppType.VIDEO -> openProjectEditor(webApp, Routes.editMediaApp(webApp.id))
                                com.webtoapp.data.model.AppType.GALLERY -> openProjectEditor(webApp, Routes.editGalleryApp(webApp.id))
                                com.webtoapp.data.model.AppType.HTML -> openProjectEditor(webApp, Routes.editHtmlApp(webApp.id))
                                com.webtoapp.data.model.AppType.FRONTEND -> openProjectEditor(webApp, Routes.editFrontendApp(webApp.id))
                                com.webtoapp.data.model.AppType.NODEJS_APP -> openProjectEditor(webApp, Routes.editNodeJsApp(webApp.id))
                                com.webtoapp.data.model.AppType.WORDPRESS -> {
                                    openEditor(webApp, Routes.editApp(webApp.id))
                                }
                                com.webtoapp.data.model.AppType.PHP_APP -> openProjectEditor(webApp, Routes.editPhpApp(webApp.id))
                                com.webtoapp.data.model.AppType.PYTHON_APP -> openProjectEditor(webApp, Routes.editPythonApp(webApp.id))
                                com.webtoapp.data.model.AppType.GO_APP -> openProjectEditor(webApp, Routes.editGoApp(webApp.id))
                                com.webtoapp.data.model.AppType.MULTI_WEB -> openProjectEditor(webApp, Routes.editMultiWebApp(webApp.id))
                            }
                        },
                        onPreviewApp = { summary ->
                            previewScope.launch {
                                if (!AdvancedAppTypes.awaitUsable(context, summary.appType)) {
                                    Toast.makeText(context, Strings.advancedFeaturesOff, Toast.LENGTH_SHORT).show()
                                } else when (summary.appType) {
                                    AppType.GALLERY -> {
                                        val config = viewModel.getWebApp(summary.id)?.galleryConfig
                                            ?: return@launch
                                        GalleryPlayerActivity.launch(context, config, 0, summary.id)
                                    }
                                    AppType.IMAGE, AppType.VIDEO -> {
                                        val app = viewModel.getWebApp(summary.id) ?: return@launch
                                        MediaAppActivity.startForPreview(context, app)
                                    }
                                    else -> WebViewActivity.start(context, summary.id)
                                }
                            }
                        },
                        onOpenAppModifier = { navController.navigate(Routes.APP_MODIFIER) },
                        onOpenAiSettings = { navController.navigate(Routes.AI_SETTINGS) },
                        onOpenAgent = { navController.navigate(Routes.AGENT) },
                        onOpenPlugins = { navController.navigate(Routes.PLUGINS) },
                        onOpenLinuxEnvironment = { navController.navigate(Routes.LINUX_ENVIRONMENT) },
                        onOpenBrowserKernel = { navController.navigate(Routes.BROWSER_KERNEL) },
                        onOpenHostsAdBlock = { navController.navigate(Routes.HOSTS_ADBLOCK) },
                        onOpenRuntimeDeps = { navController.navigate(Routes.RUNTIME_DEPS) },
                        onOpenPortManager = { navController.navigate(Routes.PORT_MANAGER) },
                        onOpenStats = { navController.navigate(Routes.STATS) },
                        onOpenBackup = { navController.navigate(Routes.BACKUP) },
                        onOpenAbout = { navController.navigate(Routes.ABOUT) },
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                        onOpenPlayStore = { navController.navigate(Routes.playStore()) },
                        onOpenFileManager = { navController.navigate(Routes.FILE_MANAGER) },
                        onBuildApk = { project ->
                            openProject(project, Routes.buildApk(project.id)) { entry ->
                                ViewModelProvider.create(entry)[BuildSession::class].project = project
                            }
                        }
                    )
                }
            }

            composable(Routes.STATS) {
                val apps by viewModel.webAppSummaries.collectAsStateWithLifecycle()
                StatsScreen(apps = apps.orEmpty(), onBack = { navController.popBackStackSafely() })
            }

            composable(Routes.CREATE_APP) { entry ->
                AppEditorDestination(navController, entry, viewModel.selectedCategoryId.value)
            }

            composable(Routes.CREATE_MEDIA_APP) { backStackEntry ->
                val save = editorSave(navController, backStackEntry)
                CreateMediaAppScreen(
                    onBack = { if (!save.isSaving) navController.popBackStackSafely() },
                    onCreated = { name, appType, mediaUri, mediaConfig, iconUri, themeType ->
                        save.submit {
                            viewModel.saveMediaApp(name, appType, mediaUri, mediaConfig, iconUri, themeType)
                        }
                    }
                )
            }

            composable(Routes.CREATE_GALLERY_APP) { backStackEntry ->
                val save = editorSave(navController, backStackEntry)
                CreateGalleryAppScreenV2(
                    onBack = { if (!save.isSaving) navController.popBackStackSafely() },
                    onCreated = { name, galleryConfig, iconUri, themeType, onFinished ->
                        save.submit(onFinished = onFinished) {
                            viewModel.saveGalleryApp(name, galleryConfig, iconUri, themeType)
                        }
                    }
                )
            }

            composable(
                route = "${Routes.CREATE_HTML_APP}?importDir={importDir}&projectName={projectName}",
                arguments = listOf(
                    navArgument("importDir") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("projectName") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                )
            ) { backStackEntry ->
                val save = editorSave(navController, backStackEntry)
                val importDir = backStackEntry.arguments?.getString("importDir")?.let {
                    try {
                        java.net.URLDecoder.decode(it, "UTF-8")
                    } catch (_: Exception) {
                        null
                    }
                }
                val projectName = backStackEntry.arguments?.getString("projectName")?.let {
                    try {
                        java.net.URLDecoder.decode(it, "UTF-8")
                    } catch (_: Exception) {
                        null
                    }
                }
                CreateHtmlAppScreen(
                    onBack = { if (!save.isSaving) navController.popBackStackSafely() },
                    onCreated = { name, htmlConfig, iconUri, themeType ->
                        save.submit {
                            viewModel.saveHtmlApp(name, htmlConfig, iconUri, themeType)
                        }
                    },
                    onZipCreated = {
                        name: String,
                        extractedDir: String,
                        entryFile: String,
                        iconUri: Uri?,
                        enableJs: Boolean,
                        enableStorage: Boolean,
                        loadMode: HtmlLoadMode,
                        port: Int,
                        portConflictMode: com.webtoapp.data.model.PortConflictMode ->
                        save.submit {
                            viewModel.saveZipHtmlApp(
                                name = name,
                                extractedDir = extractedDir,
                                entryFile = entryFile,
                                iconUri = iconUri,
                                enableJavaScript = enableJs,
                                enableLocalStorage = enableStorage,
                                loadMode = loadMode,
                                port = port,
                                portConflictMode = portConflictMode
                            )
                        }
                    },
                    importDir = importDir,
                    importProjectName = projectName
                )
            }

            composable(Routes.CREATE_FRONTEND_APP) { backStackEntry ->
                val save = editorSave(navController, backStackEntry)
                CreateFrontendAppScreen(
                    onBack = { if (!save.isSaving) navController.popBackStackSafely() },
                    onCreated = { name, outputPath, iconUri, framework ->
                        save.submit {
                            viewModel.saveFrontendApp(
                                name = name,
                                outputPath = outputPath,
                                iconUri = iconUri,
                                framework = framework.name
                            )
                        }
                    },
                    onNavigateToLinuxEnv = { navController.navigate(Routes.LINUX_ENVIRONMENT) }
                )
            }

            composable(Routes.CREATE_WORDPRESS_APP) { backStackEntry ->
                val save = editorSave(navController, backStackEntry)
                CreateWordPressAppScreen(
                    onBack = { if (!save.isSaving) navController.popBackStackSafely() },
                    onCreated = { name, wordpressConfig, iconUri, themeType ->
                        save.submit {
                            viewModel.saveWordPressApp(name, wordpressConfig, iconUri, themeType)
                        }
                    }
                )
            }

            composable(Routes.CREATE_NODEJS_APP) { backStackEntry ->
                val save = editorSave(navController, backStackEntry)
                CreateNodeJsAppScreen(
                    onBack = { if (!save.isSaving) navController.popBackStackSafely() },
                    onCreated = { name, nodejsConfig, iconUri, themeType ->
                        save.submit {
                            viewModel.saveNodeJsApp(name, nodejsConfig, iconUri, themeType)
                        }
                    },
                    onOpenLinuxEnv = { navController.navigate(Routes.LINUX_ENVIRONMENT) },
                )
            }

            composable(Routes.CREATE_PHP_APP) { backStackEntry ->
                val save = editorSave(navController, backStackEntry)
                CreatePhpAppScreen(
                    onBack = { if (!save.isSaving) navController.popBackStackSafely() },
                    onCreated = { name, phpAppConfig, iconUri, themeType ->
                        save.submit {
                            viewModel.savePhpApp(name, phpAppConfig, iconUri, themeType)
                        }
                    },
                    onOpenLinuxEnv = { navController.navigate(Routes.LINUX_ENVIRONMENT) },
                )
            }

            composable(Routes.CREATE_PYTHON_APP) { backStackEntry ->
                val save = editorSave(navController, backStackEntry)
                CreatePythonAppScreen(
                    onBack = { if (!save.isSaving) navController.popBackStackSafely() },
                    onCreated = { name, pythonAppConfig, iconUri, themeType ->
                        save.submit {
                            viewModel.savePythonApp(name, pythonAppConfig, iconUri, themeType)
                        }
                    },
                    onOpenLinuxEnv = { navController.navigate(Routes.LINUX_ENVIRONMENT) },
                )
            }

            composable(Routes.CREATE_GO_APP) { backStackEntry ->
                val save = editorSave(navController, backStackEntry)
                CreateGoAppScreen(
                    onBack = { if (!save.isSaving) navController.popBackStackSafely() },
                    onCreated = { name, goAppConfig, iconUri, themeType ->
                        save.submit {
                            viewModel.saveGoApp(name, goAppConfig, iconUri, themeType)
                        }
                    }
                )
            }

            projectEditor(Routes.EDIT_PHP_APP) { app, save, back ->
                CreatePhpAppScreen(
                    existingApp = app,
                    onBack = back,
                    onCreated = { name, phpAppConfig, iconUri, themeType ->
                        save.submit {
                            viewModel.updatePhpApp(app.id, name, phpAppConfig, iconUri, themeType)
                        }
                    },
                    onOpenLinuxEnv = { navController.navigate(Routes.LINUX_ENVIRONMENT) },
                )
            }

            projectEditor(Routes.EDIT_PYTHON_APP) { app, save, back ->
                CreatePythonAppScreen(
                    existingApp = app,
                    onBack = back,
                    onCreated = { name, pythonAppConfig, iconUri, themeType ->
                        save.submit {
                            viewModel.updatePythonApp(app.id, name, pythonAppConfig, iconUri, themeType)
                        }
                    },
                    onOpenLinuxEnv = { navController.navigate(Routes.LINUX_ENVIRONMENT) },
                )
            }

            projectEditor(Routes.EDIT_GO_APP) { app, save, back ->
                CreateGoAppScreen(
                    existingApp = app,
                    onBack = back,
                    onCreated = { name, goAppConfig, iconUri, themeType ->
                        save.submit {
                            viewModel.updateGoApp(app.id, name, goAppConfig, iconUri, themeType)
                        }
                    }
                )
            }

            composable(Routes.CREATE_MULTI_WEB_APP) { backStackEntry ->
                val save = editorSave(navController, backStackEntry)
                CreateMultiWebAppScreen(
                    onBack = { if (!save.isSaving) navController.popBackStackSafely() },
                    onCreated = { name, multiWebConfig, iconUri, injectScripts, themeType, pluginsEnabled, pluginIds, preserveIconShape, nativeLaunchSceneJson, systemAutofillEnabled, webViewLoginsEnabled, geckoLoginsEnabled ->
                        save.submit {
                            viewModel.saveMultiWebApp(
                                name, multiWebConfig, iconUri, injectScripts, themeType,
                                pluginsEnabled, pluginIds.toList(), preserveIconShape, nativeLaunchSceneJson,
                                systemAutofillEnabled = systemAutofillEnabled,
                                webViewLoginsEnabled = webViewLoginsEnabled,
                                geckoLoginsEnabled = geckoLoginsEnabled
                            )
                        }
                    }
                )
            }

            projectEditor(Routes.EDIT_MULTI_WEB_APP) { app, save, back ->
                CreateMultiWebAppScreen(
                    existingApp = app,
                    onBack = back,
                    onCreated = { name, multiWebConfig, iconUri, injectScripts, themeType, pluginsEnabled, pluginIds, preserveIconShape, nativeLaunchSceneJson, systemAutofillEnabled, webViewLoginsEnabled, geckoLoginsEnabled ->
                        save.submit {
                            viewModel.updateMultiWebApp(
                                app.id, name, multiWebConfig, iconUri, injectScripts, themeType,
                                pluginsEnabled, pluginIds.toList(), preserveIconShape, nativeLaunchSceneJson,
                                systemAutofillEnabled = systemAutofillEnabled,
                                webViewLoginsEnabled = webViewLoginsEnabled,
                                geckoLoginsEnabled = geckoLoginsEnabled
                            )
                        }
                    }
                )
            }

            composable(Routes.CREATE_OFFLINE_PACK) { backStackEntry ->
                val save = editorSave(navController, backStackEntry)
                val draft = viewModel<OfflinePackDraftViewModel>(viewModelStoreOwner = backStackEntry)
                val state by draft.state.collectAsStateWithLifecycle()
                CreateOfflinePackScreen(
                    state = state,
                    onBack = { if (!save.isSaving) navController.popBackStackSafely() },
                    onStartScrape = draft::prepare,
                    onClosePreview = { if (!save.isSaving) draft.discard() },
                    onDismissError = draft::discard,
                    onSavePack = { pack ->
                        if (draft.beginSaving()) {
                            val accepted = save.submit(onFinished = draft::finishSaving) {
                                viewModel.saveOfflinePack(pack)
                            }
                            if (!accepted) draft.finishSaving(false)
                        }
                    }
                )
            }

            composable(Routes.LINUX_ENVIRONMENT) {
                LinuxEnvironmentScreen(
                    onBack = { navController.popBackStackSafely() },
                    onOpenRuntimes = { navController.navigate(Routes.RUNTIME_DEPS) }
                )
            }

            for (route in listOf(Routes.EDIT_APP, Routes.EDIT_WEB_APP)) {
                composable(
                    route = route,
                    arguments = listOf(navArgument("appId") { type = NavType.LongType })
                ) { entry ->
                    ProjectPage(this) {
                        AppEditorDestination(navController, entry)
                    }
                }
            }

            projectEditor(Routes.EDIT_MEDIA_APP) { app, save, back ->
                CreateMediaAppScreen(
                    existingApp = app,
                    onBack = back,
                    onCreated = { name, appType, mediaUri, mediaConfig, iconUri, themeType ->
                        save.submit {
                            viewModel.updateMediaApp(app.id, name, appType, mediaUri, mediaConfig, iconUri, themeType)
                        }
                    }
                )
            }

            projectEditor(Routes.EDIT_GALLERY_APP) { app, save, back ->
                CreateGalleryAppScreenV2(
                    existingApp = app,
                    onBack = back,
                    onCreated = { name, galleryConfig, iconUri, themeType, onFinished ->
                        save.submit(onFinished = onFinished) {
                            viewModel.updateGalleryApp(app.id, name, galleryConfig, iconUri, themeType)
                        }
                    }
                )
            }

            projectEditor(Routes.EDIT_HTML_APP) { app, save, back ->
                CreateHtmlAppScreen(
                    existingApp = app,
                    onBack = back,
                    onCreated = { name, htmlConfig, iconUri, themeType ->
                        save.submit {
                            viewModel.updateHtmlApp(app.id, name, htmlConfig, iconUri, themeType)
                        }
                    },
                    onZipCreated = { name, extractedDir, entryFile, iconUri, enableJs, enableStorage, loadMode, port, portConflictMode ->
                        save.submit {
                            viewModel.updateZipHtmlApp(
                                appId = app.id,
                                name = name,
                                extractedDir = extractedDir,
                                entryFile = entryFile,
                                iconUri = iconUri,
                                enableJavaScript = enableJs,
                                enableLocalStorage = enableStorage,
                                loadMode = loadMode,
                                port = port,
                                portConflictMode = portConflictMode
                            )
                        }
                    }
                )
            }

            projectEditor(Routes.EDIT_FRONTEND_APP) { app, save, back ->
                CreateFrontendAppScreen(
                    existingApp = app,
                    onBack = back,
                    onCreated = { name, outputPath, iconUri, framework ->
                        save.submit {
                            viewModel.updateFrontendApp(app.id, name, outputPath, iconUri, framework.name)
                        }
                    },
                    onNavigateToLinuxEnv = { navController.navigate(Routes.LINUX_ENVIRONMENT) }
                )
            }

            projectEditor(Routes.EDIT_NODEJS_APP) { app, save, back ->
                CreateNodeJsAppScreen(
                    existingApp = app,
                    onBack = back,
                    onCreated = { name, nodejsConfig, iconUri, themeType ->
                        save.submit {
                            viewModel.updateNodeJsApp(app.id, name, nodejsConfig, iconUri, themeType)
                        }
                    },
                    onOpenLinuxEnv = { navController.navigate(Routes.LINUX_ENVIRONMENT) },
                )
            }

            composable(Routes.APP_MODIFIER) {
                AppModifierScreen(
                    onBack = { navController.popBackStackSafely() },
                    onSelectApp = { packageName ->
                        navController.navigate(Routes.appModifierModify(packageName))
                    }
                )
            }

            composable(
                route = Routes.APP_MODIFIER_MODIFY,
                arguments = listOf(navArgument("packageName") { type = NavType.StringType })
            ) { backStackEntry ->
                val packageName = backStackEntry.arguments?.getString("packageName").orEmpty()
                AppModifyFullScreen(
                    packageName = packageName,
                    onBack = { navController.popBackStackSafely() }
                )
            }

            composable(
                route = "${Routes.AI_SETTINGS}?addModel={addModel}",
                arguments = listOf(navArgument("addModel") {
                    type = NavType.BoolType
                    defaultValue = false
                })
            ) { entry ->
                AiSettingsScreen(
                    onBack = { navController.popBackStackSafely() },
                    startAddingModel = entry.arguments?.getBoolean("addModel") == true
                )
            }

            composable(Routes.AGENT) {
                AgentScreen(
                    onBack = { navController.popBackStackSafely() },
                    onOpenAiSettings = { navController.navigate(Routes.AI_SETTINGS) },
                    onAddModel = { navController.navigate("${Routes.AI_SETTINGS}?addModel=true") },
                    onOpenApp = { appId -> navController.navigate(Routes.editApp(appId)) }
                )
            }

            composable(Routes.BROWSER_KERNEL) {
                BrowserKernelScreen(onBack = { navController.popBackStackSafely() })
            }

            composable(Routes.HOSTS_ADBLOCK) {
                HostsAdBlockScreen(onBack = { navController.popBackStackSafely() })
            }

            composable(Routes.RUNTIME_DEPS) {
                RuntimeDepsScreen(onBack = { navController.popBackStackSafely() })
            }

            composable(Routes.PORT_MANAGER) {
                PortManagerScreen(onBack = { navController.popBackStackSafely() })
            }

            composable(
                route = Routes.PLAY_STORE,
                arguments = listOf(
                    navArgument("appId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = ""
                    },
                    navArgument("autoStart") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = "false"
                    }
                )
            ) { backStackEntry ->
                val rawAppId = backStackEntry.arguments?.getString("appId").orEmpty()
                val initialAppId = rawAppId.toLongOrNull()
                val autoStart = backStackEntry.arguments?.getString("autoStart")?.equals("true", ignoreCase = true) == true
                ProjectPage(this) {
                    PlayStoreScreen(
                        onBack = { navController.popBackStackSafely(backStackEntry) },
                        initialAppId = initialAppId,
                        onCreate = { navController.navigate(Routes.CREATE_APP) },
                        onEdit = { navController.navigate(Routes.editApp(it)) },
                        onConfigure = { navController.navigate(Routes.buildApk(it)) },
                        onBackup = { navController.navigate(Routes.BACKUP) },
                        onAbout = { navController.navigate(Routes.ABOUT) },
                        autoStartExport = autoStart,
                        viewModel = viewModel
                    )
                }
            }

            composable(Routes.FILE_MANAGER) {
                FileManagerScreen(onBack = { navController.popBackStackSafely() })
            }

            composable(
                route = Routes.BUILD_APK,
                arguments = listOf(navArgument("appId") { type = NavType.LongType })
            ) { backStackEntry ->
                val appId = backStackEntry.arguments?.getLong("appId") ?: 0L
                ProjectPage(this) {
                    BuildApkScreen(
                        onOpenBrowserKernel = { navController.navigate(Routes.BROWSER_KERNEL) },
                        appId = appId,
                        onBack = { navController.popBackStackSafely(backStackEntry) },
                        onExportAab = { project ->
                            if (navController.currentBackStackEntry === backStackEntry) {
                                navController.navigate(Routes.playStore(appId = project.id, autoStart = true))
                                navController.currentBackStackEntry?.let { entry ->
                                    ViewModelProvider.create(entry)[AabExportSession::class].select(project)
                                }
                            }
                        }
                    )
                }
            }

            composable(Routes.BACKUP) { entry ->
                DataBackupScreen(viewModel, onBack = { navController.popBackStackSafely(entry) })
            }

            composable(Routes.ABOUT) { entry ->
                com.webtoapp.ui.screens.SearchDestination(entry.savedStateHandle["searchTarget"]) {
                    AboutScreen(onBack = { navController.popBackStackSafely() })
                }
            }

            composable(Routes.SETTINGS) { entry ->
                com.webtoapp.ui.screens.SearchDestination(entry.savedStateHandle["searchTarget"]) {
                    SettingsScreen(onBack = { navController.popBackStackSafely() })
                }
            }

            composable(Routes.PLUGINS) { entry ->
                PluginManagerScreen(
                    initialPluginId = entry.savedStateHandle["searchTarget"],
                    onNavigateBack = { navController.popBackStackSafely() },
                    onNavigateToEditor = { pluginId ->
                        if (pluginId == null) {
                            navController.navigate(Routes.PLUGIN_EDITOR)
                        } else {
                            navController.navigate(Routes.editPlugin(pluginId))
                        }
                    },
                    onNavigateToMarket = { navController.navigate(Routes.pluginMarket(0)) }
                )
            }

            composable(
                route = "${Routes.PLUGIN_MARKET}?initialTab={initialTab}",
                arguments = listOf(
                    navArgument("initialTab") {
                        type = androidx.navigation.NavType.StringType
                        defaultValue = "0"
                        nullable = true
                    }
                )
            ) { backStackEntry ->
                val rawTab = backStackEntry.arguments?.getString("initialTab") ?: "0"
                val initialTab = rawTab.toIntOrNull() ?: 0
                ModuleMarketScreen(
                    initialItemKey = backStackEntry.savedStateHandle["searchTarget"],
                    onNavigateBack = { navController.popBackStackSafely() },
                    initialTab = initialTab,
                    onOpenHostsAdBlock = { navController.navigate(Routes.HOSTS_ADBLOCK) }
                )
            }

            composable(Routes.PLUGIN_EDITOR) {
                PluginEditorScreen(
                    pluginId = null,
                    onNavigateBack = { navController.popBackStackSafely() }
                )
            }

            composable(
                route = Routes.PLUGIN_EDITOR_EDIT,
                arguments = listOf(navArgument("pluginId") { type = NavType.StringType })
            ) { backStackEntry ->
                val pluginId = backStackEntry.arguments?.getString("pluginId")
                PluginEditorScreen(
                    pluginId = pluginId,
                    onNavigateBack = { navController.popBackStackSafely() }
                )
            }
        }
    }
}
