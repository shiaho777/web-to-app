package com.webtoapp.ui.components

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.animateContentSize
import com.webtoapp.ui.design.*
import com.webtoapp.R
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.border
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.FloatingBorderStyle
import com.webtoapp.data.model.FloatingWindowAspectRatioMode
import com.webtoapp.data.model.FloatingWindowConfig
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.util.IconStorage
import java.io.File
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.window.DialogProperties
import com.webtoapp.core.floatingwindow.WindowHeader
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FloatingWindowConfigCard(
    config: FloatingWindowConfig,
    onConfigChange: (FloatingWindowConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val aspectRatioMode = if (!config.lockAspectRatio && config.aspectRatioMode == FloatingWindowAspectRatioMode.SCREEN) {
        FloatingWindowAspectRatioMode.FREE
    } else {
        config.aspectRatioMode
    }
    val iconPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        val oldPath = config.minimizedIconPath
        IconStorage.saveIconFromUri(context, uri)?.let { path ->
            if (oldPath != path) {
                IconStorage.deleteIcon(oldPath)
            }
            onConfigChange(config.copy(minimizedIconPath = path))
        }
    }

    var preview by remember { mutableStateOf(false) }
    if (preview) WindowDemo(config, aspectRatioMode) { preview = false }
    val tabs = listOf(Strings.fwSectionSize, Strings.fwSectionAppearance, Strings.fwSectionBehavior)
    val reveal = LocalWtaSettingReveal.current
    var page by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(reveal) {
        val index = tabs.indexOfFirst { reveal?.contains(it) == true }
        if (index >= 0) page = index
    }

    WtaSettingCard(modifier = modifier) {
        WtaToggleRow(
            icon = Icons.Outlined.PictureInPicture,
            title = Strings.floatingWindowTitle,
            checked = config.enabled,
            onCheckedChange = { onConfigChange(config.copy(enabled = it)) }
        )

        AnimatedVisibility(
            visible = wtaSettingChildrenVisible(Strings.floatingWindowTitle, config.enabled),
            enter = CardExpandTransition,
            exit = CardCollapseTransition
        ) {
            Column(Modifier.animateContentSize(MaterialTheme.motionScheme.fastSpatialSpec()).wtaPageChange(page, page)) {
                Column(
                    Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap),
                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
                ) {
                    Box(Modifier.wtaSettingAnchor(tabs[page])) {
                        WtaAdaptiveChoices(tabs, page, true) { page = it }
                    }
                    if (page != 2) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
                        ) {
                            WindowPreview(config, aspectRatioMode) { preview = true }
                            Column(Modifier.weight(1f)) {
                                if (page == 0) {
                                    WindowSlider(Strings.fwWidthLabel, config.widthPercent, 30..100, 13) {
                                        onConfigChange(config.copy(widthPercent = it, windowSizePercent = it))
                                    }
                                    val free = aspectRatioMode == FloatingWindowAspectRatioMode.FREE
                                    WtaReveal(free || wtaSettingRequested(Strings.fwHeightLabel)) {
                                        WindowSlider(Strings.fwHeightLabel, config.heightPercent, 30..100, 13, enabled = free) {
                                            onConfigChange(config.copy(heightPercent = it))
                                        }
                                    }
                                } else {
                                    WindowSlider(Strings.floatingWindowOpacity, config.opacity, 30..100, 6) {
                                        onConfigChange(config.copy(opacity = it))
                                    }
                                    WindowSlider(Strings.fwCornerRadius, config.cornerRadius, 0..32, 7, " dp") {
                                        onConfigChange(config.copy(cornerRadius = it))
                                    }
                                }
                            }
                        }
                    }
                    if (page == 2) {
                        TextButton(onClick = { preview = true }, modifier = Modifier.align(Alignment.End).wtaSettingAnchor(Strings.preview)) {
                            Icon(Icons.Outlined.OpenInFull, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(Strings.announcementSample)
                        }
                    }
                    when (page) {
                        0 -> {
                            val ratios = listOf(
                                FloatingWindowAspectRatioMode.FREE to Strings.fwAspectFree,
                                FloatingWindowAspectRatioMode.SCREEN to Strings.fwAspectScreen,
                                FloatingWindowAspectRatioMode.CUSTOM to Strings.fwAspectCustom,
                                FloatingWindowAspectRatioMode.RATIO_16_9 to "16:9",
                                FloatingWindowAspectRatioMode.RATIO_9_16 to "9:16",
                                FloatingWindowAspectRatioMode.RATIO_4_3 to "4:3",
                                FloatingWindowAspectRatioMode.SQUARE to "1:1"
                            )
                            Column(Modifier.wtaSettingAnchor(Strings.fwAspectRatio)) {
                                Text(Strings.fwAspectRatio, style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                                    ratios.forEach { (mode, label) ->
                                        WtaChip(selected = aspectRatioMode == mode, label = label, onClick = {
                                            onConfigChange(config.copy(aspectRatioMode = mode,
                                                lockAspectRatio = mode != FloatingWindowAspectRatioMode.FREE))
                                        })
                                    }
                                }
                            }
                            val custom = aspectRatioMode == FloatingWindowAspectRatioMode.CUSTOM
                            WtaReveal(custom || wtaSettingRequested(Strings.fwAspectWidth) || wtaSettingRequested(Strings.fwAspectHeight)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
                                    Column(Modifier.weight(1f)) {
                                        WindowSlider(Strings.fwAspectWidth, config.customAspectRatioWidth, 1..32, 30, "", custom) {
                                            onConfigChange(config.copy(customAspectRatioWidth = it))
                                        }
                                    }
                                    Column(Modifier.weight(1f)) {
                                        WindowSlider(Strings.fwAspectHeight, config.customAspectRatioHeight, 1..32, 30, "", custom) {
                                            onConfigChange(config.copy(customAspectRatioHeight = it))
                                        }
                                    }
                                }
                            }
                        }
                        1 -> {
                            WtaLabeledChoices(
                                Strings.fwBorderStyle,
                                listOf(Strings.fwBorderNone, Strings.fwBorderSubtle, Strings.fwBorderGlow, Strings.fwBorderAccent),
                                config.borderStyle.ordinal
                            ) { onConfigChange(config.copy(borderStyle = FloatingBorderStyle.entries[it])) }
                            FloatingWindowMinimizedIconPicker(
                                iconPath = config.minimizedIconPath,
                                onSelect = { iconPickerLauncher.launch("image/*") },
                                onClear = {
                                    IconStorage.deleteIcon(config.minimizedIconPath)
                                    onConfigChange(config.copy(minimizedIconPath = null))
                                }
                            )
                            WindowSlider(Strings.fwMinimizedIconSize, config.minimizedIconSizePercent, 50..100, 4) {
                                onConfigChange(config.copy(minimizedIconSizePercent = it))
                            }
                            WtaOptionGrid(listOf(
                                WtaOption(Strings.fwMinimizedIconEdgeDocking, config.minimizedIconEdgeDocking) {
                                    onConfigChange(config.copy(minimizedIconEdgeDocking = it))
                                }
                            ), 1)
                        }
                        2 -> WtaOptionGrid(
                            listOf(
                                WtaOption(Strings.floatingWindowShowTitleBar, config.showTitleBar) {
                                    onConfigChange(config.copy(showTitleBar = it))
                                },
                                WtaOption(Strings.fwAutoHideTitleBar, config.autoHideTitleBar, enabled = config.showTitleBar) {
                                    onConfigChange(config.copy(autoHideTitleBar = it))
                                },
                                WtaOption(Strings.fwEdgeSnapping, config.edgeSnapping) {
                                    onConfigChange(config.copy(edgeSnapping = it))
                                },
                                WtaOption(Strings.fwResizeHandle, config.showResizeHandle) {
                                    onConfigChange(config.copy(showResizeHandle = it))
                                },
                                WtaOption(Strings.floatingWindowStartMinimized, config.startMinimized) {
                                    onConfigChange(config.copy(startMinimized = it))
                                },
                                WtaOption(Strings.floatingWindowRememberPosition, config.rememberPosition) {
                                    onConfigChange(config.copy(rememberPosition = it))
                                },
                                WtaOption(Strings.fwLockPosition, config.lockPosition) {
                                    onConfigChange(config.copy(lockPosition = it))
                                }
                            ), 2
                        )
                    }
                }
            }
        }
    }
}

