package com.webtoapp.ui.plugin

import com.webtoapp.ui.design.WtaWindowDialog
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.rememberUpdatedState
import com.webtoapp.ui.design.WtaDefaults
import com.webtoapp.ui.design.wtaEntrance
import com.webtoapp.ui.design.WtaSheet
import android.view.MotionEvent
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TextButton
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.webtoapp.core.i18n.AppLanguage
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.plugin.PluginEntryStyle
import com.webtoapp.core.plugin.PluginHostState
import com.webtoapp.core.plugin.PluginInjection
import com.webtoapp.core.plugin.PluginKind
import com.webtoapp.core.plugin.PluginPanelStyle
import com.webtoapp.core.plugin.PluginSession
import com.webtoapp.data.model.KeyboardAdjustMode
import com.webtoapp.ui.design.WtaMotion
import com.webtoapp.ui.shared.needsPanelImePadding

private val pluginsTitle: String
    @Composable get() = when (Strings.lang) {
        AppLanguage.CHINESE -> "插件"
        AppLanguage.ENGLISH -> "Plugins"
        AppLanguage.ARABIC -> "الإضافات"
        AppLanguage.PORTUGUESE -> "Plugins"
        AppLanguage.SPANISH -> "Plugins"
        AppLanguage.FRENCH -> "Plugins"
        AppLanguage.GERMAN -> "Plugins"
        AppLanguage.RUSSIAN -> "Плагины"
        AppLanguage.JAPANESE -> "プラグイン"
        AppLanguage.KOREAN -> "플러그인"
    }

private val activeOnPage: String
    @Composable get() = when (Strings.lang) {
        AppLanguage.CHINESE -> "此页面运行中"
        AppLanguage.ENGLISH -> "Active on this page"
        AppLanguage.ARABIC -> "نشط على هذه الصفحة"
        AppLanguage.PORTUGUESE -> "Ativo nesta página"
        AppLanguage.SPANISH -> "Activo en esta página"
        AppLanguage.FRENCH -> "Actif sur cette page"
        AppLanguage.GERMAN -> "Auf dieser Seite aktiv"
        AppLanguage.RUSSIAN -> "Активен на странице"
        AppLanguage.JAPANESE -> "このページで有効"
        AppLanguage.KOREAN -> "이 페이지에서 활성"
    }

private val inactiveOnPage: String
    @Composable get() = when (Strings.lang) {
        AppLanguage.CHINESE -> "页面不匹配"
        AppLanguage.ENGLISH -> "Does not match this page"
        AppLanguage.ARABIC -> "لا يطابق هذه الصفحة"
        AppLanguage.PORTUGUESE -> "Não corresponde a esta página"
        AppLanguage.SPANISH -> "No coincide con esta página"
        AppLanguage.FRENCH -> "Ne correspond pas à cette page"
        AppLanguage.GERMAN -> "Passt nicht zu dieser Seite"
        AppLanguage.RUSSIAN -> "Не совпадает со страницей"
        AppLanguage.JAPANESE -> "このページには非対応"
        AppLanguage.KOREAN -> "이 페이지와 일치하지 않음"
    }

private val closeLabel: String
    @Composable get() = when (Strings.lang) {
        AppLanguage.CHINESE -> "关闭"
        AppLanguage.ENGLISH -> "Close"
        AppLanguage.ARABIC -> "إغلاق"
        AppLanguage.PORTUGUESE -> "Fechar"
        AppLanguage.SPANISH -> "Cerrar"
        AppLanguage.FRENCH -> "Fermer"
        AppLanguage.GERMAN -> "Schließen"
        AppLanguage.RUSSIAN -> "Закрыть"
        AppLanguage.JAPANESE -> "閉じる"
        AppLanguage.KOREAN -> "닫기"
    }

private val noPluginsInstalled: String
    @Composable get() = when (Strings.lang) {
        AppLanguage.CHINESE -> "没有已启用的插件"
        AppLanguage.ENGLISH -> "No enabled plugins"
        AppLanguage.ARABIC -> "لا توجد إضافات مفعّلة"
        AppLanguage.PORTUGUESE -> "Nenhum plugin ativo"
        AppLanguage.SPANISH -> "No hay plugins activos"
        AppLanguage.FRENCH -> "Aucun plugin actif"
        AppLanguage.GERMAN -> "Keine aktiven Plugins"
        AppLanguage.RUSSIAN -> "Нет активных плагинов"
        AppLanguage.JAPANESE -> "有効なプラグインなし"
        AppLanguage.KOREAN -> "활성화된 플러그인 없음"
    }

