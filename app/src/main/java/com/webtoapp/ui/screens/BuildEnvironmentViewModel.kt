package com.webtoapp.ui.screens

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.webtoapp.core.download.DependencyDownloadEngine
import com.webtoapp.core.frontend.PackageManager
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.linux.EnvironmentInfo
import com.webtoapp.core.linux.LinuxEnvironmentManager
import com.webtoapp.core.linux.NativeNodeEngine
import com.webtoapp.core.network.DownloadMirrorPreference
import com.webtoapp.core.nodejs.NodeDependencyManager
import com.webtoapp.core.python.PythonDependencyManager
import com.webtoapp.core.wordpress.WordPressDependencyManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

internal enum class EnvironmentAction {
    CORE, PNPM, YARN, ESBUILD, FRONTEND, PHP, COMPOSER, PYTHON, CACHE, RESET;

    val maintenance get() = this == CACHE || this == RESET

    val label: String get() = when (this) {
        CORE -> "Node.js + npm"
        PNPM -> "pnpm"
        YARN -> "Yarn"
        ESBUILD -> "esbuild"
        FRONTEND -> Strings.linuxEnvPackageManagers
        PHP -> "PHP"
        COMPOSER -> "Composer"
        PYTHON -> "Python"
        CACHE -> Strings.btnClearCache
        RESET -> Strings.resetEnvironment
    }

    fun ready(info: EnvironmentInfo): Boolean = when (this) {
        CORE -> info.nodeReady && info.npmReady
        PNPM -> info.pnpmReady
        YARN -> info.yarnReady
        ESBUILD -> info.esbuildAvailable
        FRONTEND -> CORE.ready(info) && info.pnpmReady && info.yarnReady && info.esbuildAvailable
        PHP -> info.phpReady
        COMPOSER -> info.phpReady && info.composerReady
        PYTHON -> info.pythonReady
        CACHE, RESET -> true
    }
}

internal data class EnvironmentFailure(val action: EnvironmentAction?, val details: String)

internal class BuildEnvironmentViewModel(application: Application) : AndroidViewModel(application) {
    private val manager = LinuxEnvironmentManager.getInstance(application)
    private val context = application.applicationContext
    private var task: Job? = null
    var info by mutableStateOf<EnvironmentInfo?>(null)
        private set
    var refreshing by mutableStateOf(false)
        private set
    var active by mutableStateOf<EnvironmentAction?>(null)
        private set
    var cancelling by mutableStateOf(false)
        private set
    var fraction by mutableStateOf<Float?>(null)
        private set
    var step by mutableStateOf("")
        private set
    var failure by mutableStateOf<EnvironmentFailure?>(null)
        private set
    var notice by mutableStateOf<String?>(null)
    var mirror by mutableStateOf(DownloadMirrorPreference.get(context))
        private set

    val busy get() = refreshing || active != null

    fun setSource(mode: DownloadMirrorPreference.Mode) {
        if (busy) return
        DownloadMirrorPreference.set(context, mode)
        mirror = mode
    }

    fun refresh() {
        if (busy) return
        mirror = DownloadMirrorPreference.get(context)
        viewModelScope.launch { inspect() }
    }

