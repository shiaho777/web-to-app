package com.webtoapp.ui.components

import com.webtoapp.ui.theme.LocalShowDescriptions
import kotlin.math.roundToInt
import com.webtoapp.ui.design.WtaFineSlider
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.StatusBarBackgroundType
import com.webtoapp.data.model.StatusBarColorMode
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.ui.design.WtaButton
import com.webtoapp.ui.design.WtaButtonVariant
import com.webtoapp.ui.design.WtaChip
import com.webtoapp.ui.design.WtaRadius
import com.webtoapp.ui.design.WtaSettingRow
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.shared.resolveStatusBarAppearance
import com.webtoapp.ui.appearance.LocalSchemes
import com.webtoapp.ui.theme.LocalIsDarkTheme

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StatusBarConfigCard(
    config: WebViewConfig,
    onConfigChange: (WebViewConfig) -> Unit,
    modifier: Modifier = Modifier,
    previewDark: Boolean = LocalIsDarkTheme.current
) {
    val density = LocalDensity.current

    val topInsetPx = WindowInsets.statusBars.getTop(density)
    val systemStatusBarHeight = if (topInsetPx > 0) {
        with(density) { topInsetPx.toDp().value.toInt() }
    } else {
        24
    }

    val currentHeightDp = when {
        config.statusBarHeightDp >= 0 -> config.statusBarHeightDp
        else -> systemStatusBarHeight
    }

    var pendingImageUri by remember { mutableStateOf<Uri?>(null) }
    var showCropper by remember { mutableStateOf(false) }
    var showColorPicker by remember { mutableStateOf(false) }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            pendingImageUri = it
            showCropper = true
        }
    }

    if (showColorPicker) {
        ColorPickerDialog(
            currentColor = config.statusBarColor,
            onColorSelected = { color ->
                onConfigChange(config.copy(
                    statusBarColorMode = StatusBarColorMode.CUSTOM,
                    statusBarBackgroundType = StatusBarBackgroundType.COLOR,
                    statusBarColor = color
                ))
            },
            onDismiss = { showColorPicker = false }
        )
    }

    if (showCropper && pendingImageUri != null) {
        StatusBarImageCropper(
            imageUri = pendingImageUri!!,
            statusBarHeightDp = currentHeightDp,
            onCropComplete = { croppedPath ->
                onConfigChange(config.copy(
                    statusBarBackgroundType = StatusBarBackgroundType.IMAGE,
                    statusBarBackgroundImage = croppedPath
                ))
                showCropper = false
                pendingImageUri = null
            },
            onDismiss = {
                showCropper = false
                pendingImageUri = null
            }
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.SectionGap)
    ) {
        StatusBarPreviewBox(
            previewDark = previewDark,
            heightDp = currentHeightDp,
            colorMode = config.statusBarColorMode,
            backgroundType = config.statusBarBackgroundType,
            backgroundColor = config.statusBarColor,
            backgroundImage = config.statusBarBackgroundImage,
            alpha = config.statusBarBackgroundAlpha,
            darkIcons = config.statusBarDarkIcons
        )

        HeightSlider(
            currentHeight = currentHeightDp,
            systemDefaultHeight = systemStatusBarHeight,
            onHeightChange = { onConfigChange(config.copy(statusBarHeightDp = it)) }
        )

        Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
            GroupLabel(Strings.backgroundType)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
            ) {
                WtaChip(
                    selected = config.statusBarBackgroundType == StatusBarBackgroundType.COLOR,
                    onClick = { onConfigChange(config.copy(statusBarBackgroundType = StatusBarBackgroundType.COLOR)) },
                    label = Strings.solidColor,
                    modifier = Modifier.weight(1f),
                    leadingIcon = Icons.Default.Palette,
                    showSelectedCheck = false
                )
                WtaChip(
                    selected = config.statusBarBackgroundType == StatusBarBackgroundType.IMAGE,
                    onClick = { onConfigChange(config.copy(statusBarBackgroundType = StatusBarBackgroundType.IMAGE)) },
                    label = Strings.image,
                    modifier = Modifier.weight(1f),
                    leadingIcon = Icons.Default.Image,
                    showSelectedCheck = false
                )
            }
        }

        when (config.statusBarBackgroundType) {
            StatusBarBackgroundType.COLOR -> {
                Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                    GroupLabel(Strings.backgroundColor)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small),
                        verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                    ) {
                        WtaChip(
                            selected = config.statusBarColorMode == StatusBarColorMode.TRANSPARENT,
                            onClick = { onConfigChange(config.copy(statusBarColorMode = StatusBarColorMode.TRANSPARENT)) },
                            label = Strings.transparent,
                            showSelectedCheck = false
                        )
                        WtaChip(
                            selected = config.statusBarColorMode == StatusBarColorMode.THEME,
                            onClick = { onConfigChange(config.copy(statusBarColorMode = StatusBarColorMode.THEME)) },
                            label = Strings.tagTheme,
                            showSelectedCheck = false
                        )
                        WtaChip(
                            selected = config.statusBarColorMode == StatusBarColorMode.PAGE_TOP,
                            onClick = { onConfigChange(config.copy(statusBarColorMode = StatusBarColorMode.PAGE_TOP)) },
                            label = Strings.followPageTop,
                            showSelectedCheck = false
                        )
                        WtaChip(
                            selected = config.statusBarColorMode == StatusBarColorMode.CUSTOM,
                            onClick = { onConfigChange(config.copy(statusBarColorMode = StatusBarColorMode.CUSTOM)) },
                            label = Strings.backgroundColor,
                            showSelectedCheck = false
                        )
                    }

                    if (config.statusBarColorMode == StatusBarColorMode.CUSTOM) {
                        ColorSelectionRow(currentColor = config.statusBarColor, onColorClick = { showColorPicker = true })
                    }
                }
            }
            StatusBarBackgroundType.IMAGE -> {
                ImageSelectionRow(
                    currentImagePath = config.statusBarBackgroundImage,
                    onSelectImage = { imagePickerLauncher.launch("image/*") },
                    onClearImage = { onConfigChange(config.copy(statusBarBackgroundImage = null, statusBarBackgroundType = StatusBarBackgroundType.COLOR)) }
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
            GroupLabel(Strings.statusBarIconsLabel)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
            ) {
                WtaChip(
                    selected = config.statusBarDarkIcons == null,
                    onClick = { onConfigChange(config.copy(statusBarDarkIcons = null)) },
                    label = Strings.statusBarIconsAuto,
                    modifier = Modifier.weight(1f),
                    showSelectedCheck = false
                )
                WtaChip(
                    selected = config.statusBarDarkIcons == true,
                    onClick = { onConfigChange(config.copy(statusBarDarkIcons = true)) },
                    label = Strings.statusBarIconsDark,
                    modifier = Modifier.weight(1f),
                    showSelectedCheck = false
                )
                WtaChip(
                    selected = config.statusBarDarkIcons == false,
                    onClick = { onConfigChange(config.copy(statusBarDarkIcons = false)) },
                    label = Strings.statusBarIconsLight,
                    modifier = Modifier.weight(1f),
                    showSelectedCheck = false
                )
            }
        }

        AlphaSlider(alpha = config.statusBarBackgroundAlpha, onAlphaChange = { onConfigChange(config.copy(statusBarBackgroundAlpha = it)) })
    }
}

