package com.webtoapp.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.shell.MultiWebShellConfig
import com.webtoapp.core.shell.MultiWebSiteShellConfig
import com.webtoapp.data.model.MultiWebAppearance
import com.webtoapp.data.model.MultiWebPicture
import com.webtoapp.data.model.MultiWebSite
import com.webtoapp.ui.components.ColorPickerDialog
import com.webtoapp.ui.design.*
import com.webtoapp.ui.shared.parseBandColor
import com.webtoapp.ui.shell.*
import java.io.File

internal fun MultiWebSite.presentationSite() = MultiWebSiteShellConfig(
    id = id, name = name, url = url, iconEmoji = iconEmoji, faviconUrl = faviconUrl,
    category = category, artwork = artwork, themeColor = themeColor
)

internal fun linkedSiteIcon(path: String?): MultiWebPicture? {
    if (path.isNullOrBlank()) return null
    val uri = Uri.parse(path)
    val source = when (uri.scheme) {
        null -> File(path).takeIf(File::isFile)?.let(Uri::fromFile)
        "file", "content", "android.resource" -> uri
        else -> null
    } ?: return null
    return MultiWebPicture(pickedUri = source.toString())
}

@Composable
internal fun MultiWebPictureField(
    title: String, picture: MultiWebPicture?, square: Boolean = false,
    onChange: (MultiWebPicture?) -> Unit
) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) onChange(MultiWebPicture(pickedUri = uri.toString()))
    }
    WtaChoiceRow(title, if (picture == null) Strings.selectImage else Strings.changeImage,
        icon = Icons.Outlined.Image) { picker.launch("image/*") }
    if (picture != null) {
        Column(Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MultiWebImage(picture, Modifier.weight(1f).height(if (square) 64.dp else 92.dp)
                    .clip(MaterialTheme.shapes.medium).then(if (square) Modifier.wrapContentWidth().size(64.dp) else Modifier))
                IconButton(onClick = { onChange(null) }) { Icon(Icons.Outlined.Delete, Strings.remove) }
            }
            CropPosition(Strings.multiWebFocusX, picture.focusX) { onChange(picture.copy(focusX = it)) }
            CropPosition(Strings.multiWebFocusY, picture.focusY) { onChange(picture.copy(focusY = it)) }
        }
    }
}

@Composable
private fun CropPosition(label: String, value: Float, onChange: (Float) -> Unit) {
    Text(label, style = MaterialTheme.typography.labelMedium)
    Slider(value, onChange, modifier = Modifier.semantics { contentDescription = label })
}

@Composable
internal fun MultiWebColorField(title: String, value: String, onChange: (String) -> Unit) {
    var picker by rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        WtaChoiceRow(title, value.ifBlank { Strings.defaultLabel }, Modifier.weight(1f),
            icon = Icons.Outlined.Palette) { picker = true }
        if (value.isNotBlank()) IconButton(onClick = { onChange("") }) {
            Icon(Icons.Outlined.Clear, Strings.remove)
        }
    }
    if (picker) ColorPickerDialog(value.takeIf(String::isNotBlank), { onChange(it); picker = false }, { picker = false })
}

@Composable
internal fun MultiWebBackgroundFields(style: MultiWebAppearance, onChange: (MultiWebAppearance) -> Unit) {
    MultiWebColorField(Strings.backgroundColor, style.backgroundColor) { onChange(style.copy(backgroundColor = it)) }
    MultiWebPictureField(Strings.multiWebBackground, style.background) { onChange(style.copy(background = it)) }
}

