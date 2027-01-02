package com.webtoapp.ui.viewmodel

import com.webtoapp.core.host.icons.IconImage
import com.webtoapp.util.FaviconFetcher
import com.webtoapp.util.WebsiteIcons
import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.webtoapp.core.home.AppListSortStore
import com.webtoapp.core.host.html.HtmlHistory
import com.webtoapp.core.host.html.HtmlUpdate
import com.webtoapp.core.host.html.withHtmlVersion
import kotlinx.coroutines.sync.withLock
import com.webtoapp.core.host.files.EditorScriptFiles
import com.webtoapp.data.dao.WebAppSummary
import com.webtoapp.data.dao.CategoryMove
import com.webtoapp.data.dao.CategoryConflict
import com.webtoapp.data.home.AppListSort
import com.webtoapp.data.home.mergeVisibleOrder
import com.webtoapp.data.home.sortedForHome
import com.webtoapp.data.model.*
import com.webtoapp.data.repository.AppCategoryRepository
import com.webtoapp.ui.theme.ThemeManager
import com.webtoapp.util.HtmlStorage
import com.webtoapp.util.MediaStorage
import com.webtoapp.util.SplashStorage
import com.webtoapp.data.repository.WebAppRepository
import com.webtoapp.util.IconStorage
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.pwa.PwaAnalyzer
import com.webtoapp.core.pwa.PwaAnalysisResult
import com.webtoapp.core.pwa.PwaAnalysisState
import com.webtoapp.core.pwa.PwaHttpClient
import com.webtoapp.core.pwa.PwaDataSource
import android.content.Context
import com.webtoapp.util.HtmlProjectHelper
import kotlinx.coroutines.Dispatchers
import com.webtoapp.core.script.UserScriptStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import java.io.File
import okhttp3.Request