    private suspend fun inspect(): EnvironmentInfo? {
        refreshing = true
        return try {
            manager.checkEnvironment()
            manager.getEnvironmentInfo().also {
                info = it
                val previous = failure?.action
                if (previous == null || (!previous.maintenance && previous.ready(it))) failure = null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failure = EnvironmentFailure(null, e.message ?: Strings.buildEnvReadFailed)
            null
        } finally {
            refreshing = false
        }
    }

    fun start(action: EnvironmentAction) {
        if (busy || info == null || DependencyDownloadEngine.isActive) return
        active = action
        fraction = null
        step = if (action.maintenance) action.label else Strings.linuxEnvInstallingTool(action.label)
        failure = null
        notice = null
        task = viewModelScope.launch {
            val progress: (String, Float) -> Unit = { name, fraction ->
                if (fraction < 1f) {
                    step = name
                    this@BuildEnvironmentViewModel.fraction = if (name == Strings.nodeDownloadEsbuild && fraction > 0.1f) {
                        ((fraction - 0.1f) / 0.8f).coerceIn(0f, 1f)
                    } else null
                }
            }
            try {
                var freed = 0L
                when (action) {
                    EnvironmentAction.CORE -> manager.prepareFrontend(PackageManager.NPM, progress).getOrThrow()
                    EnvironmentAction.PNPM -> manager.prepareFrontend(PackageManager.PNPM, progress).getOrThrow()
                    EnvironmentAction.YARN -> manager.prepareFrontend(PackageManager.YARN, progress).getOrThrow()
                    EnvironmentAction.ESBUILD -> NativeNodeEngine.initialize(context, progress).getOrThrow()
                    EnvironmentAction.FRONTEND -> {
                        manager.initialize(progress).getOrThrow()
                        if (!NativeNodeEngine.isAvailable(context)) error(Strings.nodeEsbuildInstallFailed)
                    }
                    EnvironmentAction.PHP -> manager.installPhpRuntime(progress).getOrThrow()
                    EnvironmentAction.COMPOSER -> {
                        manager.installPhpRuntime(progress).getOrThrow()
                        ensureActive()
                        manager.installComposer(progress).getOrThrow()
                    }
                    EnvironmentAction.PYTHON -> manager.installPythonRuntime(progress).getOrThrow()
                    EnvironmentAction.CACHE -> freed = manager.clearCache().getOrThrow()
                    EnvironmentAction.RESET -> manager.reset().getOrThrow()
                }
                ensureActive()
                fraction = null
                step = Strings.checkingEnv
                val checked = inspect() ?: return@launch
                if (!action.ready(checked)) {
                    failure = EnvironmentFailure(action, Strings.buildEnvNotFullyReady)
                } else {
                    notice = when (action) {
                        EnvironmentAction.CACHE -> Strings.linuxEnvCacheFreed(DependencyDownloadEngine.formatSize(freed))
                        EnvironmentAction.RESET -> Strings.linuxEnvResetDone
                        else -> Strings.linuxEnvInstalledToast(action.label)
                    }
                }
            } catch (e: CancellationException) {
                notice = Strings.downloadCanceled
                throw e
            } catch (e: Exception) {
                inspect()
                failure = EnvironmentFailure(action, e.message ?: Strings.unknownError)
            } finally {
                active = null
                fraction = null
                cancelling = false
            }
        }
    }

    fun cancel() {
        if (active?.maintenance != false || cancelling || refreshing) return
        cancelling = true
        task?.cancel()
        cancelTransfer()
        task?.invokeOnCompletion { viewModelScope.launch { refresh() } }
    }

    private fun cancelTransfer() {
        if (!DependencyDownloadEngine.isActive) return
        when (active) {
            EnvironmentAction.CORE, EnvironmentAction.FRONTEND, EnvironmentAction.PNPM, EnvironmentAction.YARN ->
                if (NodeDependencyManager.downloadState.value.let {
                        it is NodeDependencyManager.DownloadState.Downloading || it is NodeDependencyManager.DownloadState.Paused
                    }) {
                    NodeDependencyManager.cancelDownload()
                }
            EnvironmentAction.PHP, EnvironmentAction.COMPOSER ->
                if (WordPressDependencyManager.downloadState.value.let {
                        it is WordPressDependencyManager.DownloadState.Downloading || it is WordPressDependencyManager.DownloadState.Paused
                    }) {
                    WordPressDependencyManager.cancelDownload()
                }
            EnvironmentAction.PYTHON ->
                if (PythonDependencyManager.downloadState.value.let {
                        it is PythonDependencyManager.DownloadState.Downloading || it is PythonDependencyManager.DownloadState.Paused
                    }) {
                    PythonDependencyManager.cancelDownload()
                }
            else -> Unit
        }
    }

    override fun onCleared() {
        cancelTransfer()
        super.onCleared()
    }
}
