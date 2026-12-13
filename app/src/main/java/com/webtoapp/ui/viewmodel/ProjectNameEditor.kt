package com.webtoapp.ui.viewmodel

import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.data.dao.WebAppSummary
import com.webtoapp.data.home.ProjectNames
import com.webtoapp.data.repository.WebAppRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class ProjectNameEdit(
    val app: WebAppSummary,
    val duplicate: Boolean,
    val name: String,
    val saving: Boolean = false,
    val bytes: Long = 0,
    val error: String? = null
)

internal class ProjectNameEditor(
    private val repository: WebAppRepository,
    private val scope: CoroutineScope
) {
    class Saved(val id: Long, val name: String, val duplicate: Boolean)

    private val edit = MutableStateFlow<ProjectNameEdit?>(null)
    val state = edit.asStateFlow()
    private val result = MutableStateFlow<Saved?>(null)
    val saved = result.asStateFlow()
    private var job: Job? = null

    fun start(app: WebAppSummary, duplicate: Boolean, apps: List<WebAppSummary>) {
        if (edit.value != null) return
        val name = if (duplicate) ProjectNames(apps.map { it.name }).suggestion(app.name, Strings.copySuffix) else app.name
        edit.value = ProjectNameEdit(app, duplicate, name)
    }

    fun changeName(name: String) {
        edit.update { if (it?.saving == false) it.copy(name = name, error = null) else it }
    }

    fun dismiss() {
        if (edit.value?.saving == true) job?.cancel() else edit.value = null
    }

    fun consume(event: Saved) {
        result.compareAndSet(event, null)
    }

    fun submit() {
        val request = edit.value ?: return
        val name = request.name.trim()
        if (request.saving || name.isBlank() || name == request.app.name) return
        val running = request.copy(name = name, saving = true, bytes = 0, error = null)
        if (!edit.compareAndSet(request, running)) return
        val saving = scope.launch(Dispatchers.IO) {
            try {
                val id = request.app.id
                val savedId = if (request.duplicate) {
                    repository.duplicateWebApp(id, name) { bytes ->
                        edit.value = running.copy(bytes = bytes)
                    }
                } else id.takeIf { repository.renameWebApp(id, name) }
                if (savedId == null) {
                    edit.value = request.copy(error = Strings.appNotFound)
                } else {
                    edit.value = null
                    result.value = Saved(savedId, name, request.duplicate)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.w("ProjectNameEditor", "Could not save project name or copy", e)
                val message = when (e.message) {
                    Strings.projectNameConflict -> Strings.projectNameConflict
                    Strings.projectCopySourceUnavailable -> Strings.projectCopySourceUnavailable
                    else -> if (e is java.io.IOException) Strings.fileLibraryIoError else Strings.saveFailed
                }
                edit.value = request.copy(error = message)
            }
        }
        job = saving
        saving.invokeOnCompletion { failure ->
            if (failure is CancellationException) {
                edit.update { if (it?.saving == true && job === saving) null else it }
            }
        }
    }
}
