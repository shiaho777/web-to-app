package com.webtoapp.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.AppLanguage
import com.webtoapp.core.i18n.LanguageManager
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.animation.startupActionColors
import com.webtoapp.ui.design.WtaAlertDialog
import com.webtoapp.ui.design.WtaButton
import com.webtoapp.ui.design.WtaButtonSize
import com.webtoapp.ui.design.WtaPopIn
import com.webtoapp.ui.design.WtaPopOut
import com.webtoapp.ui.design.WtaSectionDivider
import com.webtoapp.ui.design.WtaSettingCard
import com.webtoapp.ui.design.WtaSettingRow
import com.webtoapp.ui.design.WtaSize
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.design.rememberHapticClick
import com.webtoapp.ui.design.wtaControlIndication
import com.webtoapp.ui.theme.LocalShowDescriptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.Locale

internal fun preferredLanguage(locales: List<Locale>): AppLanguage? =
    locales.firstNotNullOfOrNull { locale ->
        AppLanguage.entries.firstOrNull { it.code == locale.language }
    }

@Composable
private fun deviceLanguage(): AppLanguage? {
    val locales = LocalConfiguration.current.locales
    return remember(locales) { preferredLanguage(List(locales.size()) { locales[it] }) }
}

internal fun languageOrder(first: AppLanguage): List<AppLanguage> =
    listOf(first) + (AppLanguage.entries - first)

internal fun AppLanguage.localizedName(language: AppLanguage): String? {
    if (this == language) return null
    val name = locale.getDisplayLanguage(language.locale)
    return name.replaceFirstChar { it.titlecase(language.locale) }
        .takeUnless { it.isBlank() || it.equals(nativeName, ignoreCase = true) }
}

internal data class LanguagePreview(
    val title: String,
    val hint: String,
    val deviceLabel: String,
    val action: String
)

internal fun languagePreview(language: AppLanguage): LanguagePreview {
    val preview = Snapshot.takeMutableSnapshot()
    return try {
        preview.enter {
            Strings.setLanguage(language)
            LanguagePreview(
                Strings.languagePickerTitle,
                Strings.languagePickerHint,
                Strings.deviceLanguage,
                Strings.continueInLanguage
            )
        }
    } finally {
        preview.dispose()
    }
}

private class LanguageSaveState(
    private val manager: LanguageManager,
    private val scope: CoroutineScope
) {
    var saving by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set

    fun save(language: AppLanguage, onSaved: () -> Unit = {}) {
        if (saving) return
        saving = true
        failed = false
        scope.launch {
            try {
                manager.setLanguage(language)
            } catch (_: IOException) {
                failed = true
                saving = false
                return@launch
            }
            onSaved()
        }
    }
}

@Composable
private fun rememberLanguageSaveState(): LanguageSaveState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return remember(context, scope) { LanguageSaveState(LanguageManager.getInstance(context), scope) }
}

@Composable
fun LanguageSelectorButton(
    onLanguageChanged: () -> Unit = {},
    buttonSize: Dp = 44.dp
) {
    var showDialog by rememberSaveable { mutableStateOf(false) }
    IconButton(onClick = { showDialog = true }, modifier = Modifier.size(buttonSize)) {
        Icon(
            imageVector = Icons.Outlined.Language,
            contentDescription = Strings.languageSettings,
            modifier = Modifier.size(WtaSize.Icon),
            tint = MaterialTheme.colorScheme.onSurface
        )
    }
    if (showDialog) {
        LanguageSelectionDialog(onLanguageChanged, onDismiss = { showDialog = false })
    }
}

@Composable
fun LanguageSettingsCard(onLanguageChanged: () -> Unit = {}) {
    var showDialog by rememberSaveable { mutableStateOf(false) }
    WtaSettingCard {
        WtaSettingRow(
            title = Strings.languageSettings,
            icon = Icons.Outlined.Language,
            onClick = { showDialog = true },
            trailing = { Text(Strings.lang.nativeName) }
        )
    }
    if (showDialog) {
        LanguageSelectionDialog(onLanguageChanged, onDismiss = { showDialog = false })
    }
}

@Composable
internal fun LanguageSelectionDialog(onLanguageChanged: () -> Unit, onDismiss: () -> Unit) {
    val state = rememberLanguageSaveState()
    val current = Strings.lang
    val device = deviceLanguage()
    WtaAlertDialog(
        onDismissRequest = { if (!state.saving) onDismiss() },
        title = Strings.languageSettings,
        content = {
            LanguageList(
                device = device,
                deviceLabel = Strings.deviceLanguage,
                first = current,
                selected = current,
                enabled = !state.saving,
                modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                onSelect = { language ->
                    if (language == current) {
                        onDismiss()
                    } else {
                        state.save(language) {
                            onDismiss()
                            onLanguageChanged()
                        }
                    }
                }
            )
            if (state.failed) LanguageSaveError()
        },
        confirmButton = {
            TextButton(enabled = !state.saving, onClick = onDismiss) { Text(Strings.btnCancel) }
        }
    )
}

