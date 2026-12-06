package com.webtoapp.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.webtoapp.core.apkbuilder.ApkTemplate
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.iconeditor.IconArtworkShape
import com.webtoapp.core.iconeditor.MAX_ICON_SYMBOL_SCALE
import com.webtoapp.core.iconeditor.MIN_ICON_SYMBOL_SCALE
import com.webtoapp.core.iconeditor.MaterialIconArtwork
import com.webtoapp.core.iconeditor.MaterialSymbol
import com.webtoapp.core.iconeditor.MaterialSymbolCatalog
import com.webtoapp.core.iconeditor.MaterialSymbolOutline
import com.webtoapp.core.iconeditor.render
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.ui.design.WtaChoiceRow
import com.webtoapp.ui.design.WtaLoadingIndicator
import com.webtoapp.ui.design.WtaSectionDivider
import com.webtoapp.ui.design.WtaSegmentedRow
import com.webtoapp.ui.design.WtaSettingCard
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.theme.ifDescriptionsShown
import com.webtoapp.util.IconLibraryStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

private val artworkSaver = listSaver<MaterialIconArtwork, Any>(
    save = { listOf(it.codepoint, it.foreground, it.background, it.shape.name, it.scale, it.cornerRadius) },
    restore = {
        MaterialIconArtwork(
            codepoint = it[0] as Int,
            foreground = it[1] as Int,
            background = it[2] as Int,
            shape = IconArtworkShape.valueOf(it[3] as String),
            scale = it[4] as Float,
            cornerRadius = it[5] as Float
        )
    }
)

