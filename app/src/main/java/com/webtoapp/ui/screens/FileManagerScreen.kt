package com.webtoapp.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.webtoapp.core.apkbuilder.ApkInstaller
import com.webtoapp.core.host.files.*
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.components.InstallPermissionDialog
import com.webtoapp.ui.components.formatFileSize
import com.webtoapp.ui.design.*
import com.webtoapp.ui.screens.files.*
import com.webtoapp.ui.theme.ifDescriptionsShown
import java.io.File

@Composable
fun FileManagerScreen(onBack: () -> Unit) {
    val model: FileLibraryModel = viewModel()
    val library = model.library
    val context = LocalContext.current
    val pages = rememberSaveableStateHolder()
    var area by rememberSaveable { mutableStateOf<LibraryArea?>(null) }
    var folderPath by rememberSaveable { mutableStateOf<String?>(null) }
    var sort by rememberSaveable { mutableStateOf(LibrarySort.NEWEST) }
    var preview by rememberSaveable { mutableStateOf<DocumentSource?>(null) }
    val saveDocument = rememberDocumentSaver(model::refresh)
    var importFolder by rememberSaveable { mutableStateOf<String?>(null) }
    var permission by rememberSaveable { mutableStateOf(false) }
    var dialog by model.dialogState
    val snackbar = remember { SnackbarHostState() }
    val folder = folderPath?.let(::File)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        var paused = false
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) paused = true
            if (event == Lifecycle.Event.ON_RESUME && paused) {
                paused = false
                model.refresh()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val measureSizes = sort == LibrarySort.LARGEST
    val listing = readLibrary(area, folder, model.revision, measureSizes) {
        val contents = library.list(area, folder)
        if (measureSizes) library.measuredEntries(contents) else contents
    }
    val folderArea = remember(folder) {
        if (folder == null) null else if (folder.startsWith(library.personalRoot)) LibraryArea.PERSONAL else LibraryArea.PROJECTS
    }
    val personal = (folderArea ?: area) == LibraryArea.PERSONAL
    val destination = folder ?: library.personalRoot

    fun navigate(nextArea: LibraryArea?, nextFolder: File?) {
        model.clearSelection()
        area = nextArea
        folderPath = nextFolder?.path
    }
    fun notifyUser(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    fun send(files: List<File>, share: Boolean) {
        try {
            context.sendFiles(library, files, share)
        } catch (error: Exception) { notifyUser(error.userMessage()) }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        importFolder?.let { model.importFiles(File(it), uris) }
        importFolder = null
    }
    fun importDocuments() {
        importFolder = destination.path
        try { importLauncher.launch(arrayOf("*/*")) }
        catch (error: Exception) { importFolder = null; notifyUser(error.userMessage()) }
    }
    fun showDirectory(location: LibraryArea?, directory: File?) {
        try {
            val id = directory?.let { library.documentKey(library.entry(it)) } ?: LibraryDocuments.areaId(location)
            context.openLibraryDirectory(id)
        } catch (error: Exception) { notifyUser(error.userMessage()) }
    }
    fun showLocation(entry: LibraryEntry) {
        showDirectory(entry.area, if (entry.directory) entry.file else library.parentFolder(entry.file))
    }
    fun open(entry: LibraryEntry) {
        when {
            entry.directory -> navigate(area, entry.file)
            entry.file.extension.equals("apk", true) -> {
                if (!ApkInstaller.canInstallFromThisApp(context)) permission = true
                else if (!ApkInstaller.install(context, entry.file)) notifyUser(Strings.fileManagerInstallFailed)
            }
            entry.area == LibraryArea.LOGS || entry.file.isTextDocument() -> preview = DocumentSource(entry)
            else -> send(listOf(entry.file), false)
        }
    }

    val result = model.result
    LaunchedEffect(result) {
        if (result != null && result.failures.isEmpty()) {
            if (preview != null) notifyUser(result.summary) else snackbar.showSnackbar(result.summary)
            if (model.result === result) model.result = null
        }
    }
    if (result != null && result.failures.isNotEmpty()) {
        WtaAlertDialog(onDismissRequest = { model.result = null }, title = result.summary,
            content = {
                LazyColumn(Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(result.failures) { (name, reason) ->
                        Column { Text(name, style = MaterialTheme.typography.titleSmall); Text(reason) }
                    }
                }
            }, confirmButton = { TextButton({ model.result = null }) { Text(Strings.close) } })
    }
    if (permission) InstallPermissionDialog { permission = false }
    preview?.let { source ->
        val file = source.file
        DocumentPreview(library, file, { preview = null }, { send(listOf(file), true) }, { saveDocument(source) },
            onOpenWith = { send(listOf(file), false) })
        return
    }

    pages.SaveableStateProvider(if (folder == null) "root" else "${area?.name}|$folderPath") {
        var searching by rememberSaveable { mutableStateOf(false) }
        var query by rememberSaveable { mutableStateOf("") }
        val scroll = rememberLazyListState()
        val entries = remember(listing.value, query, sort) { listing.value.orEmpty().visibleEntries(query, sort) }
        val selected = remember(entries, model.selected) { entries.filter { it.path in model.selected } }
        LaunchedEffect(entries, listing.value != null) {
            if (listing.value != null && model.selecting) model.selected = selected.map { it.path }.toSet()
        }
        var previousArea by rememberSaveable { mutableStateOf(area) }
        var previousQuery by rememberSaveable { mutableStateOf(query) }
        var previousSort by rememberSaveable { mutableStateOf(sort) }
        LaunchedEffect(query, sort, area) {
            if (query != previousQuery || sort != previousSort || area != previousArea) {
                previousArea = area
                scroll.scrollToItem(0)
                previousQuery = query
                previousSort = sort
            }
        }
        fun toggle(entry: LibraryEntry) {
            model.selecting = true
            model.selected = if (entry.path in model.selected) model.selected - entry.path else model.selected + entry.path
        }
        fun back() {
            when {
                model.busy -> Unit
                model.selecting -> model.clearSelection()
                searching -> { query = ""; searching = false }
                folder != null -> navigate(area, library.parentFolder(folder))
                area != null -> navigate(null, null)
                else -> onBack()
            }
        }
        BackHandler(onBack = ::back)
        val selectedSize = if (selected.isEmpty()) null else selected.knownBytes()
            ?: readLibrary(selected) { library.measuredEntries(selected).sumOf { it.bytes } }.value
        var menu by remember { mutableStateOf(false) }
        WtaScreen(title = if (model.selecting) Strings.selectedCount2.format(selected.size) else Strings.fileManagerTitle,
            subtitle = selectedSize?.let { formatFileSize(it) },
            onBack = ::back, snackbarHostState = snackbar,
            actions = {
                if (model.selecting) {
                    val all = selected.isNotEmpty() && selected.size == entries.size
                    ToolbarIcon(if (all) Strings.deselectAll else Strings.selectAll,
                        if (all) Icons.Outlined.Deselect else Icons.Outlined.SelectAll, entries.isNotEmpty()) {
                        model.selected = if (all) emptySet() else entries.map { it.path }.toSet()
                    }
                    ToolbarIcon(Strings.delete, Icons.Outlined.DeleteOutline, selected.isNotEmpty()) {
                        dialog = LibraryDialog.Delete(selected)
                    }
                } else {
                    if (personal) {
                        ToolbarIcon(Strings.fileLibraryImport, Icons.Outlined.FileUpload, !model.busy, ::importDocuments)
                    } else {
                        ToolbarIcon(Strings.depSectionStorage, Icons.Outlined.Storage, !model.busy) { dialog = LibraryDialog.Storage }
                    }
                    ToolbarIcon(Strings.search, Icons.Outlined.Search, !model.busy) {
                        searching = !searching
                        if (!searching) query = ""
                    }
                }
                if (!model.selecting) {
                    Box {
                        ToolbarIcon(Strings.moreOptions, Icons.Outlined.MoreVert, !model.busy) { menu = true }
                        DropdownMenu(menu, { menu = false }) {
                            if (personal) {
                                FileAction(Strings.galleryNewFolder, Icons.Outlined.CreateNewFolder) {
                                    menu = false; dialog = LibraryDialog.Name(destination)
                                }
                            }
                            FileAction(Strings.fileManagerSelect, Icons.Outlined.Checklist) { menu = false; model.selecting = true }
                            FileAction(Strings.fileLibraryOpenManager, Icons.Outlined.FolderOpen) {
                                menu = false
                                showDirectory(area, folder)
                            }
                            if (personal) FileAction(Strings.depSectionStorage, Icons.Outlined.Storage) { menu = false; dialog = LibraryDialog.Storage }
                            FileAction(Strings.refresh, Icons.Outlined.Refresh) { menu = false; model.refresh() }
                        }
                    }
                }
            }) {
            Column(Modifier.fillMaxSize()) {
                if (searching && !model.selecting) {
                    val focus = remember { FocusRequester() }
                    LaunchedEffect(Unit) { focus.requestFocus() }
                    WtaTextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp).focusRequester(focus),
                        placeholder = Strings.fileManagerSearchHint, singleLine = true, leadingIcon = Icons.Outlined.Search,
                        trailingIcon = { ToolbarIcon(Strings.close, Icons.Outlined.Close) { query = ""; searching = false } })
                }
                if (model.selecting) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = WtaSpacing.ScreenHorizontal, vertical = WtaSpacing.Small),
                        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                    ) {
                        item {
                            WtaButton(
                                onClick = { dialog = LibraryDialog.Transfer(selected.map { it.file }, false) },
                                enabled = selected.isNotEmpty(),
                                text = Strings.fileLibraryCopyTo,
                                leadingIcon = Icons.Outlined.ContentCopy,
                                variant = WtaButtonVariant.Tonal
                            )
                        }
                        if (selected.isNotEmpty() && selected.all { it.area == LibraryArea.PERSONAL }) {
                            item {
                                WtaButton(
                                    onClick = { dialog = LibraryDialog.Transfer(selected.map { it.file }, true) },
                                    text = Strings.galleryMoveToFolder,
                                    leadingIcon = Icons.AutoMirrored.Outlined.DriveFileMove,
                                    variant = WtaButtonVariant.Tonal
                                )
                            }
                        }
                        if (selected.none { it.directory }) {
                            item {
                                WtaButton(
                                    onClick = { send(selected.map { it.file }, true) },
                                    enabled = selected.isNotEmpty(),
                                    text = Strings.share,
                                    leadingIcon = Icons.Outlined.Share,
                                    variant = WtaButtonVariant.Tonal
                                )
                            }
                            selected.singleOrNull()?.let { entry ->
                                item {
                                    WtaButton(
                                        onClick = { saveDocument(DocumentSource(entry)) },
                                        text = Strings.fileLibrarySaveAs,
                                        leadingIcon = Icons.Outlined.SaveAlt,
                                        variant = WtaButtonVariant.Tonal
                                    )
                                }
                            }
                        }
                    }
                } else {
                    LibraryLocationBar(area, folder, remember(folder) {
                        generateSequence(folder?.let(library::parentFolder), library::parentFolder).toList().asReversed()
                    }, folderArea, listing.value?.let { entries }, sort, !model.busy, ::navigate, { sort = it })
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                if (model.busy) LinearProgressIndicator(
                    progress = { model.progress.toFloat() / model.total.coerceAtLeast(1) }, modifier = Modifier.fillMaxWidth())
                when {
                    listing.error != null -> WtaFullEmptyState(listing.error, icon = Icons.Outlined.ErrorOutline,
                        action = { TextButton({ model.refresh() }) { Text(Strings.retry) } })
                    listing.value == null -> WtaLoadingState()
                    entries.isEmpty() -> WtaFullEmptyState(
                        title = if (query.isNotBlank()) Strings.fileManagerNoMatch else if (folder != null || personal) Strings.fileLibraryFolderEmpty else Strings.fileManagerEmpty,
                        message = when {
                            query.isNotBlank() -> Strings.fileManagerNoMatchHint
                            personal -> Strings.fileLibraryPersonalHint.ifDescriptionsShown()
                            area == null && folder == null -> Strings.fileManagerEmptyHint.ifDescriptionsShown()
                            else -> null
                        },
                        icon = if (query.isNotBlank()) Icons.Outlined.Search else Icons.Outlined.FolderOpen,
                        action = if (personal && query.isBlank()) { { TextButton(::importDocuments, enabled = !model.busy) { Text(Strings.fileLibraryImport) } } } else null)
                    else -> LazyColumn(Modifier.fillMaxSize(), state = scroll) {
                        items(entries, key = { it.path }) { entry ->
                            LibraryFileRow(entry, folder == null && (area == null || area == LibraryArea.PROJECTS),
                                model.selecting, entry.path in model.selected, !model.busy,
                                { open(entry) }, { toggle(entry) }) { close ->
                                if (!entry.directory && entry.file.extension.equals("apk", true)) {
                                    FileAction(Strings.install, Icons.Outlined.InstallMobile) { close(); open(entry) }
                                }
                                if (!entry.directory) {
                                    FileAction(Strings.agentFileOpenWith, Icons.AutoMirrored.Outlined.OpenInNew) {
                                        close()
                                        send(listOf(entry.file), false)
                                    }
                                }
                                FileAction(if (entry.directory) Strings.fileLibraryOpenManager else Strings.fileLibraryShowFolder,
                                    Icons.Outlined.FolderOpen) {
                                    close()
                                    showLocation(entry)
                                }
                                FileAction(Strings.fileManagerSelect, Icons.Outlined.Checklist) { close(); toggle(entry) }
                                FileAction(Strings.fileLibraryCopyTo, Icons.Outlined.ContentCopy) {
                                    close(); dialog = LibraryDialog.Transfer(listOf(entry.file), false)
                                }
                                if (entry.area == LibraryArea.PERSONAL) {
                                    FileAction(Strings.galleryMoveToFolder, Icons.AutoMirrored.Outlined.DriveFileMove) {
                                        close(); dialog = LibraryDialog.Transfer(listOf(entry.file), true)
                                    }
                                    FileAction(Strings.agentSessionRename, Icons.Outlined.Edit) {
                                        close(); dialog = LibraryDialog.Name(entry.file.parentFile!!, entry.file)
                                    }
                                }
                                if (!entry.directory) {
                                    FileAction(Strings.fileLibrarySaveAs, Icons.Outlined.SaveAlt) { close(); saveDocument(DocumentSource(entry)) }
                                    FileAction(Strings.share, Icons.Outlined.Share) { close(); send(listOf(entry.file), true) }
                                }
                                FileAction(Strings.details, Icons.Outlined.Info) { close(); dialog = LibraryDialog.Details(entry) }
                                FileAction(Strings.delete, Icons.Outlined.DeleteOutline) { close(); dialog = LibraryDialog.Delete(listOf(entry)) }
                            }
                        }
                    }
                }
            }
        }
    }

    when (val pending = dialog) {
        is LibraryDialog.Name -> NameDialog(if (pending.existing == null) Strings.galleryNewFolder else Strings.agentSessionRename,
            pending.existing?.name.orEmpty(), { dialog = null }) { name ->
            dialog = null
            model.perform(Strings.done, listOf(name), { it }) {
                if (pending.existing == null) library.createFolder(pending.folder, it) else library.rename(pending.existing, it)
            }
        }
        is LibraryDialog.Transfer -> DestinationDialog(library, pending.files, pending.move, { dialog = null }) { target ->
            dialog = null
            model.perform(if (pending.move) Strings.done else Strings.copied, pending.files, File::getName) {
                library.transfer(it, target, pending.move)
            }
        }
        LibraryDialog.Storage -> StorageDialog(library, { dialog = null }) { location ->
            dialog = null
            sort = LibrarySort.LARGEST
            navigate(location, null)
        }
        is LibraryDialog.Details -> FileDetailsDialog(library, pending.entry) { dialog = null }
        is LibraryDialog.Delete -> {
            val entries = pending.entries
            val question = if (entries.size == 1) Strings.fileManagerDeleteConfirmFile.format(entries.first().name)
                else Strings.fileManagerDeleteConfirmMany.format(entries.size)
            WtaAlertDialog(onDismissRequest = { dialog = null }, title = Strings.delete,
                content = {
                    Text(question)
                    if (entries.any { it.area == LibraryArea.PROJECTS }) {
                        Text(Strings.fileLibraryProjectDelete, color = MaterialTheme.colorScheme.error)
                    }
                    if (entries.size > 1) {
                        LazyColumn(Modifier.heightIn(max = 240.dp)) {
                            items(entries, key = { it.path }) { entry ->
                                Text(library.relativePath(entry), style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(vertical = WtaSpacing.Tiny))
                            }
                        }
                    }
                },
                dismissButton = { TextButton({ dialog = null }) { Text(Strings.cancel) } },
                confirmButton = { TextButton({
                    dialog = null
                    model.perform(Strings.deleted, entries, { it.name }) { entry ->
                        library.delete(entry)
                    }
                }) { Text(Strings.delete, color = MaterialTheme.colorScheme.error) } })
        }
        null -> Unit
    }
}
