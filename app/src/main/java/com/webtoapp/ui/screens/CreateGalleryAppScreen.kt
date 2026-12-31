package com.webtoapp.ui.screens

import com.webtoapp.ui.components.AppNameTextField
import androidx.compose.ui.text.input.ImeAction
import com.webtoapp.ui.screens.create.CreateAction
import androidx.compose.foundation.lazy.grid.GridItemSpan
import com.webtoapp.ui.design.WtaFineSlider
import com.webtoapp.ui.shared.THEME_MEDIA_BACKGROUND
import com.webtoapp.ui.design.WtaAdaptiveChoices
import com.webtoapp.ui.design.WtaPopOut
import com.webtoapp.ui.design.WtaPopIn
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloatAsState
import com.webtoapp.ui.animation.projectCardBounds
import android.net.Uri
import com.webtoapp.ui.design.WtaButton
import com.webtoapp.ui.design.WtaRadius
import androidx.compose.runtime.saveable.rememberSaveable
import com.webtoapp.ui.design.WtaSection
import com.webtoapp.ui.design.WtaSectionHeaderStyle
import com.webtoapp.ui.design.WtaSettingCard
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.design.WtaToggleRow
import androidx.activity.compose.BackHandler
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.ifDescriptionsShown
import com.webtoapp.data.model.*
import com.webtoapp.ui.components.*
import com.webtoapp.ui.screens.create.WtaCreateFlowScaffold
import com.webtoapp.ui.shared.GalleryVideoTitle
import com.webtoapp.util.MediaStorage
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import com.webtoapp.ui.design.WtaAlertDialog
import com.webtoapp.ui.design.WtaExpandIn
import com.webtoapp.ui.design.WtaShrinkOut

