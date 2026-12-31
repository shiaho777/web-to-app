package com.webtoapp.ui.agent.components

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.outlined.OpenInFull
import com.webtoapp.ui.design.WtaLineViewer
import com.webtoapp.ui.components.WorkspaceDialog
import kotlinx.coroutines.delay
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.automirrored.rounded.WrapText
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.WtaIconButton
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.design.progressMotionEnabled

internal data class TextSegment(
    val isCode: Boolean,
    val text: String,
    val language: String? = null
)

internal fun parseTextSegments(text: String): List<TextSegment> {
    if (text.isEmpty()) return emptyList()
    val out = mutableListOf<TextSegment>()
    var i = 0
    val n = text.length
    while (i < n) {
        val fence = text.indexOf("```", i)
        if (fence < 0) {
            out += TextSegment(false, text.substring(i))
            break
        }
        if (fence > i) out += TextSegment(false, text.substring(i, fence))
        val langStart = fence + 3
        val nlAfterLang = text.indexOf('\n', langStart)
        val (langEnd, codeStart) = if (nlAfterLang < 0) langStart to langStart
        else nlAfterLang to (nlAfterLang + 1)
        val lang = text.substring(langStart, langEnd).trim().takeIf { it.isNotEmpty() }
        val close = text.indexOf("```", codeStart)
        if (close < 0) {
            out += TextSegment(true, text.substring(codeStart), lang)
            return out
        }
        out += TextSegment(true, text.substring(codeStart, close), lang)
        i = close + 3
        if (i < n && text[i] == '\n') i++
    }
    return out
}

@Composable
fun RichAssistantText(
    text: String,
    onSurface: Color,
    streamingCaret: Boolean = false,
    modifier: Modifier = Modifier
) {
    val segments = remember(text) { parseTextSegments(text) }
    Column(modifier = modifier.fillMaxWidth()) {
        segments.forEachIndexed { idx, seg ->
            val isLast = idx == segments.lastIndex
            if (seg.isCode) {
                if (idx > 0) Spacer(Modifier.size(WtaSpacing.ContentGap))
                CodeBlock(
                    code = seg.text.trimEnd('\n'),
                    language = seg.language,
                    showCaret = streamingCaret && isLast
                )
                Spacer(Modifier.size(WtaSpacing.Tiny))
            } else if (seg.text.isNotEmpty()) {
                MarkdownText(
                    text = seg.text,
                    color = onSurface,
                    showCaret = streamingCaret && isLast
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CodeBlock(
    code: String,
    language: String?,
    showCaret: Boolean = false,
    maxHeightDp: Int = 320
) {
    val clipboard = LocalClipboardManager.current
    val colors = MaterialTheme.colorScheme
    var wrap by rememberSaveable { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val title = language?.takeIf { it.isNotBlank() }?.lowercase() ?: Strings.code
    if (expanded) {
        WorkspaceDialog(onDismissRequest = { expanded = false }) {
            WtaLineViewer(code, title, { expanded = false }, Modifier.fillMaxSize())
        }
    }
    var copied by remember(code) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1400)
            copied = false
        }
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.surfaceContainerHigh,
        shape = MaterialTheme.shapes.large
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = WtaSpacing.Medium, end = WtaSpacing.Tiny),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                WtaIconButton({ expanded = true }, Icons.Outlined.OpenInFull, Strings.expand)
                IconToggleButton(checked = wrap, onCheckedChange = { wrap = it }) {
                    Icon(Icons.AutoMirrored.Rounded.WrapText, Strings.codeEditorSoftWrap, Modifier.size(20.dp))
                }
                WtaIconButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(code))
                        copied = true
                    },
                    icon = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                    contentDescription = if (copied) Strings.copied else Strings.agentCodeCopy,
                    tonal = copied
                )
            }

            val hScroll = rememberScrollState()
            val vScroll = rememberScrollState()
            val bodyModifier = Modifier.fillMaxWidth()
                .then(if (showCaret) Modifier else Modifier.heightIn(max = maxHeightDp.dp).verticalScroll(vScroll))
                .then(if (wrap) Modifier else Modifier.horizontalScroll(hScroll))
                .padding(horizontal = WtaSpacing.Medium, vertical = WtaSpacing.Small + 2.dp)
            Box(modifier = bodyModifier) {
                SelectionContainer {
                    val highlighted = remember(code, language, showCaret, colors) {
                        if (showCaret) null else SyntaxHighlight.highlight(code, language, colors)
                    }
                    if (highlighted != null) {
                        Text(
                            text = highlighted,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp
                            )
                        )
                    } else {
                        Text(
                            text = AnnotatedString(code).withStreamingCaret(showCaret),
                            inlineContent = streamingCaretContent(showCaret, colors.onSurface),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = colors.onSurface
                            )
                        )
                    }
                }
            }
        }
    }
}

private const val CaretId = "stream-caret"
private val caret = buildAnnotatedString { appendInlineContent(CaretId, "\u200B") }

internal fun AnnotatedString.withStreamingCaret(visible: Boolean): AnnotatedString =
    if (visible) this + caret else this

@Composable
internal fun streamingCaretContent(visible: Boolean, color: Color): Map<String, InlineTextContent> {
    if (!visible) return emptyMap()
    return remember(color) {
        mapOf(CaretId to InlineTextContent(Placeholder(0.6.em, 1.em, PlaceholderVerticalAlign.TextCenter)) {
            val opacity = if (progressMotionEnabled()) {
                rememberInfiniteTransition(label = CaretId).animateFloat(
                    initialValue = 1f,
                    targetValue = 0.2f,
                    animationSpec = infiniteRepeatable(tween(550), RepeatMode.Reverse),
                    label = "caret-opacity"
                )
            } else null
            Canvas(Modifier.fillMaxSize()) { drawRect(color, alpha = opacity?.value ?: 1f) }
        })
    }
}
