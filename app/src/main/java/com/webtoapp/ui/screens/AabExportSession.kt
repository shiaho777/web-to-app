package com.webtoapp.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.webtoapp.core.playstore.aab.AabExportCoordinator
import com.webtoapp.core.playstore.aab.AabExportException
import com.webtoapp.core.playstore.aab.AabExporter
import com.webtoapp.core.playstore.aab.FailureStage
import com.webtoapp.core.host.files.DocumentSource
import com.webtoapp.data.model.WebApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal sealed interface ExportState {
    data object Idle : ExportState
    data class Running(val stage: AabExporter.Stage, val percent: Int?) : ExportState
    data class Success(val source: DocumentSource) : ExportState
    data object Cancelled : ExportState
    data class Failed(
        val failureStage: FailureStage,
        val technicalDetails: String,
        val throwable: Throwable? = null
    ) : ExportState
}

internal class AabExportSession : ViewModel() {
    var project by mutableStateOf<WebApp?>(null)
        private set
    var state by mutableStateOf<ExportState>(ExportState.Idle)
        private set
    var busy by mutableStateOf(false)
        private set
    var cancelling by mutableStateOf(false)
        private set
    private var job: Job? = null

    fun select(app: WebApp?) {
        if (busy) return
        project = app
        state = ExportState.Idle
    }

    fun start(app: WebApp, coordinator: AabExportCoordinator) {
        if (busy) return
        project = app
        busy = true
        state = ExportState.Running(AabExporter.Stage.STARTING, null)
        job = viewModelScope.launch {
            val task = coroutineContext.job
            try {
                val result = withContext(Dispatchers.IO) {
                    val bundle = coordinator.export(app) { stage, percent ->
                        task.ensureActive()
                        viewModelScope.launch progress@{
                            if (!task.isActive) return@progress
                            val progress = state as? ExportState.Running ?: return@progress
                            state = ExportState.Running(stage, nextBuildPercent(progress.percent, percent))
                        }
                    }
                    DocumentSource(bundle.signedAab)
                }
                ensureActive()
                state = ExportState.Success(result)
            } catch (cancelled: CancellationException) {
                state = ExportState.Cancelled
                throw cancelled
            } catch (error: Exception) {
                if (!task.isActive) {
                    state = ExportState.Cancelled
                    ensureActive()
                }
                state = ExportState.Failed(
                    (error as? AabExportException)?.failureStage ?: FailureStage.UNKNOWN,
                    error.message ?: error.javaClass.simpleName,
                    error
                )
            } finally {
                cancelling = false
                busy = false
            }
        }
    }

    fun cancel() {
        if (!busy || cancelling) return
        cancelling = true
        job?.cancel()
    }
}
