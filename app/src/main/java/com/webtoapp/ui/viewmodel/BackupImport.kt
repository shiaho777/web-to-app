package com.webtoapp.ui.viewmodel

import android.content.Context
import android.net.Uri
import com.webtoapp.core.backup.BackupPrompt
import com.webtoapp.core.backup.BackupReview
import com.webtoapp.core.backup.DataBackupManager
import com.webtoapp.core.backup.ImportResult
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.repository.WebAppRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal sealed interface ImportState {
    data class Working(val message: String) : ImportState
    data class Reviewing(
        val preview: BackupReview,
        val selected: Set<Long>,
        val response: CompletableDeferred<Set<Long>>
    ) : ImportState
    data class Unlocking(val invalid: Boolean, val response: CompletableDeferred<String>) : ImportState
    data class Finished(val result: Result<ImportResult>) : ImportState
}

internal class BackupImport(
    context: Context,
    private val repository: WebAppRepository,
    private val scope: CoroutineScope
) {
    private val manager = DataBackupManager(context)
    private val current = MutableStateFlow<ImportState?>(null)
    val state = current.asStateFlow()
    private var job: Job? = null

    fun open(uri: Uri) {
        if (!current.compareAndSet(null, ImportState.Working(Strings.backupReadingBackup))) return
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
                val result = manager.importData(repository, uri, prompt) { _, _, message ->
                    current.value = ImportState.Working(message)
                }
                current.value = ImportState.Finished(result)
            } catch (cancelled: CancellationException) {
                current.value = null
                throw cancelled
            }
        }
    }

    fun select(ids: Set<Long>) {
        current.update { review ->
            if (review is ImportState.Reviewing && review.preview.selective) {
                review.copy(selected = ids.intersect(review.preview.available))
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
        when (current.value) {
            is ImportState.Reviewing, is ImportState.Unlocking -> job?.cancel()
            is ImportState.Finished -> current.value = null
            else -> Unit
        }
    }
}
