@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.webtoapp.ui.design

import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Edit
import com.webtoapp.core.i18n.Strings
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
internal fun WtaFineSlider(
    label: String,
    value: Int,
    range: IntRange,
    modifier: Modifier = Modifier,
    step: Int = 1,
    enabled: Boolean = true,
    display: String = value.toString(),
    onChange: (Int) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val bounded = value.coerceIn(range)
    val active = enabled && range.last > range.first
    val stride = step.coerceAtLeast(1)
    val intervals = (range.last - range.first) / stride
    var editing by rememberSaveable(label, range.first, range.last) { mutableStateOf(false) }
    val precise = active && intervals >= 15
    if (editing && precise) {
        FineValueDialog(label, bounded, range, stride, { editing = false }) {
            editing = false
            if (it != bounded) onChange(it)
        }
    }
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge,
                color = colors.onSurfaceVariant)
            val numbers = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
            if (precise) {
                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 40.dp) {
                    TextButton(onClick = { editing = true }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                        Text(display, style = numbers)
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Outlined.Edit, Strings.edit, Modifier.size(15.dp))
                    }
                }
            } else Text(display, style = numbers, color = if (active) colors.primary else colors.onSurfaceVariant)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            WtaStepButton(Icons.Outlined.Remove, "− $label", active && bounded > range.first) {
                onChange((bounded - stride).coerceAtLeast(range.first))
            }
            Slider(
                value = bounded.toFloat(),
                onValueChange = {
                    val next = range.first + ((it - range.first) / stride).roundToInt() * stride
                    if (next != bounded) onChange(next.coerceIn(range))
                },
                steps = if (intervals in 2..12 && (range.last - range.first) % stride == 0) intervals - 1 else 0,
                valueRange = range.first.toFloat()..range.last.coerceAtLeast(range.first + 1).toFloat(),
                enabled = active,
                modifier = Modifier.weight(1f).semantics {
                    contentDescription = label
                    stateDescription = display
                }
            )
            WtaStepButton(Icons.Outlined.Add, "+ $label", active && bounded < range.last) {
                onChange((bounded + stride).coerceAtMost(range.last))
            }
        }
    }
}

@Composable
internal fun WtaStepButton(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    onStep: () -> Unit
) {
    val source = remember { MutableInteractionSource() }
    val latest by rememberUpdatedState(onStep)
    val canStep by rememberUpdatedState(enabled)
    var held by remember { mutableStateOf(false) }
    LaunchedEffect(source, enabled) {
        if (!enabled) return@LaunchedEffect
        held = false
        var repeating: Job? = null
        source.interactions.collect { event ->
            when (event) {
                is PressInteraction.Press -> {
                    repeating?.cancel()
                    held = false
                    repeating = launch {
                        delay(420)
                        var interval = 145L
                        while (canStep) {
                            held = true
                            latest()
                            delay(interval)
                            interval = (interval * 85 / 100).coerceAtLeast(62L)
                        }
                    }
                }
                is PressInteraction.Cancel, is PressInteraction.Release -> {
                    repeating?.cancel()
                    if (event is PressInteraction.Cancel) held = false
                }
                else -> Unit
            }
        }
    }
    FilledTonalIconButton(
        enabled = enabled,
        interactionSource = source,
        shapes = IconButtonDefaults.shapes(),
        onClick = {
            if (!held) latest()
            held = false
        }
    ) { Icon(icon, description, Modifier.size(19.dp)) }
}

@Composable
private fun FineValueDialog(
    label: String,
    initial: Int,
    range: IntRange,
    step: Int,
    dismiss: () -> Unit,
    confirm: (Int) -> Unit
) {
    var draft by rememberSaveable { mutableStateOf(initial.toString()) }
    val number = draft.toIntOrNull()?.takeIf { it in range && ((it - range.first) % step == 0 || it == range.last) }
    val hint = "${range.first} – ${range.last}" + if (step > 1) "  ·  ±$step" else ""
    WtaAlertDialog(
        title = label,
        onDismissRequest = dismiss,
        content = {
            val focus = remember { FocusRequester() }
            LaunchedEffect(focus) { focus.requestFocus() }
            WtaTextField(
                value = draft,
                onValueChange = { raw ->
                    val digits = if (range.first < 0) raw.removePrefix("-") else raw
                    if (digits.length <= 10 && digits.all { it.isDigit() }) draft = raw
                },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                trailingIcon = {
                    if (draft.isNotEmpty()) IconButton(onClick = { draft = "" }) {
                        Icon(Icons.Outlined.Clear, Strings.clear)
                    }
                },
                singleLine = true,
                supportingText = hint,
                isError = draft.isNotEmpty() && draft != "-" && number == null,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (range.first < 0) KeyboardType.Ascii else KeyboardType.Number,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { number?.let(confirm) })
            )
        },
        confirmButton = { TextButton(enabled = number != null, onClick = { number?.let(confirm) }) { Text(Strings.btnConfirm) } },
        dismissButton = { TextButton(onClick = dismiss) { Text(Strings.cancel) } }
    )
}
