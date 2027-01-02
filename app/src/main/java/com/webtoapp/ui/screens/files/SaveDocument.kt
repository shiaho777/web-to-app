package com.webtoapp.ui.screens.files

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.webtoapp.core.host.files.DocumentSource
import com.webtoapp.core.host.files.FileProblem
import com.webtoapp.core.host.files.LibraryException
import com.webtoapp.core.host.files.ManagedFileLibrary
import com.webtoapp.core.host.files.mime
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.components.formatFileSize
import com.webtoapp.ui.design.WtaAlertDialog
import com.webtoapp.ui.design.WtaButton
import com.webtoapp.ui.design.WtaButtonVariant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal sealed interface SaveStatus {
    data class Writing(val source: DocumentSource, val bytes: Long) : SaveStatus
    data class Failed(val source: DocumentSource, val reason: String) : SaveStatus
    data object Saved : SaveStatus
}

internal class SaveDocumentModel(app: Application) : AndroidViewModel(app) {
    private val library by lazy { ManagedFileLibrary(app.filesDir, app.getExternalFilesDir(null)) }
    private val resolver = app.contentResolver
    var status by mutableStateOf<SaveStatus?>(null)
        private set

    fun dismiss() {
        if (status !is SaveStatus.Writing) status = null
    }

    fun save(source: DocumentSource, uri: Uri) {
        if (status != null) return
        status = SaveStatus.Writing(source, 0)
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    source.copyTo(library, {
                        resolver.openOutputStream(uri, "wt") ?: throw LibraryException(FileProblem.IO, source.file)
                    }, launcherCache = getApplication<Application>().cacheDir) { written ->
                        ensureActive()
                        status = SaveStatus.Writing(source, written)
                    }
                }
                status = SaveStatus.Saved
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                status = SaveStatus.Failed(source, error.userMessage())
            }
        }
    }
}

@Composable
internal fun rememberDocumentSaver(onSourceRefresh: () -> Unit): (DocumentSource) -> Unit {
    val context = LocalContext.current
    val model = viewModel<SaveDocumentModel>()
    var pending by rememberSaveable { mutableStateOf<DocumentSource?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val source = pending
        pending = null
        if (result.resultCode == Activity.RESULT_OK && source != null) {
            val destination = result.data?.data
            if (destination != null) model.save(source, destination)
            else Toast.makeText(context, Strings.saveFailed, Toast.LENGTH_SHORT).show()
        }
    }
    when (val status = model.status) {
        null -> Unit
        SaveStatus.Saved -> LaunchedEffect(status) {
            Toast.makeText(context, Strings.saveSuccess, Toast.LENGTH_SHORT).show()
            model.dismiss()
        }
        is SaveStatus.Writing -> WtaAlertDialog(
            onDismissRequest = {},
            title = Strings.saving,
            content = {
                Text(status.source.displayName)
                val total = status.source.bytes
                if (total > 0) {
                    LinearProgressIndicator(progress = { status.bytes.toFloat() / total }, modifier = Modifier.fillMaxWidth())
                    Text("${formatFileSize(status.bytes)} / ${formatFileSize(total)}")
                } else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {}
        )
        is SaveStatus.Failed -> {
            LaunchedEffect(status) { onSourceRefresh() }
            WtaAlertDialog(
                onDismissRequest = model::dismiss,
                title = Strings.saveFailed,
                icon = Icons.Outlined.SaveAlt,
                text = listOf(status.source.displayName, status.reason, Strings.fileSaveIncomplete).joinToString("\n"),
                confirmButton = {
                    WtaButton(onClick = model::dismiss, text = Strings.close, variant = WtaButtonVariant.Text)
                }
            )
        }
    }
    return { source ->
        if (pending == null && model.status == null) {
            pending = source
            try {
                launcher.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = source.file.mime()
                    putExtra(Intent.EXTRA_TITLE, source.displayName)
                })
            } catch (error: Exception) {
                pending = null
                Toast.makeText(context, error.userMessage(), Toast.LENGTH_SHORT).show()
            }
        }
    }
}