private fun formatFileSize(bytes: Long): String {
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format(java.util.Locale.getDefault(), "%.1f KB", bytes / 1024.0)
        bytes < 1024 * 1024 * 1024 -> String.format(java.util.Locale.getDefault(), "%.1f MB", bytes / 1024.0 / 1024.0)
        else -> String.format(java.util.Locale.getDefault(), "%.2f GB", bytes / 1024.0 / 1024.0 / 1024.0)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun CreateGalleryAppScreenV2(
    existingApp: WebApp? = null,
    onBack: () -> Unit,
    onSingle: (String, AppType, Uri?, MediaConfig, Uri?, (Boolean) -> Unit) -> Boolean,
    onCreated: (
        name: String,
        galleryConfig: GalleryConfig,
        iconUri: Uri?,
        themeType: String,
        onFinished: (Boolean) -> Unit
    ) -> Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()

    val draft: GalleryEditorDraft = viewModel {
        GalleryEditorDraft().also { state -> existingApp?.let(state::load) }
    }

    LaunchedEffect(existingApp?.id) {
        if (existingApp?.appType == AppType.IMAGE || existingApp?.appType == AppType.VIDEO) {
            val original = draft.items.value.singleOrNull() ?: return@LaunchedEffect
            val bytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { File(original.path).length() }
            draft.items.value = draft.items.value.map { if (it.id == original.id) it.copy(fileSize = bytes) else it }
        }
    }

    var appName by draft.name
    var appIconPath by draft.iconPath
    var galleryItems by draft.items
    var folders by draft.folders
    var activeFolderId by draft.activeFolderId
    var useDeviceFolder by draft.useDeviceFolder
    var importProgress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var importJob by remember { mutableStateOf<Job?>(null) }
    var importFailures by remember { mutableStateOf<List<String>>(emptyList()) }
    val draftItems = draft.importedItems
    var showMoveDialog by remember { mutableStateOf(false) }
    var showFolderNameDialog by remember { mutableStateOf(false) }
    var editingFolder by remember { mutableStateOf<GalleryCategory?>(null) }
    var deletingFolder by remember { mutableStateOf<GalleryCategory?>(null) }
    var moveToNewFolder by remember { mutableStateOf(false) }
    val activeFolder = folders.firstOrNull { it.id == activeFolderId }
    val visibleItems = remember(galleryItems, activeFolderId) {
        if (activeFolderId == null) galleryItems else galleryItems.filter { it.categoryId == activeFolderId }
    }
    val isLoadingMedia = importProgress != null

    var selectedItems by remember { mutableStateOf<Set<String>>(emptySet()) }
    val isSelectionMode = selectedItems.isNotEmpty()

    var loop by draft.loop
    var imageInterval by draft.imageInterval
    var enableAudio by draft.enableAudio
    var videoAutoNext by draft.videoAutoNext

    var showSettingsSheet by rememberSaveable { mutableStateOf(false) }
    var previewId by rememberSaveable { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf(false) }
    fun removeItems(ids: Set<String>) {
        ids.forEach { id -> draftItems.remove(id)?.let(MediaStorage::deleteGalleryMedia) }
        galleryItems = galleryItems.filterNot { it.id in ids }
        selectedItems = emptySet()
        removing = false
        previewId = null
    }
    var previousFolder by rememberSaveable { mutableStateOf(activeFolderId) }
    LaunchedEffect(activeFolderId) {
        if (activeFolderId != previousFolder) {
            previousFolder = activeFolderId
            gridState.scrollToItem(0)
        }
    }
    LaunchedEffect(isLoadingMedia) {
        if (isLoadingMedia) gridState.scrollToItem(1)
    }
    fun toggleMedia(id: String) {
        selectedItems = if (id in selectedItems) selectedItems - id else selectedItems + id
    }

    DisposableEffect(Unit) {
        onDispose { importJob?.cancel() }
    }

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty() && importProgress == null) {
            val targetFolder = activeFolderId
            val firstSortIndex = (galleryItems.maxOfOrNull { it.sortIndex } ?: -1) + 1
            importProgress = 0 to uris.size
            importJob = scope.launch {
                val added = mutableListOf<GalleryItem>()
                val failed = mutableListOf<String>()
                try {
                    uris.forEachIndexed { index, uri ->
                        val result = MediaStorage.importGalleryMedia(context, uri)
                        val item = result.item
                        if (item == null) {
                            failed += result.name
                        } else {
                            val filed = item.copy(categoryId = targetFolder, sortIndex = firstSortIndex + index)
                            added += filed
                            draft.trackImportedItem(filed)
                        }
                        importProgress = (index + 1) to uris.size
                    }
                } finally {
                    galleryItems = galleryItems + added
                    importFailures = failed
                    importProgress = null
                }
            }
        }
    }
    val canCreate = !draft.isSaving && !isLoadingMedia &&
        (useDeviceFolder || galleryItems.isNotEmpty())
    val singleAvailable = !useDeviceFolder && galleryItems.size == 1 && folders.isEmpty()
    val single = singleAvailable && draft.preferSingle
    var autoPlay by (if (single) draft.singleAutoPlay else draft.autoPlay)
    val moveSelected: (String?) -> Unit = { destination ->
        galleryItems = galleryItems.map { item ->
            if (item.id in selectedItems) item.copy(categoryId = destination) else item
        }
        selectedItems = emptySet()
        showMoveDialog = false
    }
    val handleBack: () -> Unit = {
        when {
            isLoadingMedia -> importJob?.cancel()
            isSelectionMode -> selectedItems = emptySet()
            else -> onBack()
        }
    }
    BackHandler(enabled = isLoadingMedia || isSelectionMode, onBack = handleBack)

    WtaCreateFlowScaffold(
        title = if (isSelectionMode) "${selectedItems.size} ${Strings.galleryItemCount}" else if (existingApp != null) Strings.editApp else Strings.galleryApp,
        onBack = handleBack,
        actions = {
            if (isSelectionMode) {
                val allSelected = selectedItems.size == visibleItems.size
                ToolIconButton({
                    selectedItems = if (allSelected) emptySet() else visibleItems.map { it.id }.toSet()
                }, if (allSelected) Icons.Outlined.Deselect else Icons.Outlined.SelectAll,
                    if (allSelected) Strings.deselectAll else Strings.selectAll)
                ToolIconButton({ showMoveDialog = true }, Icons.Outlined.DriveFileMove, Strings.galleryMoveToFolder)
                ToolIconButton({ removing = true }, Icons.Outlined.DeleteOutline, Strings.delete,
                    colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.error))
            } else {
                if (!useDeviceFolder && activeFolder != null && !isLoadingMedia) {
                    ToolIconButton({ editingFolder = activeFolder; showFolderNameDialog = true }, Icons.Outlined.Edit, Strings.edit)
                    ToolIconButton({ deletingFolder = activeFolder }, Icons.Outlined.DeleteOutline, Strings.delete)
                }
                ToolIconButton({ showSettingsSheet = true }, Icons.Outlined.Tune, Strings.labelDisplaySettings, enabled = !isLoadingMedia)
                CreateAction(
                    label = if (existingApp != null) Strings.btnSave else Strings.btnCreate,
                    small = true, busy = draft.isSaving,
                    onClick = {
                        val finalIconUri = appIconPath?.let { Uri.fromFile(File(it)) }
                        if (single) {
                            val item = galleryItems.single()
                            val type = if (item.type == GalleryItemType.VIDEO) AppType.VIDEO else AppType.IMAGE
                            val changed = existingApp?.appType != type || item.path != existingApp.url
                            val media = MediaConfig(item.path, enableAudio, loop, autoPlay, draft.fillScreen,
                                draft.orientation, draft.background, draft.keepScreenOn)
                            draft.isSaving = true
                            val accepted = onSingle(
                                appName.ifBlank { Strings.createMediaApp }, type,
                                if (changed) Uri.fromFile(File(item.path)) else null, media, finalIconUri,
                                draft::finishSingleSave
                            )
                            if (!accepted) draft.finishSave(false)
                            return@CreateAction
                        }
                        val config = (existingApp?.galleryConfig ?: GalleryConfig()).copy(
                            orientation = draft.orientation,
                            backgroundColor = draft.background,
                            showThumbnailBar = draft.thumbnails,
                            showMediaInfo = draft.info,
                            shuffleOnLoop = draft.shuffle,
                            rememberPosition = draft.resume,
                            defaultView = draft.defaultView,
                            gridColumns = draft.columns,
                            items = galleryItems,
                            categories = folders,
                            useDeviceFolder = useDeviceFolder,
                            imageInterval = imageInterval,
                            loop = loop,
                            autoPlay = autoPlay,
                            enableAudio = enableAudio,
                            videoAutoNext = videoAutoNext
                        )
                        draft.isSaving = true
                        val accepted = onCreated(
                            appName.ifBlank { Strings.galleryApp }, config, finalIconUri, "AURORA", draft::finishSave
                        )
                        if (!accepted) draft.finishSave(false)
                    },
                    enabled = canCreate
                )
            }
        },
        floatingActionButton = {
            if (!isSelectionMode && !useDeviceFolder && !isLoadingMedia && visibleItems.isNotEmpty()) {
                val expanded by remember(gridState) { derivedStateOf { gridState.firstVisibleItemIndex == 0 } }
                ExtendedFloatingActionButton(
                    expanded = expanded,
                    onClick = { mediaPickerLauncher.launch(arrayOf("image/*", "video/*")) },
                    icon = { Icon(Icons.Default.Add, if (expanded) null else Strings.galleryAddMedia) },
                    text = { Text(Strings.galleryAddMedia) }
                )
            }
        },
        contentScrollEnabled = false
    ) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(104.dp),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 92.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    WtaSettingCard(contentPadding = PaddingValues(vertical = WtaSpacing.Medium)) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            IconLibraryButton(
                                appName = appName,
                                iconBackgroundColor = existingApp?.apkExportConfig?.iconBackgroundColor,
                                iconPath = appIconPath,
                                modifier = Modifier.size(56.dp),
                                onIconSelected = { appIconPath = it }
                            )
                            AppNameTextField(appName, { appName = it }, Modifier.weight(1f),
                                placeholder = Strings.galleryApp, imeAction = ImeAction.Done)
                        }
                    }
                    if (singleAvailable) {
                        com.webtoapp.ui.design.WtaSegmentedRow(
                            listOf(Strings.mediaSingle, Strings.appTypeGallery),
                            if (single) 0 else 1,
                            { draft.preferSingle = it == 0 },
                            Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal)
                        )
                    }

                    if (!useDeviceFolder && galleryItems.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                StatChip(icon = Icons.Outlined.Image, value = galleryItems.count { it.type == GalleryItemType.IMAGE })
                                StatChip(icon = Icons.Outlined.Videocam, value = galleryItems.count { it.type == GalleryItemType.VIDEO })
                            }
                            Text(text = formatFileSize(galleryItems.sumOf { it.fileSize }), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    GallerySourceSetting(
                        modifier = Modifier.projectCardBounds(existingApp),
                        useDeviceFolder = useDeviceFolder,
                        enabled = !isLoadingMedia && !isSelectionMode,
                        onSourceChange = { useDeviceFolder = it }
                    )
                    AnimatedVisibility(visible = !useDeviceFolder, enter = WtaExpandIn, exit = WtaShrinkOut) {
                        GalleryFolderStrip(
                            folders = folders,
                            selectedId = activeFolderId,
                            enabled = !isSelectionMode && !isLoadingMedia,
                            onSelect = { activeFolderId = it },
                            onNewFolder = { editingFolder = null; showFolderNameDialog = true }
                        )
                    }

                }
            }
            if (!useDeviceFolder) {
                val progress = importProgress
                if (progress != null) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(
                            Modifier.fillMaxWidth().padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("${progress.first} / ${progress.second}")
                            TaskProgressBar(progress.second.takeIf { it > 0 }?.let { progress.first.toFloat() / it })
                            TextButton(onClick = { importJob?.cancel() }) { Text(Strings.cancel) }
                        }
                    }
                } else if (visibleItems.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        EmptyGalleryState { mediaPickerLauncher.launch(arrayOf("image/*", "video/*")) }
                    }
                } else {
                    items(visibleItems, key = { it.id }) { item ->
                        GalleryMediaItem(
                            item = item,
                            isSelected = item.id in selectedItems,
                            isSelectionMode = isSelectionMode,
                            onClick = {
                                if (isSelectionMode) toggleMedia(item.id) else previewId = item.id
                            },
                            onLongClick = { toggleMedia(item.id) },
                            modifier = Modifier.animateItem()
                        )
                    }
                }
            }
        }
    }

    if (showMoveDialog) {
        GalleryMoveDialog(
            folders = folders,
            onDismiss = { showMoveDialog = false },
            onMove = moveSelected,
            onNewFolder = {
                showMoveDialog = false
                moveToNewFolder = true
                editingFolder = null
                showFolderNameDialog = true
            }
        )
    }
    if (showFolderNameDialog) {
        GalleryFolderNameDialog(
            folder = editingFolder,
            folders = folders,
            onDismiss = { moveToNewFolder = false; showFolderNameDialog = false },
            onSave = { name ->
                val previous = editingFolder
                if (previous != null) {
                    folders = folders.map { if (it.id == previous.id) it.copy(name = name) else it }
                } else {
                    val folder = GalleryCategory(name = name, sortIndex = (folders.maxOfOrNull { it.sortIndex } ?: -1) + 1)
                    folders = folders + folder
                    if (moveToNewFolder) moveSelected(folder.id)
                    activeFolderId = folder.id
                }
                moveToNewFolder = false
                showFolderNameDialog = false
            }
        )
    }
    deletingFolder?.let { folder ->
        WtaAlertDialog(
            title = folder.name,
            onDismissRequest = { deletingFolder = null },
            dismissButton = { TextButton(onClick = { deletingFolder = null }) { Text(Strings.cancel) } },
            confirmButton = {
                TextButton(onClick = {
                    folders = folders.filterNot { it.id == folder.id }
                    galleryItems = galleryItems.map { if (it.categoryId == folder.id) it.copy(categoryId = null) else it }
                    activeFolderId = null
                    deletingFolder = null
                }) { Text(Strings.delete) }
            }
        )
    }
    if (importFailures.isNotEmpty()) {
        WtaAlertDialog(
            title = Strings.failed,
            onDismissRequest = { importFailures = emptyList() },
            confirmButton = { TextButton(onClick = { importFailures = emptyList() }) { Text(Strings.confirm) } },
            content = {
                LazyColumn(modifier = Modifier.heightIn(max = 280.dp).fillMaxWidth()) {
                    items(importFailures) { name ->
                        Text(name, modifier = Modifier.padding(vertical = 4.dp))
                    }
                }
            }
        )
    }

    if (showSettingsSheet) {
        val dismiss = { showSettingsSheet = false }
        HostModalSheet(onDismiss = dismiss) { closeWith ->
            GallerySettingsSheet(
                draft = draft, single = single,
                loop = loop, onLoopChange = { loop = it },
                autoPlay = autoPlay, onAutoPlayChange = { autoPlay = it },
                imageInterval = imageInterval, onImageIntervalChange = { imageInterval = it },
                enableAudio = enableAudio, onEnableAudioChange = { enableAudio = it },
                videoAutoNext = videoAutoNext, onVideoAutoNextChange = { videoAutoNext = it },
                onDismiss = { closeWith(dismiss) }
            )
        }
    }

    if (removing) {
        GalleryRemoveDialog(galleryItems.filter { it.id in selectedItems }, { removing = false }) {
            removeItems(selectedItems)
        }
    }
    previewId?.let { id ->
        val index = visibleItems.indexOfFirst { it.id == id }
        if (index >= 0) GalleryDraftPreview(visibleItems, index, enableAudio, { position ->
            previewId = null
            val layout = gridState.layoutInfo
            val target = position + 1
            val cell = layout.visibleItemsInfo.find { it.index == target }
            if (cell == null || cell.offset.y < 0 || cell.offset.y + cell.size.height > layout.viewportEndOffset) {
                scope.launch { gridState.scrollToItem(target) }
            }
        }) {
            removeItems(setOf(it.id))
        }
    }
}

