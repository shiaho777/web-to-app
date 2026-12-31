package com.webtoapp.ui.components

import com.webtoapp.ui.theme.ifDescriptionsShown
import androidx.compose.animation.AnimatedVisibility
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.animation.CardCollapseTransition
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.BgmConfig
import com.webtoapp.data.model.BgmPlayMode
import com.webtoapp.data.model.PresetLrcThemes
import com.webtoapp.ui.design.*
import com.webtoapp.ui.shell.*
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.webtoapp.core.apkbuilder.previewBgmConfig
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.LrcLine
import com.webtoapp.data.model.LrcTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BgmCard(
    enabled: Boolean,
    config: BgmConfig,
    onEnabledChange: (Boolean) -> Unit,
    onConfigChange: (BgmConfig) -> Unit
) {
    var showSelectorDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf(false) }
    if (preview) MusicPreview(config) { preview = false }
    val primary = MaterialTheme.colorScheme.primary

    WtaSettingCard {
        Column {
            WtaToggleRow(
                icon = Icons.Outlined.MusicNote,
                title = Strings.bgmTitle,
                checked = enabled,
                onCheckedChange = onEnabledChange
            )
            AnimatedVisibility(
                visible = wtaSettingChildrenVisible(Strings.bgmTitle, enabled),
                enter = CardExpandTransition,
                exit = CardCollapseTransition
            ) {
                Column(
                    modifier = Modifier.padding(bottom = WtaSpacing.ContentGap),
                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)
                ) {

                    val playlist = config.playlist
                    val summary = if (playlist.isEmpty()) Strings.selectMusic.ifDescriptionsShown()
                        else playlist.take(2).joinToString("、") { it.name } +
                            if (playlist.size > 2) " " + Strings.andMoreTracks.format(playlist.size - 2) else ""
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val buttonWidth = maxWidth * .42f
                        Row(Modifier.fillMaxWidth().padding(end = WtaSpacing.Small), verticalAlignment = Alignment.CenterVertically) {
                            WtaSettingRow(
                                title = Strings.bgmLibraryTitle,
                                modifier = Modifier.weight(1f),
                                titleStyle = MaterialTheme.typography.titleSmall,
                                subtitle = summary,
                                subtitleMaxLines = 2,
                                showIconPlate = false,
                                icon = Icons.Outlined.LibraryMusic,
                                contentPadding = PaddingValues(start = WtaSpacing.RowHorizontal, end = WtaSpacing.Tiny, top = 4.dp, bottom = 4.dp),
                                onClick = { showSelectorDialog = true }
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(18.dp))
                            }
                            TextButton(
                                onClick = { preview = true },
                                modifier = Modifier.widthIn(max = buttonWidth).wtaSettingAnchor(Strings.preview)
                            ) {
                                Icon(Icons.Outlined.Headphones, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(WtaSpacing.Tiny))
                                Text(if (playlist.isEmpty()) Strings.announcementSample else Strings.preview, textAlign = TextAlign.Center)
                            }
                        }
                    }

                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal),
                        verticalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)
                    ) {
                        WtaLabeledChoices(
                            Strings.playMode, listOf(Strings.loopMode, Strings.sequentialMode, Strings.shuffleMode),
                            BgmPlayMode.entries.indexOf(config.playMode), enabled = enabled
                        ) { onConfigChange(config.copy(playMode = BgmPlayMode.entries[it])) }
                        Row(
                            modifier = Modifier.fillMaxWidth().wtaSettingAnchor(Strings.volume),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.VolumeUp, Strings.volume, Modifier.size(20.dp), tint = primary)
                            Slider(
                                value = config.volume, enabled = enabled,
                                onValueChange = { onConfigChange(config.copy(volume = it)) },
                                modifier = Modifier.weight(1f)
                            )
                            Text((config.volume * 100).toInt().toString() + "%", style = MaterialTheme.typography.labelLarge,
                                color = primary, modifier = Modifier.widthIn(min = 44.dp), textAlign = TextAlign.End)
                        }
                        WtaOptionGrid(
                            listOf(
                                WtaOption(Strings.autoPlay, config.autoPlay, Icons.Outlined.PlayCircle, enabled = enabled) {
                                    onConfigChange(config.copy(autoPlay = it))
                                },
                                WtaOption(Strings.showLyrics, config.showLyrics, Icons.Outlined.Subtitles, enabled = enabled) {
                                    onConfigChange(config.copy(showLyrics = it))
                                },
                                WtaOption(Strings.bgmFloatingPlayer, config.showFloatingPlayer != false,
                                    Icons.Outlined.OpenWith, enabled = enabled) {
                                    onConfigChange(config.copy(showFloatingPlayer = it))
                                },
                                WtaOption(Strings.bgmNotificationPlayer, config.showNotificationPlayer != false,
                                    Icons.Outlined.Notifications, enabled = enabled) {
                                    onConfigChange(config.copy(showNotificationPlayer = it))
                                }
                            ), 2
                        )
                    }
                    AnimatedVisibility(
                        visible = wtaSettingChildrenVisible(Strings.showLyrics, config.showLyrics),
                        enter = CardExpandTransition,
                        exit = CardCollapseTransition
                    ) {
                        WtaSettingRow(
                            title = Strings.selectLyricsTheme,
                            titleStyle = MaterialTheme.typography.titleSmall,
                            icon = Icons.Outlined.Palette,
                            showIconPlate = false,
                            enabled = enabled && config.showLyrics,
                            onClick = { showThemeDialog = true }
                        ) {
                            Text(PresetLrcThemes.resolve(config.lrcTheme).name, Modifier.weight(1f, fill = false),
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }

    if (showSelectorDialog) {
        BgmSelectorDialog(
            currentConfig = config,
            onDismiss = { showSelectorDialog = false },
            onConfirm = { newConfig ->
                onConfigChange(newConfig)
                showSelectorDialog = false
            }
        )
    }

    if (showThemeDialog) {
        LrcThemeDialog(
            currentTheme = PresetLrcThemes.resolve(config.lrcTheme),
            onDismiss = { showThemeDialog = false },
            onSelect = { theme ->
                onConfigChange(config.copy(lrcTheme = theme))
                showThemeDialog = false
            }
        )
    }
}

internal fun LrcTheme.renderTheme() = com.webtoapp.core.shell.LrcShellTheme(
    id = id, name = name, fontFamily = fontFamily, fontSize = fontSize, textColor = textColor,
    highlightColor = highlightColor, backgroundColor = backgroundColor, strokeColor = strokeColor,
    strokeWidth = strokeWidth, shadowEnabled = shadowEnabled, animationType = animationType.name,
    position = position.name, showTranslation = showTranslation
)

internal fun sampleLyric(second: Boolean) = if (second) {
    LrcLine(0, 5000, Strings.playerSampleNext, Strings.playerTranslationNext)
} else {
    LrcLine(0, 5000, Strings.playerSampleLine, Strings.playerTranslationLine)
}

@Composable
internal fun lyricBackdrop(theme: com.webtoapp.core.shell.LrcShellTheme?) =
    if (theme?.backgroundColor?.startsWith("#00") == true) MaterialTheme.colorScheme.inverseSurface
    else MaterialTheme.colorScheme.surfaceContainerHigh

@Composable
private fun MusicPreview(config: BgmConfig, close: () -> Unit) {
    val tracks = remember(config) { config.playlist.sortedBy { it.sortOrder } }
    val playback = remember(config) {
        WebApp(name = "", url = "", bgmEnabled = true, bgmConfig = config.copy(
            autoPlay = false, showNotificationPlayer = false, showFloatingPlayer = true
        )).previewBgmConfig(tracks)
    }
    val player = rememberBgmPlayerState(LocalContext.current, playback, true, tracks)
    val path = player?.coverPath
    val cover by produceState<Any?>(null, player, path) {
        value = null
        value = path?.let { player?.coverModel(it) }
    }
    var time by remember { mutableLongStateOf(62200L) }
    var playing by remember { mutableStateOf(false) }
    LaunchedEffect(playing) {
        while (playing) {
            kotlinx.coroutines.delay(100)
            time = (time + 100) % 218000L
        }
    }
    val position = player?.elapsed ?: time
    val duration = player?.duration ?: 218000L
    val lyrics = player?.currentLrcData
    val line = if (player == null) sampleLyric(position / 5000 % 2 == 1L)
        else lyrics?.lines?.getOrNull(player.currentLrcLineIndex)
    val progress = if (player == null || line == null) (position % 5000) / 5000f
        else (position - line.startTime).toFloat() / (line.endTime - line.startTime).coerceAtLeast(1)
    val theme = playback.bgmLrcTheme
    WtaSheet(onDismiss = close) { closeWith ->
        Column(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 480.dp).fillMaxWidth()
            .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 6.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                Icon(Icons.Outlined.Headphones, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                Text(if (player == null) Strings.silentMusicDemo else Strings.preview, style = MaterialTheme.typography.titleSmall)
            }
            WtaReveal(config.showLyrics && (lyrics != null || player == null)) {
                Box(Modifier.fillMaxWidth().heightIn(min = 120.dp)
                    .background(lyricBackdrop(theme), RoundedCornerShape(WtaRadius.Preview)).padding(12.dp),
                    contentAlignment = lyricAlignment(theme)) {
                    if (line != null) LyricCard(line, theme, progress)
                    else Text(player?.title.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center), style = MaterialTheme.typography.bodyMedium)
                }
            }
            MusicPanel(player?.title ?: Strings.playerSampleTitle, player?.isPlaying ?: playing, position, duration, cover,
                onSeek = { if (player != null) player.seek(it) else time = it },
                onToggle = { if (player != null) player.toggle() else playing = !playing },
                onPrevious = { if (player != null) player.previous() else time = (time - 5000).coerceAtLeast(0L) },
                onNext = { if (player != null) player.next() else time = (time + 5000) % duration },
                onClose = { closeWith(close) })
        }
    }
}
