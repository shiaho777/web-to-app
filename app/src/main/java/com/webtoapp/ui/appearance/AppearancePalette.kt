package com.webtoapp.ui.appearance

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Web
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.WtaAlertDialog
import com.webtoapp.ui.design.WtaTextField
import com.webtoapp.ui.design.wtaControlIndication
import com.webtoapp.ui.design.WtaLabeledChoices
import com.webtoapp.ui.design.WtaSelectableRow
import com.webtoapp.ui.design.WtaSettingCard
import com.webtoapp.ui.design.rememberHapticClick
import com.webtoapp.ui.theme.AppAccent
import com.webtoapp.ui.theme.LocalIsDarkTheme
import kotlinx.coroutines.launch

@Composable
internal fun AppearancePalette() {
    val state = LocalAppearance.current
    val prefs = LocalPreferences.current
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val chosen = Palette.entries.find { it.name == prefs.key }
    val dark = LocalIsDarkTheme.current
    val accentChoice = AppAccent.entries.find { it.name == prefs.key }
    var editing by rememberSaveable { mutableStateOf(false) }
    var showMore by rememberSaveable { mutableStateOf(false) }
    val sample = state.preview
    val title = when {
        sample != null -> sample.hex()
        chosen != null -> chosen.title + " · " + chosen.pale.hex()
        accentChoice != null -> accentChoice.getDisplayName()
        else -> prefs.key
    }
    WtaSettingCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(Strings.settingsThemeColor, style = MaterialTheme.typography.titleSmallEmphasized, modifier = Modifier.widthIn(max = 110.dp))
            Text(title, Modifier.padding(start = 8.dp).weight(1f), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            TextButton(
                onClick = { scope.launch { state.store.restoreDefaultColor() } },
                contentPadding = PaddingValues(horizontal = 4.dp),
                modifier = Modifier.widthIn(max = 112.dp)
            ) { Text(Strings.restoreDefault, textAlign = TextAlign.Center) }
        }
        val context = LocalContext.current
        val system = if (supportsSystemColors) {
            val preview = remember(context, prefs.tint, LocalConfiguration.current, SystemPaletteUpdates.current) {
                context.appearanceColors(AppAccent.DYNAMIC.name, prefs.tint)
            }
            if (dark) preview.dark else preview.light
        } else null
        val custom = chosen == null && accentChoice == null
        val extended = accentChoice != null && accentChoice != AppAccent.DYNAMIC
        val options = buildList {
            if (system != null) {
                add(PaletteOption(Strings.accentDynamic, Icons.Outlined.Palette, system.primaryContainer,
                    system.onPrimaryContainer, accentChoice == AppAccent.DYNAMIC) {
                    scope.launch { state.store.chooseColor(AppAccent.DYNAMIC.name) }
                })
            }
            Palette.entries.forEach { item ->
                add(PaletteOption(item.title, Icons.Outlined.Web, if (dark) item.deep else item.pale,
                    if (dark) item.pale else item.deep, item == chosen) {
                    scope.launch { state.store.chooseColor(item.name) }
                })
            }
            add(PaletteOption(Strings.customOption, Icons.Rounded.Edit,
                if (custom) colors.primaryContainer else colors.surfaceContainerHigh,
                if (custom) colors.onPrimaryContainer else colors.onSurface, custom, opensDialog = true) {
                editing = true
            })
            add(PaletteOption(Strings.more, Icons.Outlined.MoreHoriz,
                if (extended) colors.primaryContainer else colors.surfaceContainerHigh,
                if (extended) colors.onPrimaryContainer else colors.onSurface, extended, opensDialog = true) {
                showMore = true
            })
        }
        BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
            val columns = if (maxWidth < 272.dp || LocalDensity.current.fontScale > 1.15f) 2 else 4
            Column {
                options.chunked(columns).forEach { row ->
                    Row(Modifier.fillMaxWidth()) {
                        row.forEach { option -> PaletteSwatch(option, Modifier.weight(1f)) }
                        if (row.size < columns) Spacer(Modifier.weight((columns - row.size).toFloat()))
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        WtaLabeledChoices(Strings.appearanceTint, listOf(Strings.tintSoft, Strings.standard, Strings.tintRich), prefs.tint.ordinal) {
            scope.launch { state.store.setTint(Tint.entries[it]) }
        }
    }
    if (editing) ColorEditor(prefs.custom, { editing = false }) { hex ->
        scope.launch {
            state.store.chooseColor(hex)
            editing = false
        }
    }
    if (showMore) {
        val context = LocalContext.current
        WtaAlertDialog(
            onDismissRequest = { showMore = false },
            title = Strings.appearanceMore,
            confirmButton = { TextButton(onClick = { showMore = false }) { Text(Strings.btnCancel) } },
            content = {
                Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                    AppAccent.entries.filterNot { it == AppAccent.DYNAMIC }.forEach { accent ->
                        val schemes = remember(accent, context, prefs.tint, LocalConfiguration.current) {
                            context.appearanceColors(accent.name, prefs.tint)
                        }
                        val scheme = if (dark) schemes.dark else schemes.light
                        WtaSelectableRow(accent.getDisplayName(), accentChoice == accent, {
                            scope.launch { state.store.chooseColor(accent.name) }
                            showMore = false
                        }, leading = {
                            Box(Modifier.size(34.dp).background(scheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.Web, null, Modifier.size(22.dp), tint = scheme.onPrimaryContainer)
                            }
                        })
                    }
                }
            }
        )
    }
}

private data class PaletteOption(
    val title: String,
    val icon: ImageVector,
    val fill: Color,
    val ink: Color,
    val selected: Boolean,
    val opensDialog: Boolean = false,
    val onClick: () -> Unit
)

@Composable
private fun PaletteSwatch(option: PaletteOption, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val click = rememberHapticClick(option.onClick)
    val indication = wtaControlIndication(leadingMark = false)
    val action = if (option.opensDialog) {
        Modifier.clickable(interactionSource = null, indication = indication, role = Role.Button, onClick = click)
            .semantics { selected = option.selected }
    } else {
        Modifier.selectable(selected = option.selected, role = Role.RadioButton,
            interactionSource = null, indication = indication, onClick = { if (!option.selected) click() })
    }
    Column(
        modifier.clip(MaterialTheme.shapes.medium).then(action).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val ring = if (option.selected) Modifier.border(2.dp, colors.primary, MaterialTheme.shapes.large) else Modifier
        Box(Modifier.size(48.dp).then(ring), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(37.dp).background(option.fill, MaterialTheme.shapes.medium),
                contentAlignment = Alignment.Center
            ) {
                Icon(option.icon, null, Modifier.size(23.dp), tint = option.ink)
            }
            if (option.selected) Icon(
                Icons.Filled.Check, null, Modifier.align(Alignment.BottomEnd).size(16.dp)
                    .background(colors.primary, CircleShape).padding(2.dp), tint = colors.onPrimary
            )
        }
        Text(option.title, style = MaterialTheme.typography.labelMedium,
            color = if (option.selected) colors.primary else colors.onSurfaceVariant,
            textAlign = TextAlign.Center, modifier = Modifier.padding(top = 5.dp))
    }
}

