package com.webtoapp.ui.shell

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.ui.text.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import com.webtoapp.data.model.LrcLine
import com.webtoapp.core.shell.LrcShellTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.webtoapp.core.bgm.bgmControlEnabled
import com.webtoapp.core.shell.ShellConfig
import com.webtoapp.core.i18n.Strings

@Composable
internal fun BoxScope.BgmOverlays(state: BgmPlayerState?) {
    if (state == null) return
    ShellLyricsOverlay(state.config, state)
    if (bgmControlEnabled(state.config.bgmShowFloatingPlayer)) {
        val path = state.coverPath
        val cover by produceState<Any?>(null, state, path) {
            value = null
            value = path?.let { state.coverModel(it) }
        }
        BgmFloatingPlayer(
            elapsed = state.elapsed,
            duration = state.duration,
            cover = cover,
            onSeek = state::seek,
            title = state.title,
            playing = state.isPlaying,
            onToggle = state::toggle,
            onPrevious = state::previous,
            onNext = state::next,
            onClose = state::pause
        )
    }
}

@Composable
private fun BoxScope.ShellLyricsOverlay(
    config: ShellConfig,
    bgmState: BgmPlayerState
) {
    val lrcData = bgmState.currentLrcData ?: return
    val line = lrcData.lines.getOrNull(bgmState.currentLrcLineIndex) ?: return
    if (!config.bgmShowLyrics) return
    val theme = config.bgmLrcTheme
    val fraction = (bgmState.elapsed - line.startTime).toFloat() / (line.endTime - line.startTime).coerceAtLeast(1)
    LyricCard(line, theme, fraction, Modifier.align(lyricAlignment(theme)).padding(16.dp))
}

internal fun lyricAlignment(theme: LrcShellTheme?) = when (theme?.position) {
    "TOP" -> Alignment.TopCenter
    "CENTER" -> Alignment.Center
    else -> Alignment.BottomCenter
}

