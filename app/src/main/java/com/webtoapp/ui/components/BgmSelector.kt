@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.webtoapp.ui.components

import com.webtoapp.ui.design.WtaChangingIcon
import com.webtoapp.ui.design.WtaWindowDialog
import com.webtoapp.ui.design.WtaShrinkOut
import com.webtoapp.ui.design.WtaExpandIn
import com.webtoapp.ui.design.WtaIconButton
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.saveable.rememberSaveable
import com.webtoapp.ui.design.WtaToggleRow
import com.webtoapp.ui.design.wtaEntrance
import com.webtoapp.ui.design.WtaDefaults
import com.webtoapp.ui.design.WtaSheet
import com.webtoapp.ui.design.progressMotionEnabled
import com.webtoapp.ui.design.WtaDropdownMenu
import com.webtoapp.ui.design.WtaSearchField
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.ui.shell.LyricCard
import com.webtoapp.ui.shell.lyricAlignment
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.design.WtaAdaptiveChoices
import com.webtoapp.ui.design.tonalChoiceColors
import com.webtoapp.ui.design.WtaAlertDialog
import com.webtoapp.ui.design.WtaButton
import com.webtoapp.ui.design.WtaButtonVariant
import com.webtoapp.ui.design.WtaChip
import com.webtoapp.ui.design.WtaLoadingIndicator
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.design.WtaTextField
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.*
import com.webtoapp.util.BgmStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BgmSelectorDialog(
    currentConfig: BgmConfig,
    onDismiss: () -> Unit,
    onConfirm: (BgmConfig) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var availableBgm by remember { mutableStateOf<List<BgmItem>>(emptyList()) }

    var selectedPlaylist by remember { mutableStateOf(currentConfig.playlist.sortedBy { it.sortOrder }) }

    var previewingBgm by remember { mutableStateOf<BgmItem?>(null) }

    var showUploadDialog by remember { mutableStateOf(false) }

    var showOnlineMusicDialog by remember { mutableStateOf(false) }

    var query by remember { mutableStateOf("") }
    var selectedTagFilter by remember { mutableStateOf<BgmTag?>(null) }

    var editingTagsBgm by remember { mutableStateOf<BgmItem?>(null) }

    var showLrcPreviewDialog by remember { mutableStateOf(false) }
    var previewLrcBgm by remember { mutableStateOf<BgmItem?>(null) }

    var showManualAlignerDialog by remember { mutableStateOf(false) }
    var manualAlignerBgm by remember { mutableStateOf<BgmItem?>(null) }

    var showLrcEditorDialog by remember { mutableStateOf(false) }
    var lrcEditorBgm by remember { mutableStateOf<BgmItem?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    val refreshLibrary: () -> Unit = {
        scope.launch {
            val scanned = withContext(Dispatchers.IO) {
                BgmStorage.scanAllBgm(context)
            }
            availableBgm = scanned
            selectedPlaylist = selectedPlaylist.map { selected ->
                scanned.find { it.path == selected.path }?.let { fresh ->
                    selected.copy(
                        tags = fresh.tags.ifEmpty { selected.tags },
                        lrcData = fresh.lrcData ?: selected.lrcData
                    )
                } ?: selected
            }
        }
    }

    LaunchedEffect(Unit) {
        availableBgm = withContext(Dispatchers.IO) { BgmStorage.scanAllBgm(context) }
    }

    val anotherPlayer = showLrcPreviewDialog || showLrcEditorDialog || showManualAlignerDialog || showOnlineMusicDialog
    LaunchedEffect(anotherPlayer) {
        if (anotherPlayer) previewingBgm = null
    }
    if (!anotherPlayer) previewingBgm?.let { item ->
        val preview = rememberLyricSession(item.path, trackPosition = false)
        LaunchedEffect(preview, preview.ready, preview.failed) {
            if (preview.failed) {
                previewingBgm = null
                scope.launch { snackbarHostState.showSnackbar(Strings.loadFailed) }
            } else if (preview.ready) {
                preview.player?.setVolume(currentConfig.volume, currentConfig.volume)
                preview.toggle()
            }
        }
        LaunchedEffect(preview, preview.completed) {
            if (preview.completed) previewingBgm = null
        }
        androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_PAUSE) {
            previewingBgm = null
        }
    }

    fun previewBgm(bgm: BgmItem) {
        previewingBgm = bgm.takeUnless { it.path == previewingBgm?.path }
    }

    WorkspaceDialog(
        onDismissRequest = onDismiss
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {

                TopAppBar(
                    title = { Text(Strings.selectBgm) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                        actionIconContentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, Strings.close)
                        }
                    },
                actions = {
                    TextButton(
                        onClick = {
                            onConfirm(currentConfig.copy(
                                playlist = selectedPlaylist.mapIndexed { index, item ->
                                    item.copy(sortOrder = index)
                                }
                            ))
                        }
                    ) {
                        Text(Strings.btnOk)
                    }
                }
            )

            Column(
                modifier = Modifier
                    .weight(weight = 1f, fill = true)
                    .padding(horizontal = 16.dp)
            ) {

                if (selectedPlaylist.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${Strings.selectedMusic} (${selectedPlaylist.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (LocalShowDescriptions.current) Text(
                            Strings.clickArrowToReorder,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                    ) {
                        itemsIndexed(selectedPlaylist, key = { _, item -> item.id }) { index, bgm ->
                            SelectedBgmItemWithReorder(
                                bgm = bgm,
                                index = index,
                                totalCount = selectedPlaylist.size,
                                isPlaying = previewingBgm?.path == bgm.path,
                                onPlay = { previewBgm(bgm) },
                                onRemove = {
                                    selectedPlaylist = selectedPlaylist - bgm
                                },
                                onEditTags = { editingTagsBgm = bgm },
                                onGenerateLrc = {
                                    manualAlignerBgm = bgm
                                    showManualAlignerDialog = true
                                },
                                onPreviewLrc = if (bgm.lrcData != null) {
                                    {
                                        previewLrcBgm = bgm
                                        showLrcPreviewDialog = true
                                    }
                                } else null,
                                onMoveUp = if (index > 0) {
                                    {
                                        val mutableList = selectedPlaylist.toMutableList()
                                        val item = mutableList.removeAt(index)
                                        mutableList.add(index - 1, item)
                                        selectedPlaylist = mutableList
                                    }
                                } else null,
                                onMoveDown = if (index < selectedPlaylist.size - 1) {
                                    {
                                        val mutableList = selectedPlaylist.toMutableList()
                                        val item = mutableList.removeAt(index)
                                        mutableList.add(index + 1, item)
                                        selectedPlaylist = mutableList
                                    }
                                } else null
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                }

                if (availableBgm.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${Strings.availableMusic} (${availableBgm.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row {

                        TextButton(onClick = { showOnlineMusicDialog = true }) {
                            Icon(
                                Icons.Outlined.CloudDownload,
                                null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(Strings.onlineMusic)
                        }

                        TextButton(onClick = { showUploadDialog = true }) {
                            Icon(
                                Icons.Outlined.Add,
                                null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(Strings.uploadMusic)
                        }
                    }
                }
                }

                if (availableBgm.isNotEmpty()) {
                    WtaSearchField(query, { query = it }, Modifier.padding(bottom = 8.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item {
                            WtaChip(
                                selected = selectedTagFilter == null,
                                onClick = { selectedTagFilter = null },
                                label = Strings.allTag,
                                showSelectedCheck = false
                            )
                        }
                        items(BgmTag.entries.take(10)) { tag ->
                            WtaChip(
                                selected = selectedTagFilter == tag,
                                onClick = {
                                    selectedTagFilter = if (selectedTagFilter == tag) null else tag
                                },
                                label = tag.displayName,
                                showSelectedCheck = false
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (availableBgm.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(weight = 1f, fill = true),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            val ink = MaterialTheme.colorScheme.primary
                            Icon(Icons.Outlined.LibraryMusic, null, Modifier.size(44.dp), tint = ink.copy(.65f))
                            Spacer(Modifier.height(18.dp))
                            Text(Strings.noMusicAvailable, style = MaterialTheme.typography.titleLarge)
                            if (LocalShowDescriptions.current) {
                                Spacer(Modifier.height(6.dp))
                                Text(Strings.bgmEmptyHint, style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                            }
                            Spacer(Modifier.height(24.dp))
                            Button(onClick = { showUploadDialog = true }) {
                                Icon(Icons.Outlined.Add, null, Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(Strings.uploadMusic)
                            }
                            TextButton(onClick = { showOnlineMusicDialog = true }) {
                                Icon(Icons.Outlined.CloudDownload, null, Modifier.size(20.dp), tint = ink)
                                Spacer(Modifier.width(8.dp))
                                Text(Strings.onlineMusic, color = ink)
                            }
                        }
                    }
                } else {

                    val filteredBgm = availableBgm.filter { item ->
                        (selectedTagFilter == null || item.tags.contains(selectedTagFilter)) &&
                            (item.name.contains(query.trim(), true) || item.tags.any { it.displayName.contains(query.trim(), true) })
                    }
                    if (filteredBgm.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(weight = 1f, fill = true),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                if (query.isBlank()) Strings.noMusicWithTag else Strings.noSearchResults,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(weight = 1f, fill = true)
                        ) {
                            items(filteredBgm, key = { it.path }) { bgm ->
                                val isSelected = selectedPlaylist.any { it.path == bgm.path }
                                AvailableBgmItem(
                                    bgm = bgm,
                                    isSelected = isSelected,
                                    isPlaying = previewingBgm?.path == bgm.path,
                                    onPlay = { previewBgm(bgm) },
                                    onSelect = {
                                        if (isSelected) {
                                            selectedPlaylist = selectedPlaylist.filter { it.path != bgm.path }
                                        } else {
                                            selectedPlaylist = selectedPlaylist + bgm
                                        }
                                    },
                                    onEditTags = { editingTagsBgm = bgm },
                                    onGenerateLrc = {
                                        manualAlignerBgm = bgm
                                        showManualAlignerDialog = true
                                    },
                                    onPreviewLrc = if (bgm.lrcData != null) {
                                        {
                                            previewLrcBgm = bgm
                                            showLrcPreviewDialog = true
                                        }
                                    } else null,
                                    onDelete = if (!bgm.isAsset) {
                                        {
                                            scope.launch {
                                                withContext(Dispatchers.IO) {
                                                    BgmStorage.deleteBgm(context, bgm)
                                                }
                                                availableBgm = availableBgm.filter { it.path != bgm.path }
                                                selectedPlaylist = selectedPlaylist.filter { it.path != bgm.path }
                                            }
                                        }
                                    } else null
                                )
                            }
                        }
                    }
                }
            }

            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp),
                snackbar = { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = if (data.visuals.message.startsWith("[OK]"))
                            MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.errorContainer,
                        contentColor = if (data.visuals.message.startsWith("[OK]"))
                            MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onErrorContainer,
                        shape = MaterialTheme.shapes.medium
                    )
                }
            )
        }
    }

    if (showUploadDialog) {
        UploadBgmDialog(
            onDismiss = { showUploadDialog = false },
            onUploaded = { _ ->
                refreshLibrary()
                showUploadDialog = false
            }
        )
    }

    if (showOnlineMusicDialog) {
        OnlineMusicSearchDialog(
            onDismiss = { showOnlineMusicDialog = false },
            onMusicDownloaded = { _ ->
                refreshLibrary()
            }
        )
    }

    editingTagsBgm?.let { bgm ->
        EditTagsDialog(
            bgm = bgm,
            onDismiss = { editingTagsBgm = null },
            onConfirm = { updatedBgm ->
                scope.launch {
                    withContext(Dispatchers.IO) {
                        BgmStorage.saveTagsForBgm(context, updatedBgm, updatedBgm.tags)
                    }
                }
                availableBgm = availableBgm.map {
                    if (it.path == updatedBgm.path) updatedBgm else it
                }
                selectedPlaylist = selectedPlaylist.map {
                    if (it.path == updatedBgm.path) updatedBgm else it
                }
                editingTagsBgm = null
            }
        )
    }

    if (showLrcPreviewDialog && previewLrcBgm != null) {
        LrcPreviewDialog(
            bgm = previewLrcBgm!!,
            theme = PresetLrcThemes.resolve(currentConfig.lrcTheme),
            onDismiss = {
                showLrcPreviewDialog = false
                previewLrcBgm = null
            },
            onEdit = {

                lrcEditorBgm = previewLrcBgm
                showLrcPreviewDialog = false
                previewLrcBgm = null
                showLrcEditorDialog = true
            }
        )
    }

    if (showManualAlignerDialog && manualAlignerBgm != null) {
        ManualLrcAlignerDialog(
            bgm = manualAlignerBgm!!,
            existingLrc = manualAlignerBgm!!.lrcData,
            onDismiss = {
                showManualAlignerDialog = false
                manualAlignerBgm = null
            },
            onSave = { newLrcData ->
                val path = manualAlignerBgm!!.path
                availableBgm = availableBgm.map { if (it.path == path) it.copy(lrcData = newLrcData) else it }
                selectedPlaylist = selectedPlaylist.map { if (it.path == path) it.copy(lrcData = newLrcData) else it }
                showManualAlignerDialog = false
                manualAlignerBgm = null

                scope.launch {
                    snackbarHostState.showSnackbar(
                        message = Strings.lyricsSaved,
                        duration = SnackbarDuration.Short
                    )
                }
            }
        )
    }

    if (showLrcEditorDialog && lrcEditorBgm != null && lrcEditorBgm!!.lrcData != null) {
        LrcEditorDialog(
            bgm = lrcEditorBgm!!,
            lrcData = lrcEditorBgm!!.lrcData!!,
            onDismiss = {
                showLrcEditorDialog = false
                lrcEditorBgm = null
            },
            onSave = { newLrcData ->
                val path = lrcEditorBgm!!.path
                availableBgm = availableBgm.map { if (it.path == path) it.copy(lrcData = newLrcData) else it }
                selectedPlaylist = selectedPlaylist.map { if (it.path == path) it.copy(lrcData = newLrcData) else it }
                showLrcEditorDialog = false
                lrcEditorBgm = null

                scope.launch {
                    snackbarHostState.showSnackbar(
                        message = Strings.lyricsUpdated,
                        duration = SnackbarDuration.Short
                    )
                }
            }
        )
    }
}

@Composable
private fun SelectedBgmItem(
    bgm: BgmItem,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onRemove: () -> Unit
) {
    val context = LocalContext.current

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BgmCover(bgm, context, Modifier.size(40.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                bgm.name,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(weight = 1f, fill = true),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            IconButton(onClick = onPlay) {
                Icon(
                    if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) Strings.stop else Strings.play,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(onClick = onRemove) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = Strings.remove,
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

private data class BgmMenuAction(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val label: String,
    val danger: Boolean = false,
    val onClick: () -> Unit
)

@Composable
private fun BgmRowOverflowMenu(actions: List<BgmMenuAction?>) {
    val items = actions.filterNotNull()
    if (items.isEmpty()) return
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }, modifier = Modifier.size(32.dp)) {
            Icon(
                Icons.Default.MoreVert,
                contentDescription = Strings.moreOptions,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        WtaDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            items.forEach { action ->
                val tint = if (action.danger) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurface
                DropdownMenuItem(
                    text = { Text(action.label, color = tint) },
                    leadingIcon = {
                        Icon(action.icon, null, modifier = Modifier.size(18.dp), tint = tint)
                    },
                    onClick = {
                        expanded = false
                        action.onClick()
                    }
                )
            }
        }
    }
}

@Composable
private fun SelectedBgmItemWithReorder(
    bgm: BgmItem,
    index: Int,
    totalCount: Int,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onRemove: () -> Unit,
    onEditTags: () -> Unit,
    onGenerateLrc: () -> Unit,
    onPreviewLrc: (() -> Unit)? = null,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null
) {
    val context = LocalContext.current

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {

            Column {
                IconButton(
                    onClick = { onMoveUp?.invoke() },
                    enabled = onMoveUp != null,
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        Icons.Default.KeyboardArrowUp,
                        contentDescription = Strings.moveUp,
                        modifier = Modifier.size(20.dp),
                        tint = if (onMoveUp != null) MaterialTheme.colorScheme.primary
                               else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                    )
                }
                IconButton(
                    onClick = { onMoveDown?.invoke() },
                    enabled = onMoveDown != null,
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        Icons.Default.KeyboardArrowDown,
                        contentDescription = Strings.moveDown,
                        modifier = Modifier.size(20.dp),
                        tint = if (onMoveDown != null) MaterialTheme.colorScheme.primary
                               else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                    )
                }
            }
            Spacer(modifier = Modifier.width(4.dp))
            BgmCoverAdaptive(bgm, context, Modifier.size(48.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(weight = 1f, fill = true)) {
                Text(
                    bgm.name,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (bgm.tags.isNotEmpty()) {
                    Text(
                        bgm.tags.take(2).joinToString(" ") { it.displayName },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                }
            }

            IconButton(onClick = onPlay, modifier = Modifier.size(32.dp)) {
                Icon(
                    if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) Strings.stop else Strings.play,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            BgmRowOverflowMenu(
                listOf(
                    onPreviewLrc?.let {
                        BgmMenuAction(Icons.Outlined.Subtitles, Strings.previewLyrics, onClick = it)
                    },
                    BgmMenuAction(
                        com.webtoapp.ui.icons.LrcAlignIcon,
                        Strings.manualLyricTiming,
                        onClick = onGenerateLrc
                    ),
                    BgmMenuAction(Icons.Outlined.Label, Strings.editTags, onClick = onEditTags)
                )
            )
            IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = Strings.remove,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun AvailableBgmItem(
    bgm: BgmItem,
    isSelected: Boolean,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onSelect: () -> Unit,
    onEditTags: () -> Unit,
    onGenerateLrc: () -> Unit,
    onPreviewLrc: (() -> Unit)? = null,
    onDelete: (() -> Unit)?
) {
    val context = LocalContext.current

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable { onSelect() },
        shape = MaterialTheme.shapes.small,
        color = if (isSelected)
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        else
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onSelect() }
            )
            BgmCover(bgm, context, Modifier.size(48.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(weight = 1f, fill = true)) {
                Text(
                    bgm.name,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (bgm.isAsset) Strings.presetMusic else Strings.userUploaded,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(onClick = onPlay, modifier = Modifier.size(32.dp)) {
                Icon(
                    if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) Strings.stop else Strings.preview,
                    modifier = Modifier.size(20.dp),
                    tint = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            BgmRowOverflowMenu(
                listOf(
                    onPreviewLrc?.let {
                        BgmMenuAction(Icons.Outlined.Subtitles, Strings.previewLyrics, onClick = it)
                    },
                    BgmMenuAction(
                        com.webtoapp.ui.icons.LrcAlignIcon,
                        Strings.manualLyricTiming,
                        onClick = onGenerateLrc
                    ),
                    BgmMenuAction(Icons.Outlined.Label, Strings.editTags, onClick = onEditTags),
                    onDelete?.let {
                        BgmMenuAction(Icons.Outlined.Delete, Strings.btnDelete, danger = true, onClick = it)
                    }
                )
            )
        }
    }
}

@Composable
private fun BgmCover(bgm: BgmItem, context: android.content.Context, modifier: Modifier) {
    Surface(
        modifier = modifier.clip(RoundedCornerShape(8.dp)),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        if (bgm.coverPath != null) {
            val coverData = if (bgm.coverPath.startsWith("asset:///")) {
                "file:///android_asset/${bgm.coverPath.removePrefix("asset:///")}"
            } else {
                File(bgm.coverPath)
            }
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(coverData)
                    .crossfade(true)
                    .build(),
                contentDescription = Strings.cdCover,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Outlined.MusicNote,
                    null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun BgmCoverAdaptive(bgm: BgmItem, context: android.content.Context, modifier: Modifier) {
    Surface(
        modifier = modifier.clip(RoundedCornerShape(8.dp)),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        if (bgm.coverPath != null) {
            val coverData = if (bgm.coverPath.startsWith("asset:///")) {
                "file:///android_asset/${bgm.coverPath.removePrefix("asset:///")}"
            } else {
                File(bgm.coverPath)
            }
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(coverData)
                    .crossfade(true)
                    .build(),
                contentDescription = Strings.cdCover,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Outlined.MusicNote,
                    null,
                    modifier = Modifier.size(24.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun UploadBgmDialog(
    onDismiss: () -> Unit,
    onUploaded: (BgmItem) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var bgmName by remember { mutableStateOf("") }
    var bgmUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var coverUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var isUploading by remember { mutableStateOf(false) }

    val bgmPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            bgmUri = it
            if (bgmName.isBlank()) {
                val fileName = uri.lastPathSegment ?: ""
                bgmName = fileName.substringBeforeLast(".").substringAfterLast("/")
            }
        }
    }

    val coverPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri -> coverUri = uri }

    WtaAlertDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Outlined.AudioFile,
        title = Strings.uploadMusicTitle,
        content = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                WtaTextField(
                    value = bgmName,
                    onValueChange = { bgmName = it },
                    label = { Text(Strings.musicName) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WtaButton(
                        variant = WtaButtonVariant.Outlined,
                        onClick = { bgmPicker.launch("audio/*") },
                        modifier = Modifier.weight(weight = 1f, fill = true)
                    ) {
                        Icon(Icons.Outlined.AudioFile, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (bgmUri != null) Strings.selected else Strings.selectMusic)
                    }
                    if (bgmUri != null) {
                        IconButton(onClick = { bgmUri = null }) {
                            Icon(Icons.Default.Close, Strings.clear)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WtaButton(
                        variant = WtaButtonVariant.Outlined,
                        onClick = { coverPicker.launch("image/*") },
                        modifier = Modifier.weight(weight = 1f, fill = true)
                    ) {
                        Icon(Icons.Outlined.Image, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (coverUri != null) Strings.selected else Strings.selectCoverOptional)
                    }
                    if (coverUri != null) {
                        IconButton(onClick = { coverUri = null }) {
                            Icon(Icons.Default.Close, Strings.clear)
                        }
                    }
                }
            }
        },
        confirmButton = {
            WtaButton(
                onClick = {
                    val uri = bgmUri ?: return@WtaButton
                    val name = bgmName.ifBlank { Strings.unnamed }

                    isUploading = true
                    scope.launch {
                        try {
                            val savedPath = withContext(Dispatchers.IO) {
                                BgmStorage.saveBgm(context, uri, name)
                            }

                            if (savedPath != null) {
                                val savedCoverPath = coverUri?.let { coverUri ->
                                    withContext(Dispatchers.IO) {
                                        BgmStorage.saveCover(context, coverUri, name)
                                    }
                                }

                                onUploaded(BgmItem(
                                    name = name,
                                    path = savedPath,
                                    coverPath = savedCoverPath,
                                    isAsset = false
                                ))
                            }
                        } catch (e: Exception) {
                            AppLogger.e("BgmSelector", "Operation failed", e)
                        } finally {
                            isUploading = false
                        }
                    }
                },
                enabled = bgmUri != null && !isUploading
            ) {
                if (isUploading) {
                    WtaLoadingIndicator(size = 16.dp)
                } else {
                    Text(Strings.upload)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(Strings.btnCancel)
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun EditTagsDialog(
    bgm: BgmItem,
    onDismiss: () -> Unit,
    onConfirm: (BgmItem) -> Unit
) {
    var selectedTags by remember { mutableStateOf(bgm.tags.toSet()) }

    WtaAlertDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Outlined.Sell,
        title = Strings.editTagsTitle,
        content = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    bgm.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    Strings.selectTagsHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small),
                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                ) {
                    BgmTag.entries.forEach { tag ->
                        WtaChip(
                            selected = tag in selectedTags,
                            onClick = {
                                selectedTags = if (tag in selectedTags) {
                                    selectedTags - tag
                                } else {
                                    selectedTags + tag
                                }
                            },
                            label = tag.displayName
                        )
                    }
                }
            }
        },
        confirmButton = {
            WtaButton(
                onClick = {
                    onConfirm(bgm.copy(tags = selectedTags.toList()))
                }
            ) {
                Text(Strings.btnSave)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(Strings.btnCancel)
            }
        }
    )
}

@Composable
internal fun LrcThemeDialog(
    currentTheme: LrcTheme,
    onDismiss: () -> Unit,
    onSelect: (LrcTheme) -> Unit
) {
    val presets = remember(Strings.lang) { PresetLrcThemes.themes }
    val draftSaver = remember(currentTheme, presets) {
        androidx.compose.runtime.saveable.listSaver<LrcTheme, Any>(
            save = { listOf(it.id, it.position.name, it.showTranslation, it.fontSize, it.animationType.name) },
            restore = { saved ->
                val base = presets.firstOrNull { it.id == saved[0] } ?: currentTheme
                base.copy(
                    position = LrcPosition.valueOf(saved[1] as String),
                    showTranslation = saved[2] as Boolean,
                    fontSize = saved[3] as Float,
                    animationType = LrcAnimationType.valueOf(saved[4] as String)
                )
            }
        )
    }
    var draft by rememberSaveable(currentTheme, stateSaver = draftSaver) { mutableStateOf(currentTheme) }
    var clock by rememberSaveable { mutableLongStateOf(0L) }
    var paused by rememberSaveable { mutableStateOf(false) }
    val animate = progressMotionEnabled()
    LaunchedEffect(paused, animate) {
        if (!animate) {
            clock = 2000L
            return@LaunchedEffect
        }
        if (paused) return@LaunchedEffect
        var previous = withFrameMillis { it }
        while (true) {
            val now = withFrameMillis { it }
            clock = (clock + (now - previous).coerceIn(0L, 120L)) % 8000L
            previous = now
        }
    }
    val colors = MaterialTheme.colorScheme
    val area = LocalWindowInfo.current.containerSize
    val wide = with(LocalDensity.current) { area.width >= 660.dp.roundToPx() && area.width > area.height }
    val optionsScroll = rememberScrollState()
    WtaWindowDialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false), composeEntrance = true) {
        Surface(
            Modifier.padding(if (wide) 8.dp else 14.dp).widthIn(max = if (wide) 960.dp else 580.dp)
                .heightIn(max = 780.dp).fillMaxWidth().fillMaxHeight(if (wide) 1f else .94f).wtaEntrance(),
            color = WtaDefaults.floatingContainer, shape = MaterialTheme.shapes.extraLarge
        ) {
            Column {
                Row(Modifier.padding(start = 20.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(Strings.selectLyricsTheme, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    if (animate) {
                        IconButton(onClick = { paused = !paused }) {
                            WtaChangingIcon(if (paused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                                if (paused) Strings.play else Strings.pause)
                        }
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, Strings.close) }
                }
                val rendered = remember(draft) { draft.renderTheme() }
                val preview: @Composable (Modifier) -> Unit = { modifier ->
                    Box(modifier.padding(horizontal = 14.dp).clip(MaterialTheme.shapes.large)
                        .background(lyricBackdrop(rendered)).padding(10.dp), contentAlignment = lyricAlignment(rendered)) {
                        LyricCard(sampleLyric(clock >= 4000L), rendered, ((clock % 4000L) / 3500f).coerceAtMost(1f))
                    }
                }
                val largeText = LocalDensity.current.fontScale > 1.3f
                val options: @Composable (Modifier) -> Unit = { modifier ->
                    Column(modifier.verticalScroll(optionsScroll).padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                        presets.chunked(if (largeText) 1 else 2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
                                pair.forEach { theme ->
                                    val selected = draft.id == theme.id
                                    TonalToggleButton(
                                        checked = selected,
                                        colors = tonalChoiceColors(),
                                        shapes = ToggleButtonDefaults.shapes(shape = MaterialTheme.shapes.large, checkedShape = MaterialTheme.shapes.large),
                                        onCheckedChange = { if (it) draft = theme.copy(position = draft.position, showTranslation = draft.showTranslation) },
                                        modifier = Modifier.weight(1f).fillMaxHeight(),
                                        contentPadding = PaddingValues(0.dp)
                                    ) {
                                        Row(Modifier.heightIn(min = 46.dp).padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                            Text(theme.name, Modifier.weight(1f),
                                                fontFamily = com.webtoapp.ui.shell.lrcFontFamily(theme.fontFamily),
                                                fontSize = (theme.fontSize * .78f).sp)
                                            if (selected) Icon(Icons.Outlined.Check, null, Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(WtaSpacing.Tiny))
                        Text(Strings.lyricPosition, style = MaterialTheme.typography.labelMedium, color = colors.primary)
                        WtaAdaptiveChoices(LrcPosition.entries.map { it.displayName }, draft.position.ordinal, true) {
                            draft = draft.copy(position = LrcPosition.entries[it])
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(Strings.fontSizeTitle, style = MaterialTheme.typography.labelMedium, color = colors.primary)
                            Slider(value = draft.fontSize.coerceIn(12f, 32f), onValueChange = { draft = draft.copy(fontSize = it) },
                                modifier = Modifier.weight(1f).padding(horizontal = 12.dp), valueRange = 12f..32f, steps = 19)
                            Text(draft.fontSize.toInt().toString(), style = MaterialTheme.typography.labelLarge)
                        }
                        Text(Strings.lyricMotion, style = MaterialTheme.typography.labelMedium, color = colors.primary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            LrcAnimationType.entries.forEach { mode ->
                                WtaChip(selected = mode == draft.animationType, label = mode.displayName,
                                    onClick = {
                                        draft = draft.copy(animationType = mode)
                                        if (animate && !paused) clock = 0L
                                    })
                            }
                        }
                        WtaToggleRow(Strings.lyricTranslation, draft.showTranslation, { draft = draft.copy(showTranslation = it) })
                    }
                }
                if (wide) {
                    Row(Modifier.fillMaxWidth().weight(1f)) {
                        preview(Modifier.weight(.44f).fillMaxHeight())
                        options(Modifier.weight(.56f).fillMaxHeight())
                    }
                } else {
                    preview(Modifier.fillMaxWidth().weight(.32f))
                    options(Modifier.fillMaxWidth().weight(.68f))
                }
                Spacer(Modifier.height(WtaSpacing.Tiny))
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(draft.animationType.displayName + " · " + draft.position.displayName,
                        Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    Button(onClick = { onSelect(draft) }) { Text(Strings.confirm) }
                }
            }
        }
    }
}

@Composable
private fun LrcPreviewDialog(
    bgm: BgmItem,
    theme: LrcTheme,
    onDismiss: () -> Unit,
    onEdit: (() -> Unit)? = null
) {
    val lrcData = bgm.lrcData
    if (lrcData == null) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val audio = rememberLyricSession(bgm.path)
    val lines = remember(lrcData) { lrcData.lines.sortedBy { it.startTime } }
    val current by remember(lines, audio) {
        derivedStateOf {
            val match = lines.binarySearchBy(audio.position) { it.startTime }
            if (match >= 0) match else -match - 2
        }
    }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var follow by remember { mutableStateOf(true) }
    val term = if (searching) query.trim() else ""
    val indices = remember(lines, term) {
        lines.indices.filter { index ->
            term.isEmpty() || lines[index].text.contains(term, true) || lines[index].translation?.contains(term, true) == true
        }
    }
    val list = rememberLazyListState()
    val dragged by list.interactionSource.collectIsDraggedAsState()
    val animate = progressMotionEnabled()
    val rendered = remember(theme) { theme.renderTheme() }
    LaunchedEffect(dragged) { if (dragged && !searching) follow = false }
    LaunchedEffect(term, searching) {
        if (searching && indices.isNotEmpty()) list.scrollToItem(0)
    }
    LaunchedEffect(current, follow, searching) {
        if (follow && !searching && current >= 0) {
            val target = (current - 2).coerceAtLeast(0)
            if (animate) list.animateScrollToItem(target) else list.scrollToItem(target)
        }
    }
    fun finishSearch() {
        searching = false
        query = ""
        follow = true
    }
    WtaSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.88f).imePadding().padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(bgm.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(Strings.lrcLineCount.format(indices.size), style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!searching) WtaIconButton({ searching = true }, Icons.Outlined.Search, Strings.search)
                if (onEdit != null) WtaIconButton({ audio.pause(); onEdit() }, Icons.Outlined.Edit, Strings.edit)
                WtaIconButton(onDismiss, Icons.Outlined.Close, Strings.close)
            }
            AnimatedVisibility(searching, enter = WtaExpandIn, exit = WtaShrinkOut) {
                WtaSearchField(query, { query = it }, Modifier.fillMaxWidth(), autoFocus = true, onClose = ::finishSearch)
            }
            val ink = if (theme.backgroundColor.startsWith("#00")) MaterialTheme.colorScheme.inverseOnSurface
                else MaterialTheme.colorScheme.onSurface
            LazyColumn(
                state = list,
                modifier = Modifier.weight(1f).fillMaxWidth().clip(MaterialTheme.shapes.extraLarge)
                    .background(lyricBackdrop(rendered)),
                contentPadding = PaddingValues(vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (indices.isEmpty()) item {
                    Text(Strings.noSearchResult, Modifier.padding(18.dp), color = ink)
                }
                items(indices, key = { it }) { index ->
                    val line = lines[index]
                    Box(Modifier.animateItem().fillMaxWidth().clickable(enabled = audio.ready) {
                        audio.seek(line.startTime)
                        finishSearch()
                    }.padding(horizontal = 12.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                        if (!searching && (index == current || current < 0 && index == 0)) {
                            val fraction = (audio.position - line.startTime).toFloat() / (line.endTime - line.startTime).coerceAtLeast(1)
                            LyricCard(line, rendered, fraction.coerceIn(0f, 1f))
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                if (searching) Text(lyricTime(line.startTime), color = ink, style = MaterialTheme.typography.labelSmall)
                                Text(line.text, color = ink.copy(.78f), textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.bodyLarge)
                                if (theme.showTranslation || searching) line.translation?.let {
                                    Text(it, color = ink.copy(.7f), textAlign = TextAlign.Center,
                                        style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
            if (audio.failed) Text(Strings.loadFailed, color = MaterialTheme.colorScheme.error)
            LyricTransport(audio, Modifier.padding(bottom = 10.dp), skipSeconds = 10) {
                if (!follow && !searching) WtaIconButton({ follow = true }, Icons.Outlined.MyLocation, Strings.previewLyrics)
            }
        }
    }
}