private fun windowDimensions(config: FloatingWindowConfig, mode: FloatingWindowAspectRatioMode,
    screenWidth: androidx.compose.ui.unit.Dp, screenHeight: androidx.compose.ui.unit.Dp
): Pair<androidx.compose.ui.unit.Dp, androidx.compose.ui.unit.Dp> {
    val fraction = config.widthPercent.coerceIn(30, 100) / 100f
    val width = screenWidth * fraction
    val height = when (mode) {
        FloatingWindowAspectRatioMode.FREE -> screenHeight * (config.heightPercent.coerceIn(30, 100) / 100f)
        FloatingWindowAspectRatioMode.SCREEN -> screenHeight * fraction
        FloatingWindowAspectRatioMode.RATIO_16_9 -> width * (9f / 16f)
        FloatingWindowAspectRatioMode.RATIO_9_16 -> width * (16f / 9f)
        FloatingWindowAspectRatioMode.RATIO_4_3 -> width * 0.75f
        FloatingWindowAspectRatioMode.SQUARE -> width
        FloatingWindowAspectRatioMode.CUSTOM -> width * config.customAspectRatioHeight.coerceIn(1, 32) /
            config.customAspectRatioWidth.coerceIn(1, 32)
    }
    val scale = minOf(1f, screenHeight / height)
    return width * scale to height * scale
}

