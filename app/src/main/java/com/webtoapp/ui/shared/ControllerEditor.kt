package com.webtoapp.ui.shared

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.Gson
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.ControllerLayout
import com.webtoapp.data.model.ControllerPresets
import com.webtoapp.data.model.VirtualControl
import com.webtoapp.data.model.VirtualControllerConfig
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions

internal val controllerColors = listOf(0xFF18223A, 0xFF006E57, 0xFFA62E4C, 0xFF2156BF, 0xFF925500, 0xFF6839A2).map { Color(it) }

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
    Box(Modifier.fillMaxSize().background(if (live) Color.Black.copy(alpha = .24f) else Color(0xff111b30))) {
        Canvas(Modifier.fillMaxSize()) {
            val space = 24.dp.toPx()
            for (i in 1..(size.width / space).toInt()) for (k in 1..(size.height / space).toInt()) {
                drawCircle(Color.White.copy(alpha = .22f), 1.dp.toPx(), androidx.compose.ui.geometry.Offset(i * space, k * space))
            }
        }
        ControllerBoard(config, null, onMove = { i, control ->
            controls(layout.controls.toMutableList().also { it[i] = control })
        }, onSelect = { selected = it })
        Column(Modifier.align(if (bottom) Alignment.BottomCenter else Alignment.TopCenter).padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(shape = RoundedCornerShape(20.dp), tonalElevation = 6.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    WtaIconButton(cancel, Icons.Outlined.Close, Strings.btnCancel)
                    TextButton({ settings = true }) {
                        Text(controllerTitle(config), maxLines = 1, modifier = Modifier.widthIn(max = 112.dp))
                        Icon(Icons.Outlined.ArrowDropDown, null)
                    }
                    WtaIconButton({ selected = layout.controls.size }, Icons.Outlined.Add, Strings.add, enabled = layout.controls.size < 48)
                    WtaIconButton({ bottom = !bottom }, Icons.Outlined.SwapVert, Strings.controllerEdit)
                    WtaIconButton({ save(config) }, Icons.Outlined.Check, Strings.btnSave)
                }
            }
            if (LocalShowDescriptions.current) Text(Strings.controllerEdit, color = Color.White, fontSize = 12.sp,
                modifier = Modifier.padding(4.dp).background(Color.Black.copy(alpha = .6f), CircleShape).padding(horizontal = 10.dp))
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
    AlertDialog(onDismissRequest = close, title = { Text(Strings.controllerLayout) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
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
    }, confirmButton = { TextButton({ apply(draft) }) { Text(Strings.btnSave) } },
        dismissButton = { TextButton(close) { Text(Strings.btnCancel) } })
}

@Composable
private fun Level(label: String, value: Int, range: IntRange, update: (Int) -> Unit) {
    Text("$label  $value", style = MaterialTheme.typography.labelLarge)
    Slider(value.toFloat(), { update(it.toInt()) }, valueRange = range.first.toFloat()..range.last.toFloat())
}

@Composable
private fun ControlSettings(existing: VirtualControl?, close: () -> Unit, apply: (VirtualControl?) -> Unit) {
    var item by remember { mutableStateOf(existing ?: VirtualControl()) }
    var chord by remember { mutableStateOf(item.binding.contains('+')) }
    val valid = item.valid()
    AlertDialog(onDismissRequest = close, title = { Text(Strings.controllerMapping) }, text = {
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(item.binding, Modifier.weight(1f), color = MaterialTheme.colorScheme.primary)
                    WtaChip(chord, { chord = !chord }, "Ctrl + …")
                }
                Column(Modifier.heightIn(max = 175.dp).verticalScroll(rememberScrollState())) {
                    val selected = item.binding.split('+')
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        ControllerPresets.keys.forEach { key ->
                            WtaChip(key in selected, {
                                val next = when {
                                    !chord -> listOf(key)
                                    key in selected -> selected - key
                                    else -> (selected.filter(String::isNotEmpty) + key).take(5)
                                }
                                item = item.copy(binding = next.joinToString("+"))
                            }, (if (key.startsWith("PAD")) "🎮 " else "") + ControllerPresets.caption(key),
                                showSelectedCheck = false)
                        }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(Strings.controllerHold, Strings.controllerTurbo, Strings.controllerLatch).forEachIndexed { i, label ->
                        WtaChip(item.behavior == i, { item = item.copy(behavior = i) }, label)
                    }
                }
            } else if (item.kind != "mouse") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("WASD" to "WASD", "DPAD" to "←↑↓→", "PAD" to "🎮 ✚", "LEFT" to "🎮 L", "RIGHT" to "🎮 R").forEach { (key, label) ->
                        WtaChip(item.binding == key, { item = item.copy(binding = key) }, label)
                    }
                }
            }
            Level(Strings.size, item.size, 32..220) { item = item.copy(size = it) }
            Level(Strings.floatingWindowOpacity, item.opacity, 15..100) { item = item.copy(opacity = it) }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                controllerColors.forEachIndexed { i, color ->
                    Box(Modifier.size(34.dp).background(color, CircleShape).clickable { item = item.copy(color = i) },
                        contentAlignment = Alignment.Center) {
                        if (item.color == i) Icon(Icons.Outlined.Check, Strings.selectColor, tint = Color.White)
                    }
                }
            }
            FlowRow {
                WtaChip(!item.square, { item = item.copy(square = false) }, "●")
                WtaChip(item.square, { item = item.copy(square = true) }, "■")
                if (existing != null) TextButton({ apply(null) }) { Text(Strings.delete) }
            }
        }
    }, confirmButton = { TextButton({ apply(item) }, enabled = valid) { Text(Strings.btnSave) } },
        dismissButton = { TextButton(close) { Text(Strings.btnCancel) } })
}
