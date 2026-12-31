package com.webtoapp.ui.shell

import com.webtoapp.ui.theme.RuntimeSurface
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.runtime.*
import androidx.activity.compose.setContent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.webtoapp.core.i18n.Strings
import com.webtoapp.util.CreateDownloadDocument
import com.webtoapp.util.DownloadSavePrompter
import com.webtoapp.util.SaveChoice

class DownloadSaveActivity : AppCompatActivity() {
    private var launched = false
    private var delivered = false
    private val id get() = intent.getStringExtra(EXTRA_ID)
    private val titleText get() = intent.getStringExtra(EXTRA_TITLE) ?: "download"
    private val document = registerForActivityResult(CreateDownloadDocument()) { uri ->
        uri?.let { DownloadSavePrompter.retain(this, it) }
        finishWith(uri?.let { SaveChoice.Document(it) })
    }
    private val tree = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { DownloadSavePrompter.retain(this, it) }
        finishWith(uri?.let { SaveChoice.Folder(it) })
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!DownloadSavePrompter.started(id)) {
            finish()
            return
        }
        launched = savedInstanceState?.getBoolean(STATE_LAUNCHED) == true
        if (launched) return
        val folder = intent.getStringExtra(EXTRA_FOLDER)
        val retry = intent.getBooleanExtra(EXTRA_RETRY, false)
        if (!retry) {
            if (folder == null) saveAs() else launchPicker { tree.launch(initialFolder(folder)) }
            return
        }
        val actions = mutableListOf<Pair<String, () -> Unit>>()
        if (folder != null) {
            actions += Strings.downloadChooseTree to {
                launchPicker { tree.launch(initialFolder(folder)) }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && folder != null) {
            actions += Strings.downloadPublicOnce to { finishWith(SaveChoice.PublicDownloads) }
        }
        actions += Strings.downloadSaveAs to ::saveAs
        setContent {
            var visible by remember { mutableStateOf(true) }
            if (visible) MaterialExpressiveTheme(colorScheme = RuntimeSurface.colors) {
                SaveLocationPrompt(
                    if (retry) Strings.downloadRetryLocation else Strings.downloadAuthorizeLocation,
                    titleText, actions.map { (name, choose) -> name to { visible = false; choose() } }
                ) { finishWith(null) }
            }
        }
    }

    private fun initialFolder(folder: String): Uri? {
        if (Build.VERSION.SDK_INT < 26) return null
        val treeUri = Uri.parse(folder)
        val authority = treeUri.authority ?: return null
        if (treeUri.scheme != "content" || !DocumentsContract.isTreeUri(treeUri)) return null
        return DocumentsContract.buildDocumentUri(authority, DocumentsContract.getTreeDocumentId(treeUri))
    }

    private fun saveAs() = launchPicker {
        document.launch((intent.getStringExtra(EXTRA_MIME) ?: "application/octet-stream") to titleText)
    }

    private fun launchPicker(start: () -> Unit) {
        launched = true
        try {
            start()
        } catch (e: RuntimeException) {
            finishWith(null, e)
        }
    }

    private fun finishWith(choice: SaveChoice?, failure: Exception? = null) {
        if (delivered) return
        delivered = true
        DownloadSavePrompter.complete(id, choice, failure)
        finish()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(STATE_LAUNCHED, launched)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        if (isFinishing && !delivered) DownloadSavePrompter.complete(id, null)
        super.onDestroy()
    }

    companion object {
        const val EXTRA_ID = "com.webtoapp.DOWNLOAD_SAVE_ID"
        const val EXTRA_TITLE = "com.webtoapp.DOWNLOAD_SAVE_TITLE"
        const val EXTRA_MIME = "com.webtoapp.DOWNLOAD_SAVE_MIME"
        const val EXTRA_FOLDER = "com.webtoapp.DOWNLOAD_SAVE_FOLDER"
        const val EXTRA_RETRY = "com.webtoapp.DOWNLOAD_SAVE_RETRY"
        private const val STATE_LAUNCHED = "launched"
    }
}
