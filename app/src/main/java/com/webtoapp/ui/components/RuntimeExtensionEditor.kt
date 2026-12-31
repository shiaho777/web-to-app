@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.webtoapp.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.CustomPhpExtension.Kind
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions

internal data class ExtensionLabels(
    val title: String,
    val hint: String,
    val add: String,
    val name: String,
    val file: String,
    val order: String,
    val suffix: String
)

internal data class ExtensionEntry(
    val name: String = "",
    val file: String = "",
    val enabled: Boolean = true,
    val order: Int = 0,
    val kind: Kind = Kind.EXTENSION
)

@Composable
internal fun RuntimeExtensions(
    labels: ExtensionLabels,
    entries: List<ExtensionEntry>,
    php: Boolean = false,
    builtIns: Map<String, Boolean> = emptyMap(),
    toggleBuiltIn: (String, Boolean) -> Unit = { _, _ -> },
    update: (List<ExtensionEntry>) -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Int?>(null) }
    var deleting by remember { mutableStateOf<Int?>(null) }
    val colors = MaterialTheme.colorScheme
    val count = entries.size + builtIns.size
    val active = entries.count { it.enabled } + builtIns.values.count { it }
    val kinds = listOf("EXT", "ZEND")
    WtaSettingCard {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            RuntimeSectionHeader(Icons.Outlined.Extension, labels.title) {
                RuntimeAddAction(if (count > 0) "$active / $count" else null, labels.add) { editing = -1 }
            }
            AnimatedVisibility(LocalShowDescriptions.current, enter = WtaExpandIn, exit = WtaShrinkOut) {
                Text(labels.hint, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            if (builtIns.isNotEmpty()) {
                FlowRow(Modifier.fillMaxWidth().animateContentSize(), horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val all = builtIns.entries.toList()
                    val shown = if (expanded || all.size <= 6) all else all.take(6)
                    shown.forEach { (name, enabled) ->
                        key(name) { WtaChip(enabled, { toggleBuiltIn(name, !enabled) }, name) }
                    }
                    if (all.size > 6) {
                        TextButton(onClick = { expanded = !expanded }) {
                            Text(if (expanded) Strings.collapse else "${Strings.expandAll} · ${all.size}")
                        }
                    }
                }
            }
            if (entries.isNotEmpty()) Column(Modifier.fillMaxWidth().animateContentSize()) {
                entries.withIndex().sortedBy { it.value.order }.forEach { (index, entry) ->
                    key(index, entry.name) {
                        Surface(onClick = { editing = index }, color = androidx.compose.ui.graphics.Color.Transparent, shape = MaterialTheme.shapes.large) {
                            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Text(entry.name, style = MaterialTheme.typography.titleSmall)
                                    Text(listOfNotNull(entry.order.toString(), if (php) kinds[entry.kind.ordinal] else null,
                                        entry.file.ifBlank { entry.name + labels.suffix }).joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace,
                                            textDirection = TextDirection.Ltr), color = colors.onSurfaceVariant)
                                }
                                WtaSwitch(entry.enabled, { enabled ->
                                    update(entries.toMutableList().apply { set(index, entry.copy(enabled = enabled)) })
                                }, modifier = Modifier.semantics { contentDescription = entry.name })
                                WtaIconButton({ deleting = index }, Icons.Outlined.Delete, "${Strings.delete} ${entry.name}")
                            }
                        }
                    }
                }
            }
        }
    }
    editing?.let { index ->
        val entry = entries.getOrNull(index)
        if (index == -1 || entry != null) {
            ExtensionDialog(labels, php, kinds, entry, { name ->
                entries.indices.any { it != index && entries[it].name == name }
            }, { editing = null }) { value ->
                update(entries.toMutableList().apply { if (index < 0) add(value) else set(index, value) })
                editing = null
            }
        }
    }
    deleting?.let { index ->
        val entry = entries.getOrNull(index) ?: return@let
        WtaAlertDialog(onDismissRequest = { deleting = null }, title = Strings.deleteConfirmTitle, text = entry.name,
            icon = Icons.Outlined.Delete, confirmButton = {
                TextButton(onClick = {
                    update(entries.toMutableList().apply { removeAt(index) })
                    deleting = null
                }) { Text(Strings.delete, color = colors.error) }
            }, dismissButton = { TextButton(onClick = { deleting = null }) { Text(Strings.cancel) } })
    }
}

@Composable
private fun ExtensionDialog(
    labels: ExtensionLabels,
    php: Boolean,
    kinds: List<String>,
    entry: ExtensionEntry?,
    taken: (String) -> Boolean,
    close: () -> Unit,
    save: (ExtensionEntry) -> Unit
) {
    val base = entry ?: ExtensionEntry()
    var name by rememberSaveable { mutableStateOf(base.name) }
    var file by rememberSaveable { mutableStateOf(base.file) }
    var kind by rememberSaveable { mutableIntStateOf(base.kind.ordinal) }
    var order by rememberSaveable { mutableStateOf(base.order.toString()) }
    val number = order.toIntOrNull()?.takeIf { php || it >= 0 }
    val id = name.trim()
    val duplicate = id.isNotEmpty() && taken(id)
    val valid = id.isNotEmpty() && !duplicate && number != null
    fun submit() {
        if (valid) save(base.copy(name = id, file = file.trim(), order = number, kind = Kind.entries[kind]))
    }
    WtaAlertDialog(
        title = if (entry == null) labels.add else Strings.btnEdit + " · " + entry.name,
        onDismissRequest = close, icon = Icons.Outlined.Extension,
        content = {
            val next = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next)
            val code = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr)
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                WtaTextField(name, { name = it }, Modifier.fillMaxWidth(), label = labels.name, singleLine = true,
                    keyboardOptions = next, textStyle = code, isError = duplicate,
                    supportingText = if (duplicate) Strings.extensionNameTaken else null)
                WtaTextField(file, { file = it }, Modifier.fillMaxWidth(), label = labels.file, singleLine = true,
                    keyboardOptions = next, textStyle = code, placeholder = id + labels.suffix)
                if (php) WtaAdaptiveChoices(kinds, kind, true) { kind = it }
                Text(labels.order, style = MaterialTheme.typography.labelLarge)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WtaStepButton(Icons.Outlined.Remove, "− 1", number != null && number > (if (php) Int.MIN_VALUE else 0)) {
                        number?.let { order = (it - 1).toString() }
                    }
                    WtaTextField(order, { order = it }, Modifier.weight(1f), singleLine = true, textStyle = code,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submit() }), isError = number == null,
                        supportingText = if (number == null) Strings.invalidValue else null)
                    WtaStepButton(Icons.Outlined.Add, "+ 1", number != null && number < Int.MAX_VALUE) {
                        number?.let { order = (it + 1).toString() }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = ::submit, enabled = valid) { Text(if (entry == null) Strings.add else Strings.btnSave) } },
        dismissButton = { TextButton(onClick = close) { Text(Strings.cancel) } }
    )
}