@Composable
private fun LanguageSaveError() {
    Text(
        text = Strings.saveFailed,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyMedium
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FirstLaunchLanguageScreen() {
    val device = deviceLanguage()
    val first = device ?: AppLanguage.ENGLISH
    var draft by rememberSaveable { mutableStateOf<AppLanguage?>(null) }
    val selected = draft ?: first
    val preview = remember(selected) { languagePreview(selected) }
    val state = rememberLanguageSaveState()
    val motion = MaterialTheme.motionScheme
    val direction = if (selected.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier.widthIn(max = 560.dp).fillMaxSize()
                    .padding(horizontal = WtaSpacing.ScreenHorizontal)
            ) {
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())
                        .padding(vertical = WtaSpacing.ScreenVertical),
                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.ExtraLarge, Alignment.CenterVertically)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.Small),
                        verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                    ) {
                        Text(
                            text = preview.title,
                            modifier = Modifier.semantics { heading() },
                            style = MaterialTheme.typography.headlineMediumEmphasized,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (LocalShowDescriptions.current) {
                            Text(
                                text = preview.hint,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        LanguageList(
                            device = device,
                            deviceLabel = preview.deviceLabel,
                            first = first,
                            selected = selected,
                            enabled = !state.saving,
                            modifier = Modifier.padding(WtaSpacing.Tiny),
                            onSelect = { draft = it }
                        )
                    }
                }
                if (state.failed) LanguageSaveError()
                WtaButton(
                    onClick = { state.save(selected) },
                    enabled = !state.saving,
                    size = WtaButtonSize.Large,
                    colors = startupActionColors(),
                    modifier = Modifier.fillMaxWidth().padding(
                        top = WtaSpacing.Small, bottom = WtaSpacing.ScreenVertical
                    )
                ) {
                    Crossfade(
                        targetState = preview.action,
                        animationSpec = motion.fastEffectsSpec(),
                        label = "languagePreview"
                    ) { action ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = action,
                                modifier = Modifier.weight(1f, fill = false),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(WtaSize.Icon))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LanguageList(
    device: AppLanguage?,
    deviceLabel: String,
    first: AppLanguage,
    selected: AppLanguage,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onSelect: (AppLanguage) -> Unit
) {
    val languages = remember(first) { languageOrder(first) }
    val stacked = LocalDensity.current.fontScale > 1.3f || LocalConfiguration.current.screenWidthDp < 360
    Column(modifier.fillMaxWidth().selectableGroup()) {
        languages.forEachIndexed { index, language ->
            if (index > 0) {
                WtaSectionDivider(Modifier.graphicsLayer {
                    alpha = if (selected == language || selected == languages[index - 1]) 0f else 1f
                })
            }
            val localized = remember(language, selected) { language.localizedName(selected) }
            LanguageOption(
                language = language,
                supportingText = when {
                    language.translationInProgress -> Strings.translationInProgressBadge
                    language == device -> deviceLabel
                    else -> localized
                },
                stacked = stacked,
                selected = language == selected,
                enabled = enabled,
                onClick = { onSelect(language) }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LanguageOption(
    language: AppLanguage,
    supportingText: String?,
    stacked: Boolean,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val background by animateColorAsState(
        if (selected) lerp(colors.primaryContainer, colors.onPrimaryContainer, .09f)
        else colors.surface.copy(alpha = 0f),
        MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "languageSelection"
    )
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(background)
            .selectable(
                selected = selected,
                onClick = rememberHapticClick(onClick),
                enabled = enabled,
                role = Role.RadioButton,
                interactionSource = null,
                indication = wtaControlIndication()
            )
            .heightIn(min = 56.dp)
            .padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.Small),
        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val name: @Composable () -> Unit = {
            Text(
                text = language.nativeName,
                style = if (selected) MaterialTheme.typography.titleMediumEmphasized else MaterialTheme.typography.titleMedium,
                color = if (selected) colors.onPrimaryContainer else colors.onSurface
            )
        }
        val detail: @Composable () -> Unit = {
            if (supportingText != null) {
                Text(
                    text = supportingText,
                    textAlign = if (stacked) TextAlign.Start else TextAlign.End,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant
                )
            }
        }
        if (stacked) {
            Column(Modifier.weight(1f)) {
                name()
                detail()
            }
        } else {
            Box(Modifier.weight(1f)) { name() }
            Box(Modifier.weight(1.25f), contentAlignment = Alignment.CenterEnd) { detail() }
        }
        AnimatedVisibility(visible = selected, enter = WtaPopIn, exit = WtaPopOut) {
            Icon(Icons.Rounded.CheckCircle, null, Modifier.size(WtaSize.Icon), tint = colors.onPrimaryContainer)
        }
    }
}