@Composable
private fun FloatingWindowConfig.edgeColor() = when (borderStyle) {
    FloatingBorderStyle.NONE -> Color.Transparent
    FloatingBorderStyle.SUBTLE -> MaterialTheme.colorScheme.outlineVariant
    FloatingBorderStyle.GLOW -> MaterialTheme.colorScheme.primaryContainer
    FloatingBorderStyle.ACCENT -> MaterialTheme.colorScheme.primary
}

@Composable
private fun WindowPreview(config: FloatingWindowConfig, mode: FloatingWindowAspectRatioMode, open: () -> Unit) {
    val screen = LocalConfiguration.current
    val ratio = screen.screenWidthDp.coerceAtLeast(1).toFloat() / screen.screenHeightDp.coerceAtLeast(1)
    val colors = MaterialTheme.colorScheme
    val screenWidth = 98.dp * ratio.coerceAtMost(.82f)
    val (width, height) = windowDimensions(config, mode, screenWidth, 98.dp)
    val shape = RoundedCornerShape((config.cornerRadius * .19f).dp)
    Surface(
        onClick = open, modifier = Modifier.width(100.dp).wtaSettingAnchor(Strings.preview),
        shape = MaterialTheme.shapes.large, color = colors.surfaceContainerLowest
    ) {
        Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(screenWidth, 98.dp).background(colors.surfaceContainerHighest, MaterialTheme.shapes.small),
                contentAlignment = Alignment.Center) {
                Box(Modifier.size(width, height).alpha(config.opacity.coerceIn(30, 100) / 100f)
                    .clip(shape).background(colors.surfaceContainerLowest).border(1.dp, config.edgeColor(), shape), Alignment.Center) {
                    if (config.showTitleBar) {
                        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(6.dp).background(colors.primaryContainer))
                    }
                    Icon(Icons.Outlined.OpenInFull, null, Modifier.size(14.dp), tint = colors.primary)
                }
            }
            Text(Strings.preview, style = MaterialTheme.typography.labelLarge, color = colors.primary)
        }
    }
}

