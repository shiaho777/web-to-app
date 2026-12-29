package com.webtoapp.ui.viewmodel

import com.webtoapp.data.model.unifyBrowserContent
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.linux.HtmlProjectOptimizer
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.data.model.HtmlConfig
import com.webtoapp.data.model.HtmlFile
import com.webtoapp.data.model.HtmlFileType
import com.webtoapp.data.model.HtmlLoadMode
import com.webtoapp.data.model.PortConflictMode
import com.webtoapp.data.model.WebApp
import com.webtoapp.ui.components.CodeEditorDraft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

internal data class HtmlEditorStateSnapshot(
    val appName: String = "",
    val manualFiles: List<HtmlFile> = emptyList(),
    val appIconPath: String? = null,
    val enableJavaScript: Boolean = true,
    val enableLocalStorage: Boolean = true,
    val loadMode: HtmlLoadMode = HtmlLoadMode.AUTO,
    val serverPort: Int = 0,
    val portConflictMode: PortConflictMode = PortConflictMode.AUTO_KILL
)

private fun restoreHtmlFiles(filesDir: File, config: HtmlConfig?, importDir: String?): List<HtmlFile> {
    val files = config?.files.orEmpty().toMutableList()
    val directory = when {
        importDir != null -> File(importDir)
        config != null && config.projectId.isNotBlank() -> File(filesDir, "html_projects/" + config.projectId)
        else -> return files
    }
    val names = files.mapTo(mutableSetOf()) { it.name }
    if (importDir == null && !directory.exists()) return files
    val children = directory.listFiles() ?: throw IOException()
    children.forEach { file ->
        if (file.isFile && names.add(file.name)) {
            files.add(HtmlFile(name = file.name, path = file.absolutePath, type = getFileType(file.name)))
        }
    }
    return files
}

private fun getFileType(fileName: String): HtmlFileType {
    val extension = fileName.substringAfterLast('.', "").lowercase()
    return when (extension) {
        "html", "htm" -> HtmlFileType.HTML
        "css" -> HtmlFileType.CSS
        "js" -> HtmlFileType.JS
        "png", "jpg", "jpeg", "gif", "webp", "svg", "ico" -> HtmlFileType.IMAGE
        "ttf", "otf", "woff", "woff2", "eot" -> HtmlFileType.FONT
        else -> HtmlFileType.OTHER
    }
}

private const val EDITOR_BYTE_LIMIT = 256 * 1024

private fun newHtmlPage(): String = """
    <!doctype html>
    <html lang="${Strings.lang.code}" dir="${if (Strings.lang.isRtl) "rtl" else "ltr"}">
    <head>
        <meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <title>WebToApp · WebView</title>
        <style>
            :root { color-scheme: light dark }
            body { font: 1rem/1.6 system-ui; margin: 1.5rem; overflow-wrap: anywhere }
            output { font-size: 1.5rem; font-weight: bold }
        </style>
    </head>
    <body>
        <h1>WebToApp · WebView</h1>
        <output id="size"></output>
        <p id="agent"></p>
        <noscript>${Strings.enableJavaScript}</noscript>
        <script>
            function measure() {
                document.querySelector('#size').textContent =
                    innerWidth + ' × ' + innerHeight + ' CSS px · ' + devicePixelRatio + ' DPR'
            }
            addEventListener('resize', measure)
            measure()
            document.querySelector('#agent').textContent = navigator.language + ' · ' + navigator.userAgent
        </script>
    </body>
    </html>
""".trimIndent()

internal class HtmlDocument(
    val source: HtmlFile?,
    val type: HtmlFileType,
    val initial: String
) {
    val editor = CodeEditorDraft(initial)
    val name = source?.name ?: when (type) {
        HtmlFileType.HTML -> "index.html"
        HtmlFileType.CSS -> "style.css"
        HtmlFileType.JS -> "script.js"
        else -> "file.txt"
    }
}

internal enum class HtmlFileAction { RESTORE, IMPORT, READ, WRITE }

