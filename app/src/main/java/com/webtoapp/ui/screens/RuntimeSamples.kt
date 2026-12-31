package com.webtoapp.ui.screens

import com.webtoapp.ui.design.WtaRadius
import com.webtoapp.ui.design.WtaWindowDialog
import com.webtoapp.ui.design.wtaEntrance
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.*
import com.webtoapp.ui.design.wtaSettingAnchor
import com.webtoapp.ui.shared.SplashCornerChip
import com.webtoapp.ui.shell.BrowserChromeBar
import com.webtoapp.ui.shell.ConsoleLevel
import com.webtoapp.ui.shell.ConsoleLogEntry
import com.webtoapp.ui.shell.ConsolePanel
import com.webtoapp.ui.shell.FindInPageBar
import com.webtoapp.ui.shell.translationButtonScript
import com.webtoapp.ui.webview.SplashOverlay
import com.webtoapp.util.JsStrings
import kotlinx.coroutines.delay

@Composable
private fun SamplePanel(
    label: String = Strings.previewExamplePanel,
    headerAction: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    val tones = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().wtaSettingAnchor(label), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = tones.primary)
            headerAction()
        }
        Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(tones.surfaceContainerLowest)) {
            content()
        }
    }
}

@Composable
internal fun BrowserToolbarSample(web: WebViewConfig) {
    val tones = MaterialTheme.colorScheme
    var second by remember { mutableStateOf(true) }
    var loading by remember { mutableStateOf(false) }
    var console by remember(web.toolbarShowConsole) { mutableStateOf(false) }
    var find by remember(web.toolbarShowFind) { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    val title = if (second) Strings.previewSecondPage else Strings.previewFirstPage
    val url = if (second) "https://example.org/read" else "https://example.org"
    val messages = remember { mutableStateListOf<ConsoleLogEntry>() }
    LaunchedEffect(title, loading) {
        if (loading) {
            delay(650)
            loading = false
        } else {
            if (messages.size >= 16) messages.removeAt(0)
            messages.add(ConsoleLogEntry(ConsoleLevel.INFO, title, url, 1, System.currentTimeMillis()))
        }
    }
    SamplePanel {
        BrowserChromeBar(
            title = title, showTitle = web.toolbarShowTitle, url = url, showUrl = web.toolbarShowUrl,
            applyInsets = false, containerColor = tones.surfaceContainerLowest,
            showBack = web.toolbarShowBack, canGoBack = second, onBack = { second = false },
            showForward = web.toolbarShowForward, canGoForward = !second, onForward = { second = true },
            showRefresh = web.toolbarShowRefresh, onRefresh = { loading = true },
            showConsoleButton = web.toolbarShowConsole, consoleExpanded = console,
            onToggleConsole = { console = !console; find = false },
            showFindButton = web.toolbarShowFind, findExpanded = find,
            onToggleFind = { find = !find; console = false }
        )
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (find) FindInPageBar(null, { find = false }, sample = "$title $url")
        if (console) {
            ConsolePanel(messages, expanded, { expanded = !expanded }, messages::clear, {}, { console = false },
                modifier = Modifier.heightIn(max = if (expanded) 284.dp else 148.dp), allowInput = false)
        }
    }
}

@Composable
private fun SampleBrand(name: String, icon: Any?, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier, verticalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val shape = RoundedCornerShape(WtaRadius.Preview)
        Box(Modifier.size(54.dp).clip(shape).background(colors.primaryContainer), Alignment.Center) {
            Icon(Icons.Outlined.Language, null, Modifier.size(28.dp), tint = colors.onPrimaryContainer)
            if (icon != null) AsyncImage(icon, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
        Text(name.ifBlank { "WebToApp" }, modifier = Modifier.padding(horizontal = 16.dp),
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, color = colors.onSurface)
    }
}

@Composable
internal fun SplashSample(
    config: SplashConfig, media: Any?, name: String, icon: Any?, clear: () -> Unit
) {
    var playing by remember(media) { mutableStateOf(false) }
    var showChip by remember(media, config, playing) { mutableStateOf(true) }
    val tones = MaterialTheme.colorScheme
    val video = config.type == SplashType.VIDEO && media != null
    val duration = if (video) ((config.videoEndMs - config.videoStartMs + 999) / 1000).toInt().coerceAtLeast(1)
        else config.duration.coerceAtLeast(1)
    val label = if (media == null) Strings.previewExamplePanel else Strings.splashPreview
    Column(Modifier.fillMaxWidth().wtaSettingAnchor(label)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = tones.primary)
            if (media != null && !video) IconButton(onClick = clear) { Icon(Icons.Outlined.Delete, Strings.remove) }
            TextButton(onClick = { playing = true }) {
                Icon(Icons.Outlined.PlayArrow, null, Modifier.size(18.dp))
                Text(Strings.play)
            }
        }
        Box(Modifier.fillMaxWidth()
            .height(if (config.orientation == SplashOrientation.LANDSCAPE) 128.dp else 164.dp)
            .clip(MaterialTheme.shapes.large).background(tones.surfaceContainerLowest)) {
            when {
                media == null -> SampleBrand(name, icon, Modifier.fillMaxSize())
                video -> FilledTonalIconButton(onClick = { playing = true }, modifier = Modifier.align(Alignment.Center)) {
                    Icon(Icons.Outlined.PlayArrow, Strings.play)
                }
                else -> AsyncImage(media, Strings.splashPreview, Modifier.fillMaxSize(),
                    contentScale = if (config.fillScreen) ContentScale.Crop else ContentScale.Fit)
            }
            if (showChip) {
                SplashCornerChip(config.showCountdown, duration, if (config.clickToSkip) ({ showChip = false }) else null,
                    Modifier.align(Alignment.TopEnd).padding(8.dp))
            } else {
                IconButton(onClick = { showChip = true }, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                    Icon(Icons.Outlined.Refresh, Strings.refresh, tint = tones.primary)
                }
            }
        }
    }
    if (!playing) return
    WtaWindowDialog(onDismissRequest = { playing = false }, properties = DialogProperties(usePlatformDefaultWidth = false), composeEntrance = true) {
        var seconds by remember { mutableIntStateOf(duration) }
        val stop = { playing = false }
        if (!video) {
            LaunchedEffect(duration) {
                while (seconds > 0) {
                    delay(1000)
                    seconds--
                }
                stop()
            }
        }
        val landscape = config.orientation == SplashOrientation.LANDSCAPE
        Column(
            Modifier.safeDrawingPadding().padding(12.dp).widthIn(max = if (landscape) 760.dp else 440.dp)
                .fillMaxWidth().wtaEntrance(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(Modifier.weight(1f, fill = false).aspectRatio(if (landscape) 16f / 9 else 9f / 16)
                .clip(MaterialTheme.shapes.extraLarge).background(tones.surfaceContainerLow)) {
                val skip = stop.takeIf { config.clickToSkip }
                if (media == null) {
                    SampleBrand(name, icon, Modifier.fillMaxSize())
                    SplashCornerChip(config.showCountdown, seconds, skip, Modifier.align(Alignment.TopEnd).padding(16.dp))
                } else {
                    SplashOverlay(config.copy(mediaPath = media.toString()), seconds, skip, stop)
                }
            }
            FilledTonalButton(onClick = stop, modifier = Modifier.padding(top = 10.dp)) { Text(Strings.close) }
        }
    }
}

@Composable
internal fun TranslationSample(config: TranslateConfig) {
    val colors = MaterialTheme.colorScheme
    val language = Strings.lang
    val script = remember(colors, language) { translationButtonScript(colors) }
    val target = config.targetLanguage
    fun Color.hex() = "#" + (toArgb() and 0xffffff).toString(16).padStart(6, '0')
    val page = remember(config, language, colors, script) {
        """
        <!doctype html>
        <html><head><meta name="viewport" content="width=device-width, initial-scale=1">
        <style>
        body{display:flex;justify-content:center;flex-direction:column;box-sizing:border-box;min-height:100vh;
          font:15px/1.5 system-ui;background:${colors.surfaceContainerLowest.hex()};color:${colors.onSurface.hex()};
          margin:0;padding:14px 16px;padding-right:${if (config.showFloatingButton) "42%" else "16px"}}
        time{display:block;font-weight:600;font-size:17px}small{font-size:13px;color:${colors.onSurfaceVariant.hex()}}
        #_wta_translate_fab{max-width:40%!important}
        </style></head><body>
        <time dir="auto"></time><small dir="auto"></small>
        <script>
        const showBtn = ${config.showFloatingButton};
        let isTranslating = false, isTranslated = false;
        const target = ${JsStrings.quote(target.code)};
        const original = target === 'en' ? 'zh-CN' : 'en';
        const today = new Date();
        function display(translated) {
            isTranslated = translated;
            const locale = translated ? target : original;
            document.querySelector('time').textContent = today.toLocaleDateString(locale,{year:'numeric',month:'long',day:'numeric'});
            document.querySelector('small').textContent = today.toLocaleDateString(locale,{weekday:'long'});
            setFabState(translated ? 'translated' : 'idle');
        }
        function translatePage(){display(true)}
        function restoreOriginal(){display(false)}
        $script
        display(${config.autoTranslateOnLoad});
        </script></body></html>
        """.trimIndent()
    }
    SamplePanel {
        key(page) {
            AndroidView(
                factory = { context ->
                    WebView(context).apply {
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.blockNetworkLoads = true
                        settings.javaScriptEnabled = true
                        webViewClient = WebViewClient()
                        setBackgroundColor(colors.surfaceContainerLowest.toArgb())
                        loadDataWithBaseURL(null, page, "text/html", "utf-8", null)
                    }
                },
                modifier = Modifier.fillMaxWidth().height(if (config.showFloatingButton) 106.dp else 84.dp),
                onRelease = { it.destroy() }
            )
        }
    }
}
