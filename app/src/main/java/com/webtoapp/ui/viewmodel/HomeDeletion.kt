package com.webtoapp.ui.viewmodel

import android.content.Context
import com.webtoapp.core.app.ProjectDirCleaner
import com.webtoapp.core.host.files.EditorScriptFiles
import com.webtoapp.core.host.files.ProjectCopyFiles
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.data.dao.ProjectDeletionConflict
import com.webtoapp.data.dao.WebAppSummary
import com.webtoapp.data.home.HomeSelection
import com.webtoapp.data.repository.WebAppRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class HomeDeletion(
    private val context: Context,
    private val repository: WebAppRepository,
    private val scope: CoroutineScope,
    private val onError: (String) -> Unit
) {
    private val draft = MutableStateFlow<HomeSelection?>(null)
    val review = draft.asStateFlow()
    private val commits = Mutex()

    fun review(app: WebAppSummary) {
        review(HomeSelection(listOf(app), setOf(app.id), listOf(app)))
    }

    fun review(selection: HomeSelection) {
        if (selection.apps.isNotEmpty()) draft.value = selection
    }

    fun dismissReview() {
        draft.value = null
    }

    fun confirm(selection: HomeSelection, ids: Set<Long>): Job? {
        val apps = selection.apps.filter { it.id in ids }
        if (apps.isEmpty() || apps.size != ids.size || !draft.compareAndSet(selection, null)) return null
        return scope.launch {
            try {
                commits.withLock { delete(apps) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: ProjectDeletionConflict) {
                onError(Strings.projectDeletionChanged)
            } catch (error: Exception) {
                AppLogger.e("HomeDeletion", "Could not remove projects", error)
                onError(Strings.deleteFailed)
            }
        }
    }

    private suspend fun delete(apps: List<WebAppSummary>) = withContext(NonCancellable + Dispatchers.IO) {
        val removed = repository.deleteReviewedProjects(apps)
        try {
            val remaining = repository.allWebApps.first()
            val scripts = EditorScriptFiles.deleteForApps(context, removed.mapTo(hashSetOf()) { it.id }, remaining)
            val projects = ProjectDirCleaner.deleteForApps(context, removed, remaining)
            val assets = ProjectCopyFiles.deleteUnusedCopies(context, removed, remaining)
            if (!scripts || !projects.complete || !assets) onError(Strings.projectDeletionCleanupFailed)
        } catch (error: Exception) {
            AppLogger.e("HomeDeletion", "Could not clean up deleted project files", error)
            onError(Strings.projectDeletionCleanupFailed)
        }
    }
}
