package com.webtoapp.ui.screens.files

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webtoapp.core.host.files.LibraryArea
import com.webtoapp.core.host.files.LibraryEntry
import com.webtoapp.core.host.files.LibraryUsage
import com.webtoapp.core.host.files.ManagedFileLibrary
import com.webtoapp.core.host.files.findText
import com.webtoapp.core.host.files.label
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.*
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible

internal data class LibraryRead<T>(val value: T? = null, val error: String? = null)

@Composable
internal fun <T> readLibrary(vararg keys: Any?, delayMillis: Long = 0, load: () -> T): LibraryRead<T> = key(keys.toList()) {
    val result by produceState(LibraryRead<T>()) {
        if (delayMillis > 0) delay(delayMillis)
        value = try {
            LibraryRead(value = runInterruptible(Dispatchers.IO) { load() })
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            LibraryRead(error = error.userMessage())
        }
    }
    result
}

@Composable
internal fun NameDialog(title: String, initial: String, onClose: () -> Unit, onName: (String) -> Unit) {
    var value by rememberSaveable { mutableStateOf(initial) }
    WtaAlertDialog(onDismissRequest = onClose, title = title,
        content = {
            WtaTextField(value, { value = it }, label = Strings.name, singleLine = true, modifier = Modifier.fillMaxWidth())
        },
        dismissButton = { TextButton(onClose) { Text(Strings.cancel) } },
        confirmButton = { TextButton({ onName(value) }, enabled = value.isNotBlank() && value != initial) { Text(Strings.confirm) } })
}

@Composable
internal fun DestinationDialog(
    library: ManagedFileLibrary, sources: List<File>, move: Boolean, onClose: () -> Unit, onChoose: (File) -> Unit
) {
    var path by rememberSaveable { mutableStateOf(library.personalRoot.path) }
    val scope = rememberCoroutineScope()
    var naming by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val directory = File(path)
    val children = readLibrary(path) { library.destinationFolders(directory) }
    val title = if (move) Strings.galleryMoveToFolder else Strings.fileLibraryCopyTo
    WtaAlertDialog(onDismissRequest = onClose, title = title,
        content = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (directory != library.personalRoot) ToolbarIcon(Strings.back, Icons.Outlined.ArrowUpward) { path = directory.parent!! }
                val relative = directory.relativeTo(library.personalRoot).path
                Text(listOf(Strings.fileManagerSectionUserFiles, relative).filter { it.isNotEmpty() }.joinToString(" / "),
                    modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                ToolbarIcon(Strings.galleryNewFolder, Icons.Outlined.CreateNewFolder) { naming = true }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            when {
                children.error != null -> Text(children.error)
                children.value == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                children.value.isEmpty() -> Text(Strings.fileLibraryFolderEmpty, style = MaterialTheme.typography.bodyMedium)
                else -> LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                    items(children.value, key = { it.path }) { child ->
                        val allowed = sources.none { child.startsWith(it) }
                        Row(Modifier.fillMaxWidth().clickable(enabled = allowed) { path = child.path }.heightIn(min = 50.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Folder, null, tint = MaterialTheme.colorScheme.secondary)
                            Spacer(Modifier.width(12.dp))
                            Text(child.name, color = if (allowed) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
                        }
                    }
                }
            }
        },
        dismissButton = { TextButton(onClose) { Text(Strings.cancel) } },
        confirmButton = { TextButton(
            { onChoose(directory) },
            enabled = children.value != null && sources.none { directory.startsWith(it) || it.parentFile == directory }
        ) { Text(if (move) Strings.galleryMoveToFolder else Strings.copy) } })
    if (naming) NameDialog(Strings.galleryNewFolder, "", { naming = false }) { name ->
        naming = false
        scope.launch {
            try {
                runInterruptible(Dispatchers.IO) { library.createFolder(directory, name) }
                path = File(directory, name).path
                error = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = failure.userMessage()
            }
        }
    }
}