@Composable
internal fun LyricCard(line: LrcLine, theme: LrcShellTheme?, progress: Float, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val preset = remember(theme) {
        theme?.let { com.webtoapp.data.model.PresetLrcThemes.getById(it.id) }
    }
    val followsTheme = theme == null || (preset != null && theme.textColor == preset.textColor &&
        theme.highlightColor == preset.highlightColor && theme.backgroundColor == preset.backgroundColor)
    val reversed = theme?.id == "dark" || theme?.id == "karaoke"
    val background = when {
        !followsTheme -> theme?.backgroundColor.toLrcColor(colors.surface)
        reversed -> colors.primary
        theme?.id == "minimal" -> colors.surface.copy(alpha = .94f)
        theme?.id in listOf("classic", "neon") -> colors.surfaceContainerLowest
        else -> colors.primaryContainer
    }
    val ink = when {
        !followsTheme -> theme?.textColor.toLrcColor(colors.onSurface)
        reversed -> colors.onPrimary
        theme?.id == "minimal" -> colors.onSurface
        theme?.id in listOf("classic", "neon") -> colors.primary
        else -> colors.onPrimaryContainer
    }
    val karaoke = followsTheme && theme?.animationType == "KARAOKE"
    val foreground = if (karaoke) ink.copy(alpha = .64f) else ink
    val highlight = if (followsTheme) ink else theme?.highlightColor.toLrcColor(colors.primary)
    val size = theme?.fontSize ?: 18f
    val stroke = theme?.strokeWidth ?: 0f
    val outline = theme?.strokeColor.toLrcColor(Color.Transparent)
    val animation = theme?.animationType
    val style = TextStyle(fontFamily = lrcFontFamily(theme?.fontFamily), fontWeight = FontWeight.SemiBold,
        fontSize = size.sp, lineHeight = (size * 1.38f).sp, textAlign = TextAlign.Center,
        shadow = if (theme?.shadowEnabled == true && !followsTheme) androidx.compose.ui.graphics.Shadow(colors.scrim.copy(.65f), blurRadius = 6f) else null)
    val motion = MaterialTheme.motionScheme
    AnimatedContent(targetState = line, modifier = modifier.background(background, MaterialTheme.shapes.large),
        contentAlignment = Alignment.Center, transitionSpec = {
            when (animation) {
                "SLIDE_UP" -> (slideInVertically(motion.defaultSpatialSpec()) { it } + fadeIn(motion.defaultEffectsSpec())) togetherWith (slideOutVertically(motion.defaultSpatialSpec()) { -it } + fadeOut(motion.fastEffectsSpec()))
                "SLIDE_LEFT" -> (slideInHorizontally(motion.defaultSpatialSpec()) { it } + fadeIn(motion.defaultEffectsSpec())) togetherWith (slideOutHorizontally(motion.defaultSpatialSpec()) { -it } + fadeOut(motion.fastEffectsSpec()))
                "SCALE" -> (scaleIn(motion.defaultSpatialSpec(), initialScale = .84f) + fadeIn(motion.defaultEffectsSpec())) togetherWith fadeOut(motion.fastEffectsSpec())
                "NONE", "KARAOKE", "TYPEWRITER" -> (EnterTransition.None togetherWith ExitTransition.None).using(null)
                else -> fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec())
            }
        }, label = "lyrics") { current ->
        val text = current.text
        val animated = animation == "KARAOKE" || animation == "TYPEWRITER"
        val boundaries = remember(text, animated) {
            if (!animated) emptyList() else {
                val iterator = java.text.BreakIterator.getCharacterInstance().apply { setText(text) }
                generateSequence(iterator.first()) { iterator.next().takeIf { it != java.text.BreakIterator.DONE } }.toList()
            }
        }
        val end = if (animated) boundaries[kotlin.math.ceil(progress.coerceIn(0f, 1f) * boundaries.lastIndex).toInt()] else text.length
        val display = buildAnnotatedString {
            append(text)
            if (animation == "KARAOKE") addStyle(SpanStyle(color = highlight), 0, end)
            if (animation == "TYPEWRITER") addStyle(SpanStyle(color = Color.Transparent, shadow = androidx.compose.ui.graphics.Shadow.None), end, text.length)
        }
        Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center) {
                if (stroke > 0f && outline != Color.Transparent) {
                    Text(if (animation == "TYPEWRITER") display else AnnotatedString(text), color = outline,
                        style = style.copy(drawStyle = androidx.compose.ui.graphics.drawscope.Stroke(
                            width = stroke * 2f, join = androidx.compose.ui.graphics.StrokeJoin.Round)))
                }
                Text(display, color = foreground, style = style)
            }
            current.translation?.takeIf { theme?.showTranslation != false && it.isNotBlank() }?.let {
                Text(it, Modifier.padding(top = 4.dp), color = ink.copy(alpha = ink.alpha * .82f),
                    style = style.copy(fontSize = (size * .78f).sp, lineHeight = (size * 1.1f).sp, fontWeight = FontWeight.Normal))
            }
        }
    }
}

internal fun String?.toLrcColor(fallback: Color): Color = try {
    Color(android.graphics.Color.parseColor(this ?: ""))
} catch (e: Exception) {
    fallback
}

internal fun lrcFontFamily(name: String?): androidx.compose.ui.text.font.FontFamily = when (name?.lowercase()) {
    "serif" -> androidx.compose.ui.text.font.FontFamily.Serif
    "monospace" -> androidx.compose.ui.text.font.FontFamily.Monospace
    "cursive" -> androidx.compose.ui.text.font.FontFamily.Cursive
    "sans-serif", "sans_serif" -> androidx.compose.ui.text.font.FontFamily.SansSerif
    else -> androidx.compose.ui.text.font.FontFamily.Default
}

@Composable
fun BoxScope.ShellErrorCard(
    errorMessage: String?,
    onDismiss: () -> Unit
) {
    errorMessage?.let { error ->
        Card(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer
            )
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Error,
                    null,
                    tint = MaterialTheme.colorScheme.error
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(error, modifier = Modifier.weight(weight = 1f, fill = true))
                TextButton(onClick = onDismiss) {
                    Text(Strings.cdClose)
                }
            }
        }
    }
}