private val iconPalettes = listOf(
    0xFFE7FFF9.toInt() to 0xFF146C63.toInt(),
    0xFFFFF0D6.toInt() to 0xFFA43225.toInt(),
    0xFFE2E9FF.toInt() to 0xFF343E92.toInt(),
    0xFF282119.toInt() to 0xFFFFCE70.toInt(),
    0xFFFFE1EB.toInt() to 0xFF85305B.toInt(),
    0xFFF0FFD6.toInt() to 0xFF38592D.toInt()
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MaterialIconEditorDialog(
    onBack: () -> Unit,
    onIconSaved: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    var loadAttempt by remember { mutableIntStateOf(0) }
    val catalogResult by produceState<Result<MaterialSymbolCatalog>?>(null, loadAttempt) {
        value = null
        value = withContext(Dispatchers.IO) { runCatching { MaterialSymbolCatalog.load(context) } }
    }
    val catalog = catalogResult?.getOrNull()
    var draft by rememberSaveable(stateSaver = artworkSaver) { mutableStateOf(MaterialIconArtwork(0)) }
    var query by rememberSaveable { mutableStateOf("") }
    var style by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var saveFailed by remember { mutableStateOf(false) }
    var editingForeground by remember { mutableStateOf<Boolean?>(null) }
    val selected = catalog?.symbols?.firstOrNull { it.codepoint == draft.codepoint } ?: catalog?.suggested?.first()

    Dialog(
        onDismissRequest = onBack,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !saving,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth().fillMaxHeight(),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(Modifier.fillMaxSize()) {
                TopAppBar(
                    title = { Text(Strings.createLibraryIcon) },
                    navigationIcon = {
                        IconButton(onClick = onBack, enabled = !saving) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, Strings.back)
                        }
                    }
                )

                if (catalog != null && selected != null) {
                    val artwork = draft.copy(codepoint = selected.codepoint)
                    IconArtworkPreviews(artwork, catalog)
                    WtaSegmentedRow(
                        options = listOf(Strings.iconEditorSymbol, Strings.iconEditorStyle),
                        selectedIndex = if (style) 1 else 0,
                        onSelect = {
                            keyboard?.hide()
                            style = it == 1
                        },
                        modifier = Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = 6.dp),
                        enabled = !saving
                    )
                    if (style) {
                        IconArtworkStyle(
                            artwork = artwork,
                            onChange = { draft = it },
                            onColorClick = { editingForeground = it },
                            enabled = !saving,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        MaterialSymbolGrid(
                            catalog = catalog,
                            query = query,
                            selected = selected,
                            onQueryChange = { query = it },
                            onSelect = {
                                keyboard?.hide()
                                draft = artwork.copy(codepoint = it.codepoint)
                            },
                            enabled = !saving,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (saveFailed) {
                        Text(
                            Strings.saveFailed,
                            modifier = Modifier.padding(horizontal = WtaSpacing.RowHorizontal),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FilledTonalButton(
                            enabled = !saving,
                            onClick = {
                                keyboard?.hide()
                                val symbol = catalog.suggested.filterNot { it == selected }.randomOrNull() ?: selected
                                val (foreground, background) = iconPalettes.filterNot {
                                    it.first == artwork.foreground && it.second == artwork.background
                                }.random()
                                draft = artwork.copy(codepoint = symbol.codepoint, foreground = foreground, background = background)
                                query = ""
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.Shuffle, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(Strings.iconEditorRandom)
                        }
                        Button(
                            enabled = !saving,
                            onClick = {
                                keyboard?.hide()
                                saving = true
                                saveFailed = false
                                scope.launch {
                                    try {
                                        val item = withContext(Dispatchers.Default) {
                                            val bitmap = artwork.render(catalog.typeface)
                                            try {
                                                IconLibraryStorage.saveFromBitmap(context, bitmap, selected.name)
                                            } finally {
                                                bitmap.recycle()
                                            }
                                        }
                                        if (item != null) onIconSaved(item.path) else saveFailed = true
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        AppLogger.e("MaterialIconEditor", "Could not render icon", e)
                                        saveFailed = true
                                    } finally {
                                        saving = false
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            if (saving) WtaLoadingIndicator(size = 18.dp) else Text(Strings.iconEditorSave)
                        }
                    }
                } else {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        if (catalogResult == null) {
                            WtaLoadingIndicator(size = 32.dp)
                        } else {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(WtaSpacing.RowHorizontal)
                            ) {
                                Text(Strings.iconEditorLoadFailed, color = MaterialTheme.colorScheme.error)
                                TextButton(onClick = { loadAttempt++ }) { Text(Strings.btnRetry) }
                            }
                        }
                    }
                }
            }
        }
    }

    editingForeground?.let { foreground ->
        val value = if (foreground) draft.foreground else draft.background
        ColorPickerDialog(
            currentColor = colorHex(value),
            onColorSelected = {
                if (it.length == 7 || it.length == 9) {
                    val color = parseColor(it).toArgb()
                    draft = if (foreground) draft.copy(foreground = color) else draft.copy(background = color)
                }
            },
            onDismiss = { editingForeground = null }
        )
    }
}

@Composable
private fun IconArtworkPreviews(artwork: MaterialIconArtwork, catalog: MaterialSymbolCatalog) {
    val (image, plate) = remember(artwork, catalog) {
        val bitmap = artwork.render(catalog.typeface, 144)
        bitmap.asImageBitmap() to Color(ApkTemplate.deriveLauncherBackgroundColor(bitmap))
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(36.dp, Alignment.CenterHorizontally)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Image(
                bitmap = image,
                contentDescription = null,
                modifier = Modifier.size(76.dp).background(MaterialTheme.colorScheme.surfaceContainer)
            )
            Text(Strings.iconEditorOriginal, style = MaterialTheme.typography.labelMedium)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Image(
                bitmap = image,
                contentDescription = null,
                modifier = Modifier.size(76.dp).clip(CircleShape).background(plate)
            )
            Text(Strings.adaptiveAppIcon, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun MaterialSymbolGrid(
    catalog: MaterialSymbolCatalog,
    query: String,
    selected: MaterialSymbol,
    onQueryChange: (String) -> Unit,
    onSelect: (MaterialSymbol) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val symbols = remember(catalog, query) { catalog.search(query) }
    val gridState = rememberLazyGridState()
    Column(modifier.padding(horizontal = WtaSpacing.RowHorizontal)) {
        PremiumTextField(
            value = query,
            onValueChange = onQueryChange,
            enabled = enabled,
            singleLine = true,
            label = { Text(Strings.iconEditorSearch) },
            leadingIcon = { Icon(Icons.Outlined.Search, null) },
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            selected.name.replace('_', ' '),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 8.dp)
        )
        if (symbols.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(Strings.iconEditorNoResults, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LaunchedEffect(query) { gridState.scrollToItem(0) }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(50.dp),
                modifier = Modifier.fillMaxWidth().weight(1f),
                state = gridState,
                contentPadding = PaddingValues(bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(symbols, key = { it.codepoint }) { symbol ->
                    val active = symbol.codepoint == selected.codepoint
                    val outline = remember(catalog, symbol) { MaterialSymbolOutline(catalog.typeface, symbol.codepoint) }
                    val shape = MaterialTheme.shapes.medium
                    val foreground = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                    Canvas(
                        Modifier
                            .height(50.dp)
                            .clip(shape)
                            .background(
                                if (active) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainer
                            )
                            .then(if (active) Modifier.border(1.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
                            .selectable(selected = active, enabled = enabled, role = Role.Button) {
                                onSelect(symbol)
                            }
                            .semantics { contentDescription = symbol.name.replace('_', ' ') }
                    ) {
                        drawIntoCanvas { outline.draw(it.nativeCanvas, size.width, size.height, 0.52f, foreground.toArgb()) }
                    }
                }
            }
        }
    }
}

@Composable
private fun IconArtworkStyle(
    artwork: MaterialIconArtwork,
    onChange: (MaterialIconArtwork) -> Unit,
    onColorClick: (Boolean) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(horizontal = WtaSpacing.RowHorizontal, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        WtaSettingCard {
            Column {
                WtaChoiceRow(
                    title = Strings.iconEditorForeground,
                    value = colorHex(artwork.foreground),
                    enabled = enabled,
                    onClick = { onColorClick(true) }
                )
                WtaSectionDivider()
                WtaChoiceRow(
                    title = Strings.backgroundColor,
                    value = colorHex(artwork.background),
                    enabled = enabled,
                    onClick = { onColorClick(false) }
                )
            }
        }
        Text(Strings.iconEditorShape, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        WtaSegmentedRow(
            options = listOf(Strings.iconEditorCircle, Strings.iconEditorRounded, Strings.iconEditorSquircle),
            selectedIndex = artwork.shape.ordinal,
            onSelect = { onChange(artwork.copy(shape = IconArtworkShape.entries[it])) },
            enabled = enabled
        )
        if (artwork.shape == IconArtworkShape.ROUNDED_SQUARE) {
            IconArtworkSlider(Strings.iconEditorRadius, artwork.cornerRadius, 0f..0.5f, enabled) {
                onChange(artwork.copy(cornerRadius = it))
            }
        }
        IconArtworkSlider(
            Strings.iconEditorScale, artwork.scale, MIN_ICON_SYMBOL_SCALE..MAX_ICON_SYMBOL_SCALE, enabled
        ) { onChange(artwork.copy(scale = it)) }
        Strings.iconEditorSafeArea.ifDescriptionsShown()?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun IconArtworkSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onChange: (Float) -> Unit
) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text("${(value * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            enabled = enabled,
            modifier = Modifier.semantics { contentDescription = label }
        )
    }
}

private fun colorHex(color: Int): String =
    if (android.graphics.Color.alpha(color) == 255) {
        String.format(Locale.ROOT, "#%06X", color and 0xFFFFFF)
    } else {
        String.format(Locale.ROOT, "#%08X", color)
    }