@Composable
internal fun DocumentPreview(
    library: ManagedFileLibrary, file: File, onBack: () -> Unit, onShare: () -> Unit, onSave: () -> Unit, onOpenWith: () -> Unit
) {
    val contents = readLibrary(file) { library.preview(file) }
    val context = LocalContext.current
    var searching by rememberSaveable(file.path) { mutableStateOf(false) }
    var query by rememberSaveable(file.path) { mutableStateOf("") }
    val scroll = rememberLazyListState()
    fun back() {
        if (searching) {
            searching = false
            query = ""
        } else onBack()
    }
    BackHandler(onBack = ::back)
    WtaScreen(title = file.name, onBack = ::back, actions = {
        if (!searching) {
            ToolbarIcon(Strings.codeEditorFind, Icons.Outlined.Search) { searching = true }
            ToolbarIcon(Strings.copy, Icons.Outlined.ContentCopy, contents.value != null) {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText(file.name, contents.value!!.first))
                android.widget.Toast.makeText(context, Strings.copiedToClipboard, android.widget.Toast.LENGTH_SHORT).show()
            }
        }
        var more by remember { mutableStateOf(false) }
        Box {
            ToolbarIcon(Strings.moreOptions, Icons.Outlined.MoreVert) { more = true }
            WtaDropdownMenu(more, { more = false }) {
                FileAction(Strings.agentFileOpenWith, Icons.AutoMirrored.Outlined.OpenInNew) { more = false; onOpenWith() }
                FileAction(Strings.fileLibrarySaveAs, Icons.Outlined.SaveAlt) { more = false; onSave() }
                FileAction(Strings.share, Icons.Outlined.Share) { more = false; onShare() }
            }
        }
    }) {
        when {
            contents.error != null -> WtaFullEmptyState(contents.error, icon = Icons.Outlined.ErrorOutline)
            contents.value == null -> WtaLoadingState()
            else -> Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                if (searching) {
                    val requester = remember { FocusRequester() }
                    val focus = LocalFocusManager.current
                    LaunchedEffect(Unit) { requester.requestFocus() }
                    WtaTextField(
                        query, { query = it.replace("\n", " ").replace("\r", " ") },
                        modifier = Modifier.fillMaxWidth().focusRequester(requester),
                        placeholder = Strings.codeEditorFind,
                        leadingIcon = Icons.Outlined.Search,
                        trailingIcon = { ToolbarIcon(Strings.close, Icons.Outlined.Close, action = ::back) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() })
                    )
                }
                if (query.isNotEmpty()) {
                    DocumentSearchResults(library, file, query)
                    return@Column
                }
                if (contents.value.second) Text(Strings.fileLibraryTruncated, Modifier.padding(vertical = 8.dp),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                val lines = remember(contents.value.first) {
                    contents.value.first.lineSequence().flatMap { line ->
                        if (line.isEmpty()) sequenceOf("") else line.chunked(1500).asSequence()
                    }.toList()
                }
                SelectionContainer {
                    LazyColumn(Modifier.fillMaxSize(), state = scroll, contentPadding = PaddingValues(vertical = 8.dp)) {
                        items(lines.size) { index ->
                            Text(lines[index], modifier = Modifier.fillMaxWidth(),
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DocumentSearchResults(library: ManagedFileLibrary, file: File, query: String) {
    var ready by remember(file, query) { mutableStateOf(false) }
    LaunchedEffect(file, query) {
        delay(180)
        ready = true
    }
    if (!ready) return
    val search = readLibrary(file, query) { library.findText(file, query) }
    val result = search.value
    when {
        search.error != null -> WtaFullEmptyState(search.error, icon = Icons.Outlined.ErrorOutline)
        result == null -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = WtaSpacing.Small))
        result.hits.isEmpty() -> WtaFullEmptyState(Strings.codeEditorNoMatches, icon = Icons.Outlined.Search)
        else -> {
            val colors = MaterialTheme.colorScheme
            val highlight = SpanStyle(background = colors.primary, color = colors.onPrimary)
            Text(
                Strings.fileMatchesTitle + " · " + result.hits.size + if (result.truncated) "+" else "",
                modifier = Modifier.padding(vertical = WtaSpacing.Medium),
                style = MaterialTheme.typography.labelMedium,
                color = colors.primary
            )
            SelectionContainer {
                LazyColumn(Modifier.fillMaxSize().imePadding()) {
                    items(result.hits) { hit ->
                        Row(Modifier.fillMaxWidth().padding(vertical = WtaSpacing.Small),
                            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                            Text(hit.line.toString(), color = colors.primary, style = MaterialTheme.typography.labelMedium)
                            Text(
                                buildAnnotatedString {
                                    append(hit.text)
                                    addStyle(highlight, hit.start, hit.end)
                                },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    textDirection = TextDirection.ContentOrLtr
                                )
                            )
                        }
                        HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.35f))
                    }
                }
            }
        }
    }
}

@Composable
internal fun FileDetailsDialog(library: ManagedFileLibrary, entry: LibraryEntry, onClose: () -> Unit) {
    val context = LocalContext.current
    val usage = if (entry.directory) readLibrary(entry.path) { library.folderUsage(entry.file) } else null
    WtaAlertDialog(onDismissRequest = onClose, title = entry.name, content = {
        Text(entry.area.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        SelectionContainer { Text(library.relativePath(entry), style = MaterialTheme.typography.bodyMedium) }
        Text(DateFormat.getDateTimeInstance().format(Date(entry.modified)))
        when {
            usage == null -> Text(librarySize(entry.bytes))
            usage.error != null -> Text(usage.error)
            usage.value != null -> Text(Strings.fileLibraryFileCount(usage.value.first) + " · " + librarySize(usage.value.second))
            else -> LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }, dismissButton = { TextButton({
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(entry.name, entry.path))
    }) { Text(Strings.agentFileCopyPath) } }, confirmButton = { TextButton(onClose) { Text(Strings.close) } })
}

@Composable
internal fun StorageDialog(
    usage: LibraryRead<List<LibraryUsage>>, onClose: () -> Unit, onArea: (LibraryArea) -> Unit
) {
    WtaAlertDialog(onDismissRequest = onClose, title = Strings.depSectionStorage, content = {
        when {
            usage.error != null -> Text(usage.error)
            usage.value == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            usage.value.isEmpty() -> Text(Strings.fileManagerEmpty)
            else -> {
                val total = usage.value.sumOf { it.bytes }
                Text(librarySize(total), style = MaterialTheme.typography.headlineMedium)
                Text(Strings.fileLibraryFileCount(usage.value.sumOf { it.files }), style = MaterialTheme.typography.bodyMedium)
                LazyColumn(Modifier.heightIn(max = 340.dp)) {
                    items(usage.value, key = { it.area }) { section ->
                        Column(Modifier.fillMaxWidth().clickable { onArea(section.area) }.padding(vertical = 10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(section.area.symbol, null, Modifier.size(WtaSize.Icon), tint = section.area.accent())
                                Spacer(Modifier.width(WtaSpacing.Medium))
                                Column(Modifier.weight(1f)) {
                                    Text(section.area.label, style = MaterialTheme.typography.titleSmall)
                                    Text(Strings.fileLibraryFileCount(section.files), style = MaterialTheme.typography.bodySmall)
                                }
                                Text(librarySize(section.bytes), style = MaterialTheme.typography.labelMedium)
                            }
                            LinearProgressIndicator(progress = { section.bytes.toFloat() / total.coerceAtLeast(1) },
                                color = section.area.accent(), modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                        }
                    }
                }
            }
        }
    }, confirmButton = { TextButton(onClose) { Text(Strings.close) } })
}