class MainViewModel(
    application: Application,
    private val repository: WebAppRepository,
    private val categoryRepository: AppCategoryRepository
) : AndroidViewModel(application) {

    internal val projectNames by lazy { ProjectNameEditor(repository, viewModelScope) }
    internal val backupImport by lazy { BackupImport(getApplication(), repository, viewModelScope) }
    internal val projectBackup by lazy { SelectedProjectBackup(getApplication(), repository, viewModelScope) }

    val webApps: StateFlow<List<WebApp>> by lazy {
        repository.allWebApps.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    }

    val webAppSummaries: StateFlow<List<WebAppSummary>?> by lazy {
        repository.allWebAppSummaries.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    }

    val categories: StateFlow<List<AppCategory>> by lazy {
        categoryRepository.allCategories.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    }

    private val categoryFilterStore by lazy { com.webtoapp.core.category.CategoryFilterStore(application) }
    private val appListSortStore by lazy { AppListSortStore(application) }

    private val _selectedCategoryId by lazy {
        val selection = MutableStateFlow<Long?>(null)
        viewModelScope.launch {
            if (!categoryFilterStore.rememberEnabled) return@launch
            val saved = categoryFilterStore.loadSelection() ?: return@launch
            val restored = when {
                saved == -1L -> saved
                saved > 0L -> {
                    val existing = categoryRepository.allCategories.first()
                    saved.takeIf { id -> existing.any { it.id == id } }
                }
                else -> null
            }
            selection.compareAndSet(null, restored)
        }
        selection
    }
    val selectedCategoryId: StateFlow<Long?> by lazy { _selectedCategoryId.asStateFlow() }

    private val _currentApp = MutableStateFlow<WebApp?>(null)
    val currentApp: StateFlow<WebApp?> = _currentApp.asStateFlow()

    private val editor = lazy { EditorHistory() }
    private val history by editor
    val editState get() = history.state
    internal val editControls get() = history.controls
    internal val savedEditState: EditState get() = history.baseline
    private val _preparingEdit = MutableStateFlow(false)
    val preparingEdit = _preparingEdit.asStateFlow()
    private val _previewId = MutableStateFlow<Long?>(null)
    val previewId = _previewId.asStateFlow()
    private var creationCategoryId: Long? = null

    private val _uiState = MutableStateFlow<UiState>(UiState.Idle)
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private val _appListSort by lazy { MutableStateFlow(appListSortStore.load()) }
    val appListSort: StateFlow<AppListSort> by lazy { _appListSort.asStateFlow() }

    fun setAppListSort(sort: AppListSort) {
        if (_appListSort.value == sort) return
        _appListSort.value = sort
        appListSortStore.save(sort)
    }

    fun switchToCustomOrder(visibleIds: List<Long>) {
        if (visibleIds.isEmpty()) return
        if (_appListSort.value != AppListSort.CUSTOM) {
            _appListSort.value = AppListSort.CUSTOM
            appListSortStore.save(AppListSort.CUSTOM)
        }
        saveVisibleHomeOrder(visibleIds)
    }

    fun saveVisibleHomeOrder(visibleIdsInOrder: List<Long>) {
        if (visibleIdsInOrder.isEmpty()) return
        viewModelScope.launch {
            try {
                val fullIds = (webAppSummaries.value ?: return@launch)
                    .sortedForHome(AppListSort.CUSTOM)
                    .map { it.id }
                repository.setHomeSortOrder(mergeVisibleOrder(fullIds, visibleIdsInOrder))
            } catch (e: Exception) {
                _uiState.value = UiState.Error(e.message ?: Strings.saveFailed)
            }
        }
    }

    private val _pwaAnalysisState = MutableStateFlow<PwaAnalysisState>(PwaAnalysisState.Idle)
    val pwaAnalysisState: StateFlow<PwaAnalysisState> = _pwaAnalysisState.asStateFlow()

    override fun onCleared() {
        super.onCleared()

        if (editor.isInitialized()) editState.value.iconBitmap?.recycle()
    }

    internal suspend fun searchProjects() = repository.allWebApps.first()

    suspend fun getWebApp(id: Long): WebApp? = repository.getWebApp(id)

    internal val homeDeletion by lazy {
        HomeDeletion(getApplication(), repository, viewModelScope) { message ->
            _uiState.value = UiState.Error(message)
        }
    }

    private val _categoryMove = MutableStateFlow<CategoryMove?>(null)
    val categoryMove = _categoryMove.asStateFlow()
    private val _moving = MutableStateFlow(false)
    val moving = _moving.asStateFlow()

    fun moveApps(apps: List<WebAppSummary>, destination: AppCategory?) {
        if (apps.isEmpty()) return
        changeCategories {
            _categoryMove.value = categoryRepository.moveApps(apps.associate { it.id to it.categoryId }, destination)
        }
    }

    fun finishMove(move: CategoryMove, undo: Boolean) {
        if (!_categoryMove.compareAndSet(move, null)) return
        if (undo) changeCategories { categoryRepository.undoMove(move) }
    }

    private fun changeCategories(change: suspend () -> Unit) {
        if (!_moving.compareAndSet(false, true)) return
        _categoryMove.value = null
        viewModelScope.launch {
            try {
                change()
            } catch (e: CancellationException) {
                throw e
            } catch (e: CategoryConflict) {
                _uiState.value = UiState.Error(Strings.categoryMoveConflict)
            } catch (e: Exception) {
                _uiState.value = UiState.Error(Strings.moveFailed.replaceFirst("%s", e.message ?: Strings.saveFailed))
            } finally {
                _moving.value = false
            }
        }
    }

    internal fun editorReady(id: Long?, categoryId: Long?): Boolean {
        if (_currentApp.value?.id != id) return false
        if (id == null) creationCategoryId = categoryId?.takeIf { it > 0L }
        return true
    }

    suspend fun openEditor(id: Long?, categoryId: Long?): Boolean {
        if (editorReady(id, categoryId)) return true
        val app = id?.let { repository.getWebApp(it) } ?: return false
        editApp(app)
        return true
    }

    internal fun initializeFromHome(webApp: WebApp) {
        if (_currentApp.value != null) return
        if (webApp.webViewConfig.injectScripts.any { UserScriptStorage.isFileReference(it.code) }) return
        bindEditor(webApp, webApp.toEditState())
    }

    suspend fun editApp(webApp: WebApp) {
        val state = webApp.toEditState()
        val scripts = state.webViewConfig.injectScripts
        val ready = if (scripts.any { UserScriptStorage.isFileReference(it.code) }) {
            val resolved = withContext(Dispatchers.IO) {
                UserScriptStorage.internalizeScripts(getApplication(), scripts)
            }
            if (resolved.indices.any { UserScriptStorage.isFileReference(scripts[it].code) && resolved[it].code.isEmpty() }) {
                throw EditorSaveException(Strings.loadFailed)
            }
            state.copy(webViewConfig = state.webViewConfig.copy(injectScripts = resolved))
        } else state
        bindEditor(webApp, ready)
    }

    private fun bindEditor(webApp: WebApp, state: EditState) {
        history.reset(state)
        _currentApp.value = webApp
        _uiState.value = UiState.Idle
        _pwaAnalysisState.value = PwaAnalysisState.Idle
    }

    fun updateEditState(update: EditState.() -> EditState) {
        if (_uiState.value == UiState.Loading) return
        val before = editState.value
        history.update(before.update(), android.os.SystemClock.elapsedRealtime())
        afterEdit(before)
    }

    internal fun revertToSaved(restore: (EditState.(EditState) -> EditState)?) {
        if (_uiState.value == UiState.Loading || preparingEdit.value) return
        val before = editState.value
        history.revertToSaved(restore)
        afterEdit(before)
    }

    fun restoreEdit(redo: Boolean) {
        if (_uiState.value == UiState.Loading || preparingEdit.value) return
        val before = editState.value
        if (redo) history.redo() else history.undo()
        afterEdit(before)
    }

    private fun afterEdit(before: EditState) {
        if (editState.value == before) return
        if (_uiState.value is UiState.Error) resetUiState()
        if (before.url != editState.value.url) resetPwaState()
    }

    private fun prepareEdit(block: suspend () -> Unit) {
        if (_uiState.value == UiState.Loading || !_preparingEdit.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.value = UiState.Error(e.message ?: Strings.loadFailed)
            } finally {
                _preparingEdit.value = false
            }
        }
    }

    fun updateRuntimePermissions(transform: (ApkRuntimePermissions) -> ApkRuntimePermissions) {
        updateEditState {
            val currentExport = apkExportConfig
            copy(
                apkExportConfig = currentExport.copy(
                    runtimePermissions = transform(currentExport.runtimePermissions)
                )
            )
        }
    }

    fun analyzePwa(url: String) {
        if (url.isBlank()) return
        val project = editState.value
        viewModelScope.launch {
            _pwaAnalysisState.value = PwaAnalysisState.Analyzing
            try {
                val result = PwaAnalyzer.analyze(
                    url,
                    project.apkExportConfig.networkTrustConfig,
                    project.webViewConfig.antiCapture
                )
                if (editState.value.url != project.url) return@launch
                _pwaAnalysisState.value = if (result.errorMessage != null) {
                    PwaAnalysisState.Error(result.errorMessage)
                } else {
                    PwaAnalysisState.Success(result)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (editState.value.url != project.url) return@launch
                AppLogger.e("MainViewModel", "PWA analysis error", e)
                _pwaAnalysisState.value = PwaAnalysisState.Error(
                    e.message ?: Strings.pwaAnalysisFailed
                )
            }
        }
    }

    fun applyPwaResult(result: PwaAnalysisResult) {
        val project = editState.value
        prepareEdit {
            val iconPath = result.suggestedIconUrl?.takeIf { project.savedIconPath == null && project.iconUri == null }?.let { iconUrl ->
                withContext(Dispatchers.IO) { downloadAndSaveIcon(iconUrl, project) }
            }
            var draft = editState.value
            if (project.url != draft.url) return@prepareEdit
            fun change(update: EditState.() -> EditState) {
                draft = draft.update()
            }
            result.suggestedName?.takeIf { it.isNotBlank() && draft.name.isBlank() }?.let { name ->
                change { copy(name = name) }
            }
            if (iconPath != null && draft.savedIconPath == null && draft.iconUri == null) {
                change { copy(savedIconPath = iconPath, iconUri = null) }
            }

            result.suggestedThemeColor?.let { color ->
                change {
                    copy(
                        webViewConfig = webViewConfig.copy(
                            statusBarColorMode = StatusBarColorMode.CUSTOM,
                            statusBarColor = color
                        )
                    )
                }
            }

            result.suggestedOrientation?.let { orientation ->
                val mode = when (orientation.lowercase()) {
                    "portrait", "portrait-primary", "portrait-secondary" -> OrientationMode.PORTRAIT
                    "landscape", "landscape-primary", "landscape-secondary" -> OrientationMode.LANDSCAPE
                    "any", "natural" -> OrientationMode.AUTO
                    else -> null
                }
                mode?.let {
                    change {
                        copy(webViewConfig = webViewConfig.copy(orientationMode = it))
                    }
                }
            }

            result.suggestedDisplay?.let { display ->
                when (display.lowercase()) {
                    "fullscreen" -> change {
                        copy(webViewConfig = webViewConfig.copy(
                            hideToolbar = true,
                            fullscreenEnabled = true
                        ))
                    }
                    "standalone" -> change {
                        copy(webViewConfig = webViewConfig.copy(hideToolbar = true))
                    }
                    "minimal-ui" -> {  }
                    "browser" -> {  }
                }
            }

            if (result.source == PwaDataSource.MANIFEST) {
                change {
                    copy(webViewConfig = webViewConfig.copy(pwaOfflineEnabled = true))
                }
            }

            val hosts = PwaAnalyzer.suggestDeepLinkHosts(result, draft.url)
            if (hosts.isNotEmpty()) {
                change {
                    copy(apkExportConfig = apkExportConfig.copy(
                        deepLinkEnabled = true,
                        customDeepLinkHosts = hosts
                    ))
                }
            }

            result.startUrl?.let { startUrl ->
                val currentUrl = draft.url.trim()
                if (startUrl != currentUrl && startUrl.isNotBlank()) {

                    val currentHost = PwaAnalyzer.extractHost(currentUrl)
                    val startHost = PwaAnalyzer.extractHost(startUrl)
                    if (currentHost == startHost) {
                        change { copy(url = startUrl) }
                    }
                }
            }
            updateEditState { draft }
        }
    }

    fun resetPwaState() {
        _pwaAnalysisState.value = PwaAnalysisState.Idle
    }

    private fun downloadAndSaveIcon(iconUrl: String, project: EditState): String? {
        fun store(bytes: ByteArray): String? {
            val bitmap = IconImage.decode(bytes) ?: return null
            return try {
                IconStorage.saveIconFromBitmap(getApplication(), bitmap)
            } finally {
                bitmap.recycle()
            }
        }
        if (iconUrl.startsWith("data:", true)) return IconImage.inline(iconUrl)?.let(::store)
        val address = WebsiteIcons.pageUrl(iconUrl) ?: return null
        val client = PwaHttpClient.create(
            project.apkExportConfig.networkTrustConfig,
            project.webViewConfig.antiCapture,
            "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36"
        )
        val request = Request.Builder().url(address).build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body ?: return null
            val source = body.source()
            if (body.contentLength() > IconImage.LIMIT || source.request(IconImage.LIMIT + 1)) return null
            store(source.readByteArray())
        }
    }

    fun handleIconSelected(uri: Uri) {
        prepareEdit {
            val path = withContext(Dispatchers.IO) { IconStorage.saveIconFromUri(getApplication(), uri) }
                ?: throw EditorSaveException(Strings.failedSaveIcon)
            updateEditState { copy(iconUri = Uri.parse(path), savedIconPath = path) }
        }
    }

    fun handleSplashMediaSelected(uri: Uri, type: SplashType) {
        prepareEdit {
            val path = withContext(Dispatchers.IO) { SplashStorage.saveMediaFromUri(getApplication(), uri, type) }
                ?: throw EditorSaveException(Strings.failedSaveSplash)
            updateEditState {
                copy(
                    splashMediaUri = Uri.parse(path),
                    savedSplashPath = path,
                    splashConfig = splashConfig.copy(type = type, videoStartMs = 0L, videoEndMs = 5000L, videoDurationMs = 0L)
                )
            }
        }
    }

    fun clearSplashMedia() {
        updateEditState { copy(splashMediaUri = null, savedSplashPath = null, splashConfig = splashConfig.copy(type = SplashType.IMAGE, mediaPath = null)) }
    }

    private suspend fun deleteReplacedIconIfUnused(previousPath: String?, currentPath: String?) {
        if (previousPath.isNullOrBlank() || previousPath == currentPath) return
        withContext(Dispatchers.IO) { IconStorage.deleteIcon(previousPath) }
    }

    private suspend fun deleteUnusedGalleryFiles(previous: GalleryConfig?, current: GalleryConfig?) {
        if (previous?.items.isNullOrEmpty() || previous?.items === current?.items) return
        val currentPaths = current?.items.orEmpty().mapTo(hashSetOf()) { it.path }
        val removed = previous?.items.orEmpty().filter { it.path !in currentPaths }
        if (removed.isEmpty()) return
        withContext(Dispatchers.IO) {
            val referenced = repository.allWebApps.first().asSequence()
                .flatMap { app ->
                    val single = sequenceOf(app.mediaConfig?.mediaPath, app.url, app.webViewConfig.errorPageConfig.customMediaPath)
                    single + app.galleryConfig?.items.orEmpty().asSequence().flatMap { sequenceOf(it.path, it.thumbnailPath) }
                }
                .filterNotNull()
                .toHashSet()
            removed.forEach { item ->
                if (item.path !in referenced) {
                    MediaStorage.deleteGalleryMedia(item.copy(thumbnailPath = item.thumbnailPath?.takeUnless { it in referenced }))
                }
            }
        }
    }

    fun saveApp() {
        viewModelScope.launch { commitEditor(preview = false) }
    }

    fun requestPreview() {
        viewModelScope.launch {
            if (_previewId.value == null) _previewId.value = saveAndPreview()
        }
    }

    fun consumePreview(id: Long): Boolean = _previewId.compareAndSet(id, null)

    suspend fun saveAndPreview(): Long? = commitEditor(preview = true)

    private suspend fun commitEditor(preview: Boolean): Long? {
        val initial = _uiState.value
        if (initial == UiState.Loading || initial is UiState.Success || preparingEdit.value) return null
        val state = editState.value
        val url = if (state.appType == AppType.WEB && state.url.isNotBlank()) {
            editorWebUrl(state.url)
        } else state.url.trim()
        if (!validateInput(state, url) || url == null || !_uiState.compareAndSet(initial, UiState.Loading)) return null
        val previous = _currentApp.value
        val unchanged = previous != null && !editControls.value.changed && previous.url == url
        try {
            val saved = if (previous != null && unchanged) {
                repository.getWebApp(previous.id) ?: throw EditorSaveException(Strings.appNotFound)
            } else {
                val draft = buildDraftWebApp(state, url)
                withContext(NonCancellable + Dispatchers.IO) {
                    val stored = persistEditorApp(draft, previous)
                    cleanupAfterSave(previous, stored)
                    stored
                }
            }
            _currentApp.value = saved
            if (!unchanged) {
                val stored = state.copy(url = url, savedIconPath = saved.iconPath)
                history.reset(
                    if (previous?.splashConfig?.mediaPath != null &&
                        previous.splashConfig.mediaPath == stored.savedSplashPath && saved.splashConfig == null
                    ) stored.copy(savedSplashPath = null, splashMediaUri = null)
                    else stored
                )
            }
            _uiState.value = if (preview) UiState.Idle else UiState.Success(Strings.appSavedSuccessfully)
            return saved.id
        } catch (e: CancellationException) {
            _uiState.value = UiState.Idle
            throw e
        } catch (e: Exception) {
            _uiState.value = UiState.Error(e.message ?: Strings.saveFailed)
            return null
        }
    }

    private suspend fun persistEditorApp(input: WebApp, previous: WebApp?): WebApp {
        val scripts = EditorScriptFiles(getApplication(), previous)
        val files = EditorSaveFiles(getApplication())
        var committed = false
        try {
            val staged = input.iconPath?.takeIf { FaviconFetcher.isStaged(getApplication(), it) }
            val draft = if (staged == null) input else input.copy(iconPath = files.saveIcon(Uri.fromFile(File(staged))))
            val saved = when {
                previous != null -> {
                    val app = scripts.prepare(draft)
                    if (!repository.updateWebAppIfPresent(app)) throw EditorSaveException(Strings.appNotFound)
                    app
                }
                draft.webViewConfig.injectScripts.any { it.code.length > UserScriptStorage.EXTERNAL_STORAGE_THRESHOLD } ->
                    repository.insertEditorApp(draft, scripts::prepare)
                else -> repository.insertProject(draft)
            }
            committed = true
            return saved
        } finally {
            if (!committed) {
                files.discard()
                scripts.discard()
            }
        }
    }

    private suspend fun cleanupAfterSave(previous: WebApp?, saved: WebApp) {
        if (previous == null) return
        val oldIcon = previous.iconPath?.takeUnless { it == saved.iconPath }
        val oldSplash = previous.splashConfig?.mediaPath?.takeUnless { it == saved.splashConfig?.mediaPath }
        val oldScripts = EditorScriptFiles.replaced(previous, saved)
        if (oldIcon == null && oldSplash == null && oldScripts.isEmpty()) return
        try {
            if (oldIcon != null && !repository.usesIcon(oldIcon)) IconStorage.deleteIcon(oldIcon)
            if (oldSplash != null && !repository.usesSplash(oldSplash)) SplashStorage.deleteMedia(oldSplash)
            if (oldScripts.isNotEmpty()) EditorScriptFiles.removeUnused(getApplication(), oldScripts, repository.scriptSources())
        } catch (error: Exception) {
            AppLogger.w("EditorSave", "Saved project but could not release replaced files", error)
        }
    }

    fun resetUiState() {
        _uiState.value = UiState.Idle
    }

    private fun validateInput(state: EditState, url: String?): Boolean {
        return when {
            state.name.isBlank() -> {
                _uiState.value = UiState.Error(Strings.pleaseEnterAppName, EditorInputGroup.PROJECT)
                false
            }

            state.appType == AppType.WEB && state.url.isBlank() &&
                !(state.activationEnabled &&
                    state.activationRemoteConfig?.enabled == true &&
                    state.activationRemoteConfig?.deliverUrl == true) -> {
                _uiState.value = UiState.Error(Strings.pleaseEnterWebsiteUrl, EditorInputGroup.PROJECT)
                false
            }
            url == null -> {
                _uiState.value = UiState.Error(Strings.pleaseEnterValidUrl, EditorInputGroup.PROJECT)
                false
            }

            state.appType == AppType.WEB && !state.webViewConfig.browserLaunch.valid(url) -> {
                val target = if (state.webViewConfig.browserLaunch.target(url) == null) EditorInputGroup.PROJECT else EditorInputGroup.LAUNCH
                _uiState.value = UiState.Error(Strings.webLaunchInvalid, target)
                false
            }

            state.activationEnabled &&
                state.activationRemoteConfig?.encryptUrl == true &&
                state.activationRemoteConfig?.aesKeyBase64.isNullOrBlank() -> {
                _uiState.value = UiState.Error(Strings.remoteActivationEncryptUrlNeedsKey, EditorInputGroup.ACTIVATION)
                false
            }

            state.appType == AppType.HTML && (state.htmlConfig?.files?.isEmpty() != false) -> {
                _uiState.value = UiState.Error(Strings.pleaseSelectHtmlFile, EditorInputGroup.PROJECT)
                false
            }

            (state.appType == AppType.IMAGE || state.appType == AppType.VIDEO) && state.url.isBlank() -> {
                _uiState.value = UiState.Error(Strings.mediaFilePathEmpty, EditorInputGroup.PROJECT)
                false
            }
            else -> true
        }
    }

    private suspend fun buildDraftWebApp(state: EditState, url: String): WebApp {
        val payload = state.toDraftPayload(
            normalizedUrl = url,
            iconPath = state.savedIconPath ?: state.iconUri?.toString(),
            pluginIds = state.pluginIds,
            currentThemeType = getCurrentThemeType(),
            externalizedWebViewConfig = state.webViewConfig,
        )
        return _currentApp.value.applyDraft(
            editState = state,
            payload = payload,
            overrides = DraftBuildOverrides(categoryId = creationCategoryId),
        )
    }

    private suspend fun getCurrentThemeType(): String {
        val themeManager = ThemeManager.getInstance(getApplication())
        return themeManager.themeTypeFlow.first().name
    }

    private suspend fun saveIconIfPresent(iconUri: Uri?): String? {
        return iconUri?.let { uri ->
            withContext(Dispatchers.IO) {
                IconStorage.saveIconFromUri(getApplication(), uri)
            }
        }
    }

    private suspend fun createApp(
        typeName: String,
        iconUri: Uri?,
        buildApp: suspend EditorSaveFiles.(savedIconPath: String?, currentThemeType: String, categoryId: Long?) -> WebApp
    ) = withContext(Dispatchers.IO) {
        val files = EditorSaveFiles(getApplication())
        var committed = false
        try {
            val iconPath = files.saveIcon(iconUri)
            val app = files.buildApp(iconPath, getCurrentThemeType(), _selectedCategoryId.value?.takeIf { it > 0 })
                .unifyBrowserContent()
            withContext(NonCancellable) {
                check(repository.createWebApp(app) > 0)
                committed = true
                _uiState.value = UiState.Success(Strings.appCreatedSuccessfully.replaceFirst("%s", typeName))
            }
            files.cleanupDrafts()
        } finally {
            if (!committed) files.discard()
        }
    }

    private suspend fun updateApp(
        appId: Long,
        typeName: String,
        iconUri: Uri?,
        htmlUpdate: HtmlUpdate? = null,
        applyUpdate: suspend EditorSaveFiles.(existingApp: WebApp, savedIconPath: String?) -> WebApp
    ) = withContext(Dispatchers.IO) {
        val existingApp = repository.getWebApp(appId) ?: throw EditorSaveException(Strings.appNotFound)
        val files = EditorSaveFiles(getApplication())
        var committed = false
        try {
            val savedIconPath = files.saveIcon(iconUri, existingApp.iconPath)
            val updatedApp = files.applyUpdate(existingApp, savedIconPath)
            val history = if (existingApp.appType == AppType.HTML && existingApp.htmlConfig != null &&
                updatedApp.htmlConfig != null && existingApp.htmlConfig.projectId != updatedApp.htmlConfig.projectId
            ) HtmlHistory(getApplication(), existingApp) else null
            history?.let { files.stageHistory(it, existingApp, updatedApp, htmlUpdate) }
            withContext(NonCancellable) {
                if (!repository.updateWebAppIfPresent(updatedApp)) {
                    throw EditorSaveException(Strings.appNotFound)
                }
                committed = true
                _uiState.value = UiState.Success(Strings.appUpdatedSuccessfully.replaceFirst("%s", typeName))
            }
            try {
                history?.discardIndex(requireNotNull(existingApp.htmlConfig))
                files.cleanupDrafts()
                deleteReplacedIconIfUnused(existingApp.iconPath, updatedApp.iconPath)
                deleteUnusedGalleryFiles(existingApp.galleryConfig, updatedApp.galleryConfig)
                deleteReplacedHtmlProject(existingApp, updatedApp)
            } catch (error: Exception) {
                AppLogger.w("MainViewModel", "Could not finish cleaning up the previous project files", error)
            }
        } finally {
            if (!committed) files.discard()
        }
    }

    private suspend fun deleteReplacedHtmlProject(previous: WebApp, updated: WebApp) {
        val projectId = (previous.htmlConfig?.projectId ?: previous.multiWebConfig?.projectId)
            ?.takeIf { it.isNotBlank() } ?: return
        if (projectId == (updated.htmlConfig?.projectId ?: updated.multiWebConfig?.projectId)) return
        val inUse = repository.allWebApps.first().any { app ->
            app.htmlConfig?.projectId == projectId ||
                app.wordpressConfig?.sourceProjectId == projectId ||
                app.multiWebConfig?.projectId == projectId ||
                app.multiWebConfig?.sites.orEmpty().any { site ->
                    site.sourceProjectId == projectId || site.siteProjectId == projectId
                }
        }
        if (!inUse) HtmlStorage.deleteProject(getApplication(), projectId)
    }

    suspend fun saveMediaApp(
        name: String,
        appType: AppType,
        mediaUri: Uri?,
        mediaConfig: MediaConfig?,
        iconUri: Uri?,
        themeType: String = "AURORA"
    ) = createApp("Media", iconUri) { savedIconPath, currentThemeType, categoryId ->
        val isVideo = appType == AppType.VIDEO
        val savedMediaPath = saveMedia(mediaUri ?: throw EditorSaveException(Strings.failedSaveMediaFile), isVideo)
        WebApp(
            name = name.ifBlank { if (isVideo) "Video App" else "Image App" },
            url = savedMediaPath,
            iconPath = savedIconPath,
            appType = appType,
            mediaConfig = mediaConfig?.copy(mediaPath = savedMediaPath),
            activationEnabled = false,
            activationCodeList = emptyList(),
            bgmEnabled = false,
            bgmConfig = BgmConfig(),
            themeType = currentThemeType,
            categoryId = categoryId
        )
    }

    suspend fun saveGalleryApp(
        name: String,
        galleryConfig: GalleryConfig?,
        iconUri: Uri?,
        themeType: String = "AURORA"
    ) {
        if (galleryConfig == null || !galleryConfig.hasContent) {
            throw EditorSaveException(Strings.pleaseAddMediaFile)
        }
        createApp("Gallery", iconUri) { savedIconPath, currentThemeType, categoryId ->
            WebApp(
                name = name.ifBlank { "Media Gallery" },
                url = "",
                iconPath = savedIconPath,
                appType = AppType.GALLERY,
                galleryConfig = galleryConfig,
                activationEnabled = false,
                activationCodeList = emptyList(),
                bgmEnabled = false,
                bgmConfig = BgmConfig(),
                themeType = currentThemeType,
                categoryId = categoryId
            )
        }
    }

    private suspend fun processAndSaveHtmlFiles(
        context: Context,
        files: List<HtmlFile>,
        projectId: String,
        entry: String,
        previous: List<HtmlFile> = emptyList()
    ): List<HtmlFile> {
        return try {
            HtmlProjectHelper.processAndSaveFiles(context, files, projectId, entry, previous)
        } catch (error: java.io.IOException) {
            AppLogger.e("MainViewModel", "Could not save HTML project", error)
            throw EditorSaveException(Strings.saveFailedCannotProcessHtml)
        }
    }

    private suspend fun copyBuildOutputToStorage(
        context: Context,
        outputPath: String,
        projectId: String
    ): List<HtmlFile> = HtmlProjectHelper.copyBuildOutputToStorage(
        context, outputPath, projectId, requireAllFiles = true
    )

    private fun hasReadableHtmlEntry(files: List<HtmlFile>): Boolean {
        return files.any { file ->
            (file.type == HtmlFileType.HTML || file.name.endsWith(".html", ignoreCase = true)) &&
                java.io.File(file.path).let { it.exists() && it.isFile && it.canRead() && it.length() > 0L }
        }
    }

    suspend fun saveHtmlApp(
        name: String,
        htmlConfig: HtmlConfig?,
        iconUri: Uri?,
        themeType: String = "AURORA"
    ) = createApp("HTML", iconUri) { savedIconPath, currentThemeType, categoryId ->
        val context = getApplication<Application>()
        val projectId = newHtmlProject()
        val sourceFiles = htmlConfig?.files.orEmpty()
        val savedHtmlFiles = processAndSaveHtmlFiles(context, sourceFiles, projectId, htmlConfig?.getValidEntryFile() ?: "index.html")
        cleanupHtmlDraftOnSuccess(sourceFiles)

        if (savedHtmlFiles.none { it.type == HtmlFileType.HTML || it.name.endsWith(".html", ignoreCase = true) }) {
            AppLogger.e("MainViewModel", "No HTML files were saved successfully. savedHtmlFiles=$savedHtmlFiles")
            throw EditorSaveException(Strings.saveFailedCannotProcessHtml)
        }

        val savedHtmlConfig = htmlConfig?.copy(
            projectId = projectId,
            files = savedHtmlFiles
        )
        AppLogger.d("MainViewModel", "HTML app saved successfully: projectId=$projectId, files=${savedHtmlFiles.size}")

        WebApp(
            name = name.ifBlank { "HTML App" },
            url = "",
            iconPath = savedIconPath,
            appType = AppType.HTML,
            htmlConfig = savedHtmlConfig,
            activationEnabled = false,
            activationCodeList = emptyList(),
            bgmEnabled = false,
            bgmConfig = BgmConfig(),
            themeType = currentThemeType,
            categoryId = categoryId
        )
    }

    suspend fun saveZipHtmlApp(
        name: String,
        extractedDir: String,
        entryFile: String,
        iconUri: Uri?,
        enableJavaScript: Boolean = true,
        enableLocalStorage: Boolean = true,
        loadMode: HtmlLoadMode = HtmlLoadMode.AUTO,
        port: Int = 0,
        portConflictMode: com.webtoapp.data.model.PortConflictMode = com.webtoapp.data.model.PortConflictMode.AUTO_KILL
    ) = createApp("HTML", iconUri) { savedIconPath, currentThemeType, categoryId ->
        val context = getApplication<Application>()
        val projectId = newHtmlProject()
        val savedFiles = copyBuildOutputToStorage(context, extractedDir, projectId)
        cleanupZipDraftOnSuccess(extractedDir)

        if (savedFiles.none { it.type == HtmlFileType.HTML || it.name.endsWith(".html", ignoreCase = true) }) {
            AppLogger.e("MainViewModel", "No HTML files found in ZIP project")
            throw EditorSaveException(Strings.saveFailedNoHtmlInZip)
        }

        AppLogger.d("MainViewModel", "ZIP HTML app saved: projectId=$projectId, files=${savedFiles.size}, entry=$entryFile")

        WebApp(
            name = name.ifBlank { "HTML App" },
            url = "",
            iconPath = savedIconPath,
            appType = AppType.HTML,
            htmlConfig = HtmlConfig(
                projectId = projectId,
                entryFile = entryFile,
                files = savedFiles,
                enableJavaScript = enableJavaScript,
                enableLocalStorage = enableLocalStorage,
                loadMode = loadMode,
                port = port,
                portConflictMode = portConflictMode
            ),
            activationEnabled = false,
            activationCodeList = emptyList(),
            bgmEnabled = false,
            bgmConfig = BgmConfig(),
            themeType = currentThemeType,
            categoryId = categoryId
        )
    }

    suspend fun saveFrontendApp(
        name: String,
        outputPath: String,
        iconUri: Uri?,
        framework: String
    ) = createApp(framework, iconUri) { savedIconPath, currentThemeType, categoryId ->
        val context = getApplication<Application>()
        val projectId = newHtmlProject()
        val savedFiles = copyBuildOutputToStorage(context, outputPath, projectId)

        if (!hasReadableHtmlEntry(savedFiles)) {
            AppLogger.e("MainViewModel", "No readable HTML entry found in frontend build output: $outputPath")
            throw EditorSaveException(Strings.saveFailedCannotProcessHtml)
        }

        WebApp(
            name = name.ifBlank { "$framework App" },
            url = "",
            iconPath = savedIconPath,
            appType = AppType.FRONTEND,
            htmlConfig = HtmlConfig(
                projectId = projectId,
                files = savedFiles,
                enableJavaScript = true,
                enableLocalStorage = true
            ),
            activationEnabled = false,
            activationCodeList = emptyList(),
            bgmEnabled = false,
            bgmConfig = BgmConfig(),
            themeType = currentThemeType,
            categoryId = categoryId
        )
    }

    suspend fun saveWordPressApp(
        name: String,
        wordpressConfig: WordPressConfig,
        iconUri: Uri?,
        themeType: String = "AURORA"
    ) = createApp("WordPress", iconUri) { savedIconPath, currentThemeType, categoryId ->
        WebApp(
            name = name.ifBlank { "WordPress App" },
            url = "",
            iconPath = savedIconPath,
            appType = AppType.WORDPRESS,
            wordpressConfig = wordpressConfig,
            activationEnabled = false,
            activationCodeList = emptyList(),
            bgmEnabled = false,
            bgmConfig = BgmConfig(),
            themeType = currentThemeType,
            categoryId = categoryId
        )
    }

    suspend fun saveNodeJsApp(
        name: String,
        nodejsConfig: NodeJsConfig,
        iconUri: Uri?,
        themeType: String = "AURORA"
    ) = createApp("Node.js", iconUri) { savedIconPath, currentThemeType, categoryId ->
        WebApp(
            name = name.ifBlank { "Node.js App" },
            url = "",
            iconPath = savedIconPath,
            appType = AppType.NODEJS_APP,
            nodejsConfig = nodejsConfig,
            activationEnabled = false,
            activationCodeList = emptyList(),
            bgmEnabled = false,
            bgmConfig = BgmConfig(),
            themeType = currentThemeType,
            categoryId = categoryId
        )
    }

    suspend fun updateNodeJsApp(
        appId: Long,
        name: String,
        nodejsConfig: NodeJsConfig,
        iconUri: Uri?,
        themeType: String = "AURORA"
    ) = updateApp(appId, "Node.js", iconUri) { existingApp, savedIconPath ->
        existingApp.copy(
            name = name.ifBlank { existingApp.name },
            iconPath = savedIconPath,
            nodejsConfig = nodejsConfig,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun savePhpApp(
        name: String,
        phpAppConfig: PhpAppConfig,
        iconUri: Uri?,
        themeType: String = "AURORA"
    ) = createApp("PHP", iconUri) { savedIconPath, currentThemeType, categoryId ->
        WebApp(
            name = name.ifBlank { "PHP App" },
            url = "",
            iconPath = savedIconPath,
            appType = AppType.PHP_APP,
            phpAppConfig = phpAppConfig,
            themeType = currentThemeType,
            categoryId = categoryId
        )
    }

    suspend fun savePythonApp(
        name: String,
        pythonAppConfig: PythonAppConfig,
        iconUri: Uri?,
        themeType: String = "AURORA"
    ) = createApp("Python", iconUri) { savedIconPath, currentThemeType, categoryId ->
        WebApp(
            name = name.ifBlank { "Python App" },
            url = "",
            iconPath = savedIconPath,
            appType = AppType.PYTHON_APP,
            pythonAppConfig = pythonAppConfig,
            themeType = currentThemeType,
            categoryId = categoryId
        )
    }

    suspend fun saveGoApp(
        name: String,
        goAppConfig: GoAppConfig,
        iconUri: Uri?,
        themeType: String = "AURORA"
    ) = createApp("Go", iconUri) { savedIconPath, currentThemeType, categoryId ->
        WebApp(
            name = name.ifBlank { "Go Service" },
            url = "",
            iconPath = savedIconPath,
            appType = AppType.GO_APP,
            goAppConfig = goAppConfig,
            themeType = currentThemeType,
            categoryId = categoryId
        )
    }

    suspend fun updatePhpApp(
        appId: Long,
        name: String,
        phpAppConfig: PhpAppConfig,
        iconUri: Uri?,
        themeType: String = "AURORA"
    ) = updateApp(appId, "PHP", iconUri) { existingApp, savedIconPath ->
        existingApp.copy(
            name = name.ifBlank { existingApp.name },
            iconPath = savedIconPath,
            phpAppConfig = phpAppConfig,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun updatePythonApp(
        appId: Long,
        name: String,
        pythonAppConfig: PythonAppConfig,
        iconUri: Uri?,
        themeType: String = "AURORA"
    ) = updateApp(appId, "Python", iconUri) { existingApp, savedIconPath ->
        existingApp.copy(
            name = name.ifBlank { existingApp.name },
            iconPath = savedIconPath,
            pythonAppConfig = pythonAppConfig,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun updateGoApp(
        appId: Long,
        name: String,
        goAppConfig: GoAppConfig,
        iconUri: Uri?,
        themeType: String = "AURORA"
    ) = updateApp(appId, "Go", iconUri) { existingApp, savedIconPath ->
        existingApp.copy(
            name = name.ifBlank { existingApp.name },
            iconPath = savedIconPath,
            goAppConfig = goAppConfig,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun saveMultiWebApp(
        name: String,
        multiWebConfig: MultiWebConfig,
        iconUri: Uri?,
        injectScripts: List<com.webtoapp.data.model.UserScript> = emptyList(),
        themeType: String = "AURORA",
        pluginsEnabled: Boolean = false,
        pluginIds: List<String> = emptyList(),
        preserveIconShape: Boolean = false,
        nativeLaunchSceneJson: String? = null,
        systemAutofillEnabled: Boolean,
        webViewLoginsEnabled: Boolean,
        geckoLoginsEnabled: Boolean,
        hidePluginFloatingButton: Boolean,
    ) = createApp("Multi-Site", iconUri) { savedIconPath, currentThemeType, categoryId ->
        val storedConfig = materializeMultiWebConfig(multiWebConfig)
        WebApp(
            name = name.ifBlank { "Multi-Site App" },
            url = storedConfig.sites.firstOrNull()?.getEffectiveUrl() ?: "",
            iconPath = savedIconPath,
            appType = AppType.MULTI_WEB,
            multiWebConfig = storedConfig,
            webViewConfig = com.webtoapp.data.model.WebViewConfig(
                injectScripts = injectScripts,
                systemAutofillEnabled = systemAutofillEnabled,
                webViewLoginsEnabled = webViewLoginsEnabled,
                geckoLoginsEnabled = geckoLoginsEnabled,
                hidePluginFloatingButton = hidePluginFloatingButton
            ),
            apkExportConfig = if (preserveIconShape || nativeLaunchSceneJson != null) {
                com.webtoapp.data.model.ApkExportConfig(
                    preserveIconShape = preserveIconShape,
                    nativeLaunchSceneJson = nativeLaunchSceneJson
                )
            } else null,
            pluginsEnabled = pluginsEnabled,
            pluginIds = pluginIds,
            themeType = currentThemeType,
            categoryId = categoryId
        )
    }

    suspend fun updateMultiWebApp(
        appId: Long,
        name: String,
        multiWebConfig: MultiWebConfig,
        iconUri: Uri?,
        injectScripts: List<com.webtoapp.data.model.UserScript> = emptyList(),
        themeType: String = "AURORA",
        pluginsEnabled: Boolean = false,
        pluginIds: List<String> = emptyList(),
        preserveIconShape: Boolean = false,
        nativeLaunchSceneJson: String? = null,
        systemAutofillEnabled: Boolean,
        webViewLoginsEnabled: Boolean,
        geckoLoginsEnabled: Boolean,
        hidePluginFloatingButton: Boolean,
    ) = updateApp(appId, "Multi-Site", iconUri) { existingApp, savedIconPath ->
        val storedConfig = materializeMultiWebConfig(multiWebConfig, existingApp.multiWebConfig?.projectId)
        existingApp.copy(
            name = name.ifBlank { existingApp.name },
            url = storedConfig.sites.firstOrNull()?.getEffectiveUrl() ?: existingApp.url,
            iconPath = savedIconPath,
            multiWebConfig = storedConfig,
            webViewConfig = existingApp.webViewConfig.copy(
                injectScripts = injectScripts,
                systemAutofillEnabled = systemAutofillEnabled,
                webViewLoginsEnabled = webViewLoginsEnabled,
                geckoLoginsEnabled = geckoLoginsEnabled,
                hidePluginFloatingButton = hidePluginFloatingButton
            ),
            apkExportConfig = existingApp.apkExportConfig?.copy(
                preserveIconShape = preserveIconShape,
                nativeLaunchSceneJson = nativeLaunchSceneJson
            ) ?: if (preserveIconShape || nativeLaunchSceneJson != null) {
                com.webtoapp.data.model.ApkExportConfig(
                    preserveIconShape = preserveIconShape,
                    nativeLaunchSceneJson = nativeLaunchSceneJson
                )
            } else null,
            pluginsEnabled = pluginsEnabled,
            pluginIds = pluginIds,
            updatedAt = System.currentTimeMillis()
        )
    }

    private suspend fun EditorSaveFiles.materializeMultiWebConfig(
        config: MultiWebConfig,
        previousProjectId: String? = null
    ): MultiWebConfig {
        val context = getApplication<Application>()
        val previousId = config.projectId.ifBlank { previousProjectId.orEmpty() }
        val needsFiles = config.appearance?.background != null || config.sites.any { site ->
            site.artwork?.icon != null || site.artwork?.cover != null ||
            (site.type == "LOCAL" && (site.localFileUri.isNotBlank() || site.localFilePath.isNotBlank())) ||
                (site.type == "INLINE_HTML" && site.inlineHtml.isNotBlank()) ||
                (site.type == "EXISTING" && site.sourceProjectId.isNotBlank() && site.localFilePath.isNotBlank())
        }
        if (!needsFiles) return config.copy(projectId = "")
        val projectId = newHtmlProject()
        val previousRoot = File(context.filesDir, "html_projects/$previousId")
        if (previousId.isNotBlank()) {
            val retainedFiles = config.sites.filter { site ->
                site.type == "LOCAL" && site.localFileUri.isBlank() && site.localFilePath.isNotBlank()
            }
            retainedFiles.forEach { site ->
                val path = site.localFilePath.trimStart('/')
                val file = com.webtoapp.util.SafeZip.safeChild(previousRoot, path)
                    ?: throw EditorSaveException(Strings.saveFailedCannotProcessHtml)
                if (HtmlStorage.saveFromTempFile(context, file.absolutePath, path, projectId) == null) {
                    throw EditorSaveException(Strings.saveFailedCannotProcessHtml)
                }
            }
        }
        val projectRoot = File(context.filesDir, "html_projects/$projectId")
        val sites = config.sites.map { site ->
            when {
                site.type == "LOCAL" && site.localFileUri.isNotBlank() -> {
                    val name = buildMultiWebSiteRelativePath(site)
                    if (com.webtoapp.util.SafeZip.safeChild(projectRoot, name) == null) {
                        throw EditorSaveException(Strings.saveFailedCannotProcessHtml)
                    }
                    val saved = HtmlStorage.saveHtmlFile(context, Uri.parse(site.localFileUri), name, projectId)
                    if (saved == null || !File(saved).isFile) throw EditorSaveException(Strings.saveFailedCannotProcessHtml)
                    site.copy(localFilePath = name, localFileUri = "")
                }
                site.type == "INLINE_HTML" && site.inlineHtml.isNotBlank() -> {
                    val name = buildMultiWebSiteRelativePath(site)
                    if (com.webtoapp.util.SafeZip.safeChild(projectRoot, name) == null || HtmlStorage.saveProcessedHtml(context, site.inlineHtml, name, projectId) == null) {
                        throw EditorSaveException(Strings.saveFailedCannotProcessHtml)
                    }
                    site.copy(localFilePath = name)
                }
                site.type == "EXISTING" && site.localFilePath.isNotBlank() ->
                    site.copy(localFilePath = buildMultiWebSiteRelativePath(site))
                else -> site
            }
        }
        copyExistingMultiWebSiteFiles(context, sites, projectId, previousRoot.takeIf { previousId.isNotBlank() })
        return config.copy(sites = sites, projectId = projectId)
            .materializeArtwork(context, previousRoot.takeIf { previousId.isNotBlank() }, projectRoot)
    }

    private fun buildMultiWebSiteRelativePath(site: MultiWebSite): String {
        val original = site.localFilePath.trim().trimStart('/').ifBlank { "index.html" }
        val sitePrefix = "${site.id.ifBlank { "site" }}/"
        return if (original.startsWith(sitePrefix)) original else "$sitePrefix$original"
    }

    private fun copyExistingMultiWebSiteFiles(
        context: Application,
        sites: List<MultiWebSite>,
        projectId: String,
        previousRoot: File?
    ) {
        val htmlRoot = File(context.filesDir, "html_projects")
        val targetRoot = File(htmlRoot, projectId)
        sites.filter { it.type == "EXISTING" && it.sourceProjectId.isNotBlank() && it.localFilePath.isNotBlank() }
            .forEach { site ->
                val relativePath = site.localFilePath.trimStart('/')
                val sourceRoot = com.webtoapp.util.SafeZip.safeChild(htmlRoot, site.sourceProjectId)
                val sourceRelative = relativePath.removePrefix("${site.id.ifBlank { "site" }}/")
                val original = sourceRoot?.let { com.webtoapp.util.SafeZip.safeChild(it, sourceRelative) }
                val savedCopy = previousRoot?.let { com.webtoapp.util.SafeZip.safeChild(it, relativePath) }
                val source = original?.takeIf(File::isFile) ?: savedCopy?.takeIf(File::isFile)
                    ?: throw EditorSaveException(Strings.saveFailedCannotProcessHtml)
                if (com.webtoapp.util.SafeZip.safeChild(targetRoot, relativePath) == null ||
                    HtmlStorage.saveFromTempFile(context, source.absolutePath, relativePath, projectId) == null) {
                    throw EditorSaveException(Strings.saveFailedCannotProcessHtml)
                }
            }
    }

    suspend fun updateFrontendApp(
        appId: Long,
        name: String,
        outputPath: String?,
        iconUri: Uri?,
        framework: String
    ) = updateApp(appId, "Frontend", iconUri) { existingApp, savedIconPath ->
        val context = getApplication<Application>()

        val previousProject = existingApp.unifyBrowserContent()
        val previousBrowser = previousProject.webViewConfig
        val htmlConfig = if (!outputPath.isNullOrEmpty()) {
            val projectId = newHtmlProject()
            val savedFiles = copyBuildOutputToStorage(context, outputPath, projectId)
            if (!hasReadableHtmlEntry(savedFiles)) {
                AppLogger.e("MainViewModel", "No readable HTML entry found in frontend build output: $outputPath")
                throw EditorSaveException(Strings.saveFailedCannotProcessHtml)
            }
            HtmlConfig(
                projectId = projectId,
                files = savedFiles,
                enableJavaScript = previousBrowser.javaScriptEnabled,
                enableLocalStorage = previousBrowser.domStorageEnabled
            )
        } else {
            previousProject.htmlConfig
        }

        previousProject.copy(
            name = name.ifBlank { existingApp.name },
            iconPath = savedIconPath,
            htmlConfig = htmlConfig,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun updateMediaApp(
        appId: Long,
        name: String,
        appType: AppType,
        mediaUri: Uri?,
        mediaConfig: MediaConfig?,
        iconUri: Uri?,
        themeType: String = "AURORA"
    ) = updateApp(appId, "Media", iconUri) { existingApp, savedIconPath ->
        val isVideo = appType == AppType.VIDEO
        val savedMediaPath = mediaUri?.let { saveMedia(it, isVideo) } ?: existingApp.url

        existingApp.copy(
            name = name.ifBlank { existingApp.name },
            url = savedMediaPath,
            iconPath = savedIconPath,
            appType = appType,
            galleryConfig = null,
            mediaConfig = mediaConfig?.copy(mediaPath = savedMediaPath) ?: existingApp.mediaConfig,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun updateGalleryApp(
        appId: Long,
        name: String,
        galleryConfig: GalleryConfig?,
        iconUri: Uri?,
        themeType: String = "AURORA"
    ) {
        if (galleryConfig == null || !galleryConfig.hasContent) {
            throw EditorSaveException(Strings.pleaseAddMediaFile)
        }
        updateApp(appId, "Gallery", iconUri) { existingApp, savedIconPath ->
            existingApp.copy(
                name = name.ifBlank { existingApp.name },
                iconPath = savedIconPath,
                appType = AppType.GALLERY,
                url = if (existingApp.appType == AppType.GALLERY) existingApp.url else "",
                mediaConfig = null,
                galleryConfig = galleryConfig,
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    suspend fun updateHtmlApp(
        appId: Long,
        name: String,
        htmlConfig: HtmlConfig?,
        iconUri: Uri?,
        themeType: String = "AURORA"
    ) = updateHtmlProject(appId, iconUri) { existingApp, savedIconPath ->
        val context = getApplication<Application>()

        val previous = existingApp.htmlConfig
        val finalHtmlConfig = if (htmlConfig == null) {
            previous
        } else if (previous != null && !htmlContentChanged(previous, htmlConfig)) {
            htmlConfig.copy(projectId = previous.projectId, projectDir = previous.projectDir)
        } else {
            AppLogger.d("MainViewModel", "HTML files changed, re-processing...")

            val projectId = newHtmlProject()
            val savedHtmlFiles = processAndSaveHtmlFiles(
                context, htmlConfig.files, projectId, htmlConfig.getValidEntryFile(), previous?.files.orEmpty()
            )
            cleanupHtmlDraftOnSuccess(htmlConfig.files)

            if (savedHtmlFiles.none { it.type == HtmlFileType.HTML || it.name.endsWith(".html", ignoreCase = true) }) {
                AppLogger.e("MainViewModel", "No HTML files were saved successfully in update")
                throw EditorSaveException(Strings.saveFailedCannotProcessHtml)
            }

            htmlConfig.copy(projectId = projectId, projectDir = null, files = savedHtmlFiles)
        }

        existingApp.copy(
            name = name.ifBlank { existingApp.name },
            iconPath = savedIconPath,
            htmlConfig = finalHtmlConfig,
            updatedAt = System.currentTimeMillis()
        )
    }

    private fun htmlContentChanged(old: HtmlConfig, new: HtmlConfig): Boolean {
        if (old.files == new.files) return false
        if (old.projectId.isBlank() || new.files.size <= old.files.size) return true
        if (new.files.subList(0, old.files.size) != old.files) return true
        val root = File(getApplication<Application>().filesDir, "html_projects/${old.projectId}")
        return new.files.subList(old.files.size, new.files.size).any { file ->
            val source = File(file.path)
            source.parentFile != root || source.name != file.name
        }
    }

    private suspend fun updateHtmlProject(
        appId: Long,
        iconUri: Uri?,
        update: HtmlUpdate? = null,
        applyUpdate: suspend EditorSaveFiles.(WebApp, String?) -> WebApp
    ) = HtmlHistory.lock.withLock {
        updateApp(appId, "HTML", iconUri, update) { current, icon ->
            val changed = this.applyUpdate(current.unifyBrowserContent(), icon)
            val html = changed.htmlConfig
            if (html == null) changed else changed.withProjectBrowser(changed.webViewConfig.copy(
                javaScriptEnabled = html.enableJavaScript,
                domStorageEnabled = html.enableLocalStorage
            ))
        }
    }

    internal suspend fun replaceHtmlProject(
        app: WebApp,
        settings: HtmlConfig,
        extractedDir: String?,
        update: HtmlUpdate
    ) = updateHtmlProject(app.id, null, update) { current, _ ->
        val context = getApplication<Application>()
        val previous = requireNotNull(current.htmlConfig)
        require(current.createdAt == app.createdAt && previous.projectId == app.htmlConfig?.projectId)
        require(current.apkExportConfig == app.apkExportConfig)
        val projectId = newHtmlProject()
        val files = if (update.parent != null) {
            buildList {
                HtmlHistory(context, current).restore(update.parent) { name, source ->
                    val path = HtmlStorage.saveFromTempFile(context, source.path, name, projectId)
                        ?: throw EditorSaveException(Strings.saveFailedCannotProcessHtml)
                    add(HtmlFile(name, path, HtmlProjectHelper.detectFileType(name)))
                }
            }
        } else {
            val source = requireNotNull(extractedDir)
            copyBuildOutputToStorage(context, source, projectId).also { cleanupZipDraftOnSuccess(source) }
        }
        val config = previous.copy(
            projectId = projectId,
            projectDir = null,
            entryFile = update.after.entry,
            files = files,
            enableJavaScript = settings.enableJavaScript,
            enableLocalStorage = settings.enableLocalStorage,
            loadMode = settings.loadMode,
            port = settings.port,
            portConflictMode = settings.portConflictMode
        )
        current.copy(htmlConfig = config, updatedAt = System.currentTimeMillis()).withHtmlVersion(update.version)
    }

    internal suspend fun saveOfflinePack(draft: OfflinePackDraft) {
        val context = getApplication<Application>()
        val result = draft.result
        createApp(Strings.websiteOfflinePackTitle, null) { iconPath, themeType, categoryId ->
            val projectId = newHtmlProject()
            val savedFiles = copyBuildOutputToStorage(context, result.projectDir.absolutePath, projectId)
            if (savedFiles.none { it.name == result.entryFile && File(it.path).canRead() }) {
                throw EditorSaveException(Strings.scrapeNoHtmlFound)
            }
            WebApp(
                name = draft.name.ifBlank { java.net.URL(draft.url).host },
                url = draft.url,
                iconPath = iconPath,
                appType = AppType.HTML,
                htmlConfig = HtmlConfig(
                    projectId = projectId,
                    entryFile = result.entryFile,
                    files = savedFiles,
                    loadMode = HtmlLoadMode.LOCAL_HTTP
                ),
                themeType = themeType,
                categoryId = categoryId
            )
        }
        _uiState.value = UiState.Success(Strings.scrapePackSuccess.format(result.totalFiles, result.totalSize / 1024))
    }

    fun selectCategory(categoryId: Long?) {
        _selectedCategoryId.value = categoryId
        categoryFilterStore.saveSelection(categoryId)
    }

    fun createCategory(name: String, icon: String = "folder", color: String = "#6200EE") {
        viewModelScope.launch {
            try {
                val category = AppCategory(
                    name = name,
                    icon = icon,
                    color = color,
                    sortOrder = categories.value.size
                )
                categoryRepository.createCategory(category)
            } catch (e: Exception) {
                _uiState.value = UiState.Error(Strings.failedCreateCategory.replaceFirst("%s", e.message ?: ""))
            }
        }
    }

    fun updateCategory(category: AppCategory) {
        viewModelScope.launch {
            try {
                categoryRepository.updateCategory(category)
            } catch (e: Exception) {
                _uiState.value = UiState.Error(Strings.failedUpdateCategory.replaceFirst("%s", e.message ?: ""))
            }
        }
    }

    fun moveCategory(category: AppCategory, delta: Int) {
        val list = categories.value
        val index = list.indexOfFirst { it.id == category.id }
        val target = index + delta
        if (index < 0 || target !in list.indices) return
        viewModelScope.launch {
            try {
                val reordered = list.toMutableList().apply { add(target, removeAt(index)) }
                reordered.forEachIndexed { i, cat ->
                    if (cat.sortOrder != i) {
                        categoryRepository.updateCategory(cat.copy(sortOrder = i))
                    }
                }
            } catch (e: Exception) {
                _uiState.value = UiState.Error(Strings.failedUpdateCategory.replaceFirst("%s", e.message ?: ""))
            }
        }
    }

    fun deleteCategory(category: AppCategory) {
        viewModelScope.launch {
            try {
                categoryRepository.deleteCategory(category)

                if (_selectedCategoryId.value == category.id) {
                    selectCategory(null)
                }
            } catch (e: Exception) {
                _uiState.value = UiState.Error(Strings.failedDeleteCategory.replaceFirst("%s", e.message ?: ""))
            }
        }
    }
}
internal class EditorSaveException(message: String) : IllegalArgumentException(message)

private class EditorSaveFiles(private val context: Context) {
    private var iconPath: String? = null
    private var mediaPath: String? = null
    private var projectId: String? = null

    fun saveIcon(uri: Uri?, existingPath: String? = null): String? {
        if (uri == null) return existingPath
        val retainsStoredIcon = when (uri.scheme) {
            null -> uri.toString() == existingPath
            "file" -> uri.path == existingPath
            else -> false
        }
        if (retainsStoredIcon) return existingPath
        return (IconStorage.saveIconFromUri(context, uri) ?: throw EditorSaveException(Strings.failedSaveIcon))
            .also { iconPath = it }
    }

    fun saveMedia(uri: Uri, video: Boolean): String =
        (MediaStorage.saveMedia(context, uri, video) ?: throw EditorSaveException(Strings.failedSaveMediaFile))
            .also { mediaPath = it }

    fun newHtmlProject(): String = HtmlStorage.generateProjectId().also { projectId = it }

    private var history: HtmlHistory? = null

    fun stageHistory(store: HtmlHistory, previous: WebApp, next: WebApp, update: HtmlUpdate?) {
        history = store
        store.stage(previous, next, update)
    }

    private val draftsToClean = mutableSetOf<File>()

    fun cleanupHtmlDraftOnSuccess(files: List<HtmlFile>) {
        val root = File(context.cacheDir, "html_temp").canonicalFile
        files.map { File(it.path).canonicalFile }
            .filter { it.path.startsWith(root.path + File.separator) }
            .forEach { draftsToClean.add(it) }
    }

    fun cleanupZipDraftOnSuccess(extractedDir: String) {
        val cache = context.cacheDir.canonicalFile
        val source = File(extractedDir).canonicalFile
        if (!source.path.startsWith(cache.path + File.separator)) return
        val firstDirectory = source.relativeTo(cache).path.substringBefore(File.separator)
        if (firstDirectory.startsWith("zip_import_") || firstDirectory.startsWith("folder_import_")) {
            draftsToClean.add(File(cache, firstDirectory))
        }
    }

    fun cleanupDrafts() {
        draftsToClean.forEach { draft ->
            if (!draft.deleteRecursively()) AppLogger.w("EditorSave", "Could not remove a saved project draft")
        }
    }

    fun discard() {
        IconStorage.deleteIcon(iconPath)
        MediaStorage.deleteMedia(mediaPath)
        history?.rollback()
        projectId?.let { HtmlStorage.deleteProject(context, it) }
    }
}

enum class EditorInputGroup { PROJECT, ACTIVATION, LAUNCH }

sealed class UiState {
    data object Idle : UiState()
    data object Loading : UiState()
    data class Progress(
        val message: String,
        val current: Int,
        val total: Int
    ) : UiState() {
        val percent: Int get() = if (total > 0) (current * 100 / total).coerceIn(0, 100) else 0
    }
    data class Success(val message: String) : UiState()
    data class Error(val message: String, val inputGroup: EditorInputGroup? = null) : UiState()
}