@Composable
private fun StatChip(icon: ImageVector, value: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        ToolReading(value.toString(), style = MaterialTheme.typography.labelMediumEmphasized, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun EmptyGalleryState(onAddMedia: () -> Unit) {
    WtaSettingCard(contentPadding = PaddingValues(20.dp)) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Outlined.Collections, null, Modifier.size(42.dp), tint = MaterialTheme.colorScheme.primary)
            if (LocalShowDescriptions.current) {
                Text(Strings.gallerySupportTypes, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
            WtaButton(onAddMedia, Strings.galleryClickToAdd, leadingIcon = Icons.Outlined.AddPhotoAlternate)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GalleryMediaItem(
    item: GalleryItem,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val scale = animateFloatAsState(
        if (isSelected) .91f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "mediaSelection"
    )
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(WtaRadius.Chip))
            .background(if (isSelected) colors.primaryContainer else colors.surfaceContainerHigh)
            .semantics { if (isSelectionMode) selected = isSelected }
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context).data(File(item.thumbnailPath ?: item.path)).crossfade(true).build(),
            contentDescription = item.name.takeUnless { item.type == GalleryItemType.VIDEO },
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }.clip(MaterialTheme.shapes.medium),
            contentScale = ContentScale.Crop
        )
        if (item.type == GalleryItemType.VIDEO) {
            Box(Modifier.align(Alignment.TopStart).padding(end = if (isSelectionMode) 36.dp else 0.dp)) {
                GalleryVideoTitle(item.name)
            }
            if (item.duration > 0) {
                Surface(
                    modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface
                ) {
                    Text(item.formattedDuration, Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall)
                }
            }
            MediaPlayMarker(Modifier.align(Alignment.Center).size(36.dp))
        }
        AnimatedVisibility(
            visible = isSelectionMode, modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
            enter = WtaPopIn, exit = WtaPopOut
        ) {
            Surface(
                modifier = Modifier.size(24.dp), shape = CircleShape,
                color = if (isSelected) colors.primary else colors.surfaceContainerHighest,
                contentColor = colors.onPrimary
            ) {
                if (isSelected) Icon(Icons.Default.Check, null, Modifier.padding(4.dp))
            }
        }
    }
}