@Composable
internal fun MultiWebLayoutPreview(appName: String, config: MultiWebShellConfig) {
    val sites = config.sites
    var landscape by rememberSaveable { mutableStateOf(false) }
    var selectedId by remember(config.displayMode) { mutableStateOf<String?>(null) }
    val selected = sites.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)
    var savedIds by remember { mutableStateOf(emptySet<String>()) }
    fun toggleSaved(id: String) { savedIds = if (id in savedIds) savedIds - id else savedIds + id }
    var detail by remember(config.displayMode, sites) { mutableStateOf(false) }
    WtaSettingCard {
        WtaToggleRow(Strings.multiWebLandscapePreview, landscape, { landscape = it })
        Box(Modifier.fillMaxWidth().padding(WtaSpacing.RowHorizontal), contentAlignment = Alignment.Center) {
            OutlinedCard(Modifier.widthIn(max = if (landscape) 512.dp else 240.dp).fillMaxWidth()
                .aspectRatio(if (landscape) 1.65f else 0.78f)) {
                CompositionLocalProvider(LocalMultiWebStyle provides config) {
                    if (sites.isEmpty()) {
                        MultiWebBackdrop(Modifier.fillMaxSize()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(Strings.multiWebNoSites) }
                        }
                    } else {
                        val site = sites[selected]
                        val open: (MultiWebSiteShellConfig) -> Unit = { selectedId = it.id; detail = true }
                        val page: @Composable ColumnScope.() -> Unit = {
                            Box(Modifier.fillMaxWidth().weight(1f).padding(12.dp), contentAlignment = Alignment.Center) {
                                Text(site.name.ifBlank { extractDomain(site.url) }, maxLines = 2,
                                    overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                            }
                        }
                        Column(Modifier.fillMaxSize()) {
                            when {
                                detail -> {
                                    IconButton(onClick = { detail = false }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, Strings.back) }
                                    page()
                                }
                                config.displayMode == "CARDS" -> CardsHomeGrid(sites, appName, config.showSiteIcons,
                                    config.cardColumns, config.cardAspectRatio, applyInsets = false, onSiteClicked = open)
                                config.displayMode == "DRAWER" -> Box(Modifier.fillMaxSize()) {
                                    val style = config.appearance ?: MultiWebAppearance()
                                    MultiWebBackdrop(Modifier.align(if (style.drawerEnd) Alignment.CenterEnd else Alignment.CenterStart)
                                        .fillMaxHeight().fillMaxWidth(if (style.drawerWidth == 0) .82f else (style.drawerWidth / 420f).coerceIn(.45f, 1f))) {
                                        LazyColumn {
                                            val columns = config.drawerColumns.coerceIn(1, MULTI_WEB_MAX_DRAWER_COLUMNS)
                                            items((sites.size + columns - 1) / columns) { row ->
                                                Row {
                                                    repeat(columns) { col ->
                                                        val entry = sites.getOrNull(row * columns + col)
                                                        if (entry == null) Spacer(Modifier.weight(1f))
                                                        else if (columns == 1) DrawerSiteItem(entry, entry == site, entry.id in savedIds, { open(entry) }, { toggleSaved(entry.id) })
                                                        else DrawerSiteTile(entry, entry == site, entry.id in savedIds, { open(entry) }, { toggleSaved(entry.id) }, Modifier.weight(1f))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                config.displayMode == "FEED" -> MultiWebBackdrop(Modifier.fillMaxSize()) {
                                    LazyColumn(contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(sites.size) { index ->
                                            val entry = sites[index]
                                            FeedItemCard(FeedItem(Strings.preview, entry.url, entry.name, entry.iconEmoji, entry.url, entry.id),
                                                entry) { open(entry) }
                                        }
                                    }
                                }
                                else -> {
                                    val top = config.displayMode == "TOP_TABS"
                                    val style = config.appearance ?: MultiWebAppearance()
                                    val surface = MaterialTheme.colorScheme.surface
                                    val color = when (style.backgroundMode(top)) {
                                        "CUSTOM" -> style.backgroundColor
                                        "PAGE" -> site.themeColor
                                        else -> null
                                    }
                                    val state = rememberLazyListState()
                                    LaunchedEffect(selected) { state.animateScrollToItem(selected) }
                                    val step: (Int) -> Unit = { delta ->
                                        val next = selected + delta
                                        if (next in sites.indices || style.loopTabs) selectedId = sites[next.mod(sites.size)].id
                                    }
                                    val strip: @Composable () -> Unit = {
                                        MultiWebTabStrip(sites, selected, state, config.showSiteIcons, top,
                                            parseBandColor(color)?.compositeOver(surface) ?: surface, applyInsets = false,
                                            onSwipe = if (style.canSwipe(top) && style.swipeArea == "BAR") step else null
                                        ) { selectedId = sites[it].id }
                                    }
                                    if (top) strip()
                                    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
                                    val drag = if (style.canSwipe(top) && style.swipeArea != "BAR") {
                                        Modifier.observeSiteDrag(edgesOnly = style.swipeArea == "EDGE") { step(if (rtl) it else -it) }
                                    } else Modifier
                                    Column(Modifier.weight(1f).then(drag)) { page() }
                                    if (!top) strip()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