@Composable
private fun GroupLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun StatusBarPreviewBox(
    previewDark: Boolean,
    heightDp: Int,
    colorMode: StatusBarColorMode,
    backgroundType: StatusBarBackgroundType,
    backgroundColor: String?,
    backgroundImage: String?,
    alpha: Float,
    darkIcons: Boolean?
) {
    val schemes = LocalSchemes.current
    val scheme = when {
        previewDark == LocalIsDarkTheme.current -> MaterialTheme.colorScheme
        previewDark -> schemes.dark
        else -> schemes.light
    }
    val theme = scheme.background
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
    ) {
        GroupLabel(Strings.statusBarPreview)

        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth().height(heightDp.dp).clip(RoundedCornerShape(WtaRadius.Control))
                .background(theme)
        ) {
            val image = rememberStatusBarImage(
                backgroundImage.takeIf { backgroundType == StatusBarBackgroundType.IMAGE }, heightDp, constraints.maxWidth
            )
            val appearance = resolveStatusBarAppearance(
                mode = colorMode.name,
                customColor = backgroundColor,
                backgroundType = backgroundType.name,
                imageSamples = image?.samples,
                backgroundAlpha = alpha,
                darkIcons = darkIcons,
                pageTop = null,
                topTabs = null,
                themeColor = theme.toArgb(),
                pageBehindBar = true,
                browserToolbarVisible = false,
                classicWindow = false
            )
            StatusBarOverlay(appearance, heightDp, image = image)
            val ink = if (appearance.darkIcons) Color.Black else Color.White
            Row(modifier = Modifier.fillMaxSize().padding(horizontal = WtaSpacing.RowHorizontal),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("12:00", style = MaterialTheme.typography.labelSmall, color = ink, fontSize = 11.sp)
                if (backgroundType == StatusBarBackgroundType.IMAGE && image == null) {
                    Text(
                        Strings.noImageSelected,
                        modifier = Modifier.weight(1f).padding(horizontal = WtaSpacing.Small),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = ink
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.SignalCellularAlt, null, Modifier.size(12.dp), tint = ink)
                    Icon(Icons.Default.Wifi, null, Modifier.size(12.dp), tint = ink)
                    Icon(Icons.Default.BatteryFull, null, Modifier.size(12.dp), tint = ink)
                }
            }
        }
    }
}