@Composable
private fun MediaPlayMarker(modifier: Modifier) {
    Surface(
        modifier = modifier, shape = CircleShape,
        color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = .88f),
        contentColor = MaterialTheme.colorScheme.inverseOnSurface
    ) {
        Icon(Icons.Default.PlayArrow, null, Modifier.padding(6.dp))
    }
}

@Composable
private fun GallerySettingsSheet(
    draft: GalleryEditorDraft, single: Boolean,
    loop: Boolean, onLoopChange: (Boolean) -> Unit,
    autoPlay: Boolean, onAutoPlayChange: (Boolean) -> Unit,
    imageInterval: Int, onImageIntervalChange: (Int) -> Unit,
    enableAudio: Boolean, onEnableAudioChange: (Boolean) -> Unit,
    videoAutoNext: Boolean, onVideoAutoNextChange: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp).padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
    ) {
        if (!single || draft.items.value.singleOrNull()?.type == GalleryItemType.VIDEO) WtaSection(title = Strings.galleryGeneralSettings, headerStyle = WtaSectionHeaderStyle.Quiet) {
            WtaSettingCard {
                WtaToggleRow(
                    title = Strings.loopPlay,
                    subtitle = if (single) null else Strings.galleryLoopHint.ifDescriptionsShown(),
                    checked = loop,
                    onCheckedChange = onLoopChange
                )
                WtaToggleRow(
                    title = Strings.galleryAutoPlay,
                    subtitle = (if (single) Strings.autoPlayHint else Strings.galleryAutoPlayHint).ifDescriptionsShown(),
                    checked = autoPlay,
                    onCheckedChange = onAutoPlayChange
                )
            }
        }
        WtaSection(title = Strings.labelDisplaySettings, headerStyle = WtaSectionHeaderStyle.Quiet) {
            WtaSettingCard {
                WtaToggleRow(title = Strings.landscapeMode, checked = draft.orientation == SplashOrientation.LANDSCAPE,
                    onCheckedChange = { draft.orientation = if (it) SplashOrientation.LANDSCAPE else SplashOrientation.PORTRAIT })
                if (single) {
                    WtaToggleRow(title = Strings.fillScreen, checked = draft.fillScreen, onCheckedChange = { draft.fillScreen = it })
                    WtaToggleRow(title = Strings.keepScreenOnLabel, checked = draft.keepScreenOn, onCheckedChange = { draft.keepScreenOn = it })
                } else {
                    WtaToggleRow(title = Strings.galleryShowThumbnailBar, checked = draft.thumbnails, onCheckedChange = { draft.thumbnails = it })
                    WtaToggleRow(title = Strings.galleryShowMediaInfo, checked = draft.info, onCheckedChange = { draft.info = it })
                    WtaToggleRow(title = Strings.galleryRememberPosition, checked = draft.resume, onCheckedChange = { draft.resume = it })
                    WtaToggleRow(title = Strings.galleryShuffleOnLoop, checked = draft.shuffle, onCheckedChange = { draft.shuffle = it })
                    if (!draft.useDeviceFolder.value) {
                        Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap),
                            verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                            Text(Strings.galleryInitialLayout, style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary)
                            val views = GalleryViewMode.entries
                            WtaAdaptiveChoices(views.map {
                                when (it) {
                                    GalleryViewMode.GRID -> Strings.galleryViewGrid
                                    GalleryViewMode.LIST -> Strings.galleryViewList
                                    GalleryViewMode.TIMELINE -> Strings.galleryViewTimeline
                                }
                            }, views.indexOf(draft.defaultView), true) { draft.defaultView = views[it] }
                            AnimatedVisibility(draft.defaultView == GalleryViewMode.GRID, enter = WtaExpandIn, exit = WtaShrinkOut) {
                                Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                                    Text(Strings.galleryGridColumns, style = MaterialTheme.typography.labelMedium)
                                    WtaAdaptiveChoices((1..6).map { it.toString() }, draft.columns - 1, true) {
                                        draft.columns = it + 1
                                    }
                                }
                            }
                        }
                    }
                }
                MediaColorChoices(draft.background, allowTheme = true) { draft.background = it }
            }
        }
        if (!single) WtaSection(title = Strings.galleryImageSettings, headerStyle = WtaSectionHeaderStyle.Quiet) {
            WtaSettingCard(contentPadding = PaddingValues(WtaSpacing.Large)) {
                WtaFineSlider(Strings.galleryImageInterval, imageInterval, 1..15,
                    display = "$imageInterval ${Strings.seconds}", onChange = onImageIntervalChange)
            }
        }
        if (!single || draft.items.value.singleOrNull()?.type == GalleryItemType.VIDEO) WtaSection(title = Strings.galleryVideoSettings, headerStyle = WtaSectionHeaderStyle.Quiet) {
            WtaSettingCard {
                WtaToggleRow(
                    title = Strings.enableAudio,
                    subtitle = Strings.galleryEnableAudioHint.ifDescriptionsShown(),
                    checked = enableAudio,
                    onCheckedChange = onEnableAudioChange
                )
                if (!single) WtaToggleRow(
                    title = Strings.galleryVideoAutoNext,
                    subtitle = Strings.galleryVideoAutoNextHint.ifDescriptionsShown(),
                    checked = videoAutoNext,
                    onCheckedChange = onVideoAutoNextChange
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        WtaButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text(Strings.btnConfirm) }
    }
}

