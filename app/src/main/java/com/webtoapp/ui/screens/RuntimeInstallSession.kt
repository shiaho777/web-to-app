package com.webtoapp.ui.screens

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.webtoapp.core.download.DependencyDownloadEngine
import com.webtoapp.core.golang.GoToolchainManager
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.linux.LocalBuildEnvironment
import com.webtoapp.core.nodejs.NodeDependencyManager
import com.webtoapp.core.python.PythonDependencyManager
import com.webtoapp.core.wordpress.WordPressDependencyManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

internal enum class RuntimeKind {
    PHP, WORDPRESS, SQLITE, NODE, PYTHON, GO;

    suspend fun install(context: Context): Boolean = when (this) {
        PHP, WORDPRESS, SQLITE -> WordPressDependencyManager.downloadAllDependencies(context)
        NODE -> {
            LocalBuildEnvironment.ensureInstalled(context)
            true
        }
        PYTHON -> PythonDependencyManager.downloadPythonRuntime(context)
        GO -> GoToolchainManager.installGoToolchain(context)
    }
}

internal class RuntimeInstallSession : ViewModel() {
    var active by mutableStateOf<RuntimeKind?>(null)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var cancelling by mutableStateOf(false)
        private set
    private var job: Job? = null

    fun start(kinds: List<RuntimeKind>, success: String, install: suspend (RuntimeKind) -> Boolean) {
        if (active != null || kinds.isEmpty()) return
        message = null
        active = kinds.first()
        job = viewModelScope.launch {
            try {
                var failure: String? = null
                for (kind in kinds) {
                    ensureActive()
                    active = kind
                    val error = try {
                        if (install(kind)) null else {
                            (DependencyDownloadEngine.state.value as? DependencyDownloadEngine.State.Error)?.message
                                ?: Strings.depInstallFailed
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        error.message ?: Strings.depInstallFailed
                    }
                    if (failure == null) failure = error
                }
                ensureActive()
                message = failure ?: success
            } catch (cancelled: CancellationException) {
                message = Strings.downloadCanceled
                throw cancelled
            } finally {
                cancelling = false
                active = null
            }
        }
    }

    fun acknowledge(shown: String) {
        if (message == shown) message = null
    }

    fun cancel() {
        if (cancelling || !DependencyDownloadEngine.isActive) return
        val kind = active
        cancelling = kind != null
        job?.cancel()
        when (kind) {
            RuntimeKind.PHP, RuntimeKind.WORDPRESS, RuntimeKind.SQLITE -> WordPressDependencyManager.cancelDownload()
            RuntimeKind.NODE -> NodeDependencyManager.cancelDownload()
            RuntimeKind.PYTHON -> PythonDependencyManager.cancelDownload()
            RuntimeKind.GO, null -> DependencyDownloadEngine.cancel()
        }
    }
}
