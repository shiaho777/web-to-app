package com.webtoapp.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.webtoapp.core.apkbuilder.ApkInstaller
import com.webtoapp.core.host.files.*
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.components.InstallPermissionDialog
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
    var browsing by rememberSaveable { mutableStateOf(false) }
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
    val root = readLibrary(model.revision) { library.list(null) }
    val measured = if (root.value != null) {
        readLibrary(model.revision) { library.measuredEntries(root.value) }
    } else LibraryRead<List<LibraryEntry>>(error = root.error)
    val usage = remember(measured) {
        LibraryRead(measured.value?.let { library.storageUsage(it) }, measured.error)
    }
    val folderArea = remember(folder) {
        if (folder == null) null else if (folder.startsWith(library.personalRoot)) LibraryArea.PERSONAL else LibraryArea.PROJECTS
    }
    val personal = (folderArea ?: area) == LibraryArea.PERSONAL
    val destination = folder ?: library.personalRoot

    fun navigate(nextArea: LibraryArea?, nextFolder: File?, browse: Boolean = true) {
        browsing = browse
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
            entry.directory -> navigate(area, entry.file, browsing)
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
        var recursive by rememberSaveable { mutableStateOf(false) }
        val canSearchTree = folder != null || area == null || personal || area == LibraryArea.PROJECTS
        val deep = searching && recursive && canSearchTree && query.isNotBlank()
        val overview = !browsing && folder == null && !searching && !model.selecting
        val scroll = rememberLazyListState()
        val homeScroll = rememberLazyListState()
        val order = if (overview) LibrarySort.NEWEST else sort
        val basic = when {
            folder != null || root.error != null && area != null ->
                readLibrary(area, folder, model.revision) { library.list(area, folder) }
            area == null -> root
            else -> remember(root.value, area) { LibraryRead(root.value?.filter { it.area == area }) }
        }
        val matches = if (deep) {
            readLibrary(area, folder, model.revision, query.trim(), delayMillis = 280L) {
                library.searchFiles(area, folder, query)
            }
        } else null
        val measureSizes = order == LibrarySort.LARGEST || order == LibrarySort.SMALLEST
        val listing = when {
            matches != null -> LibraryRead(matches.value?.entries, matches.error)
            !measureSizes || basic.value == null || basic.value.none { it.directory } -> basic
            folder == null && measured.error == null -> remember(measured, area) {
                if (area == null) measured else LibraryRead(measured.value?.filter { it.area == area })
            }
            else -> readLibrary(area, folder, model.revision) { library.measuredEntries(basic.value) }
        }
        val truncated = matches?.value?.truncated == true
        val entries = remember(listing.value, query, order) {
            listing.value.orEmpty().visibleEntries(query, order)
        }
        val selected = remember(entries, model.selected) { entries.filter { it.path in model.selected } }
        LaunchedEffect(entries, listing.value != null) {
            if (listing.value != null && model.selecting) model.selected = selected.map { it.path }.toSet()
        }
        var previousArea by rememberSaveable { mutableStateOf(area) }
        var previousQuery by rememberSaveable { mutableStateOf(query) }
        var previousSort by rememberSaveable { mutableStateOf(sort) }
        var previousRecursive by rememberSaveable { mutableStateOf(recursive) }
        LaunchedEffect(query, sort, area, recursive) {
            if (query != previousQuery || sort != previousSort || area != previousArea || recursive != previousRecursive) {
                previousRecursive = recursive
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
                folder != null -> navigate(area, library.parentFolder(folder), browsing)
                browsing -> navigate(null, null, false)
                else -> onBack()
            }
        }
        BackHandler(
            enabled = model.busy || model.selecting || searching || folder != null || browsing,
            onBack = ::back
        )
        if (dialog == LibraryDialog.Storage) {
            StorageDialog(usage, { dialog = null }) { location ->
                dialog = null
                sort = LibrarySort.LARGEST
                if (folder == null) {
                    query = ""
                    searching = false
                } else pages.removeState("root")
                navigate(location, null)
            }
        }
        val selectedSize = if (selected.isEmpty()) null else selected.knownBytes()
            ?: readLibrary(selected) { library.measuredEntries(selected).sumOf { it.bytes } }.value
        var menu by remember { mutableStateOf(false) }
        val title = when {
            model.selecting -> Strings.selectedCount2.format(selected.size)
            browsing && area == null && folder == null -> Strings.fileLibraryAll
            else -> Strings.fileManagerTitle
        }
        WtaScreen(title = title,
            subtitle = selectedSize?.let { librarySize(it) },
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
                    ToolbarIcon(Strings.search, Icons.Outlined.Search, !model.busy) {
                        searching = !searching
                        if (!searching) query = ""
                    }
                }
                if (!model.selecting) {
                    Box {
                        ToolbarIcon(Strings.moreOptions, Icons.Outlined.MoreVert, !model.busy) { menu = true }
                        WtaDropdownMenu(menu, { menu = false }) {
                            FileAction(Strings.fileManagerSelect, Icons.Outlined.Checklist) { menu = false; model.selecting = true }
                            FileAction(Strings.fileLibraryOpenManager, Icons.Outlined.FolderOpen) {
                                menu = false
                                showDirectory(area, folder)
                            }
                            FileAction(Strings.depSectionStorage, Icons.Outlined.Storage) { menu = false; dialog = LibraryDialog.Storage }
                            FileAction(Strings.refresh, Icons.Outlined.Refresh) { menu = false; model.refresh() }
                        }
                    }
                }
            }) {
            Column(Modifier.fillMaxSize()) {
                if (searching && !model.selecting) {
                    val focus = remember { FocusRequester() }
                    val keyboard = LocalFocusManager.current
                    LaunchedEffect(Unit) { focus.requestFocus() }
                    WtaTextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.ScreenHorizontal).focusRequester(focus),
                        placeholder = Strings.fileManagerSearchHint, singleLine = true, leadingIcon = Icons.Outlined.Search,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { keyboard.clearFocus() }),
                        trailingIcon = {
                            ToolbarIcon(if (query.isEmpty()) Strings.close else Strings.clearText, Icons.Outlined.Close) {
                                if (query.isEmpty()) searching = false else query = ""
                            }
                        })
                    if (canSearchTree) {
                        WtaToggleRow(Strings.fileLibraryDeepSearch, recursive, { recursive = it }, enabled = !model.busy)
                    }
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
                } else if (!overview) {
                    LibraryLocationBar(area, folder, remember(folder) {
                        generateSequence(folder?.let(library::parentFolder), library::parentFolder).toList().asReversed()
                    }, folderArea, listing.value?.let { entries }, sort, !model.busy, { location, directory ->
                        navigate(location, directory, if (directory != null) browsing else true)
                    }, { sort = it })
                }
                if (truncated) {
                    Text(Strings.fileLibraryLimit.format(FILE_SEARCH_LIMIT), style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = WtaSpacing.ScreenHorizontal))
                }
                if (model.busy) {
                    if (model.total == 1) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else LinearProgressIndicator(progress = { model.progress.toFloat() / model.total }, modifier = Modifier.fillMaxWidth())
                }
                when {
                    listing.error != null -> WtaFullEmptyState(listing.error, icon = Icons.Outlined.ErrorOutline,
                        action = { TextButton({ model.refresh() }) { Text(Strings.retry) } })
                    listing.value == null -> WtaLoadingState()
                    else -> LazyColumn(
                        Modifier.fillMaxSize().imePadding(),
                        state = if (overview) homeScroll else scroll,
                        contentPadding = PaddingValues(start = WtaSpacing.ScreenHorizontal, end = WtaSpacing.ScreenHorizontal,
                            top = WtaSpacing.Small, bottom = WtaSpacing.ExtraLarge),
                        verticalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)
                    ) {
                        if (overview) {
                            item("overview") {
                                LibraryOverview(listing.value, usage, !model.busy,
                                    { dialog = LibraryDialog.Storage }, { navigate(it, null) }, ::importDocuments,
                                    { dialog = LibraryDialog.Name(library.personalRoot) })
                            }
                            if (entries.isNotEmpty()) item("recent") {
                                Row(Modifier.fillMaxWidth().padding(top = WtaSpacing.Tiny), verticalAlignment = Alignment.CenterVertically) {
                                    Text(Strings.fileLibraryRecent, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                    TextButton({ navigate(null, null) }, enabled = !model.busy) { Text(Strings.all) }
                                }
                            }
                        } else if (personal && !searching && !model.selecting) {
                            item("actions") {
                                WtaCard(contentPadding = PaddingValues(bottom = WtaSpacing.Medium),
                                    modifier = Modifier.padding(bottom = WtaSpacing.Small)) {
                                    LibraryPersonalActions(!model.busy, false, ::importDocuments) { dialog = LibraryDialog.Name(destination) }
                                }
                            }
                        }
                        if (entries.isEmpty()) item("empty") {
                            WtaEmptyState(
                                title = if (query.isNotBlank()) Strings.fileManagerNoMatch else if (folder != null || personal) Strings.fileLibraryFolderEmpty else Strings.fileManagerEmpty,
                                modifier = Modifier.padding(top = WtaSpacing.Small),
                                message = when {
                                    query.isNotBlank() -> Strings.fileManagerNoMatchHint.ifDescriptionsShown()
                                    personal -> Strings.fileLibraryPersonalHint.ifDescriptionsShown()
                                    area == null && folder == null -> Strings.fileManagerEmptyHint.ifDescriptionsShown()
                                    else -> null
                                },
                                icon = if (query.isNotBlank()) Icons.Outlined.Search else Icons.Outlined.FolderOpen,
                                actionLabel = if (query.isNotBlank()) Strings.clearText else null,
                                onAction = { query = "" }
                            )
                        }
                        items(if (overview) entries.take(6) else entries, key = { it.path }) { entry ->
                            LibraryFileRow(entry, folder == null && (area == null || area == LibraryArea.PROJECTS),
                                model.selecting, entry.path in model.selected, !model.busy,
                                { open(entry) }, { toggle(entry) },
                                modifier = Modifier.animateItem(
                                    fadeInSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                                    placementSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                                    fadeOutSpec = MaterialTheme.motionScheme.fastEffectsSpec()
                                ),
                                location = if (deep) library.displayFolder(entry) else null) { close ->
                                if (!entry.directory && entry.file.extension.equals("apk", true)) {
                                    FileAction(Strings.install, Icons.Outlined.InstallMobile) { close(); open(entry) }
                                }
                                if (!entry.directory) {
                                    FileAction(Strings.agentFileOpenWith, Icons.AutoMirrored.Outlined.OpenInNew) {
                                        close()
                                        send(listOf(entry.file), false)
                                    }
                                }
                                val parent = if (deep) library.parentFolder(entry.file) else null
                                if (parent != null && parent != folder) {
                                    FileAction(Strings.fileLibraryShowFolder, Icons.Outlined.Folder) {
                                        close()
                                        navigate(area, parent, browsing)
                                    }
                                }
                                FileAction(if (entry.directory || parent != null) Strings.fileLibraryOpenManager else Strings.fileLibraryShowFolder,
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
        LibraryDialog.Storage -> Unit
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
