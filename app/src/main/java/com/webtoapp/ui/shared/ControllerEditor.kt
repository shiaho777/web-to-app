@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.webtoapp.ui.shared

import androidx.compose.ui.BiasAlignment
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.Gson
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.ControllerPresets
import com.webtoapp.data.model.VirtualControl
import com.webtoapp.data.model.VirtualControllerConfig
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions

internal val controllerColors: List<Color>
    @Composable get() {
        val colors = MaterialTheme.colorScheme
        return remember(colors) {
            listOf(colors.primary, colors.primaryContainer,
                androidx.compose.ui.graphics.lerp(colors.primary, colors.onSurface, .28f),
                androidx.compose.ui.graphics.lerp(colors.primaryContainer, colors.surface, .45f),
                colors.onSurfaceVariant, colors.surfaceContainerHighest)
        }
    }

@Composable
internal fun controllerInk(color: Color): Color {
    val colors = MaterialTheme.colorScheme
    val background = color.luminance() + .05f
    fun contrast(ink: Color): Float {
        val value = ink.luminance() + .05f
        return maxOf(background, value) / minOf(background, value)
    }
    return listOf(colors.onPrimary, colors.onSurface, colors.surface, colors.onPrimaryContainer)
        .maxBy { contrast(it) }
}

internal fun controllerTitle(config: VirtualControllerConfig): String =
    config.active().name.ifBlank {
        when (config.selected) {
            0 -> Strings.controllerClassic
            1 -> "WASD + "+Strings.controllerMouse
            2 -> "RPG"
            3 -> Strings.controllerPlatform
            4 -> Strings.controllerRace
            5 -> Strings.controllerDual
            else -> Strings.controllerEmpty
        }
    }

private val controllerSaver = Saver<VirtualControllerConfig, String>(
    save = { Gson().toJson(it) }, restore = { ControllerPresets.decode(it) }
)

@Composable
internal fun ControllerEditor(
    initial: VirtualControllerConfig,
    live: Boolean,
    cancel: () -> Unit,
    save: (VirtualControllerConfig) -> Unit
) {
    var config by rememberSaveable(stateSaver = controllerSaver) { mutableStateOf(initial) }
    var settings by remember { mutableStateOf(false) }
    var selected by remember { mutableIntStateOf(-1) }
    var bottom by rememberSaveable { mutableStateOf(false) }
    val layout = remember(config) { config.active() }
    fun controls(list: List<VirtualControl>) {
        config = config.replace(layout.copy(controls = list))
    }
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().background(if (live) colors.scrim.copy(alpha = .24f) else colors.surfaceContainerLow)) {
        Canvas(Modifier.fillMaxSize()) {
            val space = 24.dp.toPx()
            for (i in 1..(size.width / space).toInt()) for (k in 1..(size.height / space).toInt()) {
                drawCircle(colors.primary.copy(alpha = .16f), 1.dp.toPx(), androidx.compose.ui.geometry.Offset(i * space, k * space))
            }
        }
        ControllerBoard(config, null, onMove = { i, control ->
            controls(layout.controls.toMutableList().also { it[i] = control })
        }, onSelect = { selected = it })
        val anchor = if (bottom) 1f else -1f
        val bias by animateFloatAsState(anchor, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "toolbarAnchor")
        val alignment = BiasAlignment(0f, if (progressMotionEnabled()) bias.coerceIn(-1f, 1f) else anchor)
        Column(Modifier.align(alignment).safeDrawingPadding().padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            val width = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width
            val compact = with(androidx.compose.ui.platform.LocalDensity.current) { width < 368.dp.roundToPx() }
            HorizontalFloatingToolbar(expanded = true, contentPadding = PaddingValues(horizontal = 6.dp)) {
                WtaIconButton(cancel, Icons.Outlined.Close, Strings.btnCancel)
                if (compact) {
                    WtaIconButton({ settings = true }, Icons.Outlined.Tune, controllerTitle(config))
                } else {
                    TextButton({ settings = true }) {
                        Text(controllerTitle(config), maxLines = 1, modifier = Modifier.widthIn(max = 96.dp),
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        Icon(Icons.Outlined.ArrowDropDown, null)
                    }
                }
                WtaIconButton({ selected = layout.controls.size }, Icons.Outlined.Add, Strings.add, enabled = layout.controls.size < 48)
                WtaIconButton({ bottom = !bottom }, Icons.Outlined.SwapVert, Strings.controllerEdit)
                FilledIconButton({ save(config) }, shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.Outlined.Check, Strings.btnSave)
                }
            }
            if (LocalShowDescriptions.current) Text(Strings.controllerEdit, color = colors.onPrimaryContainer, fontSize = 12.sp,
                modifier = Modifier.padding(4.dp).background(colors.primaryContainer, CircleShape).padding(horizontal = 12.dp, vertical = 7.dp))
        }
        if (selected >= 0) {
            val index = selected
            ControlSettings(layout.controls.getOrNull(index), { selected = -1 }) { control ->
                controls(layout.controls.toMutableList().apply {
                    if (control == null) removeAt(index) else if (index == size) add(control) else set(index, control)
                })
                selected = -1
            }
        }
        if (settings) ControllerLayouts(config, { settings = false }) {
            config = it
            settings = false
        }
    }
}