internal class HtmlEditorDraft(
    private val context: Context,
    existingApp: WebApp?,
    private val importDir: String?,
    importProjectName: String?,
    handle: SavedStateHandle = SavedStateHandle()
) : ViewModel() {
    private val config = existingApp?.unifyBrowserContent()?.htmlConfig
    private val store = HtmlDraftStore(context, handle)
    private val directory = store.directory
    private val project = listOf(existingApp?.id, existingApp?.updatedAt, config?.projectId, importDir).joinToString("|")
    private val saveLock = Mutex()
    private var lastSaved: HtmlRecovery? = null
    private var baseline by mutableStateOf(
        HtmlEditorStateSnapshot(
            appName = existingApp?.name ?: importProjectName.orEmpty(),
            appIconPath = existingApp?.iconPath,
            enableJavaScript = config?.enableJavaScript ?: true,
            enableLocalStorage = config?.enableLocalStorage ?: true,
            loadMode = config?.loadMode ?: HtmlLoadMode.AUTO,
            serverPort = config?.port ?: 0,
            portConflictMode = config?.portConflictMode ?: PortConflictMode.AUTO_KILL
        )
    )

    val appName = mutableStateOf(baseline.appName)
    val appIconPath = mutableStateOf(baseline.appIconPath)
    val enableJavaScript = mutableStateOf(baseline.enableJavaScript)
    val enableLocalStorage = mutableStateOf(baseline.enableLocalStorage)
    val loadMode = mutableStateOf(baseline.loadMode)
    val serverPort = mutableStateOf(baseline.serverPort)
    val portConflictMode = mutableStateOf(baseline.portConflictMode)
    val enableOptimize = mutableStateOf(false)

    var files by mutableStateOf<List<HtmlFile>>(emptyList())
        private set
    var action by mutableStateOf<HtmlFileAction?>(null)
        private set
    var document by mutableStateOf<HtmlDocument?>(null)
        private set
    var pendingReplacement by mutableStateOf<HtmlFile?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var initialized by mutableStateOf(config == null && importDir == null && !store.restoring)
        private set
    var recoveryFailed by mutableStateOf(false)
        private set
    var recovered by mutableStateOf(false)
        private set
    var checkpointFailed by mutableStateOf(false)
        private set

    private fun currentState() = HtmlEditorStateSnapshot(
        appName.value, files, appIconPath.value, enableJavaScript.value,
        enableLocalStorage.value, loadMode.value, serverPort.value, portConflictMode.value
    )

    private var recoveryPending by mutableStateOf(store.restoring)
    val awaitingRecovery: Boolean get() = recoveryPending && !initialized
    val filesModified: Boolean get() = initialized && files != baseline.manualFiles
    val modified: Boolean get() = initialized && currentState() != baseline

    internal val cleanup: Job

    init {
        val draftStore = store
        val owner = checkNotNull(viewModelScope.coroutineContext[Job])
        cleanup = CoroutineScope(Dispatchers.IO).launch {
            owner.join()
            draftStore.close()
        }
        viewModelScope.launch(Dispatchers.IO) { store.cleanExpired() }
        if (!initialized) restore()
        viewModelScope.launch {
            snapshotFlow { if (initialized) recovery() else null }
                .conflate()
                .collect { snapshot ->
                    if (snapshot?.document != null) delay(400)
                    checkpoint()
                }
        }
    }

    private fun recovery(): HtmlRecovery? {
        val state = currentState()
        val code = document?.snapshot()
        if (state == baseline && code == null && pendingReplacement == null && !enableOptimize.value) return null
        return HtmlRecovery(1, project, state, enableOptimize.value, pendingReplacement, code)
    }

    suspend fun checkpoint() = saveLock.withLock {
        if (!initialized) return@withLock
        val next = recovery()
        if (lastSaved == next && !checkpointFailed) return@withLock
        try {
            withContext(Dispatchers.IO) { store.write(next) }
            lastSaved = next
            checkpointFailed = false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            AppLogger.e("HtmlEditor", "Could not write recovery file", failure)
            checkpointFailed = true
        }
    }

    fun flush() {
        viewModelScope.launch { checkpoint() }
    }

    fun dismissRecoveryNotice() {
        recovered = false
    }

    fun restore() = restoreFiles(discard = false)

    fun discardRecovery() = restoreFiles(discard = true)

    private fun restoreFiles(discard: Boolean) = runAction(HtmlFileAction.RESTORE) {
        if (discard) {
            withContext(Dispatchers.IO) { store.write(null) }
            recoveryPending = false
            recoveryFailed = false
        }
        val restored = withContext(Dispatchers.IO) {
            restoreHtmlFiles(context.filesDir, config, importDir)
        }
        val initialName = if (importDir != null && baseline.appName.isBlank()) {
            restored.firstOrNull { it.type == HtmlFileType.HTML }?.name?.substringBeforeLast(".").orEmpty()
        } else baseline.appName
        baseline = baseline.copy(appName = initialName, manualFiles = restored)
        val (saved, restoredDocument) = try {
            withContext(Dispatchers.IO) {
                val saved = if (recoveryPending) store.read(project) else null
                saved to saved?.document?.open()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            AppLogger.e("HtmlEditor", "Could not read recovery file", failure)
            recoveryFailed = true
            return@runAction
        }
        val state = saved?.state ?: currentState().copy(
            appName = appName.value.ifBlank { initialName },
            manualFiles = restored
        )
        files = state.manualFiles
        appName.value = state.appName
        appIconPath.value = state.appIconPath
        enableJavaScript.value = state.enableJavaScript
        enableLocalStorage.value = state.enableLocalStorage
        loadMode.value = state.loadMode
        serverPort.value = state.serverPort
        portConflictMode.value = state.portConflictMode
        enableOptimize.value = saved?.optimize ?: false
        pendingReplacement = saved?.replacement
        document = restoredDocument
        lastSaved = saved
        recovered = saved != null
        recoveryFailed = false
        initialized = true
    }

    fun importFile(uri: Uri) = runAction(HtmlFileAction.IMPORT) {
        val imported = withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val column = OpenableColumns.DISPLAY_NAME
            val displayName = if (uri.scheme != "content") null else resolver.query(uri, arrayOf(column), null, null, null)?.use { cursor ->
                val index = cursor.getColumnIndex(column)
                if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
            }
            val name = displayName ?: uri.lastPathSegment ?: throw IOException()
            val target = newFile(name)
            val input = resolver.openInputStream(uri) ?: throw IOException()
            input.use { stream -> target.outputStream().use { stream.copyTo(it) } }
            HtmlFile(name, target.absolutePath, getFileType(name))
        }
        if (files.any { it.name == imported.name }) pendingReplacement = imported
        else put(imported)
    }

    fun confirmReplacement(replace: Boolean) {
        val file = pendingReplacement ?: return
        pendingReplacement = null
        if (replace) put(file)
        else viewModelScope.launch {
            checkpoint()
            if (!checkpointFailed) withContext(Dispatchers.IO) {
                if (!File(file.path).delete()) AppLogger.w("HtmlEditor", "Could not remove rejected file")
            }
        }
    }

    fun remove(file: HtmlFile) {
        if (action == null) files = files - file
    }

    private fun put(file: HtmlFile) {
        val index = files.indexOfFirst { it.name == file.name }
        files = if (index < 0) files + file else files.toMutableList().apply { set(index, file) }
        if (appName.value.isBlank() && file.type == HtmlFileType.HTML) {
            appName.value = file.name.substringBeforeLast(".")
        }
    }

    fun open(type: HtmlFileType, source: HtmlFile? = files.firstOrNull { it.type == type }) {
        if (document != null || !initialized || action != null || pendingReplacement != null) return
        if (source == null) {
            val template = when (type) {
                HtmlFileType.HTML -> newHtmlPage()
                HtmlFileType.CSS -> "body {\n    margin: 0;\n    padding: 0;\n    font-family: sans-serif;\n}\n"
                HtmlFileType.JS -> "document.addEventListener('DOMContentLoaded', () => {\n    console.log('App loaded');\n});\n"
                else -> return
            }
            document = HtmlDocument(null, type, template)
            return
        }
        runAction(HtmlFileAction.READ) {
            val text = withContext(Dispatchers.IO) { readCode(File(source.path)) }
            document = HtmlDocument(source, type, text)
        }
    }

    fun closeDocument() {
        if (action == null) {
            document = null
            flush()
        }
    }

    fun saveDocument(content: String) {
        val current = document ?: return
        if (current.source != null && current.initial == content) {
            closeDocument()
            return
        }
        runAction(HtmlFileAction.WRITE) {
            val saved = withContext(Dispatchers.IO) {
                val target = newFile(current.name.substringAfterLast('/'))
                target.writeText(content)
                HtmlFile(current.name, target.absolutePath, current.source?.type ?: current.type)
            }
            put(saved)
            document = null
            checkpoint()
        }
    }

    suspend fun optimize(config: HtmlConfig): Pair<HtmlConfig, HtmlProjectOptimizer.OptimizeResult>? {
        return try {
            withContext(Dispatchers.IO) {
                val js = config.files.firstOrNull { it.type == HtmlFileType.JS }
                val css = config.files.firstOrNull { it.type == HtmlFileType.CSS }
                val copies = listOfNotNull(js, css).associateWith { source ->
                    val copy = newFile(source.name.substringAfterLast('/'))
                    File(source.path).copyTo(copy)
                    source.copy(path = copy.absolutePath)
                }
                val result = HtmlProjectOptimizer.optimizeFiles(
                    context, js?.let { copies.getValue(it).path }, css?.let { copies.getValue(it).path }
                )
                if (!result.success) throw IOException(result.error)
                config.copy(files = config.files.map { copies[it] ?: it }) to result
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            AppLogger.e("HtmlEditor", "Unable to prepare optimized draft", failure)
            error = Strings.optimizeFailed.replace("%s", failure.message ?: Strings.saveFailed)
            null
        }
    }

    fun dismissError() {
        error = null
    }

    private fun newFile(name: String): File {
        require(name.isNotBlank() && name != "." && name != ".." && '/' !in name && '\\' !in name)
        val folder = File(directory, UUID.randomUUID().toString())
        if (!folder.mkdirs()) throw IOException()
        return File(folder, name)
    }

    private fun runAction(task: HtmlFileAction, operation: suspend () -> Unit) {
        if (action != null) return
        action = task
        error = null
        viewModelScope.launch {
            try {
                operation()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                AppLogger.e("HtmlEditor", task.name, failure)
                error = when {
                    failure is EditorSaveException -> failure.message
                    task == HtmlFileAction.WRITE -> Strings.saveFailed
                    task == HtmlFileAction.IMPORT -> Strings.projectImportFailed
                    else -> Strings.readFileFailed
                }
            } finally {
                action = null
            }
        }
    }
}

private fun readCode(file: File): String {
    if (file.length() > EDITOR_BYTE_LIMIT) throw EditorSaveException(Strings.codeEditorFileTooLarge)
    val bytes = ByteArray(EDITOR_BYTE_LIMIT + 1)
    var length = 0
    file.inputStream().use { input ->
        while (length < bytes.size) {
            val count = input.read(bytes, length, bytes.size - length)
            if (count < 0) break
            length += count
        }
    }
    if (length > EDITOR_BYTE_LIMIT) throw EditorSaveException(Strings.codeEditorFileTooLarge)
    for (index in 0 until length) {
        val value = bytes[index].toInt() and 0xff
        if (value < 32 && value != 9 && value != 10 && value != 13) {
            throw EditorSaveException(Strings.codeEditorBinaryFile)
        }
    }
    return bytes.decodeToString(endIndex = length, throwOnInvalidSequence = true)
}
