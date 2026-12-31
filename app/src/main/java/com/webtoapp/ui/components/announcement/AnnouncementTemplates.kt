@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.webtoapp.ui.components.announcement

import com.webtoapp.ui.design.WtaWindowDialog
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogProperties
import com.webtoapp.core.announcement.AnnouncementPalette
import com.webtoapp.core.announcement.palette
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.Announcement

data class AnnouncementConfig(
    val announcement: Announcement,
    val customIconBitmap: android.graphics.Bitmap? = null
)

internal fun String.announcementColor() = Color(0xFF000000 or toLong(16))

internal val AnnouncementPalette.typeface get() = if (serif)
    androidx.compose.ui.text.font.FontFamily.Serif else androidx.compose.ui.text.font.FontFamily.Default

internal val AnnouncementPalette.weight get() = when {
    heavy -> FontWeight.ExtraBold
    serif -> FontWeight.Medium
    else -> FontWeight.SemiBold
}

@Composable
internal fun AnnouncementBadge(config: AnnouncementConfig, accent: Color, modifier: Modifier = Modifier) {
    val bitmap = config.customIconBitmap
    Box(modifier.clip(RoundedCornerShape(32)).background(accent.copy(alpha = .065f)), contentAlignment = Alignment.Center) {
        if (bitmap == null) {
            Icon(Icons.Outlined.Campaign, null, Modifier.fillMaxSize(.6f), tint = accent)
        } else {
            Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

@Composable
private fun AnnouncementBody(note: Announcement, art: AnnouncementPalette) {
    if (note.content.isBlank()) return
    if (!note.contentIsHtml) {
        Text(note.content, color = art.ink.announcementColor().copy(alpha = .82f), fontSize = 16.sp, lineHeight = 26.sp,
            fontFamily = art.typeface, modifier = Modifier.fillMaxWidth(),
            textAlign = if (art.centered) TextAlign.Center else TextAlign.Start)
        return
    }
    val page = remember(note.content, art) {
        """
        <!DOCTYPE html><html dir="auto"><head>
        <meta name="viewport" content="width=device-width, initial-scale=1.0">
        <style>
          html,body{margin:0;padding:0;background:transparent;color:#${art.ink};
            font-family:${if (art.serif) "serif" else "system-ui,sans-serif"};text-align:${if (art.centered) "center" else "start"};font-size:16px;line-height:1.65;overflow-wrap:anywhere}
          body>:first-child{margin-top:0}body>:last-child{margin-bottom:0}
          img,video,iframe{max-width:100%;height:auto;border-radius:12px}
          a{color:#${art.accent}}table{max-width:100%}pre{white-space:pre-wrap}
          blockquote{margin:12px 0;padding-inline-start:12px;border-inline-start:3px solid #${art.accent}}
          ul,ol{padding-inline-start:1.5em}
        </style></head><body>${note.content}</body></html>
        """.trimIndent()
    }
    AndroidView(
        modifier = Modifier.fillMaxWidth(),
        factory = { context ->
            com.webtoapp.core.webview.WtaWebView(context).apply {
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                settings.javaScriptEnabled = false
                settings.domStorageEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                @Suppress("DEPRECATION")
                settings.allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                settings.allowUniversalAccessFromFileURLs = false
                settings.useWideViewPort = false
            }
        },
        onRelease = { it.destroy() },
        update = { web ->
            if (web.tag != page) {
                web.tag = page
                web.loadDataWithBaseURL(null, page, "text/html", "UTF-8", null)
            }
        }
    )
}

@Composable
internal fun MessageSurface(
    paper: Color,
    ink: Color,
    accent: Color,
    buttonInk: Color,
    confirm: String,
    required: Boolean,
    onDismiss: () -> Unit,
    outlined: Boolean = false,
    secondary: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    WtaWindowDialog(
        onDismissRequest = { if (!required) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !required,
            dismissOnClickOutside = !required,
            usePlatformDefaultWidth = false
        )
    ) {
        BoxWithConstraints(Modifier.padding(horizontal = 20.dp, vertical = 16.dp).widthIn(max = 440.dp)) {
            val stacked = maxWidth < 300.dp * LocalDensity.current.fontScale || confirm.length > 14
            val compact = maxHeight < 340.dp * LocalDensity.current.fontScale
            Surface(
                shape = MaterialTheme.shapes.extraLarge, color = paper, contentColor = ink,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    val confirmButton = @Composable {
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier.heightIn(min = 48.dp),
                            shapes = ButtonDefaults.shapes(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (outlined) accent.copy(alpha = .12f) else accent,
                                contentColor = if (outlined) accent else buttonInk
                            )
                        ) {
                            Text(confirm, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                        }
                    }
                    val action = @Composable {
                        val bar = Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 8.dp, bottom = 18.dp)
                        if (secondary != null && stacked) {
                            Column(bar) {
                                secondary()
                                Box(Modifier.align(Alignment.End)) { confirmButton() }
                            }
                        } else {
                            Row(bar, verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                                if (secondary != null) Box(Modifier.weight(1f)) { secondary() }
                                confirmButton()
                            }
                        }
                    }
                    Box(Modifier.weight(1f, fill = false)) {
                        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                            content()
                            if (compact) action()
                        }
                        if (!required) {
                            IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)) {
                                Box(Modifier.size(32.dp).background(paper.copy(alpha = .9f), CircleShape),
                                    contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.Close, Strings.close, Modifier.size(19.dp), tint = ink)
                                }
                            }
                        }
                    }
                    if (!compact) action()
                }
            }
        }
    }
}

