package com.webtoapp.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.webtoapp.core.apkbuilder.ApkTemplate
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.iconeditor.IconArtworkShape
import com.webtoapp.core.iconeditor.IconBackgroundPainter
import com.webtoapp.core.iconeditor.MAX_ICON_SYMBOL_SCALE
import com.webtoapp.core.iconeditor.MIN_ICON_SYMBOL_SCALE
import com.webtoapp.core.iconeditor.MaterialIconArtwork
import com.webtoapp.core.iconeditor.MaterialSymbol
import com.webtoapp.core.iconeditor.MaterialSymbolCatalog
import com.webtoapp.core.iconeditor.MaterialSymbolOutline
import com.webtoapp.ui.design.WtaButton
import com.webtoapp.ui.design.choiceBorder
import com.webtoapp.ui.design.WtaChoiceRow
import com.webtoapp.ui.design.WtaExpandIn
import com.webtoapp.ui.design.WtaLoadingIndicator
import com.webtoapp.ui.design.WtaSectionDivider
import com.webtoapp.ui.design.WtaSegmentedRow
import com.webtoapp.ui.design.WtaSettingCard
import com.webtoapp.ui.design.WtaShrinkOut
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.design.WtaTab
import com.webtoapp.ui.design.WtaTabRow
import com.webtoapp.ui.design.WtaTextField
import com.webtoapp.ui.design.wtaPressScale
import com.webtoapp.ui.theme.ifDescriptionsShown
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext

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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun MaterialIconEditor(
    onBack: () -> Unit,
    saving: Boolean,
    saveFailed: Boolean,
    onSave: (MaterialIconArtwork, MaterialSymbolCatalog, String) -> Unit
) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    var loadAttempt by remember { mutableIntStateOf(0) }
    val catalogResult by produceState<Result<MaterialSymbolCatalog>?>(null, loadAttempt) {
        value = null
        value = withContext(Dispatchers.IO) { runCatching { MaterialSymbolCatalog.load(context) } }
    }
    val catalog = catalogResult?.getOrNull()
    var draft by rememberSaveable(stateSaver = artworkSaver) { mutableStateOf(MaterialIconArtwork(0)) }
    var query by rememberSaveable { mutableStateOf("") }
    val pager = rememberPagerState { 2 }
    val browse = rememberLazyGridState()
    val term = query.trim()
    val search by produceState<Pair<String, List<MaterialSymbol>>?>(null, catalog, term) {
        value = when {
            catalog == null || term.isEmpty() -> null
            else -> term to withContext(Dispatchers.Default) { catalog.search(term) }
        }
    }
    val results = if (term.isEmpty()) browse else key(term) { rememberLazyGridState() }
    val styleScroll = rememberScrollState()
    var editingForeground by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val selected = remember(catalog, draft.codepoint) {
        catalog?.symbols?.firstOrNull { it.codepoint == draft.codepoint } ?: catalog?.suggested?.first()
    }
    LaunchedEffect(pager.currentPage) {
        if (pager.currentPage == 1) focus.clearFocus()
    }

    Surface(
        modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth().fillMaxHeight(),
        color = MaterialTheme.colorScheme.surface
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val compact = maxHeight < 460.dp
            val showPreview = maxHeight >= 400.dp || pager.settledPage == 1
            val keyboardSearch = maxHeight < 360.dp && pager.currentPage == 0 && WindowInsets.isImeVisible
            Column(Modifier.fillMaxSize()) {
                if (!keyboardSearch) {
                    TopAppBar(
                        title = { Text(Strings.createLibraryIcon) },
                        navigationIcon = {
                            IconButton(onClick = onBack, enabled = !saving) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, Strings.back)
                            }
                        }
                    )
                }

                if (catalog != null && selected != null) {
                    val artwork = draft.copy(codepoint = selected.codepoint)
                    if (!keyboardSearch) {
                        if (showPreview) {
                            IconArtworkPreviews(artwork, catalog, compact)
                        }
                        WtaTabRow(
                            tabs = listOf(WtaTab(Strings.iconEditorSymbol), WtaTab(Strings.iconEditorStyle)),
                            pagerState = pager,
                            modifier = Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = 6.dp)
                        )
                    }
                    HorizontalPager(
                        state = pager,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        flingBehavior = PagerDefaults.flingBehavior(
                            pager, snapAnimationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()
                        )
                    ) { page ->
                        if (page == 0) {
                            MaterialSymbolGrid(
                                catalog = catalog,
                                query = query,
                                gridState = results,
                                matches = if (term.isEmpty()) catalog.symbols else search?.second,
                                searching = term.isNotEmpty() && search?.first != term,
                                selected = selected,
                                onQueryChange = { query = it },
                                onSelect = {
                                    focus.clearFocus()
                                    draft = artwork.copy(codepoint = it.codepoint)
                                },
                                enabled = !saving,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            IconArtworkStyle(
                                artwork = artwork,
                                onChange = { draft = it },
                                onColorClick = { editingForeground = it },
                                enabled = !saving,
                                modifier = Modifier.fillMaxSize().verticalScroll(styleScroll)
                            )
                        }
                    }
                    if (saveFailed) {
                        Text(
                            Strings.saveFailed,
                            modifier = Modifier.padding(horizontal = WtaSpacing.RowHorizontal),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    if (!keyboardSearch) {
                        HorizontalDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            FilledTonalButton(
                                enabled = !saving,
                                onClick = {
                                    focus.clearFocus()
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
                            WtaButton(
                                enabled = !saving,
                                onClick = {
                                    focus.clearFocus()
                                    onSave(artwork, catalog, selected.name)
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                if (saving) WtaLoadingIndicator(size = 18.dp) else Text(Strings.iconEditorSave)
                            }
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
private fun IconArtworkPreviews(artwork: MaterialIconArtwork, catalog: MaterialSymbolCatalog, compact: Boolean) {
    val painter = remember { IconBackgroundPainter() }
    val outline = remember(catalog, artwork.codepoint) { MaterialSymbolOutline(catalog.typeface, artwork.codepoint) }
    val motion = MaterialTheme.motionScheme
    val foreground = animateColorAsState(Color(artwork.foreground), motion.fastEffectsSpec(), label = "iconForeground")
    val background = animateColorAsState(Color(artwork.background), motion.fastEffectsSpec(), label = "iconBackground")
    val circle = animateFloatAsState(
        if (artwork.shape == IconArtworkShape.CIRCLE) 1f else 0f,
        motion.fastSpatialSpec(),
        label = "iconRoundness"
    )
    val plate = rememberLauncherPlate(artwork)
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(36.dp, Alignment.CenterHorizontally)
    ) {
        repeat(2) { index ->
            val adaptive = index == 1
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val container = if (adaptive) Modifier.clip(CircleShape).background(plate)
                    else Modifier.background(MaterialTheme.colorScheme.surfaceContainer)
                Crossfade(
                    targetState = artwork.shape == IconArtworkShape.SQUIRCLE,
                    modifier = Modifier.size(if (compact) 44.dp else 76.dp).then(container),
                    animationSpec = motion.fastEffectsSpec(),
                    label = "iconContour"
                ) { squircle ->
                    Canvas(Modifier.fillMaxSize()) {
                        drawIntoCanvas {
                            val radius = artwork.cornerRadius + (0.5f - artwork.cornerRadius) * circle.value
                            val shape = if (squircle) IconArtworkShape.SQUIRCLE else IconArtworkShape.ROUNDED_SQUARE
                            painter.draw(it.nativeCanvas, size.minDimension, shape, radius, background.value.toArgb())
                            outline.draw(it.nativeCanvas, size.width, size.height, artwork.scale, foreground.value.toArgb())
                        }
                    }
                }
                if (!compact) {
                    Text(
                        if (adaptive) Strings.adaptiveAppIcon else Strings.iconEditorOriginal,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun rememberLauncherPlate(artwork: MaterialIconArtwork): Color {
    val current by rememberUpdatedState(artwork)
    val plate by produceState(Color(artwork.background)) {
        withContext(Dispatchers.Default) {
            val bitmap = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bitmap)
            val painter = IconBackgroundPainter()
            try {
                snapshotFlow { Triple(current.shape, current.cornerRadius, current.background) }
                    .conflate()
                    .collect { (shape, radius, color) ->
                        bitmap.eraseColor(android.graphics.Color.TRANSPARENT)
                        painter.draw(canvas, bitmap.width.toFloat(), shape, radius, color)
                        value = Color(ApkTemplate.deriveLauncherBackgroundColor(bitmap))
                    }
            } finally {
                bitmap.recycle()
            }
        }
    }
    return plate
}

@Composable
private fun MaterialSymbolGrid(
    catalog: MaterialSymbolCatalog,
    query: String,
    gridState: LazyGridState,
    matches: List<MaterialSymbol>?,
    searching: Boolean,
    selected: MaterialSymbol,
    onQueryChange: (String) -> Unit,
    onSelect: (MaterialSymbol) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val focus = LocalFocusManager.current
    Column(modifier.padding(horizontal = WtaSpacing.RowHorizontal)) {
        WtaTextField(
            value = query,
            onValueChange = onQueryChange,
            enabled = enabled,
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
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
        if (matches == null || (matches.isEmpty() && searching)) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                WtaLoadingIndicator()
            }
        } else if (matches.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(Strings.iconEditorNoResults, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(50.dp),
                modifier = Modifier.fillMaxWidth().weight(1f),
                state = gridState,
                contentPadding = PaddingValues(bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(matches, key = { it.codepoint }) { symbol ->
                    val active = symbol.codepoint == selected.codepoint
                    val outline = remember(catalog, symbol) { MaterialSymbolOutline(catalog.typeface, symbol.codepoint) }
                    val shape = MaterialTheme.shapes.medium
                    val interaction = remember { MutableInteractionSource() }
                    val colors = MaterialTheme.colorScheme
                    val motion = MaterialTheme.motionScheme
                    val foreground = animateColorAsState(
                        if (active) colors.onPrimaryContainer else colors.onSurface,
                        motion.fastEffectsSpec(), label = "symbolTint"
                    )
                    val container by animateColorAsState(
                        if (active) colors.primaryContainer else colors.surfaceContainer,
                        motion.fastEffectsSpec(), label = "symbolBackground"
                    )
                    Canvas(
                        Modifier
                            .height(50.dp)
                            .wtaPressScale(interaction, 0.92f)
                            .clip(shape)
                            .background(container)
                            .border(colors.choiceBorder(active, enabled && !searching), shape)
                            .selectable(
                                selected = active,
                                enabled = enabled && !searching,
                                role = Role.RadioButton,
                                interactionSource = interaction,
                                indication = ripple()
                            ) { onSelect(symbol) }
                            .semantics { contentDescription = symbol.name.replace('_', ' ') }
                    ) {
                        drawIntoCanvas { outline.draw(it.nativeCanvas, size.width, size.height, 0.52f, foreground.value.toArgb()) }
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
        modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = 8.dp),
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
        AnimatedVisibility(
            visible = artwork.shape == IconArtworkShape.ROUNDED_SQUARE,
            enter = WtaExpandIn,
            exit = WtaShrinkOut
        ) {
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