@Composable
private fun HeightSlider(currentHeight: Int, systemDefaultHeight: Int, onHeightChange: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        WtaFineSlider(Strings.statusBarHeight, currentHeight, 0..maxOf(48, systemDefaultHeight),
            display = "${currentHeight}dp", onChange = onHeightChange)
        TextButton(onClick = { onHeightChange(-1) }, modifier = Modifier.align(Alignment.End)) {
            Text("${Strings.restoreDefault} (${systemDefaultHeight}dp)")
        }
    }
}

@Composable
private fun ColorSelectionRow(currentColor: String?, onColorClick: () -> Unit) {
    val color = remember(currentColor) { currentColor?.let { parseColor(it) } ?: Color.Black }
    WtaSettingRow(
        title = Strings.backgroundColor,
        subtitle = currentColor?.uppercase() ?: "#000000",
        onClick = onColorClick,
        iconContent = {
            Box(
                modifier = Modifier.size(WtaSpacing.ExtraLarge)
                    .clip(RoundedCornerShape(WtaRadius.Chip))
                    .background(color)
            )
        }
    ) {
        Icon(Icons.Default.Edit, contentDescription = Strings.selectColor, tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun ImageSelectionRow(currentImagePath: String?, onSelectImage: () -> Unit, onClearImage: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
        if (currentImagePath != null) {
            Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(WtaRadius.Control)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(WtaSpacing.Small),
                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Medium), verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(model = currentImagePath, contentDescription = null, modifier = Modifier.width(80.dp).height(32.dp).clip(RoundedCornerShape(WtaRadius.Chip)), contentScale = ContentScale.Crop)
                Column(modifier = Modifier.weight(weight = 1f, fill = true)) {
                    Text(Strings.imageSelected, style = MaterialTheme.typography.bodyMedium)
                    if (LocalShowDescriptions.current) Text(Strings.clickToChangeOrClear, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onSelectImage) { Icon(Icons.Default.Edit, Strings.changeImage) }
                IconButton(onClick = onClearImage) { Icon(Icons.Default.Delete, Strings.clearImage, tint = MaterialTheme.colorScheme.error) }
            }
        } else {
            WtaButton(
                onClick = onSelectImage,
                text = Strings.selectBackgroundImage,
                variant = WtaButtonVariant.Tonal,
                leadingIcon = Icons.Default.AddPhotoAlternate,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun AlphaSlider(alpha: Float, onAlphaChange: (Float) -> Unit) {
    val percent = (alpha * 100).roundToInt()
    WtaFineSlider(Strings.backgroundAlpha, percent, 0..100, display = "$percent%") { onAlphaChange(it / 100f) }
}
