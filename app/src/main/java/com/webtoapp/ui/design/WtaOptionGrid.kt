package com.webtoapp.ui.design

import ui.feice.mochi.effect.content.mochiBounce
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

internal class WtaOption(
    val title: String,
    val checked: Boolean,
    val icon: ImageVector? = null,
    val label: String = title,
    val enabled: Boolean = true,
    val change: (Boolean) -> Unit
)

@Composable
internal fun WtaOptionGrid(
    options: List<WtaOption>,
    columns: Int,
    modifier: Modifier = Modifier,
    singleChoice: Boolean = false,
    compact: Boolean = false
) {
    if (options.isEmpty()) return
    val checks = LocalTonalControls.current && !singleChoice
    val style = if (checks) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.labelLarge
    val measure = rememberTextMeasurer()
    val density = LocalDensity.current
    val gap = WtaSpacing.Small
    val longest = with(density) {
        options.maxOf { measure.measure(it.label, style, softWrap = false).size.width }.toDp()
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val available = (maxWidth - gap * (columns - 1)) / columns
        val count = when {
            checks -> (columns downTo 1).firstOrNull { longest + 36.dp <= (maxWidth - gap * (it - 1)) / it } ?: 1
            compact && available >= maxOf(48.dp, longest + 10.dp) -> columns
            available >= 84.dp && longest <= (available - 22.dp) * 1.85f -> columns
            maxWidth >= 258.dp && density.fontScale < 1.6f -> minOf(2, columns)
            else -> 1
        }
        val width = (maxWidth - gap * (count - 1)) / count
        val stack = count > 1 && options.any { it.icon != null } && longest + 62.dp > width
        Column(verticalArrangement = Arrangement.spacedBy(if (checks) 0.dp else gap)) {
            options.chunked(count).forEach { line ->
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(gap)
                ) {
                    line.forEach { option ->
                        val cell = Modifier.weight(1f).fillMaxHeight()
                        if (checks) OptionCheck(option, cell) else OptionButton(option, stack, singleChoice, compact, cell)
                    }
                    if (checks) repeat(count - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun OptionCheck(option: WtaOption, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.heightIn(min = WtaSize.TouchTarget).wtaSettingAnchor(option.title)
            .clip(MaterialTheme.shapes.medium)
            .toggleable(option.checked, enabled = option.enabled, role = Role.Checkbox, onValueChange = hapticChange(option.change))
            .padding(start = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
    ) {
        Checkbox(checked = option.checked, onCheckedChange = null, enabled = option.enabled)
        Text(
            option.label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (option.enabled) colors.onSurface else colors.onSurface.copy(alpha = WtaAlpha.Disabled),
            modifier = if (option.label == option.title) Modifier else Modifier.semantics { contentDescription = option.title }
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun OptionButton(option: WtaOption, stack: Boolean, singleChoice: Boolean, compact: Boolean, modifier: Modifier) {
    val checked = option.checked
    val notify = hapticChange(option.change)
    TonalToggleButton(
        checked = checked,
        colors = if (LocalTonalControls.current) tonalChoiceColors() else ToggleButtonDefaults.tonalToggleButtonColors(),
        onCheckedChange = { next -> if (!singleChoice || next) notify(next) },
        enabled = option.enabled,
        modifier = modifier.heightIn(min = WtaSize.TouchTarget).wtaSettingAnchor(option.title).semantics {
            if (singleChoice) {
                role = Role.RadioButton
                selected = checked
            } else role = Role.Checkbox
        },
        contentPadding = PaddingValues(horizontal = if (compact) 4.dp else 8.dp, vertical = 8.dp)
    ) {
        val ink = LocalContentColor.current
        val check: @Composable () -> Unit = {
            WtaInline(checked) { Icon(Icons.Filled.Check, null, Modifier.size(15.dp)) }
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val label: @Composable () -> Unit = {
                Text(
                    text = option.label,
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center, color = ink,
                    modifier = if (option.label == option.title) Modifier else Modifier.semantics {
                        contentDescription = option.title
                    }
                )
            }
            if (compact) {
                label()
            } else if (stack && option.icon != null) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.weight(1f))
                        Icon(option.icon, null, Modifier.size(20.dp).mochiBounce(checked, .09f), tint = ink)
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) { check() }
                    }
                    label()
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    option.icon?.let { Icon(it, null, Modifier.size(18.dp).mochiBounce(checked, .09f), tint = ink) }
                    Box(Modifier.weight(1f, fill = false)) { label() }
                    check()
                }
            }
        }
    }
}
