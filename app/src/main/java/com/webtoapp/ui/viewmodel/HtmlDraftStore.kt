package com.webtoapp.ui.viewmodel

import android.content.Context
import android.util.AtomicFile
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.SavedStateHandle
import com.google.gson.Gson
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.data.model.HtmlFile
import com.webtoapp.data.model.HtmlFileType
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

internal data class HtmlRecovery(
    val version: Int,
    val project: String,
    val state: HtmlEditorStateSnapshot,
    val optimize: Boolean,
    val replacement: HtmlFile?,
    val document: HtmlDocumentSnapshot?
)

internal data class HtmlDocumentSnapshot(
    val source: HtmlFile?,
    val type: HtmlFileType,
    val initial: String,
    val edited: String?,
    val start: Int,
    val end: Int,
    val search: Boolean,
    val replace: Boolean,
    val query: String,
    val replacement: String,
    val matchCase: Boolean,
    val activeMatch: Int,
    val softWrap: Boolean,
    val scrollX: Int,
    val scrollY: Int
) {
    fun open(): HtmlDocument {
        val document = HtmlDocument(source, type, initial)
        val text = edited ?: initial
        val editor = document.editor
        editor.value.value = TextFieldValue(text, TextRange(start.coerceIn(0, text.length), end.coerceIn(0, text.length)))
        editor.showSearch.value = search
        editor.showReplace.value = search && replace
        editor.query.value = query
        editor.replacement.value = replacement
        editor.matchCase.value = matchCase
        editor.activeIndex.intValue = activeMatch.coerceAtLeast(0)
        editor.softWrap.value = softWrap
        editor.horizontalOffset.intValue = scrollX.coerceAtLeast(0)
        editor.verticalOffset.intValue = scrollY.coerceAtLeast(0)
        return document
    }
}

internal fun HtmlDocument.snapshot(): HtmlDocumentSnapshot {
    val input = editor.value.value
    return HtmlDocumentSnapshot(
        source, type, initial, input.text.takeUnless { it == initial },
        input.selection.start, input.selection.end,
        editor.showSearch.value, editor.showReplace.value,
        editor.query.value, editor.replacement.value,
        editor.matchCase.value, editor.activeIndex.intValue, editor.softWrap.value,
        editor.horizontalOffset.intValue, editor.verticalOffset.intValue
    )
}

internal class HtmlDraftStore(context: Context, handle: SavedStateHandle) {
    private companion object {
        val owners = mutableMapOf<String, Int>()
    }

    private val root = File(context.noBackupFilesDir, "html_editor")
    private val previousId = handle.get<String>("htmlDraftId")
    private val id = previousId?.let { UUID.fromString(it).toString() }
        ?: UUID.randomUUID().toString().also { handle["htmlDraftId"] = it }
    val directory = File(root, id)
    val restoring = previousId != null
    private val file = AtomicFile(File(directory, "editor.json"))
    private val gson by lazy { Gson() }

    init {
        synchronized(owners) { owners[id] = (owners[id] ?: 0) + 1 }
    }

    fun close() {
        val retired = synchronized(owners) {
            val count = owners.getValue(id)
            if (count > 1) {
                owners[id] = count - 1
                return
            }
            owners.remove(id)
            retire(directory)
        }
        if (retired != null && !retired.deleteRecursively()) AppLogger.w("HtmlEditor", "Could not remove editor drafts")
    }

    private fun retire(folder: File): File? {
        if (!folder.isDirectory) return null
        val target = File(root, ".discard-${UUID.randomUUID()}")
        if (folder.renameTo(target)) return target
        AppLogger.w("HtmlEditor", "Could not retire draft directory")
        return null
    }

    fun read(project: String): HtmlRecovery? {
        if (!file.baseFile.exists() && !File(directory, "editor.json.bak").exists()) return null
        val restored = file.openRead().bufferedReader().use { gson.fromJson(it, HtmlRecovery::class.java) }
        check(restored.version == 1 && restored.project == project)
        val files = restored.state.manualFiles
        check(files.all { File(it.path).isFile })
        restored.replacement?.let { check(File(it.path).isFile) }
        restored.document?.source?.let { check(it in files) }
        return restored
    }

    fun write(snapshot: HtmlRecovery?) {
        if (snapshot == null) {
            file.delete()
            if (file.baseFile.exists() || File(directory, "editor.json.bak").exists()) throw IOException()
            return
        }
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException()
        val output = file.startWrite()
        try {
            val writer = output.bufferedWriter()
            gson.toJson(snapshot, writer)
            writer.flush()
            file.finishWrite(output)
        } catch (failure: Exception) {
            file.failWrite(output)
            throw failure
        }
    }

    fun cleanExpired() {
        val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(7)
        root.listFiles()?.forEach { folder ->
            val retired = synchronized(owners) {
                if (folder.name in owners || folder.lastModified() >= cutoff) null else retire(folder)
            }
            if (retired != null && !retired.deleteRecursively()) AppLogger.w("HtmlEditor", "Could not remove an expired draft")
        }
    }
}