@Composable
private fun WindowDemo(config: FloatingWindowConfig, mode: FloatingWindowAspectRatioMode, close: () -> Unit) {
    var mini by remember { mutableStateOf(config.startMinimized) }
    var full by remember { mutableStateOf(false) }
    var second by remember { mutableStateOf(false) }
    WtaWindowDialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (!full) {
                TextButton(onClick = close, modifier = Modifier.padding(top = 4.dp),
                    colors = ButtonDefaults.textButtonColors(containerColor = MaterialTheme.colorScheme.surfaceContainer, contentColor = MaterialTheme.colorScheme.primary)) {
                    Text(Strings.announcementSample)
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.Outlined.Close, Strings.close, Modifier.size(17.dp))
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                val dimensions = windowDimensions(config, mode, maxWidth, maxHeight)
                if (mini) {
                    FilledIconButton(onClick = { mini = false },
                        modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp)
                            .size((56 * config.minimizedIconSizePercent / 100).dp),
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.primary)) {
                        val path = config.minimizedIconPath
                        if (path == null) Icon(Icons.Outlined.OpenInFull, Strings.floatingWindowRestoreWindow, tint = MaterialTheme.colorScheme.onPrimary)
                        else AsyncImage(path, Strings.floatingWindowRestoreWindow, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                } else {
                    val shape = RoundedCornerShape(if (full) 0.dp else config.cornerRadius.dp)
                    val size = if (full) Modifier.fillMaxSize() else Modifier.size(dimensions.first, dimensions.second.coerceAtLeast(92.dp))
                    Box(size.alpha(config.opacity.coerceIn(30, 100) / 100f).shadow(18.dp, shape).clip(shape)
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                        .then(if (config.borderStyle == FloatingBorderStyle.NONE) Modifier else Modifier.border(1.dp, config.edgeColor(), shape).padding(1.dp))) {
                        Column {
                            if (config.showTitleBar) {
                                val tones = MaterialTheme.colorScheme
                                androidx.compose.runtime.key(tones) {
                                    AndroidView(factory = { context ->
                                        WindowHeader(context, "WebToApp", { second = false }, { second = true },
                                            { full = false; mini = true }, { full = !full }, close, tones)
                                    }, modifier = Modifier.fillMaxWidth().height(46.dp), update = { bar ->
                                        bar.back.isEnabled = second
                                        bar.back.alpha = if (second) 1f else .35f
                                        bar.forward.isEnabled = !second
                                        bar.forward.alpha = if (second) .35f else 1f
                                        bar.fullscreen.setImageResource(if (full) R.drawable.ic_window_restore else R.drawable.ic_window_full)
                                        bar.fullscreen.contentDescription = if (full) Strings.floatingWindowExitFullscreen else Strings.floatingWindowEnterFullscreen
                                        bar.requestLayout()
                                    })
                                }
                            } else if (!config.lockPosition) {
                                Box(Modifier.fillMaxWidth().height(22.dp).background(MaterialTheme.colorScheme.surfaceContainer), Alignment.Center) {
                                    Box(Modifier.size(40.dp, 4.dp).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(.65f), CircleShape))
                                }
                            }
                            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(if (second) Strings.playerSampleTitle else Strings.announcementWelcome,
                                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface)
                                    Text(if (second) Strings.playerSampleLine + "\n" + Strings.playerSampleNext else Strings.announcementWelcomeText,
                                        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    FilledTonalButton(onClick = { second = !second }) {
                                        Text(if (second) Strings.goBack else Strings.viewDetails)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingWindowMinimizedIconPicker(
    iconPath: String?,
    onSelect: () -> Unit,
    onClear: () -> Unit
) {
    val context = LocalContext.current
    val hasIcon = !iconPath.isNullOrBlank() && File(iconPath).exists()

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(WtaRadius.Card))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable { onSelect() }
        ) {
            if (hasIcon) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(File(iconPath!!))
                        .crossfade(true)
                        .build(),
                    contentDescription = Strings.fwMinimizedIcon,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Outlined.Language,
                        contentDescription = Strings.fwDefaultMinimizedIcon,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = Strings.fwMinimizedIcon,
                modifier = Modifier.wtaSettingAnchor(Strings.fwMinimizedIcon),
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = if (hasIcon) Strings.fwCustomMinimizedIcon else Strings.fwDefaultMinimizedIcon,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(onClick = onSelect, modifier = Modifier.wtaSettingAnchor(Strings.fwSelectMinimizedIcon)) {
            Icon(Icons.Outlined.AddPhotoAlternate, Strings.fwSelectMinimizedIcon, tint = MaterialTheme.colorScheme.primary)
        }
        if (hasIcon) IconButton(onClick = onClear, modifier = Modifier.wtaSettingAnchor(Strings.fwClearMinimizedIcon)) {
            Icon(Icons.Outlined.DeleteOutline, Strings.fwClearMinimizedIcon, tint = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun WindowSlider(
    title: String,
    value: Int,
    range: IntRange,
    steps: Int,
    suffix: String = "%",
    enabled: Boolean = true,
    change: (Int) -> Unit
) {
    WtaFineSlider(title, value, range, Modifier.wtaSettingAnchor(title),
        step = (range.last - range.first) / (steps + 1), enabled = enabled,
        display = "$value$suffix", onChange = change)
}