@Composable
fun AnnouncementDialog(
    config: AnnouncementConfig,
    onDismiss: (Boolean) -> Unit,
    onLinkClick: ((String) -> Unit)? = null
) {
    val note = config.announcement
    val art = config.announcement.template.palette(MaterialTheme.colorScheme)
    val paper = art.paper.announcementColor()
    val ink = art.ink.announcementColor()
    val accent = art.accent.announcementColor()
    val plain = note.template == com.webtoapp.data.model.AnnouncementTemplateType.MINIMAL
    val canOptOut = note.allowNeverShow && !note.showOnce
    var never by rememberSaveable(note.version, canOptOut) { mutableStateOf(false) }

    MessageSurface(
        paper, ink, accent, art.buttonInk.announcementColor(),
        if (note.requireConfirmation) Strings.btnConfirm else Strings.gotIt,
        note.requireConfirmation,
        onDismiss = { onDismiss(canOptOut && never) }, outlined = art.outlined,
        secondary = if (!canOptOut) null else {
            {
                Row(Modifier.clip(MaterialTheme.shapes.medium).toggleable(never, role = Role.Checkbox) { never = it }
                    .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Checkbox(never, null, colors = CheckboxDefaults.colors(checkedColor = accent,
                        uncheckedColor = ink.copy(alpha = .55f), checkmarkColor = art.buttonInk.announcementColor()))
                    Text(Strings.announcementNeverAgain, color = ink.copy(alpha = .82f), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    ) {
        Column(
            Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 2.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = if (art.centered) Alignment.CenterHorizontally else Alignment.Start
        ) {
            val headline = note.title.ifBlank { Strings.bulletin }
            Row(
                Modifier.fillMaxWidth().padding(start = if (art.centered && !note.requireConfirmation) 32.dp else 0.dp,
                    end = if (note.requireConfirmation) 0.dp else 32.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp, if (art.centered) Alignment.CenterHorizontally else Alignment.Start)
            ) {
                if (note.showIcon) AnnouncementBadge(config, accent, Modifier.size(44.dp))
                Column(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(2.dp),
                    horizontalAlignment = if (art.centered) Alignment.CenterHorizontally else Alignment.Start) {
                    if (!plain && headline != Strings.bulletin) {
                        Text(Strings.bulletin, color = accent, style = MaterialTheme.typography.labelMedium)
                    }
                    Text(headline, color = ink, fontSize = art.size.sp, lineHeight = (art.size + 6).sp,
                        fontWeight = art.weight, fontFamily = art.typeface,
                        textAlign = if (art.centered) TextAlign.Center else TextAlign.Start)
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (note.content.isNotBlank() && !plain) {
                Surface(color = ink.copy(alpha = .045f), shape = MaterialTheme.shapes.large) {
                    Box(Modifier.fillMaxWidth().padding(16.dp)) { AnnouncementBody(note, art) }
                }
            } else AnnouncementBody(note, art)
            val url = note.linkUrl?.trim()
            if (!url.isNullOrEmpty() && onLinkClick != null) {
                TextButton(onClick = { onLinkClick(url) },
                    colors = ButtonDefaults.textButtonColors(contentColor = accent),
                    modifier = Modifier.align(if (art.centered) Alignment.CenterHorizontally else Alignment.Start)) {
                    Text(note.linkText?.takeIf { it.isNotBlank() } ?: Strings.viewDetails, Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.Outlined.OpenInNew, null, Modifier.size(18.dp))
                }
            }
        }
    }
}