private val pluginsUnsupportedByKernel: String
    @Composable get() = when (Strings.lang) {
        AppLanguage.CHINESE -> "这个内核只运行页面插件。Chrome 扩展请改用系统 WebView"
        AppLanguage.ENGLISH -> "This kernel runs page plugins only. Chrome extensions need System WebView"
        AppLanguage.ARABIC -> "هذا المحرك يشغّل إضافات الصفحة فقط. إضافات Chrome تحتاج WebView النظام"
        AppLanguage.PORTUGUESE -> "Este núcleo só executa plugins de página. Extensões Chrome precisam do WebView do sistema"
        AppLanguage.SPANISH -> "Este núcleo solo ejecuta plugins de página. Las extensiones de Chrome necesitan el WebView del sistema"
        AppLanguage.FRENCH -> "Ce moteur n'exécute que les plugins de page. Les extensions Chrome exigent le WebView système"
        AppLanguage.GERMAN -> "Dieser Kern führt nur Seiten-Plugins aus. Chrome-Erweiterungen brauchen die System-WebView"
        AppLanguage.RUSSIAN -> "Это ядро запускает только плагины страницы. Расширениям Chrome нужен системный WebView"
        AppLanguage.JAPANESE -> "このカーネルで動くのはページ用プラグインだけです。Chrome 拡張にはシステムの WebView が必要です"
        AppLanguage.KOREAN -> "이 커널은 페이지 플러그인만 실행합니다. Chrome 확장 프로그램은 시스템 WebView가 필요합니다"
    }

internal fun kindLabel(kind: PluginKind): String = when (kind) {
    PluginKind.HCJ -> "HCJ"
    PluginKind.USERSCRIPT -> "JS"
    PluginKind.CHROME_EXTENSION -> "EXT"
}

internal fun pluginIcon(icon: String): ImageVector = when (icon) {
    "dark_mode", "dark-mode" -> Icons.Filled.DarkMode
    "download", "file_download" -> Icons.Filled.Download
    "find_in_page", "search" -> Icons.Filled.FindInPage
    "insights", "analytics", "web_analyzer" -> Icons.Filled.Insights
    "play_circle", "video", "video_enhancer", "movie" -> Icons.Filled.PlayCircle
    "privacy_tip", "privacy", "shield" -> Icons.Filled.PrivacyTip
    "security", "block", "element_blocker", "block_circle", "ad_block" -> Icons.Filled.Security
    "visibility", "eye" -> Icons.Filled.Visibility
    "palette", "content_enhancer", "auto_awesome" -> Icons.Filled.Palette
    "menu", "page_menu", "quick_menu", "apps" -> Icons.Filled.Menu
    "language", "public", "link", "url_switcher" -> Icons.Filled.Language
    else -> Icons.Filled.Extension
}

@Composable
fun PluginToolbarEntries(
    onOpenSheet: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified
) {
    val entries by PluginHostState.entries.collectAsStateWithLifecycle()
    val session = PluginHostState.session
    val effectiveTint = if (tint == Color.Unspecified) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        tint
    }
    val colors = MaterialTheme.colorScheme
    val toolbarEntries = entries.filter { it.entryStyle == PluginEntryStyle.TOOLBAR }
    val hiddenEntries = entries.filter { it.entryStyle != PluginEntryStyle.TOOLBAR }

    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        toolbarEntries.forEach { entry ->
            BadgedBox(
                badge = {
                    if (entry.badge.isNotBlank()) Badge(containerColor = colors.primary, contentColor = colors.onPrimary) { Text(entry.badge.take(4)) }
                }
            ) {
                IconButton(onClick = { session?.activateEntry(entry.pluginId) }) {
                    Icon(
                        pluginIcon(entry.icon),
                        contentDescription = entry.name,
                        tint = effectiveTint
                    )
                }
            }
        }
        if (hiddenEntries.isNotEmpty() || toolbarEntries.isEmpty()) {
            val explicitBadge = hiddenEntries.firstOrNull { it.badge.isNotBlank() }?.badge
            BadgedBox(
                badge = {
                    if (explicitBadge != null) Badge { Text(explicitBadge.take(4)) }
                }
            ) {
                IconButton(onClick = onOpenSheet) {
                    Icon(
                        if (toolbarEntries.isEmpty()) Icons.Filled.MoreVert else Icons.Filled.Extension,
                        contentDescription = pluginsTitle,
                        tint = effectiveTint
                    )
                }
            }
        }
    }
}

