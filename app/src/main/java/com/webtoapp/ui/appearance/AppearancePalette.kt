package com.webtoapp.ui.appearance

import com.webtoapp.ui.design.WtaPopIn
import com.webtoapp.ui.design.WtaPopOut
import com.webtoapp.ui.components.ColorPickerDialog
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.lerp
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
import androidx.compose.material.icons.outlined.Web
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
    WtaSettingCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(Strings.settingsThemeColor, style = MaterialTheme.typography.titleMediumEmphasized)
                Text(
                    if (sample == null && accentChoice == AppAccent.DYNAMIC) title + " · " + colors.primary.hex() else title,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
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
                add(PaletteOption(Strings.accentDynamic, null, system.primaryContainer,
                    system.primary, accentChoice == AppAccent.DYNAMIC, accent = system.tertiaryContainer) {
                    scope.launch { state.store.chooseColor(AppAccent.DYNAMIC.name) }
                })
            }
            Palette.entries.forEach { item ->
                add(PaletteOption(item.title, null, if (dark) item.deep else item.pale,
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
        Spacer(Modifier.height(6.dp))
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
        Spacer(Modifier.height(16.dp))
        WtaLabeledChoices(Strings.appearanceTint, listOf(Strings.tintSoft, Strings.standard, Strings.tintRich), prefs.tint.ordinal) {
            scope.launch { state.store.setTint(Tint.entries[it]) }
        }
    }
    if (editing) ColorEditor(prefs.custom, { editing = false }) { hex ->
        scope.launch {
            state.store.chooseColor(hex)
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
    val icon: ImageVector?,
    val fill: Color,
    val ink: Color,
    val selected: Boolean,
    val opensDialog: Boolean = false,
    val accent: Color = lerp(fill, ink, .32f),
    val onClick: () -> Unit
)

@Composable
private fun PaletteSwatch(option: PaletteOption, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val click = rememberHapticClick(option.onClick)
    val indication = wtaControlIndication()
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
        val radius by animateDpAsState(
            if (option.selected) 15.dp else 26.dp,
            MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "paletteRadius"
        )
        val swatchSize by animateDpAsState(
            if (option.selected) 50.dp else 42.dp,
            MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "paletteSize"
        )
        Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
            val inner = RoundedCornerShape(radius.coerceAtLeast(0.dp))
            Box(
                Modifier.size(swatchSize).clip(inner).background(option.fill),
                contentAlignment = Alignment.Center
            ) {
                if (option.icon == null) {
                    Row(Modifier.fillMaxWidth().fillMaxHeight(.5f).align(Alignment.BottomCenter)) {
                        Spacer(Modifier.fillMaxHeight().weight(1f).background(option.ink))
                        Spacer(Modifier.fillMaxHeight().weight(1f).background(option.accent))
                    }
                } else {
                    Icon(option.icon, null, Modifier.size(21.dp), tint = option.ink)
                }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = option.selected,
                modifier = Modifier.align(if (option.icon == null) Alignment.Center else Alignment.BottomEnd),
                enter = WtaPopIn,
                exit = WtaPopOut
            ) {
                Icon(
                    Icons.Filled.Check, null,
                    Modifier.size(24.dp).background(colors.surfaceContainerLowest, CircleShape).padding(3.dp),
                    tint = colors.onSurface
                )
            }
        }
        Text(option.title, style = if (option.selected) MaterialTheme.typography.labelLargeEmphasized else MaterialTheme.typography.labelLarge,
            color = if (option.selected) colors.primary else colors.onSurfaceVariant,
            textAlign = TextAlign.Center, modifier = Modifier.padding(top = 5.dp))
    }
}

@Composable
private fun ColorEditor(initial: String, dismiss: () -> Unit, apply: (String) -> Unit) {
    val state = LocalAppearance.current
    DisposableEffect(state) { onDispose { state.preview = null } }
    ColorPickerDialog(
        currentColor = initial,
        onColorSelected = apply,
        onDismiss = dismiss,
        opaqueOnly = true,
        onPreview = { state.preview = it },
        confirmLabel = Strings.appearanceApply
    )
}
