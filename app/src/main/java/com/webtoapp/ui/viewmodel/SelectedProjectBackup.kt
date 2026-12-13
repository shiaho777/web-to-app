package com.webtoapp.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.webtoapp.core.backup.DataBackupManager
import com.webtoapp.core.backup.ExportResult
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.data.repository.WebAppRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal sealed interface BackupState {
    data class Writing(val percent: Int, val message: String) : BackupState
    data class Saved(val result: ExportResult, val requestedKeys: Boolean) : BackupState
    data class Failed(val reason: Throwable) : BackupState
}

internal class SelectedProjectBackup(
    private val context: Context,
    private val repository: WebAppRepository,
    private val scope: CoroutineScope
) {
    private val manager = DataBackupManager(context)
    private val current = MutableStateFlow<BackupState?>(null)
    val state = current.asStateFlow()
    private var job: Job? = null

    fun filename() = manager.generateBackupFileName(selectedProjects = true)

    suspend fun hasSigningProjects(ids: Set<Long>): Boolean = ids.chunked(500).any { group ->
        repository.getWebApps(group).any { app ->
            app.apkExportConfig?.let { it.perAppSigningEnabled || it.publishedPerAppSigning != null } == true
        }
    }

    fun write(ids: Set<Long>, uri: Uri, password: String?) {
        if (!current.compareAndSet(null, BackupState.Writing(0, Strings.backupReadingData))) return
        job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            var done = false
            var failure: Throwable? = null
            try {
                val result = manager.exportSelectedProjects(repository, ids, uri, password) { percent, _, message ->
                    current.value = BackupState.Writing(percent, message)
                }.getOrThrow()
                done = true
                current.value = BackupState.Saved(result, password != null)
            } catch (e: CancellationException) {
                throw e
            } catch (error: Exception) {
                failure = error
            } finally {
                if (!done) {
                    withContext(NonCancellable + Dispatchers.IO) {
                        try {
                            if (!DocumentsContract.deleteDocument(context.contentResolver, uri)) {
                                AppLogger.w("ProjectBackup", "Could not remove unfinished document")
                            }
                        } catch (e: Exception) {
                            AppLogger.w("ProjectBackup", "Could not remove unfinished document", e)
                        }
                    }
                    current.value = failure?.let { BackupState.Failed(it) }
                }
            }
        }
    }

    fun dismiss() {
        if (current.value is BackupState.Writing) job?.cancel() else current.value = null
    }
}
