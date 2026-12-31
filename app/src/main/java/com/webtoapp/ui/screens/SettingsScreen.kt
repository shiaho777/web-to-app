package com.webtoapp.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.appearance.*
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.ThemeManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(onBack: () -> Unit = {}) {
    val manager = ThemeManager.getInstance(LocalContext.current)
    val scope = rememberCoroutineScope()
    val darkMode by manager.darkModeFlow.collectAsStateWithLifecycle()
    val fontSize by manager.fontSizeFlow.collectAsStateWithLifecycle()
    val corners by manager.cornerStyleFlow.collectAsStateWithLifecycle()
    val animations by manager.enableAnimationsFlow.collectAsStateWithLifecycle()
    val haptics by manager.enableHapticsFlow.collectAsStateWithLifecycle()
    val speed by manager.animationSpeedFlow.collectAsStateWithLifecycle()
    WtaScreen(title = Strings.multiWebAppearance, onBack = onBack) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(Modifier.wtaSettingAnchor(Strings.settingsDarkMode)) {
                ThemeChoices(darkMode) { scope.launch { manager.setDarkMode(it) } }
            }
            Box(Modifier.wtaSettingAnchor(Strings.settingsThemeColor)) { AppearancePalette() }
            FontCard(fontSize) { scope.launch { manager.setFontSize(it) } }
            WtaSettingCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
                WtaLabeledChoices(Strings.cornerStyleTitle, ThemeManager.CornerStyle.entries.map { it.getDisplayName() }, corners.ordinal) {
                    scope.launch { manager.setCornerStyle(ThemeManager.CornerStyle.entries[it]) }
                }
            }
            WtaSection(title = Strings.settingsAnimation) {
                WtaSettingCard {
                    WtaToggleRow(title = Strings.animEnableAll, checked = animations, onCheckedChange = {
                        scope.launch { manager.setEnableAnimations(it) }
                    })
                    WtaSectionDivider()
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                        WtaLabeledChoices(
                            Strings.animSpeedTitle,
                            ThemeManager.AnimationSpeed.entries.map { it.getDisplayName() },
                            speed.ordinal,
                            enabled = animations
                        ) { index ->
                            scope.launch { manager.setAnimationSpeed(ThemeManager.AnimationSpeed.entries[index]) }
                        }
                    }
                    WtaSectionDivider()
                    WtaToggleRow(title = Strings.animHaptics, checked = haptics, onCheckedChange = {
                        scope.launch { manager.setEnableHaptics(it) }
                    })
                }
            }
        }
    }
}

@Composable
private fun FontCard(size: ThemeManager.FontSize, chooseSize: (ThemeManager.FontSize) -> Unit) {
    val state = LocalAppearance.current
    val prefs = LocalPreferences.current
    val scope = rememberCoroutineScope()
    var importing by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            importing = true
            failed = false
            try {
                state.store.importFont(uri)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
            } finally {
                importing = false
            }
        }
    }
    val fonts = UiFont.available(prefs.file != null)
    val labels = fonts.map {
        when (it) {
            UiFont.MISANS -> Strings.appearanceMiSans
            UiFont.SYSTEM -> Strings.appearanceSystem
            UiFont.IMPORTED -> Strings.appearanceImported
        }
    }
    val unavailable = prefs.font == UiFont.IMPORTED && MaterialTheme.typography.bodyMedium.fontFamily == FontFamily.Default
    val current = if (unavailable || prefs.font !in fonts) UiFont.SYSTEM else prefs.font
    WtaSettingCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.TextFields, null, Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text(Strings.appearanceFont, style = MaterialTheme.typography.titleMediumEmphasized, modifier = Modifier.weight(1f).wtaSettingAnchor(Strings.appearanceFont))
            TextButton(
                onClick = { picker.launch(arrayOf("font/*", "application/x-font-ttf", "application/x-font-opentype", "application/octet-stream")) },
                enabled = !importing, modifier = Modifier.widthIn(max = 145.dp)
            ) { Text(if (importing) Strings.loading else Strings.appearanceImport) }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            Modifier.fillMaxWidth().padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(Strings.appearanceLetterSample, fontSize = 36.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(
                    if (current == UiFont.IMPORTED) prefs.name.orEmpty() else labels[fonts.indexOf(current)],
                    style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(Strings.appearanceSample, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (failed || unavailable) {
            Text(Strings.appearanceFontError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        if (fonts.size > 1) WtaSegmentedRow(labels, fonts.indexOf(current), {
            failed = false
            scope.launch { state.store.setFont(fonts[it]) }
        }, Modifier.fillMaxWidth())
        HorizontalDivider(Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
        WtaLabeledChoices(Strings.appearanceSize, ThemeManager.FontSize.entries.map { it.getDisplayName() }, size.ordinal) {
            chooseSize(ThemeManager.FontSize.entries[it])
        }
    }
}