internal class GalleryEditorDraft : ViewModel() {
    val name = mutableStateOf("")
    val iconPath = mutableStateOf<String?>(null)
    val items = mutableStateOf<List<GalleryItem>>(emptyList())
    val folders = mutableStateOf<List<GalleryCategory>>(emptyList())
    val activeFolderId = mutableStateOf<String?>(null)
    val useDeviceFolder = mutableStateOf(false)
    val loop = mutableStateOf(true)
    val autoPlay = mutableStateOf(false)
    val singleAutoPlay = mutableStateOf(true)
    val imageInterval = mutableIntStateOf(3)
    val enableAudio = mutableStateOf(true)
    val videoAutoNext = mutableStateOf(true)
    val importedItems = mutableMapOf<String, GalleryItem>()
    var isSaving by mutableStateOf(false)
    var preferSingle by mutableStateOf(true)
    var fillScreen by mutableStateOf(true)
    var keepScreenOn by mutableStateOf(true)
    var thumbnails by mutableStateOf(true)
    var info by mutableStateOf(true)
    var shuffle by mutableStateOf(false)
    var resume by mutableStateOf(false)
    var columns by mutableIntStateOf(3)
    var orientation by mutableStateOf(SplashOrientation.PORTRAIT)
    var background by mutableStateOf(THEME_MEDIA_BACKGROUND)
    var defaultView by mutableStateOf(GalleryViewMode.GRID)
    private var closed = false

