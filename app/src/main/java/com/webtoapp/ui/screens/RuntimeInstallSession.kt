package com.webtoapp.ui.screens

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.webtoapp.core.download.DependencyDownloadEngine
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.nodejs.NodeDependencyManager
import com.webtoapp.core.python.PythonDependencyManager
import com.webtoapp.core.wordpress.WordPressDependencyManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class RuntimeOperation { INSTALL, REINSTALL, REMOVE, DISCARD }

internal class RuntimeInstallSession : ViewModel() {
    var active by mutableStateOf<RuntimeKind?>(null)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var cancelling by mutableStateOf(false)
        private set
    var operation by mutableStateOf(RuntimeOperation.INSTALL)
        private set
    var queue by mutableStateOf(emptyList<RuntimeKind>())
        private set
    var failures by mutableStateOf(emptyMap<RuntimeKind, String>())
        private set
    var inventory by mutableStateOf<RuntimeInventory?>(null)
        private set
    var refreshing by mutableStateOf(false)
        private set
    var readError by mutableStateOf<String?>(null)
        private set
    private var job: Job? = null
    private var app: Context? = null

    val busy get() = refreshing || active != null

    fun refresh(context: Context) {
        app = context.applicationContext
        if (busy) return
        refreshing = true
        viewModelScope.launch {
            try {
                inventory = withContext(Dispatchers.IO) { readRuntimeInventory(context.applicationContext) }
                readError = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                readError = e.message ?: Strings.runtimeReadFailed
            } finally {
                refreshing = false
            }
        }
    }

    fun run(context: Context, targets: List<RuntimeKind>, action: RuntimeOperation) {
        if (busy || targets.isEmpty() || DependencyDownloadEngine.state.value.runtimeProgress() != null) return
        val application = context.applicationContext
        app = application
        operation = action
        val success = when (action) {
            RuntimeOperation.REMOVE, RuntimeOperation.DISCARD -> Strings.depClearDone
            else -> Strings.depInstallSuccess
        }
        start(targets, success) { kind ->
            val success = kind.apply(application, action)
            val snapshot = inventory
            if (snapshot != null && queue.last() != kind) {
                val updated = withContext(Dispatchers.IO) { kind.inspect(application, snapshot.abi) }
                inventory = snapshot.copy(items = snapshot.items.map { if (it.kind == kind) updated else it })
            }
            success
        }
    }

    fun start(kinds: List<RuntimeKind>, success: String, install: suspend (RuntimeKind) -> Boolean) {
        if (busy || kinds.isEmpty()) return
        message = null
        failures = emptyMap()
        queue = kinds.distinct()
        active = queue.first()
        job = viewModelScope.launch {
            try {
                for (kind in queue) {
                    ensureActive()
                    active = kind
                    val previous = DependencyDownloadEngine.state.value
                    val error = try {
                        if (install(kind)) null else {
                            val state = DependencyDownloadEngine.state.value
                            (state as? DependencyDownloadEngine.State.Error)?.takeUnless { it === previous }?.message
                                ?: Strings.depInstallFailed
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        error.message ?: Strings.unknownError
                    }
                    ensureActive()
                    if (error != null) failures = failures + (kind to error)
                }
                message = failures.values.firstOrNull() ?: success
            } catch (cancelled: CancellationException) {
                message = Strings.downloadCanceled
                throw cancelled
            } finally {
                cancelling = false
                active = null
                queue = emptyList()
                app?.let(::refresh)
            }
        }
    }

    fun dismissFailures() {
        failures = emptyMap()
    }

    fun acknowledge(shown: String) {
        if (message == shown) message = null
    }

    fun cancel() {
        if (cancelling || !DependencyDownloadEngine.isActive) return
        val kind = active
        cancelling = kind != null
        when (kind) {
            RuntimeKind.PHP, RuntimeKind.WORDPRESS, RuntimeKind.SQLITE -> WordPressDependencyManager.cancelDownload()
            RuntimeKind.NODE -> NodeDependencyManager.cancelDownload()
            RuntimeKind.PYTHON -> PythonDependencyManager.cancelDownload()
            RuntimeKind.GO, null -> DependencyDownloadEngine.cancel()
        }
        job?.cancel()
    }

    override fun onCleared() {
        if (active != null) cancel()
        super.onCleared()
    }
}
