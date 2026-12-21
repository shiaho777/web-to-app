package com.webtoapp.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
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
import com.webtoapp.ui.design.WtaDefaults
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.wtaPressScale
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
    opaqueOnly: Boolean = false
) {
    val colors = remember(Strings.currentLanguage.value, opaqueOnly) {
        presetColors().filter { !opaqueOnly || it.hex.length == 7 }
    }
    var customColorInput by rememberSaveable(currentColor) {
        mutableStateOf(currentColor?.removePrefix("#")?.takeIf { it.isNotBlank() } ?: "2196F3")
    }
    val valid = (customColorInput.length == 6 || (!opaqueOnly && customColorInput.length == 8)) && customColorInput.all { it in "0123456789ABCDEFabcdef" }
    val selectedColor = "#" + customColorInput
    val preview by animateColorAsState(
        if (valid) parseColor(selectedColor) else MaterialTheme.colorScheme.surfaceContainer,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "colorPreview"
    )
    fun confirm() {
        if (!valid) return
        onColorSelected(selectedColor)
        onDismiss()
    }

    com.webtoapp.ui.design.WtaAlertDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Outlined.Palette,
        title = Strings.selectColor,
        content = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(preview)
                            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small)
                    )
                    Column {
                        Text(
                            text = Strings.currentSelection,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "\u200E${selectedColor.uppercase()}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                HorizontalDivider()

                Text(
                    text = Strings.presetColors,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                LazyVerticalGrid(
                    columns = GridCells.Fixed(6),
                    modifier = Modifier.height(200.dp).selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(colors, key = { it.hex }) { presetColor ->
                        ColorItem(
                            color = presetColor,
                            isSelected = selectedColor.equals(presetColor.hex, ignoreCase = true),
                            onClick = {
                                customColorInput = presetColor.hex.removePrefix("#")
                            }
                        )
                    }
                }

                HorizontalDivider()

                Text(
                    text = Strings.customColor,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    colors = WtaDefaults.outlinedTextFieldColors(),
                    value = customColorInput,
                    onValueChange = { input ->
                        customColorInput = input.trim().removePrefix("#")
                    },
                    isError = !valid,
                    label = { Text(Strings.hexColor) },
                    placeholder = { Text(if (opaqueOnly) "RRGGBB" else Strings.hexColorHint) },
                    prefix = { Text("#") },
                    textStyle = androidx.compose.material3.LocalTextStyle.current.copy(
                        textDirection = androidx.compose.ui.text.style.TextDirection.Ltr
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { confirm() }),
                    supportingText = {
                        if (!valid || LocalShowDescriptions.current) Text(if (opaqueOnly) "#RRGGBB" else Strings.hexColorFormat)
                    }
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = ::confirm
            ) {
                Text(Strings.btnOk)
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
private fun ColorItem(
    color: PresetColor,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val parsedColor = remember(color.hex) { parseColor(color.hex) }
    val interaction = remember { MutableInteractionSource() }
    val motion = MaterialTheme.motionScheme
    val stroke by animateDpAsState(
        if (isSelected) 3.dp else 1.dp,
        motion.fastSpatialSpec(),
        label = "colorSelectionWidth"
    )
    val outline by animateColorAsState(
        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        motion.fastEffectsSpec(),
        label = "colorSelectionRing"
    )
    Surface(
        selected = isSelected,
        onClick = onClick,
        modifier = Modifier.aspectRatio(1f)
            .wtaPressScale(interaction, 0.9f)
            .semantics { contentDescription = color.name },
        interactionSource = interaction,
        shape = CircleShape,
        color = parsedColor,
        border = BorderStroke(stroke, outline)
    ) {
        val background = if (parsedColor.alpha == 0f) {
            Modifier.background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color.White, Color.LightGray)))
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
                    tint = if (parsedColor.alpha == 0f || isColorLight(parsedColor)) Color.Black else Color.White
                )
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
