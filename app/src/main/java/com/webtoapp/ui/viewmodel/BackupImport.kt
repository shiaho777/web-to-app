package com.webtoapp.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.webtoapp.core.backup.BackupPrompt
import com.webtoapp.core.backup.BackupReview
import com.webtoapp.core.backup.DataBackupManager
import com.webtoapp.core.backup.ExportResult
import com.webtoapp.core.backup.ImportResult
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.data.repository.WebAppRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal sealed interface ImportState {
    data class Working(val message: String, val fraction: Float? = null, val exporting: Boolean = false) : ImportState
    data class Exported(val result: Result<ExportResult>, val selectedOnly: Boolean, val keysOmitted: Boolean) : ImportState
    data class Reviewing(
        val preview: BackupReview,
        val selected: Set<Long>,
        val response: CompletableDeferred<Set<Long>>
    ) : ImportState
    data class Unlocking(val invalid: Boolean, val response: CompletableDeferred<String>) : ImportState
    data class Finished(val result: Result<ImportResult>) : ImportState
}

internal class BackupImport(
    private val context: Context,
    private val repository: WebAppRepository,
    private val scope: CoroutineScope
) {
    private val manager = DataBackupManager(context)
    private val current = MutableStateFlow<ImportState?>(null)
    val state = current.asStateFlow()
    private var job: Job? = null

    private val preferences by lazy { context.getSharedPreferences("backup_history", Context.MODE_PRIVATE) }
    private val lastExport = MutableStateFlow<Long?>(null)
    val lastFullBackup = lastExport.asStateFlow()
    private val document = MutableStateFlow<String?>(null)
    val documentName = document.asStateFlow()

    init {
        scope.launch {
            val saved = withContext(Dispatchers.IO) { preferences.getLong("last_full", 0L) }
            lastExport.compareAndSet(null, saved)
        }
    }

    val signingIds = repository.allWebApps.map { apps ->
        apps.mapNotNullTo(hashSetOf()) { app ->
            app.id.takeIf {
                app.entrySigner != null || app.apkExportConfig?.let { config ->
                    config.perAppSigningEnabled || config.publishedPerAppSigning != null
                } == true
            }
        }
    }.distinctUntilChanged()

    fun filename(selected: Boolean) = manager.generateBackupFileName(selected)

    fun restart() = manager.scheduleAppRestart()

    private suspend fun readName(uri: Uri): String? = withContext(Dispatchers.IO) {
        val column = OpenableColumns.DISPLAY_NAME
        try {
            context.contentResolver.query(uri, arrayOf(column), null, null, null)?.use { cursor ->
                val index = cursor.getColumnIndex(column)
                if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: RuntimeException) {
            AppLogger.w("Backup", "Document name unavailable", e)
            null
        }
    }

    suspend fun discardUnfinishedDocument(uri: Uri) = withContext(NonCancellable + Dispatchers.IO) {
        try {
            if (!DocumentsContract.deleteDocument(context.contentResolver, uri)) {
                AppLogger.w("Backup", "Could not remove unfinished backup")
            }
        } catch (e: Exception) {
            AppLogger.w("Backup", "Could not remove unfinished backup", e)
        }
    }

    fun export(uri: Uri, password: String?, ids: Set<Long>? = null, keysOmitted: Boolean = false) {
        if (!current.compareAndSet(null, ImportState.Working(Strings.backupReadingData, 0f, true))) return
        document.value = null
        job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            var complete = false
            try {
                document.value = readName(uri)
                val progress = { completed: Int, total: Int, message: String ->
                    current.value = ImportState.Working(message, progressFraction(completed, total), true)
                }
                val result = if (ids == null) {
                    manager.exportAllData(repository, uri, password, progress)
                } else {
                    manager.exportSelectedProjects(repository, ids, uri, password, progress)
                }
                complete = result.isSuccess
                if (complete && ids == null) {
                    val now = System.currentTimeMillis()
                    withContext(NonCancellable + Dispatchers.IO) {
                        preferences.edit().putLong("last_full", now).apply()
                        lastExport.value = now
                    }
                }
                if (!complete) discardUnfinishedDocument(uri)
                current.value = ImportState.Exported(result, ids != null, keysOmitted)
            } catch (cancelled: CancellationException) {
                if (!complete) discardUnfinishedDocument(uri)
                current.value = null
                throw cancelled
            }
        }
    }

    private fun progressFraction(completed: Int, total: Int): Float? =
        if (total > 0) (completed.toFloat() / total).coerceIn(0f, 1f) else null

    fun open(uri: Uri) {
        if (!current.compareAndSet(null, ImportState.Working(Strings.backupReadingBackup))) return
        document.value = null
        job = scope.launch {
            val prompt = BackupPrompt(
                review = { preview ->
                    val response = CompletableDeferred<Set<Long>>()
                    current.value = ImportState.Reviewing(preview, preview.available, response)
                    response.await().also { current.value = ImportState.Working(Strings.backupImportingData) }
                },
                password = { invalid ->
                    val response = CompletableDeferred<String>()
                    current.value = ImportState.Unlocking(invalid, response)
                    response.await().also { current.value = ImportState.Working(Strings.backupImportingData) }
                }
            )
            try {
                document.value = readName(uri)
                val result = manager.importData(repository, uri, prompt) { completed, total, message ->
                    current.value = ImportState.Working(message, progressFraction(completed, total))
                }
                current.value = ImportState.Finished(result)
            } catch (cancelled: CancellationException) {
                current.value = null
                throw cancelled
            }
        }
    }

    fun select(ids: Set<Long>) = updateSelection { ids }

    fun updateSelection(transform: (Set<Long>) -> Set<Long>) {
        current.update { review ->
            if (review is ImportState.Reviewing && review.preview.selective) {
                review.copy(selected = transform(review.selected).intersect(review.preview.available))
            } else review
        }
    }

    fun confirm() {
        val review = current.value as? ImportState.Reviewing ?: return
        if (review.preview.selective && review.selected.isEmpty()) return
        if (current.compareAndSet(review, ImportState.Working(Strings.backupImportingData))) {
            review.response.complete(review.selected)
        }
    }

    fun unlock(password: String) {
        val prompt = current.value as? ImportState.Unlocking ?: return
        if (current.compareAndSet(prompt, ImportState.Working(Strings.backupImportingData))) {
            prompt.response.complete(password)
        }
    }

    fun dismiss() {
        when (val value = current.value) {
            is ImportState.Working -> if (value.exporting) job?.cancel()
            is ImportState.Reviewing, is ImportState.Unlocking -> job?.cancel()
            is ImportState.Finished, is ImportState.Exported -> current.value = null
            else -> Unit
        }
    }
}