    fun load(app: WebApp) {
        name.value = app.name
        iconPath.value = app.iconPath
        preferSingle = app.appType != AppType.GALLERY
        if (preferSingle) {
            val config = app.mediaConfig ?: MediaConfig(app.url)
            val path = config.mediaPath.ifBlank { app.url }
            val type = if (app.appType == AppType.VIDEO) GalleryItemType.VIDEO else GalleryItemType.IMAGE
            items.value = listOf(GalleryItem(path = path, type = type, name = File(path).name))
            loop.value = config.loop
            enableAudio.value = config.enableAudio
            singleAutoPlay.value = config.autoPlay
            autoPlay.value = config.autoPlay
            orientation = config.orientation
            background = config.backgroundColor
            fillScreen = config.fillScreen
            keepScreenOn = config.keepScreenOn
            return
        }
        app.galleryConfig?.let { config ->
            orientation = config.orientation
            singleAutoPlay.value = config.autoPlay
            background = config.backgroundColor
            thumbnails = config.showThumbnailBar
            info = config.showMediaInfo
            resume = config.rememberPosition
            shuffle = config.shuffleOnLoop
            defaultView = config.defaultView
            columns = config.gridColumns.coerceIn(1, 6)
            items.value = config.items
            folders.value = config.categories.sortedBy { it.sortIndex }
            useDeviceFolder.value = config.useDeviceFolder
            loop.value = config.loop
            autoPlay.value = config.autoPlay
            imageInterval.intValue = config.imageInterval
            enableAudio.value = config.enableAudio
            videoAutoNext.value = config.videoAutoNext
        }
    }

    fun trackImportedItem(item: GalleryItem) {
        if (closed) {
            MediaStorage.deleteGalleryMedia(item)
        } else {
            importedItems[item.id] = item
        }
    }

    fun finishSingleSave(saved: Boolean) {
        if (saved) discardImportedItems()
        finishSave(saved)
    }

    fun finishSave(saved: Boolean) {
        isSaving = false
        if (saved) importedItems.clear()
        if (closed) discardImportedItems()
    }

    override fun onCleared() {
        closed = true
        if (!isSaving) discardImportedItems()
    }

    private fun discardImportedItems() {
        importedItems.values.forEach(MediaStorage::deleteGalleryMedia)
        importedItems.clear()
    }
}