@Composable
private fun ColorEditor(initial: String, dismiss: () -> Unit, apply: (String) -> Unit) {
    val state = LocalAppearance.current
    var draft by rememberSaveable { mutableStateOf(initial) }
    var hsv by rememberSaveable {
        mutableStateOf(FloatArray(3).apply {
            android.graphics.Color.colorToHSV((initial.parseSeed() ?: Palette.Fallback.pale).toArgb(), this)
        })
    }
    val parsed = draft.parseSeed()
    LaunchedEffect(parsed) { if (parsed != null) state.preview = parsed }
    DisposableEffect(state) { onDispose { state.preview = null } }
    WtaAlertDialog(
        onDismissRequest = dismiss,
        title = Strings.customColor,
        confirmButton = {
            TextButton(enabled = parsed != null, onClick = { parsed?.let { apply(it.hex()) } }) {
                Text(Strings.appearanceApply)
            }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(Strings.btnCancel) } },
        content = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(48.dp).background(parsed ?: Color.Transparent, MaterialTheme.shapes.medium))
                    WtaTextField(
                        value = draft,
                        onValueChange = { raw ->
                            draft = raw
                            raw.parseSeed()?.let { value ->
                                hsv = FloatArray(3).apply { android.graphics.Color.colorToHSV(value.toArgb(), this) }
                            }
                        },
                        label = Strings.hexColor, isError = parsed == null, singleLine = true
                    )
                }
                listOf(Strings.appearanceHue, Strings.mediaSaturation, Strings.mediaBrightness).forEachIndexed { index, label ->
                    Text(label, style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = hsv[index], valueRange = 0f..(if (index == 0) 360f else 1f),
                        onValueChange = { next ->
                            hsv = hsv.copyOf().apply { this[index] = next }
                            draft = Color(android.graphics.Color.HSVToColor(hsv)).hex()
                        }
                    )
                }
            }
        }
    )
}
