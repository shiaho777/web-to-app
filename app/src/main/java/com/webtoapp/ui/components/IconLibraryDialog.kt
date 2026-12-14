package com.webtoapp.ui.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.LocalDialogBackdrop
import com.webtoapp.ui.design.WtaAlertDialog
import com.webtoapp.ui.design.WtaIdleFloat
import com.webtoapp.ui.design.WtaKawaiiBox
import com.webtoapp.ui.design.WtaLoadingIndicator
import com.webtoapp.ui.design.WtaSectionDivider
import com.webtoapp.ui.design.WtaSettingRow
import com.webtoapp.ui.design.wtaPressScale
import com.webtoapp.ui.theme.ifDescriptionsShown
import com.webtoapp.ui.viewmodel.IconLibraryViewModel
import com.webtoapp.util.IconLibraryItem
import com.webtoapp.util.IconLibraryStorage
import java.util.UUID
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IconLibraryDialog(
    onDismiss: () -> Unit,
    onSelectIcon: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val model: IconLibraryViewModel = viewModel()
    val request = rememberSaveable { UUID.randomUUID().toString() }
    val icons by IconLibraryStorage.iconsFlow.collectAsStateWithLifecycle()
    val grid = rememberLazyGridState()
    var loaded by remember { mutableStateOf(icons.isNotEmpty()) }
    var showEditor by rememberSaveable { mutableStateOf(false) }
    var deletingId by rememberSaveable { mutableStateOf<String?>(null) }
    val result = model.result?.takeIf { it.request == request }
    val busy = model.saving || result?.path != null

    LaunchedEffect(Unit) {
        IconLibraryStorage.initialize(context)
        loaded = true
    }
    LaunchedEffect(result) {
        if (result != null) {
            if (result.path != null) {
                model.consume(result)
                onSelectIcon(result.path)
            } else if (!showEditor) {
                model.consume(result)
                Toast.makeText(context, Strings.saveFailed, Toast.LENGTH_SHORT).show()
            }
        }
    }
    val upload = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) model.importImage(request, context, uri)
    }

    fun closeEditor() {
        if (!busy) {
            result?.let(model::consume)
            showEditor = false
        }
    }

    Dialog(
        onDismissRequest = { if (showEditor) closeEditor() else if (!busy) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !busy,
            dismissOnClickOutside = !busy && !showEditor
        )
    ) {
        LocalDialogBackdrop.current?.invoke()
        val motion = MaterialTheme.motionScheme
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (!showEditor && !busy) {
                Box(Modifier.matchParentSize().pointerInput(onDismiss) { detectTapGestures { onDismiss() } })
            }
            AnimatedContent(
                targetState = showEditor,
                contentAlignment = Alignment.Center,
                transitionSpec = {
                    val enter = fadeIn(motion.fastEffectsSpec()) +
                        scaleIn(motion.defaultSpatialSpec(), initialScale = if (targetState) 0.96f else 1.02f)
                    val exit = fadeOut(motion.fastEffectsSpec()) +
                        scaleOut(motion.fastSpatialSpec(), targetScale = if (targetState) 1.02f else 0.96f)
                    (enter togetherWith exit).using(SizeTransform { _, _ -> motion.defaultSpatialSpec() })
                },
                label = "iconLibraryPage"
            ) { editor ->
                if (editor) {
                    MaterialIconEditor(
                        onBack = ::closeEditor,
                        saving = busy,
                        saveFailed = result != null && result.path == null,
                        onSave = { artwork, catalog, name ->
                            if (showEditor) model.create(request, context, artwork, catalog, name)
                        }
                    )
                } else {
                    IconLibraryContent(
                        icons = icons,
                        grid = grid,
                        loaded = loaded,
                        importing = busy,
                        enabled = !showEditor && !busy,
                        onCreate = { showEditor = true },
                        onUpload = { upload.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        onSelect = onSelectIcon,
                        onDelete = { deletingId = it.id },
                        onDismiss = onDismiss
                    )
                }
            }
        }
    }

    deletingId?.let { id ->
        icons.firstOrNull { it.id == id }?.let { icon ->
            WtaAlertDialog(
                onDismissRequest = { deletingId = null },
                title = Strings.deleteIcon,
                text = Strings.deleteIconConfirm,
                confirmButton = {
                    TextButton(onClick = {
                        deletingId = null
                        scope.launch {
                            if (!IconLibraryStorage.delete(icon)) {
                                Toast.makeText(context, Strings.deleteFailed, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }) { Text(Strings.deleteAction, color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = {
                    TextButton(onClick = { deletingId = null }) { Text(Strings.btnCancel) }
                }
            )
        }
    }
}

@Composable
private fun IconLibraryContent(
    icons: List<IconLibraryItem>,
    grid: LazyGridState,
    loaded: Boolean,
    importing: Boolean,
    enabled: Boolean,
    onCreate: () -> Unit,
    onUpload: () -> Unit,
    onSelect: (String) -> Unit,
    onDelete: (IconLibraryItem) -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        modifier = Modifier.padding(horizontal = 24.dp).widthIn(max = 400.dp).fillMaxWidth()
    ) {
        Column(Modifier.padding(24.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).background(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.shapes.small),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.Collections, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Spacer(Modifier.width(12.dp))
                Text(Strings.iconLibrary, modifier = Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                IconButton(onClick = onDismiss, enabled = enabled) {
                    Icon(Icons.Default.Close, Strings.closeDialog)
                }
            }
            Spacer(Modifier.height(8.dp))
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                state = grid,
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 500.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "actions", span = { GridItemSpan(maxLineSpan) }) {
                    OutlinedCard(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        WtaSettingRow(
                            title = Strings.createLibraryIcon,
                            icon = Icons.Outlined.Brush,
                            enabled = enabled,
                            onClick = onCreate
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        WtaSectionDivider()
                        WtaSettingRow(
                            title = Strings.uploadToLibrary,
                            subtitle = Strings.uploadToLibraryDesc.ifDescriptionsShown(),
                            icon = Icons.Outlined.AddPhotoAlternate,
                            enabled = enabled,
                            onClick = onUpload
                        ) {
                            if (importing) WtaLoadingIndicator(size = 18.dp)
                            else Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (icons.isEmpty()) {
                    item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                            if (!loaded) WtaLoadingIndicator()
                            else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                WtaIdleFloat { WtaKawaiiBox(modifier = Modifier.size(72.dp)) }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    Strings.iconLibraryEmpty,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    item(key = "count", span = { GridItemSpan(maxLineSpan) }) {
                        Text(Strings.savedIcons + " (" + icons.size + ")", style = MaterialTheme.typography.labelMedium)
                    }
                    items(icons, key = { it.id }) { icon ->
                        IconGridItem(
                            icon = icon,
                            enabled = enabled,
                            onClick = { onSelect(icon.path) },
                            onDelete = { onDelete(icon) },
                            modifier = Modifier.animateItem(
                                MaterialTheme.motionScheme.fastEffectsSpec(),
                                MaterialTheme.motionScheme.fastSpatialSpec(),
                                MaterialTheme.motionScheme.fastEffectsSpec()
                            )
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            TextButton(onClick = onDismiss, enabled = enabled, modifier = Modifier.align(Alignment.End)) {
                Text(Strings.btnCancel)
            }
        }
    }
}

@Composable
private fun IconGridItem(
    icon: IconLibraryItem,
    enabled: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = MaterialTheme.shapes.small
    Box(
        modifier = modifier.aspectRatio(1f)
            .wtaPressScale(interaction, 0.94f)
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
    ) {
        AsyncImage(
            model = icon.path,
            contentDescription = icon.name,
            modifier = Modifier.fillMaxSize().clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = ripple(),
                role = Role.Button,
                onClick = onClick
            ),
            contentScale = ContentScale.Crop
        )
        IconButton(
            onClick = onDelete,
            enabled = enabled,
            modifier = Modifier.align(Alignment.TopEnd).size(24.dp)
        ) {
            Icon(Icons.Default.Close, Strings.deleteAction, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.error)
        }
    }
}