@Composable
internal fun ControllerLayouts(initial: VirtualControllerConfig, close: () -> Unit, apply: (VirtualControllerConfig) -> Unit) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf(initial) }
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val layout = draft.active()
    WtaAlertDialog(onDismissRequest = close, title = Strings.controllerLayout, icon = Icons.Outlined.Gamepad, content = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(draft.layouts.size.coerceAtLeast(7)) { i ->
                    val option = draft.copy(selected = i)
                    WtaChip(draft.selected == i, { draft = option }, controllerTitle(option))
                }
            }
            WtaTextField(layout.name, { draft = draft.replace(layout.copy(name = it.take(40))) },
                label = Strings.name, placeholder = controllerTitle(draft), singleLine = true, modifier = Modifier.fillMaxWidth())
            FlowRow {
                TextButton({ draft = draft.duplicate(controllerTitle(draft) + " " + (draft.layouts.size.coerceAtLeast(7) + 1)) },
                    enabled = draft.layouts.size < 24) { Text(Strings.controllerCopy) }
                TextButton({ draft = draft.replace(ControllerPresets.layout(draft.selected)) }) { Text(Strings.btnReset) }
                if (draft.selected > 6) TextButton({
                    draft = draft.copy(layouts = draft.layouts.filterIndexed { i, _ -> i != draft.selected }, selected = 0)
                }) { Text(Strings.delete) }
            }
            Level(Strings.floatingWindowOpacity, draft.opacity, 15..100) { draft = draft.copy(opacity = it) }
            WtaToggleRow(title = Strings.animHaptics, checked = draft.haptics, onCheckedChange = { draft = draft.copy(haptics = it) })
            TextButton({
                clipboard.setPrimaryClip(ClipData.newPlainText(Strings.virtualController, Gson().toJson(draft)))
                Toast.makeText(context, Strings.msgCopied, Toast.LENGTH_SHORT).show()
            }) { Text(Strings.controllerExport) }
            TextButton({
                val source = clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text
                val imported = source?.let { ControllerPresets.decode(it.toString()) }
                if (imported == null) Toast.makeText(context, Strings.invalidValue, Toast.LENGTH_SHORT).show()
                else draft = imported.copy(enabled = initial.enabled)
            }) { Text(Strings.controllerImport) }
        }
    }, confirmButton = { Button({ apply(draft) }, shapes = ButtonDefaults.shapes()) { Text(Strings.btnSave) } },
        dismissButton = { TextButton(close) { Text(Strings.btnCancel) } })
}

@Composable
private fun Level(label: String, value: Int, range: IntRange, update: (Int) -> Unit) {
    WtaFineSlider(label, value, range, onChange = update)
}