private val PluginButtonSize = 48.dp

private data class PluginPlacement(val position: IntOffset, val drag: Modifier)

@Composable
private fun rememberPluginPlacement(
    area: IntSize,
    item: IntSize,
    initial: Offset,
    onDragStart: () -> Unit = {}
): PluginPlacement {
    var x by rememberSaveable { mutableFloatStateOf(initial.x) }
    var y by rememberSaveable { mutableFloatStateOf(initial.y) }
    val bounds = remember(area, item) { PluginDragBounds(area, item) }
    val drag = Modifier.pointerInput(bounds) {
        detectDragGestures(
            onDragStart = { onDragStart() },
            onDrag = { change, delta ->
                change.consume()
                val next = bounds.drag(Offset(x, y), delta)
                x = next.x
                y = next.y
            }
        )
    }
    return PluginPlacement(bounds.position(Offset(x, y)), drag)
}

@Composable
private fun PluginButton(
    modifier: Modifier,
    diameter: Dp,
    icon: ImageVector,
    description: String,
    badge: String? = null,
    hub: Boolean = false,
    onClick: () -> Unit
) {
    Box(modifier.size(diameter), contentAlignment = Alignment.Center) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = if (hub) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow,
            shadowElevation = 2.dp
        ) {
            Icon(
                icon,
                contentDescription = description,
                tint = if (hub) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(minOf(10.dp, diameter / 4)).size(22.dp)
            )
        }
        if (badge != null) {
            Badge(Modifier.align(Alignment.TopEnd), containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer) {
                Text(badge.take(4), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PluginSheet(
    onDismiss: () -> Unit,
    onManage: (() -> Unit)? = null,
    pluginsUnsupported: Boolean = false
) {
    val entries by PluginHostState.entries.collectAsStateWithLifecycle()
    val session = PluginHostState.session

    PluginEntriesSheet(
        entries = entries,
        onDismiss = onDismiss,
        onManage = onManage,
        pluginsUnsupported = pluginsUnsupported,
        onActivate = { session?.activateEntry(it) },
        onCommand = { id, command -> session?.invokeMenuCommand(id, command) }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PluginEntriesSheet(
    entries: List<PluginHostState.Entry>,
    onDismiss: () -> Unit,
    onManage: (() -> Unit)? = null,
    pluginsUnsupported: Boolean = false,
    onActivate: ((String) -> Unit)? = null,
    onCommand: ((String, String) -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    WtaSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(start = 22.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(pluginsTitle, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                if (onManage != null) {
                    TextButton(onClick = {
                        onManage()
                        onDismiss()
                    }) { Text(Strings.pluginsManageTitle) }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = closeLabel)
                }
            }
            if (entries.isEmpty()) {
                Text(
                    text = if (pluginsUnsupported) pluginsUnsupportedByKernel else noPluginsInstalled,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                ) {
                    entries.forEach { entry ->
                        item(key = entry.pluginId) {
                            PluginSheetRow(
                                entry = entry,
                                preview = onActivate == null,
                                onClick = {
                                    onActivate?.invoke(entry.pluginId)
                                    onDismiss()
                                }
                            )
                        }
                        entry.menuCommands.forEach { cmd ->
                            item(key = entry.pluginId + ":menu:" + cmd) {
                                PluginMenuCommandRow(
                                    name = cmd,
                                    onClick = {
                                        onCommand?.invoke(entry.pluginId, cmd)
                                        onDismiss()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PluginSheetRow(
    entry: PluginHostState.Entry,
    preview: Boolean,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val active = preview || entry.matchesCurrentUrl
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp)
            .clip(MaterialTheme.shapes.large)
            .clickable(enabled = !preview, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = if (active) colors.primaryContainer else colors.surfaceContainer,
            contentColor = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant
        ) {
            Icon(pluginIcon(entry.icon), null, Modifier.padding(10.dp).size(21.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(entry.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                kindLabel(entry.kind),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
        if (!preview) {
            Text(
                if (active) activeOnPage else inactiveOnPage,
                modifier = Modifier.weight(0.65f, fill = false),
                style = MaterialTheme.typography.labelMedium,
                color = if (active) colors.primary else colors.onSurfaceVariant
            )
        }
        if (entry.badge.isNotBlank()) {
            Spacer(Modifier.width(8.dp))
            Badge(containerColor = colors.primary, contentColor = colors.onPrimary) { Text(entry.badge.take(4)) }
        }
    }
}

@Composable
private fun PluginMenuCommandRow(
    name: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(start = 74.dp, end = 20.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Filled.PlayCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            name,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

internal fun shouldShowPluginHandle(
    toolbarVisible: Boolean,
    hidePluginFloatingButton: Boolean,
    floatingRequested: Boolean
): Boolean = if (toolbarVisible) floatingRequested else !hidePluginFloatingButton

@Composable
fun PluginSurfaceHost(
    entryStyle: PluginEntryStyle,
    keyboardAdjustMode: KeyboardAdjustMode,
    toolbarVisible: Boolean,
    hidePluginFloatingButton: Boolean,
    floatingHandleModifier: Modifier = Modifier,
    onManage: (() -> Unit)? = null,
    pluginsUnsupported: Boolean = false
) {
    val sheetOpen by PluginHostState.sheetOpen.collectAsStateWithLifecycle()
    val panelRequest by PluginHostState.panelRequest.collectAsStateWithLifecycle()
    val panelOpen by PluginHostState.panelOpen.collectAsStateWithLifecycle()
    val entries by PluginHostState.entries.collectAsStateWithLifecycle()

    if (sheetOpen) {
        PluginSheet(
            onDismiss = { PluginHostState.dismissPluginSheet() },
            onManage = onManage,
            pluginsUnsupported = pluginsUnsupported
        )
    }

    val request = panelRequest
    if (panelOpen && request != null) {
        PluginPanelHost(
            request = request,
            style = request.panelStyle,
            onDismiss = { PluginHostState.dismissPanel() }
        )
    }

    val floatingRequested = entryStyle == PluginEntryStyle.FLOATING_HANDLE ||
        entries.any { it.entryStyle == PluginEntryStyle.FLOATING_HANDLE }
    if (shouldShowPluginHandle(toolbarVisible, hidePluginFloatingButton, floatingRequested)) {
        PluginHandleCluster(entries, keyboardAdjustMode, floatingHandleModifier)
    }
}

internal fun pluginHandleInsets(
    keyboardAdjustMode: KeyboardAdjustMode,
    safeDrawing: WindowInsets,
    ime: WindowInsets
): WindowInsets = if (needsPanelImePadding(keyboardAdjustMode)) {
    safeDrawing
} else {
    safeDrawing.exclude(ime.only(WindowInsetsSides.Bottom))
}

@Composable
private fun PluginHandleCluster(
    entries: List<PluginHostState.Entry>,
    keyboardAdjustMode: KeyboardAdjustMode,
    modifier: Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val progress by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = WtaMotion.bouncySpring(),
        label = "pluginFan"
    )
    val animation = progress.coerceIn(0f, 1f)
    BackHandler(enabled = expanded) { expanded = false }
    Box(Modifier.fillMaxSize()) {
        if (expanded) {
            PluginBackdrop { expanded = false }
        }
        val insets = pluginHandleInsets(keyboardAdjustMode, WindowInsets.safeDrawing, WindowInsets.ime)
        BoxWithConstraints(
            modifier.fillMaxSize().windowInsetsPadding(insets).padding(8.dp),
            contentAlignment = AbsoluteAlignment.TopLeft
        ) {
            val area = IntSize(constraints.maxWidth, constraints.maxHeight)
            val buttonSize = minOf(PluginButtonSize, maxWidth, maxHeight)
            val diameter = with(LocalDensity.current) { buttonSize.roundToPx() }
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            val hub = rememberPluginPlacement(
                area, IntSize(diameter, diameter), Offset(if (rtl) 0.04f else 0.96f, 0.94f)
            ) { expanded = false }
            val targets = if (expanded || animation > 0.01f) {
                remember(entries.size, area, hub.position, diameter) {
                    pluginFanPositions(entries.size, area, hub.position, diameter)
                }
            } else emptyList()
            LaunchedEffect(expanded, targets == null, entries.size) {
                if (expanded && (targets == null || entries.size < 2)) {
                    expanded = false
                    if (targets == null) PluginHostState.openPluginSheet()
                }
            }
            PluginButton(
                modifier = Modifier.absoluteOffset { hub.position }.then(hub.drag).zIndex(2f),
                diameter = buttonSize,
                icon = Icons.Filled.Extension,
                description = pluginsTitle,
                hub = true,
                badge = entries.firstOrNull { it.badge.isNotBlank() }?.badge
            ) {
                when (pluginHandleClickAction(entries.size)) {
                    PluginHandleClick.OPEN_SHEET -> PluginHostState.openPluginSheet()
                    PluginHandleClick.ACTIVATE_ONLY -> PluginHostState.session?.activateEntry(entries.first().pluginId)
                    PluginHandleClick.FAN_OUT -> expanded = !expanded
                }
            }
            if (animation > 0.01f && targets != null) {
                entries.forEachIndexed { index, entry ->
                    PluginButton(
                        diameter = buttonSize,
                        modifier = Modifier
                            .absoluteOffset { lerp(hub.position, targets[index], animation) }
                            .graphicsLayer {
                                scaleX = 0.55f + 0.45f * animation
                                scaleY = scaleX
                                alpha = animation
                            },
                        icon = pluginIcon(entry.icon),
                        description = entry.name
                    ) {
                        expanded = false
                        PluginHostState.session?.activateEntry(entry.pluginId)
                    }
                }
            }
        }
    }
}

@Composable
private fun PluginBackdrop(onDismiss: () -> Unit) {
    Box(
        Modifier.fillMaxSize().clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onDismiss
        )
    )
}

@Composable
fun PluginPanelHost(
    request: PluginHostState.PanelRequest,
    style: PluginPanelStyle,
    onDismiss: () -> Unit
) {
    when (style) {
        PluginPanelStyle.BOTTOM_SHEET -> PluginPanelBottomSheet(request, onDismiss)
        PluginPanelStyle.FLOATING_WINDOW -> PluginPanelFloating(request, onDismiss)
        PluginPanelStyle.FULLSCREEN -> PluginPanelFullscreen(request, onDismiss)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PluginPanelBottomSheet(
    request: PluginHostState.PanelRequest,
    onDismiss: () -> Unit
) {
    WtaSheet(onDismiss = onDismiss) { close ->
        Column(Modifier.fillMaxWidth().height(480.dp)) {
            PluginPanelTitle(request) { close(onDismiss) }
            PluginPanelWebView(request, Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun PluginPanelFullscreen(
    request: PluginHostState.PanelRequest,
    onDismiss: () -> Unit
) {
    WtaWindowDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        composeEntrance = true
    ) {
        Surface(Modifier.fillMaxSize().wtaEntrance(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                PluginPanelTitle(request, onDismiss)
                PluginPanelWebView(request, Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun PluginPanelFloating(
    request: PluginHostState.PanelRequest,
    onDismiss: () -> Unit
) {
    WtaWindowDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        composeEntrance = true
    ) {
        Box(Modifier.fillMaxSize()) {
            PluginBackdrop(onDismiss)
            BoxWithConstraints(
                Modifier.fillMaxSize().safeDrawingPadding().padding(8.dp),
                contentAlignment = AbsoluteAlignment.TopLeft
            ) {
                val area = IntSize(constraints.maxWidth, constraints.maxHeight)
                val width = minOf(maxWidth * 0.92f, 560.dp)
                val height = minOf(maxHeight * 0.9f, 480.dp)
                val size = with(LocalDensity.current) { IntSize(width.roundToPx(), height.roundToPx()) }
                val panel = rememberPluginPlacement(area, size, Offset(0.5f, 0.5f))
                Surface(
                    modifier = Modifier.absoluteOffset { panel.position }.size(width, height).wtaEntrance(),
                    shape = MaterialTheme.shapes.extraLarge,
                    color = WtaDefaults.floatingContainer,
                    shadowElevation = 5.dp
                ) {
                    Column(Modifier.fillMaxSize()) {
                        Column(Modifier.fillMaxWidth().then(panel.drag)) {
                            PluginPanelTitle(request, onDismiss)
                        }
                        PluginPanelWebView(request, Modifier.fillMaxSize())
                    }
                }
            }
        }
    }
}

@Composable
private fun PluginPanelTitle(
    request: PluginHostState.PanelRequest,
    onDismiss: () -> Unit
) {
    val session = PluginHostState.session
    val name = session?.pluginFor(request.pluginId)?.name ?: request.pluginId
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.Extension, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(10.dp))
        Text(
            name,
            style = MaterialTheme.typography.titleMediumEmphasized,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onDismiss) {
            Icon(Icons.Filled.Close, contentDescription = closeLabel)
        }
    }
}

@Composable
private fun PluginPanelWebView(
    request: PluginHostState.PanelRequest,
    modifier: Modifier = Modifier
) {
    val session = PluginHostState.session
    val scheme = MaterialTheme.colorScheme
    val panelCss = remember(scheme) {
        fun hex(c: Color): String = "#%06X".format(c.toArgb() and 0xFFFFFF)
        val mode = if (scheme.surface.luminance() < scheme.onSurface.luminance()) "dark" else "light"
        ":root{color-scheme:$mode;" +
            "--wta-canvas:${hex(scheme.background)};" +
            "--wta-surface-high:${hex(scheme.surfaceContainerHigh)};" +
            "--wta-on-accent-soft:${hex(scheme.onPrimaryContainer)};" +
            "--wta-surface:${hex(scheme.surface)};" +
            "--wta-surface-dim:${hex(scheme.surfaceVariant)};" +
            "--wta-on-surface:${hex(scheme.onSurface)};" +
            "--wta-on-surface-variant:${hex(scheme.onSurfaceVariant)};" +
            "--wta-outline:${hex(scheme.outlineVariant)};" +
            "--wta-accent:${hex(scheme.primary)};" +
            "--wta-on-accent:${hex(scheme.onPrimary)};" +
            "--wta-accent-soft:${hex(scheme.primaryContainer)};" +
            "--wta-danger:${hex(scheme.error)};" +
            "accent-color:var(--wta-accent)}" +
            "body{background:var(--wta-surface);color:var(--wta-on-surface)}" +
            "::selection{background:var(--wta-accent-soft);color:var(--wta-on-accent-soft)}"
    }
    val latestCss by rememberUpdatedState(panelCss)
    val themed = request.html != null && request.kind != PluginKind.CHROME_EXTENSION
    val panelThemeHead = "<style id='wta-panel-theme'>$panelCss</style>"
    fun WebView.applyPanelColors(css: String) {
        val value = org.json.JSONObject.quote(css)
        evaluateJavascript("(()=>{const t=document.getElementById('wta-panel-theme');if(t&&t.textContent!==$value)t.textContent=$value})()", null)
    }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            val chromeWv = if (request.kind == PluginKind.CHROME_EXTENSION) {
                session?.popupWebViewFactory?.invoke(request.url)
            } else null
            chromeWv ?: com.webtoapp.core.webview.WtaWebView(ctx).apply {
                setOnTouchListener { view, event ->
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> view.parent?.requestDisallowInterceptTouchEvent(true)
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> view.parent?.requestDisallowInterceptTouchEvent(false)
                    }
                    false
                }
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                setBackgroundColor(scheme.surface.toArgb())
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String?) {
                        if (themed) view.applyPanelColors(latestCss)
                    }
                }
                session?.panelEvaluator = { js ->
                    evaluateJavascript(js, null)
                }
                request.html?.let { rawHtml ->
                    val pid = request.pluginId
                    session?.createPanelBridge(pid)?.let { panelBridge ->
                        addJavascriptInterface(panelBridge, "__hcjPanelBridge")
                    }
                    val bootstrap = PluginInjection.panelBootstrap(pid)
                    val html = injectPanelBootstrap(rawHtml, bootstrap, panelThemeHead)
                    loadDataWithBaseURL(request.baseUrl, html, "text/html", "UTF-8", null)
                } ?: run {
                    request.url.takeIf { it.isNotBlank() }?.let { loadUrl(it) }
                }
            }
        },
        update = { wv ->
            if (themed) {
                wv.setBackgroundColor(scheme.surface.toArgb())
                wv.applyPanelColors(panelCss)
            }
        },
        onRelease = { wv ->
            session?.panelEvaluator = null
            if (request.kind != PluginKind.CHROME_EXTENSION) wv.destroy()
        }
    )
}

private fun injectPanelBootstrap(html: String, bootstrap: String, themeHead: String): String {
    val tag = "<script>$bootstrap</script>$themeHead"
    Regex("<head[^>]*>", RegexOption.IGNORE_CASE).find(html)?.let {
        return html.substring(0, it.range.last + 1) + tag + html.substring(it.range.last + 1)
    }
    Regex("<html[^>]*>", RegexOption.IGNORE_CASE).find(html)?.let {
        return html.substring(0, it.range.last + 1) + "<head>$tag</head>" +
            html.substring(it.range.last + 1)
    }
    return "<head>$tag</head>" + html
}
