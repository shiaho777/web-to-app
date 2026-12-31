package com.webtoapp.ui.shell

import com.webtoapp.ui.design.WtaChangingIcon
import androidx.compose.animation.animateContentSize
import androidx.compose.material3.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.Language
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.shortenForBrowserChrome
import com.webtoapp.ui.design.WtaIconButton

class BrowserChromeHost {
    var leadingAction by mutableStateOf<BrowserChromeAction?>(null)
    var refreshAction by mutableStateOf<(() -> Unit)?>(null)
}

class BrowserChromeAction(
    val contentDescription: String,
    val onClick: () -> Unit,
    val icon: ImageVector = Icons.Filled.Menu
)

val LocalBrowserChromeHost = staticCompositionLocalOf<BrowserChromeHost?> { null }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BrowserChromeBar(
    title: String,
    showTitle: Boolean,
    url: String,
    showUrl: Boolean,
    modifier: Modifier = Modifier,
    showBack: Boolean = false,
    showForward: Boolean = false,
    showRefresh: Boolean = false,
    canGoBack: Boolean = false,
    canGoForward: Boolean = false,
    onBack: () -> Unit = {},
    onForward: () -> Unit = {},
    onRefresh: () -> Unit = {},
    showConsoleButton: Boolean = false,
    consoleExpanded: Boolean = false,
    onToggleConsole: () -> Unit = {},
    consoleErrorCount: Int = 0,
    showFindButton: Boolean = false,
    findExpanded: Boolean = false,
    onToggleFind: () -> Unit = {},
    showPluginButton: Boolean = false,
    onManageLogins: (() -> Unit)? = null,
    leadingAction: BrowserChromeAction? = null,
    applyInsets: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.surface
) {
    val subtitle = if (showUrl && url.isNotEmpty()) url.shortenForBrowserChrome() else ""
    val colors = MaterialTheme.colorScheme
    val hasCaption = showTitle && title.isNotBlank() || subtitle.isNotBlank()
    val actions = listOf(showBack, showForward, showRefresh, showConsoleButton, showFindButton,
        showPluginButton, onManageLogins != null, leadingAction != null).count { it }
    val insets = if (applyInsets) Modifier.windowInsetsPadding(TopAppBarDefaults.windowInsets) else Modifier
    Surface(color = containerColor, modifier = modifier.fillMaxWidth(), contentColor = colors.primary) {
        BoxWithConstraints(Modifier.fillMaxWidth().then(insets)) {
            val stacked = hasCaption && actions > 0 &&
                maxWidth < 48.dp * actions + 112.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale
            val caption: @Composable (Modifier) -> Unit = { slot ->
                Row(slot.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (stacked && subtitle.isNotBlank()) {
                        Box(Modifier.size(36.dp).background(colors.primaryContainer, CircleShape), Alignment.Center) {
                            Icon(Icons.Outlined.Language, null, Modifier.size(20.dp), tint = colors.onPrimaryContainer)
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        if (showTitle && title.isNotBlank()) {
                            Text(title, style = MaterialTheme.typography.titleSmallEmphasized, color = colors.onSurface,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (subtitle.isNotBlank()) {
                            Text(subtitle, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            Column(Modifier.fillMaxWidth().animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())) {
                if (stacked) caption(Modifier.fillMaxWidth())
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (hasCaption && !stacked) caption(Modifier.weight(1f))
                    if (actions > 0) {
                        Row(
                            Modifier.then(if (stacked || !hasCaption) Modifier.fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .background(colors.primary.copy(alpha = .065f), CircleShape) else Modifier)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = if (stacked || !hasCaption) Arrangement.SpaceEvenly else Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (onManageLogins != null) {
                                WtaIconButton(onManageLogins, Icons.Filled.Lock, Strings.manageGeckoLogins)
                            }
                            if (leadingAction != null) {
                                WtaIconButton(leadingAction.onClick, leadingAction.icon, leadingAction.contentDescription)
                            }
                            ChromeActions(
                                showBack = showBack,
                                showForward = showForward,
                                showRefresh = showRefresh,
                                canGoBack = canGoBack,
                                canGoForward = canGoForward,
                                onBack = onBack,
                                onForward = onForward,
                                onRefresh = onRefresh,
                                showConsoleButton = showConsoleButton,
                                consoleExpanded = consoleExpanded,
                                onToggleConsole = onToggleConsole,
                                consoleErrorCount = consoleErrorCount,
                                showFindButton = showFindButton,
                                findExpanded = findExpanded,
                                onToggleFind = onToggleFind,
                                showPluginButton = showPluginButton
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RowScope.ChromeActions(
    showBack: Boolean,
    showForward: Boolean,
    showRefresh: Boolean,
    canGoBack: Boolean,
    canGoForward: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onRefresh: () -> Unit,
    showConsoleButton: Boolean,
    consoleExpanded: Boolean,
    onToggleConsole: () -> Unit,
    consoleErrorCount: Int,
    showFindButton: Boolean,
    findExpanded: Boolean,
    onToggleFind: () -> Unit,
    showPluginButton: Boolean
) {
    if (showBack) {
        WtaIconButton(
            onClick = onBack,
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = Strings.goBack,
            enabled = canGoBack
        )
    }
    if (showForward) {
        WtaIconButton(
            onClick = onForward,
            icon = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = Strings.goForward,
            enabled = canGoForward
        )
    }
    if (showRefresh) {
        WtaIconButton(
            onClick = onRefresh,
            icon = Icons.Filled.Refresh,
            contentDescription = Strings.refresh
        )
    }
    if (showConsoleButton) {
        BadgedBox(
            badge = {
                if (consoleErrorCount > 0) {
                    Badge { Text("$consoleErrorCount") }
                }
            }
        ) {
            IconToggleButton(checked = consoleExpanded, onCheckedChange = { onToggleConsole() },
                shapes = IconButtonDefaults.toggleableShapes(),
                colors = IconButtonDefaults.iconToggleButtonColors(
                    contentColor = MaterialTheme.colorScheme.primary,
                    checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            ) { WtaChangingIcon(if (consoleExpanded) Icons.Filled.Terminal else Icons.Outlined.Terminal, Strings.console) }
        }
    }
    if (showFindButton) {
        IconToggleButton(checked = findExpanded, onCheckedChange = { onToggleFind() },
            shapes = IconButtonDefaults.toggleableShapes(),
            colors = IconButtonDefaults.iconToggleButtonColors(
                contentColor = MaterialTheme.colorScheme.primary,
                checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
        ) { WtaChangingIcon(if (findExpanded) Icons.Filled.Search else Icons.Outlined.Search, Strings.nativeBridgeCapsFindInPage) }
    }
    if (showPluginButton) {
        com.webtoapp.ui.plugin.PluginToolbarEntries(
            onOpenSheet = { com.webtoapp.core.plugin.PluginHostState.openPluginSheet() }
        )
    }
}
