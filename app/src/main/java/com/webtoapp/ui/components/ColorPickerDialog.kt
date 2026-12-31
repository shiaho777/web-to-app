@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.webtoapp.ui.components

import com.webtoapp.ui.design.WtaSwap
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.graphics.toArgb
import androidx.compose.material.icons.outlined.RestartAlt
import com.webtoapp.ui.design.WtaSheet
import com.webtoapp.ui.design.WtaFineSlider
import com.webtoapp.ui.design.WtaAdaptiveChoices
import com.webtoapp.ui.design.WtaTextField
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.theme.LocalShowDescriptions

private data class PresetColor(
    val hex: String,
    val name: String
)

private fun presetColors() = listOf(
    PresetColor("#F44336", Strings.colorRed),
    PresetColor("#E91E63", Strings.colorPink),
    PresetColor("#9C27B0", Strings.colorPurple),
    PresetColor("#673AB7", Strings.colorDeepPurple),
    PresetColor("#3F51B5", Strings.colorIndigo),
    PresetColor("#2196F3", Strings.colorBlue),
    PresetColor("#03A9F4", Strings.colorLightBlue),
    PresetColor("#00BCD4", Strings.colorCyan),
    PresetColor("#009688", Strings.colorTeal),
    PresetColor("#4CAF50", Strings.colorGreen),
    PresetColor("#8BC34A", Strings.colorLightGreen),
    PresetColor("#CDDC39", Strings.colorLime),
    PresetColor("#FFEB3B", Strings.colorYellow),
    PresetColor("#FFC107", Strings.colorAmber),
    PresetColor("#FF9800", Strings.colorOrange),
    PresetColor("#FF5722", Strings.colorDeepOrange),
    PresetColor("#795548", Strings.colorBrown),
    PresetColor("#9E9E9E", Strings.colorGrey),
    PresetColor("#607D8B", Strings.colorBlueGrey),
    PresetColor("#000000", Strings.colorBlack),
    PresetColor("#FFFFFF", Strings.colorWhite),
    PresetColor("#1C1B1F", Strings.colorDarkTheme),
    PresetColor("#FFFBFE", Strings.colorLightTheme),
    PresetColor("#00000000", Strings.colorTransparent)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ColorPickerDialog(
    currentColor: String?,
    onColorSelected: (String) -> Unit,
    onDismiss: () -> Unit,
    opaqueOnly: Boolean = false,
    onPreview: ((Color) -> Unit)? = null,
    confirmLabel: String = Strings.btnOk
) {
    val palette = MaterialTheme.colorScheme
    val themeHex = rememberSaveable { "#%06X".format(palette.primary.toArgb() and 0xffffff) }
    val colors = remember(Strings.lang, opaqueOnly, themeHex) {
        (listOf(PresetColor(themeHex, Strings.settingsThemeColor)) + presetColors())
            .filter { !opaqueOnly || it.hex.length == 7 }.distinctBy { it.hex }
    }
    val initial = remember(currentColor, opaqueOnly) {
        currentColor?.removePrefix("#")?.takeIf { it.isNotBlank() }
            ?.let { if (opaqueOnly && it.length == 8) it.takeLast(6) else it }
            ?: themeHex.drop(1)
    }
    var input by rememberSaveable(currentColor, opaqueOnly) { mutableStateOf(initial) }
    var mode by rememberSaveable { mutableIntStateOf(if (onPreview == null) 0 else 1) }
    var hsvMode by rememberSaveable { mutableStateOf(onPreview != null) }
    val original = remember(initial) { parseColor("#$initial") }
    fun toHsv(value: Color) = FloatArray(3).also { android.graphics.Color.colorToHSV(value.toArgb(), it) }
    var hsv by rememberSaveable(initial) { mutableStateOf(toHsv(original)) }
    fun isValid(raw: String) = (raw.length == 6 || (!opaqueOnly && raw.length == 8)) &&
        raw.all { it in "0123456789ABCDEFabcdef" }
    val valid = isValid(input)
    val hex = "#" + input.uppercase()
    val color = remember(hex, valid, original) { if (valid) parseColor(hex) else original }
    val preview by animateColorAsState(color, MaterialTheme.motionScheme.fastEffectsSpec(), label = "pickedColor")
    LaunchedEffect(color, valid) { if (valid) onPreview?.invoke(color) }
    fun editHex(raw: String, reset: Boolean = false) {
        input = raw
        if (!isValid(raw)) return
        val next = toHsv(parseColor("#$raw"))
        if (!reset && next[1] == 0f) {
            next[0] = hsv[0]
            if (next[2] == 0f) next[1] = hsv[1]
        }
        hsv = next
    }
    fun updateArgb(argb: Int, keepHsv: Boolean) {
        val raw = if (opaqueOnly || (argb ushr 24) == 255) "%06X".format(argb and 0xffffff) else "%08X".format(argb)
        if (keepHsv) input = raw else editHex(raw)
    }
    fun channel(shift: Int, value: Int) {
        val argb = (color.toArgb() and (255 shl shift).inv()) or (value shl shift)
        updateArgb(argb, keepHsv = shift == 24)
    }
    WtaSheet(onDismiss = onDismiss) { close ->
        val focus = LocalFocusManager.current
        fun applyColor() {
            if (!valid) return
            focus.clearFocus()
            close { onColorSelected(hex); onDismiss() }
        }
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.size(76.dp, 48.dp).clip(MaterialTheme.shapes.large).then(transparencyPlate())) {
                    Spacer(Modifier.fillMaxHeight().weight(1f).background(original))
                    Spacer(Modifier.fillMaxHeight().weight(1f).background(preview))
                }
                Column(Modifier.weight(1f)) {
                    Text(Strings.selectColor, style = MaterialTheme.typography.titleMedium)
                    Text(hex, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (valid) palette.primary else palette.error,
                        style = MaterialTheme.typography.labelLarge.copy(textDirection = TextDirection.Ltr))
                }
                IconButton(enabled = !input.equals(initial, true), onClick = { editHex(initial, reset = true) },
                    shapes = IconButtonDefaults.shapes()) { Icon(Icons.Outlined.RestartAlt, Strings.btnReset) }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                WtaAdaptiveChoices(listOf(Strings.presetColors, Strings.customColor), mode, true) {
                    focus.clearFocus()
                    mode = it
                }
                WtaSwap(mode, alignment = androidx.compose.ui.Alignment.Center) { page ->
                    if (page == 0) {
                        FlowRow(Modifier.fillMaxWidth().selectableGroup(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            colors.forEach { preset ->
                                ColorItem(preset, valid && color.toArgb() == parseColor(preset.hex).toArgb()) {
                                    editHex(preset.hex.drop(1))
                                }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            WtaTextField(
                                value = input,
                                onValueChange = { editHex(it.trim().removePrefix("#")) },
                                isError = !valid,
                                label = { Text(Strings.hexColor) },
                                placeholder = { Text(if (opaqueOnly) "RRGGBB" else Strings.hexColorHint) },
                                prefix = { Text("#") },
                                textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters,
                                    imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { if (valid) applyColor() }),
                                supportingText = {
                                    if (!valid || LocalShowDescriptions.current) Text(if (opaqueOnly) "#RRGGBB" else Strings.hexColorFormat)
                                }
                            )
                            WtaAdaptiveChoices(listOf("RGB", "HSV"), if (hsvMode) 1 else 0, true) {
                                focus.clearFocus()
                                hsvMode = it == 1
                            }
                            WtaSwap(hsvMode) { hsvSelected ->
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (hsvSelected) {
                                        val labels = listOf(Strings.appearanceHue, Strings.mediaSaturation, Strings.mediaBrightness)
                                        labels.forEachIndexed { index, label ->
                                            val hue = index == 0
                                            val scale = if (hue) 1f else 100f
                                            val value = (hsv[index] * scale).roundToInt()
                                            WtaFineSlider(label, value, 0..(if (hue) 360 else 100), enabled = valid,
                                                display = if (hue) "$value°" else "$value%") { next ->
                                                hsv = hsv.copyOf().also { it[index] = next / scale }
                                                val channels = hsv.copyOf().also { it[0] = it[0] % 360f }
                                                updateArgb(android.graphics.Color.HSVToColor(color.toArgb() ushr 24, channels), keepHsv = true)
                                            }
                                        }
                                    } else {
                                        listOf(Strings.colorRed, Strings.colorGreen, Strings.colorBlue).forEachIndexed { index, label ->
                                            val shift = 16 - 8 * index
                                            WtaFineSlider(label, (color.toArgb() ushr shift) and 255, 0..255, enabled = valid) {
                                                channel(shift, it)
                                            }
                                        }
                                    }
                                }
                            }
                            if (!opaqueOnly) {
                                val alpha = color.toArgb() ushr 24
                                WtaFineSlider(Strings.backgroundAlpha, alpha, 0..255, enabled = valid,
                                    display = "$alpha / 255") { channel(24, it) }
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { close(onDismiss) }) { Text(Strings.btnCancel) }
                Button(enabled = valid, onClick = ::applyColor) { Text(confirmLabel) }
            }
        }
    }
}

@Composable
private fun ColorItem(
    color: PresetColor,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val parsedColor = remember(color.hex) { parseColor(color.hex) }
    val motion = MaterialTheme.motionScheme
    FilledIconToggleButton(
        checked = isSelected,
        onCheckedChange = { if (it) onClick() },
        modifier = Modifier.size(48.dp).semantics { contentDescription = color.name },
        shapes = IconButtonDefaults.toggleableShapes(),
        colors = IconButtonDefaults.filledIconToggleButtonColors(
            containerColor = parsedColor, checkedContainerColor = parsedColor)
    ) {
        val background = if (parsedColor.alpha == 0f) {
            transparencyPlate()
        } else Modifier
        Box(Modifier.fillMaxSize().then(background), contentAlignment = Alignment.Center) {
            AnimatedVisibility(
                visible = isSelected,
                enter = scaleIn(motion.fastSpatialSpec(), initialScale = 0.65f) + fadeIn(motion.fastEffectsSpec()),
                exit = scaleOut(motion.fastSpatialSpec(), targetScale = 0.65f) + fadeOut(motion.fastEffectsSpec())
            ) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = if (parsedColor.alpha == 0f) MaterialTheme.colorScheme.onSurface
                        else com.webtoapp.ui.shared.controllerInk(parsedColor)
                )
            }
        }
    }
}

@androidx.compose.runtime.Composable
internal fun transparencyPlate(): Modifier {
    val colors = MaterialTheme.colorScheme
    return Modifier.drawBehind {
        drawRect(colors.surfaceContainerLowest)
        val cell = 5.dp.toPx()
        val block = androidx.compose.ui.geometry.Size(cell, cell)
        for (row in 0..(size.height / cell).toInt()) {
            for (col in (row % 2)..(size.width / cell).toInt() step 2) {
                drawRect(colors.outlineVariant, androidx.compose.ui.geometry.Offset(col * cell, row * cell), block)
            }
        }
    }
}

fun parseColor(colorString: String): Color {
    return try {
        val hex = colorString.removePrefix("#")
        when (hex.length) {
            6 -> Color(android.graphics.Color.parseColor("#$hex"))
            8 -> Color(android.graphics.Color.parseColor("#$hex"))
            else -> Color.Gray
        }
    } catch (e: Exception) {
        Color.Gray
    }
}

fun isColorLight(color: Color): Boolean {
    val luminance = 0.299 * color.red + 0.587 * color.green + 0.114 * color.blue
    return luminance > 0.5
}