@Composable
private fun ControlSettings(existing: VirtualControl?, close: () -> Unit, apply: (VirtualControl?) -> Unit) {
    var item by remember { mutableStateOf(existing ?: VirtualControl()) }
    var chord by remember { mutableStateOf(item.binding.contains('+')) }
    var keyboard by remember(item.kind) { mutableStateOf(false) }
    val valid = item.valid()
    WtaAlertDialog(onDismissRequest = close, title = Strings.controllerMapping, icon = Icons.Outlined.Keyboard, content = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("key" to Strings.controllerKey, "stick" to Strings.controllerStick, "pad" to Strings.controllerPad, "mouse" to Strings.controllerMouse).forEach { (type, name) ->
                    WtaChip(item.kind == type, {
                        if (type != item.kind) item = item.copy(kind = type, binding = when (type) {
                            "mouse" -> "MOUSE"
                            "key" -> "SPACE"
                            else -> "DPAD"
                        }, size = if (type == "key") 54 else 136, behavior = 0)
                    }, name)
                }
            }
            if (item.kind == "key") {
                WtaTextField(item.label, { item = item.copy(label = it.take(16)) }, label = Strings.dialogButtonText,
                    placeholder = item.binding, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { keyboard = !keyboard }, modifier = Modifier.weight(1f),
                        shapes = ButtonDefaults.shapes(), contentPadding = PaddingValues(horizontal = 10.dp)) {
                        Icon(Icons.Outlined.Keyboard, Strings.controllerKeyboard)
                        Spacer(Modifier.width(6.dp))
                        Text(item.binding.ifBlank { Strings.controllerKey }, modifier = Modifier.weight(1f))
                        WtaChangingIcon(if (keyboard) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null)
                    }
                    WtaChip(chord, { chord = !chord; keyboard = true }, "Ctrl + …")
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = keyboard,
                    enter = WtaExpandIn, exit = WtaShrinkOut
                ) {
                    val selected = item.binding.split('+').filter(String::isNotEmpty)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ControllerPresets.keys.forEach { key ->
                            TonalToggleButton(
                                checked = key in selected, enabled = !chord || key in selected || selected.size < 5,
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                onCheckedChange = {
                                    val next = when {
                                        !chord -> listOf(key)
                                        key in selected -> selected - key
                                        else -> (selected + key).take(5)
                                    }
                                    item = item.copy(binding = next.joinToString("+"))
                                    if (!chord) keyboard = false
                                }
                            ) { Text((if (key.startsWith("PAD")) "🎮 " else "") + ControllerPresets.caption(key)) }
                        }
                    }
                }
                com.webtoapp.ui.design.WtaAdaptiveChoices(
                    listOf(Strings.controllerHold, Strings.controllerTurbo, Strings.controllerLatch),
                    selectedIndex = item.behavior, enabled = true, onSelect = { item = item.copy(behavior = it) }
                )
            } else if (item.kind != "mouse") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("WASD" to "WASD", "DPAD" to "←↑↓→", "PAD" to "🎮 ✚", "LEFT" to "🎮 L", "RIGHT" to "🎮 R").forEach { (key, label) ->
                        WtaChip(item.binding == key, { item = item.copy(binding = key) }, label)
                    }
                }
            }
            Level(Strings.size, item.size, 32..220) { item = item.copy(size = it) }
            Level(Strings.floatingWindowOpacity, item.opacity, 15..100) { item = item.copy(opacity = it) }
            val swatches = controllerColors
            val selectColor = Strings.selectColor
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                swatches.indices.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { i ->
                            val color = swatches[i]
                            TonalToggleButton(
                                checked = item.color == i,
                                onCheckedChange = { if (it) item = item.copy(color = i) },
                                modifier = Modifier.weight(1f).semantics { contentDescription = "$selectColor ${i + 1}" },
                                contentPadding = PaddingValues(4.dp),
                                colors = ToggleButtonDefaults.tonalToggleButtonColors(
                                    containerColor = color, checkedContainerColor = color, checkedContentColor = controllerInk(color))
                            ) {
                                if (item.color == i) Icon(Icons.Outlined.Check, null)
                            }
                        }
                    }
                }
            }
            FlowRow {
                WtaChip(!item.square, { item = item.copy(square = false) }, "●")
                WtaChip(item.square, { item = item.copy(square = true) }, "■")
                if (existing != null) TextButton({ apply(null) }) { Text(Strings.delete) }
            }
        }
    }, confirmButton = { Button({ apply(item) }, enabled = valid, shapes = ButtonDefaults.shapes()) { Text(Strings.btnSave) } },
        dismissButton = { TextButton(close) { Text(Strings.btnCancel) } })
}
