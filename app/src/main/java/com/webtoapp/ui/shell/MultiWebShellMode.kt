package com.webtoapp.ui.shell

import com.webtoapp.core.webview.PageKeyEvents
import com.webtoapp.data.model.preserveBackState
import com.webtoapp.data.model.effectiveBackBehavior
import com.webtoapp.core.engine.BrowserSurface
import android.os.Bundle
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.webtoapp.core.adblock.AdBlocker
import com.webtoapp.core.engine.LoginOwner
import com.webtoapp.core.engine.siteScope
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.shell.EmbeddedShellPlugin
import com.webtoapp.core.shell.MultiWebShellConfig
import com.webtoapp.core.shell.MultiWebSiteShellConfig
import com.webtoapp.core.shell.ShellConfig
import com.webtoapp.core.shell.SiteAdBlock
import com.webtoapp.core.shell.forAndroidTv
import com.webtoapp.core.shell.installBundledRules
import com.webtoapp.core.shell.ownAdBlock
import com.webtoapp.core.webview.FileChooserLifetime
import com.webtoapp.core.webview.WebViewCallbacks
import com.webtoapp.core.webview.WebViewManager
import com.webtoapp.core.webview.WebViewRestoreGuard
import com.webtoapp.core.webview.WtaWebView
import com.webtoapp.core.webview.multiWebSiteMatchesQuery
import com.webtoapp.data.model.MultiWebAppearance
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.data.model.drawerSiteBarVisible
import com.webtoapp.ui.design.WtaExpandIn
import com.webtoapp.ui.design.WtaFadeIn
import com.webtoapp.ui.design.WtaFadeOut
import com.webtoapp.ui.design.WtaLoadingIndicator
import com.webtoapp.ui.design.WtaMotion
import com.webtoapp.ui.design.WtaShrinkOut
import com.webtoapp.ui.design.performHaptic
import com.webtoapp.ui.shared.TabBarAppearance
import com.webtoapp.ui.shared.VisibleTabs
import com.webtoapp.ui.shared.visibleTabs
import com.webtoapp.ui.shared.TopTabColors
import com.webtoapp.ui.shared.parseBandColor
import com.webtoapp.ui.shared.stableHeaderForeground
import com.webtoapp.ui.theme.LocalAnimationSettings
import com.webtoapp.util.SvgIconMapper
import java.net.URL
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal fun siteVector(iconId: String, appType: String): ImageVector {
    val raw = iconId.trim()
    val key = raw.removeSuffix("\uFE0F")
    val icon = when (key) {
        "landscape", "mountain", "travel" -> Icons.Outlined.Landscape
        "museum", "architecture" -> Icons.Outlined.AccountBalance
        "park" -> Icons.Outlined.Park
        else -> when (key.firstOrNull()?.let { key.codePointAt(0) }) {
            0x1F3D4, 0x26F0 -> Icons.Outlined.Landscape
            0x1F3DB -> Icons.Outlined.AccountBalance
            0x1F333, 0x1F332 -> Icons.Outlined.Park
            else -> SvgIconMapper.getIcon(raw).takeUnless { it == Icons.Outlined.HelpOutline }
                ?: SvgIconMapper.getIcon(key)
        }
    }
    if (icon != Icons.Outlined.HelpOutline) return icon
    return when (appType) {
        "GALLERY", "IMAGE" -> Icons.Outlined.Image
        "VIDEO" -> Icons.Outlined.PlayCircle
        "HTML", "FRONTEND" -> Icons.Outlined.Web
        else -> Icons.Outlined.Language
    }
}

@Composable
internal fun SiteIconContent(
    site: MultiWebSiteShellConfig,
    iconSize: Dp,
    tint: Color,
    drawerDiameter: Dp? = null
) {
    val remoteFavicon = site.faviconUrl.takeIf {
        it.startsWith("http://") || it.startsWith("https://")
    }
    val customIcon = site.artwork?.icon?.takeIf { it.hasStoredAsset() || it.pickedUri != null }
    var localFailed by remember(customIcon) { mutableStateOf(false) }
    var remoteFailed by remember(remoteFavicon) { mutableStateOf(false) }
    val image = Modifier.size(drawerDiameter ?: iconSize).clip(if (drawerDiameter != null) CircleShape else RoundedCornerShape(24))
    Box(Modifier.size(drawerDiameter ?: iconSize), contentAlignment = Alignment.Center) {
        when {
            customIcon != null && !localFailed -> MultiWebImage(
                customIcon, image
            ) { localFailed = true }
            remoteFavicon != null && !remoteFailed -> coil.compose.AsyncImage(
                model = remoteFavicon,
                contentDescription = null,
                modifier = image,
                contentScale = if (drawerDiameter != null) ContentScale.Crop else ContentScale.Fit,
                onError = { remoteFailed = true }
            )
            else -> Icon(
                remember(site.iconEmoji, site.appType) { siteVector(site.iconEmoji, site.appType) },
                contentDescription = null, tint = tint, modifier = Modifier.size(iconSize)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultiWebShellMode(
    config: ShellConfig,
    webViewConfig: WebViewConfig,
    webViewCallbacks: WebViewCallbacks,
    webViewManager: com.webtoapp.core.webview.WebViewManager,
    onWebViewCreated: (WebView) -> Unit,
    swipeRefreshEnabled: Boolean = false,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    onBrowserSurfaceCreated: (com.webtoapp.core.engine.BrowserSurface) -> Unit = {},
    previewAppId: Long? = null,
    previewCreatedAt: Long = 0,
    onVisibleTabsChanged: (VisibleTabs) -> Unit = {}
) {
    val multiWebConfig = config.multiWebConfig
    val enabledSites = remember(multiWebConfig.sites) { multiWebConfig.sites.filter { it.enabled } }

    if (enabledSites.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    Strings.multiWebNoSites,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    val context = LocalContext.current
    val root = remember(context, previewAppId, multiWebConfig.projectId) {
        multiWebConfig.projectId.takeIf { previewAppId != null && it.isNotBlank() && it !in listOf(".", "..") && java.io.File(it).name == it }
            ?.let { java.io.File(context.filesDir, "html_projects/$it") }
    }
    val (store, resumeKey) = rememberResumeStore(config)
    val actionKey = previewAppId?.let { "preview/$it" } ?: resumeKey
    val actions = remember(enabledSites, actionKey) { MultiWebSiteActions(enabledSites, store, actionKey) }
    CompositionLocalProvider(
        LocalMultiWebProject provides root,
        LocalLoginScope provides null,
        LocalLoginOwner provides if (previewAppId == null) LoginOwner.shell
            else LoginOwner.project(previewAppId, previewCreatedAt),
        LocalMultiWebPreview provides (previewAppId != null)
    ) {
        SiteActionProvider(actions, multiWebConfig) {
            val sites = actions.sites
            when (multiWebConfig.displayMode.uppercase()) {
                "TABS" -> TabsMode(config, multiWebConfig, sites, webViewConfig, webViewCallbacks, webViewManager, onWebViewCreated, swipeRefreshEnabled, isRefreshing, onRefresh, onBrowserSurfaceCreated, TabBarPlacement.BOTTOM, onVisibleTabsChanged)
                "TOP_TABS" -> TabsMode(config, multiWebConfig, sites, webViewConfig, webViewCallbacks, webViewManager, onWebViewCreated, swipeRefreshEnabled, isRefreshing, onRefresh, onBrowserSurfaceCreated, TabBarPlacement.TOP, onVisibleTabsChanged)
                "CARDS" -> CardsMode(config, multiWebConfig, sites, webViewConfig, webViewCallbacks, webViewManager, onWebViewCreated, swipeRefreshEnabled, isRefreshing, onRefresh, onBrowserSurfaceCreated)
                "FEED" -> FeedMode(config, multiWebConfig, sites, webViewConfig, webViewCallbacks, webViewManager, onWebViewCreated, swipeRefreshEnabled, isRefreshing, onRefresh, onBrowserSurfaceCreated)
                "DRAWER" -> DrawerMode(
                    config, multiWebConfig, sites, webViewConfig, webViewCallbacks, webViewManager, onWebViewCreated,
                    swipeRefreshEnabled, isRefreshing, onRefresh, onBrowserSurfaceCreated, previewAppId
                )
                else -> TabsMode(config, multiWebConfig, sites, webViewConfig, webViewCallbacks, webViewManager, onWebViewCreated, swipeRefreshEnabled, isRefreshing, onRefresh, onBrowserSurfaceCreated)
            }
        }
    }
}

internal data class MergedSitePlugins(
    val pluginsEnabled: Boolean,
    val pluginIds: List<String>,
    val embeddedPlugins: List<EmbeddedShellPlugin>,
)

internal fun mergeSitePlugins(
    sitesUseOwnConfig: Boolean,
    parentEnabled: Boolean,
    parentIds: List<String>,
    parentPlugins: List<EmbeddedShellPlugin>,
    siteEnabled: Boolean,
    siteIds: List<String>,
    sitePlugins: List<EmbeddedShellPlugin>,
): MergedSitePlugins {
    val ownPlugins = if (sitesUseOwnConfig) sitePlugins else emptyList()
    val mergedPlugins = ownPlugins +
        parentPlugins.filter { parent -> ownPlugins.none { it.id == parent.id } }
    val mergedIds = ((if (sitesUseOwnConfig) siteIds else emptyList()) + parentIds).distinct()
    return MergedSitePlugins(
        pluginsEnabled = parentEnabled || (sitesUseOwnConfig && siteEnabled),
        pluginIds = mergedIds,
        embeddedPlugins = mergedPlugins,
    )
}

internal fun resolveSiteWebViewConfig(
    parent: com.webtoapp.core.shell.WebViewShellConfig,
    site: com.webtoapp.core.shell.WebViewShellConfig?,
    sitesUseOwnConfig: Boolean,
    androidTvMode: Boolean
): com.webtoapp.core.shell.WebViewShellConfig {
    val base = if (sitesUseOwnConfig && site != null) {
        site.copy(
            systemAutofillEnabled = parent.systemAutofillEnabled,
            webViewLoginsEnabled = parent.webViewLoginsEnabled,
            geckoLoginsEnabled = parent.geckoLoginsEnabled
        )
    } else parent
    val scripts = site?.injectScripts.orEmpty()
    val merged = if (scripts.isEmpty()) base else base.copy(
        injectScripts = scripts + parent.injectScripts.filter { candidate -> scripts.none { it.name == candidate.name } }
    )
    return if (androidTvMode) merged.forAndroidTv() else merged
}

internal val LocalMultiWebPluginEntry = staticCompositionLocalOf<MutableState<Boolean>?> { null }

internal fun ShellConfig.pluginsForSite(site: MultiWebSiteShellConfig?): MergedSitePlugins {
    val child = site?.siteShellConfig
    return mergeSitePlugins(
        sitesUseOwnConfig = multiWebConfig.sitesUseOwnConfig,
        parentEnabled = pluginsEnabled,
        parentIds = pluginIds,
        parentPlugins = embeddedPlugins,
        siteEnabled = child?.pluginsEnabled == true,
        siteIds = child?.pluginIds.orEmpty(),
        sitePlugins = child?.embeddedPlugins.orEmpty(),
    )
}

private val LocalMultiWebPreview = staticCompositionLocalOf { false }

@Composable
private fun rememberSiteManager(
    parent: WebViewManager,
    config: ShellConfig,
    site: MultiWebSiteShellConfig?,
    plugins: MergedSitePlugins,
    selected: Boolean
): WebViewManager {
    val policy = site?.ownAdBlock(config.multiWebConfig.sitesUseOwnConfig)
    val manager = when {
        policy != null -> {
            val blocker = rememberSiteBlocker(config, site, policy)
            remember(parent, site.id, blocker) { parent.createSiteManager(blocker) }
        }
        plugins.pluginsEnabled -> remember(parent, site?.id) { parent.createSiteManager() }
        else -> parent
    }
    if (selected && plugins.pluginsEnabled) {
        val entry = LocalMultiWebPluginEntry.current
        val visible = !config.androidTvMode || plugins.embeddedPlugins.any { it.hasPanel }
        DisposableEffect(manager, entry, visible) {
            manager.setPluginHostActive(true)
            entry?.value = visible
            onDispose {
                manager.setPluginHostActive(false)
                entry?.value = false
            }
        }
    }
    return manager
}

@Composable
private fun rememberSiteBlocker(
    config: ShellConfig,
    site: MultiWebSiteShellConfig,
    policy: SiteAdBlock
): AdBlocker? {
    val context = LocalContext.current
    val preview = LocalMultiWebPreview.current
    val blocker = remember(site.id, policy, preview) {
        if (policy.enabled) AdBlocker().also { it.holdRuleInstall() } else null
    }
    if (blocker != null) {
        LaunchedEffect(blocker) {
            try {
                if (preview) {
                    blocker.prepareRuntimeFilters(context, true, policy.rules, policy.subscriptions)
                } else {
                    val asset = policy.asset(config.adBlockEnabled, config.adBlockSubscriptions)
                    blocker.installBundledRules(context, policy.rules, asset)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.e("MultiWeb", "Failed to install site ad-block rules", e)
            } finally {
                blocker.releaseRuleInstall()
            }
        }
    }
    return blocker
}

private val LocalLoginOwner = staticCompositionLocalOf<LoginOwner?> { null }

@Composable
private fun WithSiteLogins(siteId: String, selected: Boolean, content: @Composable () -> Unit) {
    val owner = LocalLoginOwner.current
    val sites = LocalMultiWebStyle.current.sites
    val currentSelection = rememberUpdatedState(selected)
    val scope = remember(owner, sites, siteId) {
        owner?.siteScope(siteId, sites.map { it.id }) { currentSelection.value }
    }
    CompositionLocalProvider(LocalLoginScope provides scope, content = content)
}

@Composable
private fun SiteContent(
    site: MultiWebSiteShellConfig,
    config: ShellConfig,
    webViewConfig: WebViewConfig,
    webViewCallbacks: WebViewCallbacks,
    webViewManager: com.webtoapp.core.webview.WebViewManager,
    registry: SiteRuntimeRegistry,
    onWebViewCreated: (WebView) -> Unit,
    swipeRefreshEnabled: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    selected: Boolean = true,
    onBrowserSurfaceCreated: (com.webtoapp.core.engine.BrowserSurface) -> Unit = {}
) {
    val merged = config.pluginsForSite(site)
    val siteManager = rememberSiteManager(webViewManager, config, site, merged, selected)
    val siteCfg = site.siteShellConfig
    val sitesUseOwn = config.multiWebConfig.sitesUseOwnConfig
    val siteWebView = remember(config.webViewConfig, siteCfg?.webViewConfig, sitesUseOwn, config.androidTvMode) {
        resolveSiteWebViewConfig(config.webViewConfig, siteCfg?.webViewConfig, sitesUseOwn, config.androidTvMode)
    }
    val effectiveConfig = siteCfg?.copy(
        siteId = site.id,
        nativeLaunchScenesEnabled = config.nativeLaunchScenesEnabled,
        androidTvMode = config.androidTvMode,
        engineType = siteCfg.engineType.takeIf { !config.androidTvMode && it.isNotBlank() && it != "SYSTEM_WEBVIEW" }
            ?: config.engineType,
        pluginsEnabled = merged.pluginsEnabled,
        pluginIds = merged.pluginIds,
        embeddedPlugins = merged.embeddedPlugins,
        pluginEntryStyle = config.pluginEntryStyle,
        pluginPanelStyle = config.pluginPanelStyle,
        webViewConfig = siteWebView
    ) ?: ShellConfig(
        appName = site.name,
        appType = "WEB",
        siteId = site.id,
        nativeLaunchScenesEnabled = config.nativeLaunchScenesEnabled,
        targetUrl = site.url,
        packageName = config.packageName,
        androidTvMode = config.androidTvMode,
        engineType = config.engineType,
        pluginsEnabled = merged.pluginsEnabled,
        pluginIds = merged.pluginIds,
        embeddedPlugins = merged.embeddedPlugins,
        pluginEntryStyle = config.pluginEntryStyle,
        pluginPanelStyle = config.pluginPanelStyle,
        webViewConfig = siteWebView
    )
    val siteWvCfg = remember(siteWebView, effectiveConfig.appType, effectiveConfig.htmlUsesFileScheme) {
        buildWebViewConfig(effectiveConfig)
    }

    var recreationTick by remember(site.id) { mutableIntStateOf(0) }
    var liveWebView by remember(site.id) { mutableStateOf<WebView?>(null) }
    var recreateOnResume by remember(site.id) { mutableStateOf(false) }
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current

    val siteCallbacks = remember(site.id, lifecycleOwner, webViewCallbacks, registry) {
        object : WebViewCallbacks by webViewCallbacks {
            override fun onRenderProcessGone(webView: WebView, didCrash: Boolean) {
                if (liveWebView !== webView) return
                liveWebView = null
                registry.removeWebView(site.id, webView)
                if (lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                    recreationTick++
                } else {
                    recreateOnResume = true
                }
                webViewCallbacks.onRenderProcessGone(webView, didCrash)
            }
        }
    }
    val currentSiteCallbacks by rememberUpdatedState(siteCallbacks)

    DisposableEffect(lifecycleOwner, site.id, registry, siteManager) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                if (recreateOnResume) {
                    recreateOnResume = false
                    recreationTick++
                    return@LifecycleEventObserver
                }
                val wv = liveWebView ?: return@LifecycleEventObserver
                com.webtoapp.core.webview.RendererLivenessProbe.probe(
                    webView = wv,
                    stillCurrent = { liveWebView === wv }
                ) {
                    currentSiteCallbacks.onRenderProcessGone(wv, false)
                    siteManager.destroyRetiredWebView(wv)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            liveWebView?.let { registry.removeWebView(site.id, it) }
            liveWebView = null
        }
    }

    WithSiteLogins(site.id, selected) {
        ShellContentRouter(
            appType = site.appType,
            config = effectiveConfig,
            webViewRecreationKey = site.id.hashCode() + recreationTick,
            webViewConfig = siteWvCfg,
            webViewCallbacks = siteCallbacks,
            webViewManager = lazyOf(siteManager),
            deepLinkUrl = site.url.takeIf { site.appType == "WEB" && it.isNotBlank() },
            swipeRefreshEnabled = if (sitesUseOwn) siteWvCfg.swipeRefreshEnabled else swipeRefreshEnabled,
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            onWebViewCreated = { wv ->
                (wv as? WtaWebView)?.siteId = site.id
                liveWebView = wv
                registry.webViews[site.id] = wv
                registry.setEvictionAllowed(
                    site.id,
                    site.appType == "WEB" && !siteWvCfg.backgroundMediaPlayback &&
                        !siteWvCfg.enableNotificationPolyfill
                )
                onWebViewCreated(wv)
            },
            onWebViewRefUpdated = { },
            onActivityFinish = { },
            onBrowserSurfaceCreated = { surface ->
                registry.surfaces[site.id] = surface
                onBrowserSurfaceCreated(surface)
            },
            takeSuspendedPage = { registry.takeSuspendedPage(site.id) },
            webProfileName = if (config.multiWebConfig?.independentSessions == true) {
                com.webtoapp.core.webview.SiteWebProfiles.profileNameFor(site.id)
            } else {
                null
            }
        )
    }
}

internal data class SuspendedTabPage(val url: String, val history: Bundle?)

internal class SiteRuntimeRegistry {
    val webViews = mutableStateMapOf<String, WebView>()
    val surfaces = mutableMapOf<String, com.webtoapp.core.engine.BrowserSurface>()
    private val evictableSites = mutableSetOf<String>()
    private val suspendedUrls = mutableMapOf<String, String>()
    private val suspendedHistories = linkedMapOf<String, Bundle>()

    fun setEvictionAllowed(siteId: String, allowed: Boolean) {
        if (allowed) evictableSites.add(siteId) else evictableSites.remove(siteId)
    }

    fun canEvict(siteId: String): Boolean {
        val view = webViews[siteId] as? WtaWebView ?: return false
        return siteId in evictableSites && !view.hasOpenedEditor && !view.keepPlayingInBackground
    }

    fun suspend(siteId: String): Boolean {
        if (FileChooserLifetime.isOpen()) return false
        val view = webViews[siteId] ?: return false
        val url = view.url?.takeIf {
            it.length <= 8192 && WebViewRestoreGuard.isUsableRestoredUrl(it, null)
        } ?: return false
        suspendedUrls[siteId] = url
        suspendedHistories.remove(siteId)
        WebViewRestoreGuard.captureState(view)?.let { state ->
            suspendedHistories[siteId] = state
            if (suspendedHistories.size > 16) {
                suspendedHistories.remove(suspendedHistories.keys.first())
            }
        }
        return true
    }

    fun takeSuspendedPage(siteId: String): SuspendedTabPage? {
        val url = suspendedUrls.remove(siteId) ?: return null
        return SuspendedTabPage(url, suspendedHistories.remove(siteId))
    }

    fun removeWebView(siteId: String, webView: WebView) {
        if (webViews[siteId] === webView) {
            webViews.remove(siteId)
            evictableSites.remove(siteId)
        }
        if (surfaces[siteId]?.webView === webView) surfaces.remove(siteId)
    }

    fun pushCurrent(
        siteId: String,
        onWebViewCreated: (WebView) -> Unit,
        onBrowserSurfaceCreated: (com.webtoapp.core.engine.BrowserSurface) -> Unit
    ) {
        webViews[siteId]?.let(onWebViewCreated)
        surfaces[siteId]?.let(onBrowserSurfaceCreated)
    }
}

@Composable
private fun rememberLiveSites(
    registry: SiteRuntimeRegistry,
    selected: String?,
    visibleSites: Set<String>
): List<String> {
    val context = LocalContext.current
    val retention = remember {
        val manager = context.getSystemService(android.app.ActivityManager::class.java)
        MultiWebTabRetention(if (manager?.isLowRamDevice == true) 2 else 3)
    }
    LaunchedEffect(selected, visibleSites) {
        retention.update(selected, visibleSites, registry::canEvict, registry::suspend)
    }
    val currentlyVisible by rememberUpdatedState(visibleSites)
    DisposableEffect(context, registry) {
        val callback = object : android.content.ComponentCallbacks2 {
            override fun onConfigurationChanged(config: android.content.res.Configuration) {}
            override fun onLowMemory() {}
            override fun onTrimMemory(level: Int) {
                if (com.webtoapp.core.webview.WebViewMemoryTrimmer.shouldTeardownWebView(level)) {
                    retention.trim(currentlyVisible, 1, registry::canEvict, registry::suspend)
                }
            }
        }
        context.registerComponentCallbacks(callback)
        onDispose { context.unregisterComponentCallbacks(callback) }
    }
    return retention.liveSites
}

@Composable
private fun rememberResumeStore(
    config: ShellConfig
): Pair<com.webtoapp.core.webview.MultiWebResumeStore, String> {
    val context = LocalContext.current
    val store = remember { com.webtoapp.core.webview.MultiWebResumeStore(context) }
    val key = remember(config.packageName, config.appName) {
        "${config.packageName}/${config.appName}"
    }
    return store to key
}

private enum class TabBarPlacement { BOTTOM, TOP }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TabsMode(
    config: ShellConfig,
    multiWebConfig: MultiWebShellConfig,
    sites: List<MultiWebSiteShellConfig>,
    webViewConfig: WebViewConfig,
    webViewCallbacks: WebViewCallbacks,
    webViewManager: com.webtoapp.core.webview.WebViewManager,
    onWebViewCreated: (WebView) -> Unit,
    swipeRefreshEnabled: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onBrowserSurfaceCreated: (com.webtoapp.core.engine.BrowserSurface) -> Unit = {},
    placement: TabBarPlacement = TabBarPlacement.BOTTOM,
    onVisibleTabsChanged: (VisibleTabs) -> Unit = {}
) {
    val (resumeStore, resumeKey) = rememberResumeStore(config)
    var selectedTab by rememberSaveable {
        mutableIntStateOf(
            resolveMultiWebStartSiteId(
                multiWebConfig.startTab,
                multiWebConfig.startSiteId,
                sites.map { it.id },
                resumeStore.resumeSiteId(resumeKey)
            )?.let { savedId -> sites.indexOfFirst { it.id == savedId }.takeIf { it >= 0 } }
                ?: 0
        )
    }
    LaunchedEffect(selectedTab) {
        resumeStore.persistSelectedSiteId(resumeKey, sites.getOrNull(selectedTab)?.id)
    }
    val tabsListState = rememberLazyListState()
    val registry = remember { SiteRuntimeRegistry() }
    val top = placement == TabBarPlacement.TOP
    val style = multiWebConfig.appearance ?: MultiWebAppearance()
    val swipe = style.canSwipe(top) && sites.size > 1
    val animation = style.animation(top)
    val paging = (swipe || animation != "NONE") && sites.size > 1
    val loop = style.loopTabs && sites.size > 1
    val pageSwipe = swipe && style.swipeArea != "BAR"
    var hidden by remember(selectedTab) { mutableStateOf(false) }
    val resets = remember { mutableStateMapOf<String, Int>() }
    val pager = remember { TopTabPagerController(selectedTab.toFloat()) }
    val pageAnim = remember { Animatable(selectedTab.toFloat()) }
    val scope = rememberCoroutineScope()
    val layoutDirection = LocalLayoutDirection.current
    val hapticView = LocalView.current
    val hapticsEnabled = LocalAnimationSettings.current.hapticsEnabled
    val maxPage = (sites.size - 1).coerceAtLeast(0)
    val visibleRange by remember(paging, maxPage, loop, animation) {
        derivedStateOf {
            if (!paging || animation == "NONE") setOf(selectedTab)
            else visiblePages(pager.position, maxPage, loop)
        }
    }
    val visibleSites = remember(sites, visibleRange) {
        visibleRange.mapNotNull { index -> sites.getOrNull(index)?.id }.toSet()
    }
    val selectedSiteId = sites.getOrNull(selectedTab)?.id
    val liveSites = rememberLiveSites(registry, selectedSiteId, visibleSites)
    val highlight by remember(paging, maxPage, loop, animation) {
        derivedStateOf {
            if (!paging || animation == "NONE") selectedTab
            else sitePageIndex(pager.position.roundToInt(), sites.size, loop)
        }
    }
    val tabColors = remember(top) { TopTabColors() }
    val tabColorTracker = remember {
        object {
            var current: com.webtoapp.core.webview.StatusBarPageColorTracker? = null
        }
    }
    val samplingCallbacks = remember(webViewCallbacks, tabColorTracker) {
        object : com.webtoapp.core.webview.WebViewCallbacks by webViewCallbacks {
            override fun onPageCommitVisible(url: String?) {
                webViewCallbacks.onPageCommitVisible(url)
                tabColorTracker.current?.scheduleSample(48L, settle = true)
            }

            override fun onPageFinished(url: String?) {
                webViewCallbacks.onPageFinished(url)
                tabColorTracker.current?.scheduleSample(48L, settle = true)
            }
        }
    }
    val sampleSite = if (sites.size > 1 && style.samplesTabHeader(top)) sites.getOrNull(highlight) else null
    val sampleSiteId = sampleSite?.id
    val sampleView = sampleSiteId?.let { registry.webViews[it] }
    DisposableEffect(sampleSiteId, sampleView, tabColors) {
        if (sampleSiteId == null || sampleView == null) {
            tabColorTracker.current = null
            onDispose { }
        } else {
            val tracker = com.webtoapp.core.webview.StatusBarPageColorTracker(
                webView = sampleView,
                shouldSample = { true },
                shouldSampleRenderedTop = { top },
                shouldSampleRenderedBottom = { !top },
                onColors = { colors ->
                    if (top) tabColors.recordSample(sampleSiteId, colors.top, colors.topForeground)
                    else tabColors.recordSample(sampleSiteId, colors.bottom)
                }
            )
            tabColorTracker.current = tracker
            tracker.attach()
            tracker.scheduleSample(40L, settle = true)
            onDispose {
                tracker.detach()
                if (tabColorTracker.current === tracker) tabColorTracker.current = null
            }
        }
    }
    val siteAppearance = tabColors.siteAppearance(sampleSiteId, sampleSite?.themeColor?.takeIf { top })
    val bar = if (sites.size > 1) {
        val page = if (style.backgroundMode(top) == "PAGE") {
            tabColors.displayed(siteAppearance, androidx.compose.foundation.isSystemInDarkTheme())
        } else siteAppearance
        val surface = MaterialTheme.colorScheme.surface
        val appearance = remember(style, top, surface, page) { style.resolveTabBar(top, surface, page) }
        key(sampleSiteId) {
            appearance.copy(darkContent = stableHeaderForeground(appearance.background, appearance.darkContent))
        }
    } else null
    val tabs = visibleTabs(bar, top, hidden)
    val visibleBar = tabs.top ?: tabs.bottom
    SideEffect {
        pager.pageCount = sites.size
        pager.settledPage = selectedTab
        pager.pagingEnabled = paging
        pager.loop = loop
        pager.edgesOnly = style.swipeArea == "EDGE"
        pager.preferSiteSwitch = style.preferSiteSwitch
        pager.layoutSign = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f
        pager.onCommit = { page ->
            val next = page.coerceIn(0, maxPage)
            if (selectedTab != next) selectedTab = next
        }
        pager.requestSettle = { target, velocityPages, fromDrag ->
            val page = pager.realPage(target)
            pager.holding = false
            val ticket = pager.nextTicket()
            pager.pendingTarget = target
            pager.settleJob?.cancel()
            pager.settleJob = if (animation == "NONE") {
                pager.position = page.toFloat()
                pager.pendingTarget = null
                pager.onCommit(page)
                null
            } else scope.launch {
                try {
                    pageAnim.snapTo(pager.position)
                    pageAnim.animateTo(
                        target.toFloat(),
                        WtaMotion.settleSpring(),
                        initialVelocity = velocityPages.coerceIn(-12f, 12f)
                    ) {
                        if (ticket == pager.epoch && !pager.holding) {
                            pager.position = value
                        }
                    }
                    if (ticket == pager.epoch && !pager.holding) {
                        pager.position = page.toFloat()
                        pager.pendingTarget = null
                        if (fromDrag && page != pager.gestureStartPage && hapticsEnabled) {
                            performHaptic(hapticView)
                        }
                        if (selectedTab != page) selectedTab = page
                    }
                } catch (_: CancellationException) {
                }
            }
        }
        if (visibleBar != null && style.backgroundMode(top) == "PAGE") {
            tabColors.rememberDisplayedColor(siteAppearance)
        }
        onVisibleTabsChanged(tabs)
    }
    DisposableEffect(pager) {
        onDispose {
            pager.close()
            onVisibleTabsChanged(VisibleTabs())
        }
    }

    val activeSite = sites.getOrNull(selectedTab)
    LaunchedEffect(activeSite?.id, activeSite?.name) {
        activeSite?.let { webViewCallbacks.onTitleChanged(it.name.ifBlank { extractDomain(it.url) }) }
    }
    LaunchedEffect(selectedTab, visibleSites, sites.size) {
        val site = activeSite
        if (site != null) {
            val alive = visibleSites + site.id
            registry.surfaces.forEach { (id, surface) ->
                if (id !in alive) runCatching { surface.onCovered() }
            }
            if (paging) withFrameNanos { }
            registry.surfaces.forEach { (id, surface) ->
                if (id in alive) runCatching { surface.onResume() }
            }
            registry.pushCurrent(site.id, onWebViewCreated, onBrowserSurfaceCreated)
            webViewCallbacks.onUrlChanged(registry.webViews[site.id], registry.webViews[site.id]?.url ?: site.url)
        }
    }

    LaunchedEffect(highlight) {
        if (sites.size > 1) {
            tabsListState.animateScrollToItem(highlight)
        }
    }

    TvSitePicker(config.androidTvMode, sites, selectedSiteId) { site ->
        val index = sites.indexOf(site)
        pager.jumpTo(index)
    }

    val strip: @Composable () -> Unit = {
        if (visibleBar != null) {
            MultiWebTabStrip(
                sites, highlight, tabsListState,
                multiWebConfig.showSiteIcons || (!top && multiWebConfig.appearance == null),
                top, visibleBar,
                onSwipe = if (swipe && style.swipeArea == "BAR") pager::step else null
            ) { index ->
                val id = sites[index].id
                val surface = registry.surfaces[id]
                if (index != selectedTab || pager.pendingTarget != null) pager.jumpTo(index)
                else when (style.reselectAction) {
                    "RELOAD" -> surface?.reload()
                    "TOP" -> surface?.webView?.scrollTo(0, 0) ?: surface?.evaluateJavascript("window.scrollTo(0,0)")
                    "HOME" -> resets[id] = (resets[id] ?: 0) + 1
                }
            }
        }
    }
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0),
        topBar = { if (top) strip() },
        bottomBar = { if (!top) strip() }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .then(if (style.hideTabsOnScroll && sites.size > 1) {
                    Modifier.observeSiteDrag(vertical = true) { hidden = it < 0 }
                } else Modifier)
                .then(if (hidden) Modifier.windowInsetsPadding(
                    if (top) WindowInsets.statusBars else WindowInsets.navigationBars.exclude(WindowInsets.ime)
                ) else Modifier)
                .then(
                    if (paging) {
                        Modifier
                            .clipToBounds()
                            .onSizeChanged { pager.widthPx = it.width }
                    } else {
                        Modifier
                    }
                )
        ) {
            sites.forEachIndexed { index, site ->
                if (site.id in visibleSites || site.id in liveSites || site.id == selectedSiteId) {
                    val onScreen = index in visibleRange
                    key(site.id, resets[site.id]) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(if (index == selectedTab) 1f else 0f)
                                .then(
                                    when {
                                        !onScreen -> Modifier.alpha(0f)
                                        paging && animation == "FADE" -> Modifier.alpha(
                                            (1f - abs(pageSlot(index, pager.position, maxPage, loop) - pager.position)).coerceIn(0f, 1f)
                                        )
                                        paging && animation == "SLIDE" -> Modifier.absoluteOffset {
                                            IntOffset(
                                                TopTabPager.translationX(
                                                    pageSlot(index, pager.position, maxPage, loop),
                                                    pager.position,
                                                    pager.widthPx,
                                                    pager.layoutSign
                                                ),
                                                0
                                            )
                                        }
                                        else -> Modifier
                                    }
                                )
                        ) {
                            CompositionLocalProvider(SiteTabSwipe.handler provides if (pageSwipe) pager else null) {
                                SiteContent(
                                    site = site,
                                    config = config,
                                    selected = index == selectedTab,
                                    webViewConfig = webViewConfig,
                                    webViewCallbacks = samplingCallbacks,
                                    webViewManager = webViewManager,
                                    registry = registry,
                                    onWebViewCreated = { wv ->
                                        if (index == pager.settledPage) {
                                            onWebViewCreated(wv)
                                        }
                                    },
                                    swipeRefreshEnabled = swipeRefreshEnabled,
                                    isRefreshing = isRefreshing,
                                    onRefresh = onRefresh,
                                    onBrowserSurfaceCreated = { surface ->
                                        if (index == pager.settledPage) onBrowserSurfaceCreated(surface)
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
internal fun Modifier.observeSiteDrag(
    vertical: Boolean = false,
    edge: Int = 0,
    edgesOnly: Boolean = false,
    onDrag: (Int) -> Unit
): Modifier {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val direction = LocalLayoutDirection.current
    val left = WindowInsets.systemGestures.getLeft(density, direction)
    val right = WindowInsets.systemGestures.getRight(density, direction)
    val callback by rememberUpdatedState(onDrag)
    return pointerInput(vertical, edge, edgesOnly, left, right) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val limit = 28.dp.toPx()
            val side = siteDragEdge(down.position.x, size.width, density.density, left, right)
            if (edgesOnly && side == 0 || edge != 0 && side != edge) return@awaitEachGesture
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull() ?: break
                if (!change.pressed) break
                val delta = change.position - down.position
                val along = if (vertical) delta.y else delta.x
                val across = if (vertical) delta.x else delta.y
                if (abs(across) > limit && abs(across) > abs(along)) break
                if (abs(along) > limit && abs(along) > abs(across) * 1.3f) {
                    val sign = if (along > 0) 1 else -1
                    if (edge == 0 || edge == sign) callback(sign)
                    break
                }
            }
        }
    }
}

@Composable
internal fun MultiWebTabStrip(
    sites: List<MultiWebSiteShellConfig>,
    selectedTab: Int,
    tabsListState: androidx.compose.foundation.lazy.LazyListState,
    showIcons: Boolean,
    top: Boolean,
    bar: TabBarAppearance,
    applyInsets: Boolean = true,
    onSwipe: ((Int) -> Unit)? = null,
    onSelect: (Int) -> Unit
) {
    if (sites.isEmpty()) return
    val style = LocalMultiWebStyle.current.appearance ?: MultiWebAppearance()
    val edit = LocalSiteEditor.current
    val content = style.contentMode(showIcons)
    val indicator = style.indicator(top)
    val background = parseBandColor(bar.background) ?: MaterialTheme.colorScheme.surface
    val darkContent = bar.darkContent
    val headerTone = darkContent?.let { headerTabTone(background, it) }
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1 else -1
    val strip: @Composable () -> Unit = {
        val insets = if (!applyInsets) Modifier else Modifier.windowInsetsPadding(
            if (top) WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
            else WindowInsets.navigationBars.exclude(WindowInsets.ime)
        )
        Column(Modifier.fillMaxWidth().then(insets)) {
            val divider = LocalContentColor.current.copy(alpha = 0.10f)
            if (!top) HorizontalDivider(color = divider)
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val even = (maxWidth - 24.dp - 4.dp * (sites.size - 1)) / sites.size
                val minimum = if (content == "ICONS") 52.dp else if (top && content == "BOTH") 76.dp else 64.dp
                val stretch = style.tabWidth == "EQUAL" || style.tabWidth == "AUTO" && !top && even >= minimum
                val item = if (stretch) {
                    Modifier.width(even.coerceAtLeast(minimum))
                } else {
                    Modifier.widthIn(min = minimum, max = maxWidth.coerceAtLeast(minimum))
                }
                LazyRow(
                    state = tabsListState,
                    modifier = Modifier.fillMaxWidth().selectableGroup()
                        .then(if (onSwipe != null) Modifier.observeSiteDrag { onSwipe(it * direction) } else Modifier),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = if (top) 4.dp else 6.dp)
                ) {
                    itemsIndexed(sites) { index, site ->
                        val selected = selectedTab == index
                        val label = site.name.ifBlank { extractDomain(site.url) }
                        val tone = headerTone ?: siteTone(site, background)
                        val fill = selected && indicator == "FILL"
                        val stacked = !top && content == "BOTH"
                        val resting = headerTone?.resting ?: LocalContentColor.current.copy(alpha = 0.70f)
                        val ink = key(darkContent) {
                            animateColorAsState(
                                if (selected) tone.ink else resting, WtaMotion.standardTween(), label = "siteInk"
                            ).value
                        }
                        val panel = key(darkContent) {
                            animateColorAsState(
                                if (fill) tone.panel else Color.Transparent, WtaMotion.standardTween(), label = "sitePanel"
                            ).value
                        }
                        val icon: @Composable () -> Unit = {
                            if (content != "TEXT") SiteIconContent(site, if (top && content == "BOTH") 20.dp else 24.dp, ink)
                        }
                        val title: @Composable () -> Unit = {
                            if (content != "ICONS") Text(
                                label, maxLines = 1, overflow = TextOverflow.Ellipsis, color = ink,
                                style = if (top) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                        Column(
                            item.heightIn(min = if (stacked) 62.dp else 48.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .combinedClickable(role = Role.Tab, onClick = { onSelect(index) },
                                    onLongClickLabel = Strings.multiWebEditSite, onLongClick = { edit(site.id) })
                                .semantics { this.selected = selected }
                                .then(if (content == "ICONS") Modifier.semantics { contentDescription = label } else Modifier),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            if (stacked) {
                                Box(Modifier.size(60.dp, 32.dp).clip(CircleShape).background(panel), contentAlignment = Alignment.Center) { icon() }
                                Spacer(Modifier.height(3.dp))
                                title()
                            } else Row(
                                modifier = Modifier.then(if (stretch) Modifier.fillMaxWidth() else Modifier)
                                    .heightIn(min = 42.dp).clip(RoundedCornerShape(15.dp)).background(panel)
                                    .padding(horizontal = if (style.tabWidth == "EQUAL") 6.dp else 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                            ) {
                                icon()
                                title()
                            }
                            if (indicator != "FILL") {
                                Box(Modifier.size(if (indicator == "DOT") 5.dp else 28.dp, 4.dp).clip(CircleShape)
                                    .background(if (selected) ink else Color.Transparent))
                            }
                        }
                    }
                }
            }
            if (top) HorizontalDivider(color = divider)
        }
    }
    Surface(color = background, contentColor = headerTone?.ink ?: siteForeground(background)) {
        if (style.backgroundMode(top) == "CUSTOM" && style.background != null) {
            MultiWebBackdrop(content = strip)
        } else {
            strip()
        }
    }
}

private fun navigateDetailBack(
    tv: Boolean,
    config: WebViewConfig,
    web: WebView?,
    surface: BrowserSurface?,
    close: () -> Unit
) {
    fun navigate() {
        when {
            web != null && web.canGoBack() -> {
                if (config.preserveBackState) web.evaluateJavascript("history.back()", null)
                else web.goBack()
            }
            web == null && surface != null && surface.canGoBack() -> surface.goBack()
            else -> close()
        }
    }
    withTvCursorBack(tv, web) {
        if (config.effectiveBackBehavior == WebViewConfig.BACK_JS) {
            PageKeyEvents.dispatchBack(web, surface) { prevented -> if (!prevented) navigate() }
        } else navigate()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CardsMode(
    config: ShellConfig,
    multiWebConfig: MultiWebShellConfig,
    sites: List<MultiWebSiteShellConfig>,
    webViewConfig: WebViewConfig,
    webViewCallbacks: WebViewCallbacks,
    webViewManager: com.webtoapp.core.webview.WebViewManager,
    onWebViewCreated: (WebView) -> Unit,
    swipeRefreshEnabled: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onBrowserSurfaceCreated: (com.webtoapp.core.engine.BrowserSurface) -> Unit = {}
) {
    val (resumeStore, resumeKey) = rememberResumeStore(config)
    var openSiteId by rememberSaveable {
        mutableStateOf(
            resolveMultiWebStartSiteId(
                multiWebConfig.startTab,
                multiWebConfig.startSiteId,
                sites.map { it.id },
                resumeStore.resumeSiteId(resumeKey)
            )
        )
    }
    LaunchedEffect(openSiteId) {
        resumeStore.persistSelectedSiteId(resumeKey, openSiteId)
    }
    val openSite = sites.find { it.id == openSiteId }
    val registry = remember { SiteRuntimeRegistry() }

    fun closeSite() {
        openSiteId = null
        webViewCallbacks.onTitleChanged(config.appName)
    }

    BackHandler(enabled = openSite != null && webViewConfig.effectiveBackBehavior != WebViewConfig.BACK_EXIT) {
        val site = openSite
        val wv = site?.let { registry.webViews[it.id] }
        val surface = site?.let { registry.surfaces[it.id] }
        navigateDetailBack(config.androidTvMode, webViewConfig, wv, surface, ::closeSite)
    }

    if (openSite != null) {
        val site = openSite!!
        LaunchedEffect(site.id) {
            webViewCallbacks.onTitleChanged(site.name.ifBlank { extractDomain(site.url) })
        }
        key(site.id) {
            MultiWebDetail(onClose = ::closeSite) {
                SiteContent(
                    site, config, webViewConfig, webViewCallbacks, webViewManager, registry,
                    onWebViewCreated = onWebViewCreated,
                    swipeRefreshEnabled = swipeRefreshEnabled,
                    isRefreshing = isRefreshing,
                    onRefresh = onRefresh,
                    onBrowserSurfaceCreated = onBrowserSurfaceCreated
                )
            }
        }
    } else {
        CardsHomeGrid(
            sites = sites,
            appName = config.appName,
            showIcons = multiWebConfig.showSiteIcons,
            columns = multiWebConfig.cardColumns,
            cardAspect = multiWebConfig.cardAspectRatio,
            onSiteClicked = { openSiteId = it.id }
        )
    }
}

@Composable
private fun MultiWebDetail(
    onClose: () -> Unit,
    content: @Composable () -> Unit
) {
    val chromeHost = LocalBrowserChromeHost.current
    val backIcon = Icons.AutoMirrored.Filled.ArrowBack
    PublishMultiWebToolbarAction(chromeHost, backIcon, Strings.close, onClose)

    Box(modifier = Modifier.fillMaxSize()) {
        content()
        if (chromeHost == null) {
            val pageScrollTracker = LocalPageScrollTracker.current
            val reveal = remember { ToolbarReveal() }
            var backVisible by remember { mutableStateOf(true) }
            DisposableEffect(pageScrollTracker) {
                val tracker = pageScrollTracker ?: return@DisposableEffect onDispose {}
                val listener: (Int) -> Unit = { scrollY ->
                    if (reveal.onScroll(scrollY)) backVisible = reveal.visible
                }
                tracker.addScrollListener(listener)
                onDispose { tracker.removeScrollListener(listener) }
            }
            AnimatedVisibility(
                visible = backVisible,
                modifier = Modifier.align(Alignment.BottomStart)
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                    )
                    .padding(start = 12.dp, bottom = 12.dp),
                enter = WtaFadeIn,
                exit = WtaFadeOut
            ) {
                SmallFloatingActionButton(
                    onClick = onClose,
                    modifier = Modifier.size(48.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ) {
                    Icon(backIcon, contentDescription = Strings.close)
                }
            }
        }
    }
}

@Composable
private fun PublishMultiWebToolbarAction(
    host: BrowserChromeHost?,
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    val latestClick by rememberUpdatedState(onClick)
    DisposableEffect(host, icon, contentDescription) {
        if (host == null) return@DisposableEffect onDispose {}
        val action = BrowserChromeAction(contentDescription, { latestClick() }, icon)
        host.leadingAction = action
        onDispose {
            if (host.leadingAction === action) host.leadingAction = null
        }
    }
}

@Composable
internal fun CardsHomeGrid(
    sites: List<MultiWebSiteShellConfig>,
    appName: String,
    showIcons: Boolean,
    columns: Int,
    cardAspect: Float,
    applyInsets: Boolean = true,
    onSiteClicked: (MultiWebSiteShellConfig) -> Unit
) {
    val gridColumns = resolvedGridColumns(columns, MULTI_WEB_DEFAULT_CARD_COLUMNS, MULTI_WEB_MAX_CARD_COLUMNS)
    val aspect = resolvedCardAspect(cardAspect)
    val metrics = siteCardMetrics(gridColumns, aspect)
    val actions = LocalSiteActions.current
    val edit = LocalSiteEditor.current
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val visible = remember(sites, query) {
        if (query.isBlank()) sites else sites.filter {
            multiWebSiteMatchesQuery(it.name, it.url, extractDomain(it.url), query) ||
                it.category.contains(query.trim(), ignoreCase = true)
        }
    }
    val grouped = remember(visible, actions.savedIds) { siteCardGroups(visible, actions.savedIds) }

    val cardColors = remember {
        listOf(
            Color(0xFF6366F1),
            Color(0xFFEC4899),
            Color(0xFF14B8A6),
            Color(0xFFF59E0B),
            Color(0xFF8B5CF6),
            Color(0xFF06B6D4),
            Color(0xFFEF4444),
            Color(0xFF10B981),
        )
    }

    val showHeader = LocalBrowserChromeHost.current == null
    val appearance = LocalMultiWebStyle.current.appearance
    MultiWebBackdrop(Modifier.fillMaxSize()) {
        val viewport = if (applyInsets) {
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.exclude(WindowInsets.ime))
        } else Modifier.fillMaxSize()
        BoxWithConstraints(viewport) {
            val gap = (appearance?.cardSpacing ?: 8).coerceIn(0, 24).dp
            val cardWidth = (maxWidth - 32.dp - gap * (gridColumns - 1)) / gridColumns
            val visibleHeight = (maxHeight - 88.dp).coerceAtLeast(48.dp)
            val preferred = if (maxWidth > maxHeight) maxOf(aspect, cardWidth / visibleHeight) else aspect
            val materialAspect = preferred.coerceAtMost((cardWidth / 48.dp).coerceAtLeast(0.1f))
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(gap)
            ) {
                if (showHeader || sites.size > 4 || searching) {
                    item {
                        Row(
                            Modifier.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (searching) {
                                OutlinedTextField(
                                    query, { query = it }, Modifier.weight(1f),
                                    placeholder = { Text(Strings.multiWebSearchSites) }, singleLine = true,
                                    shape = MaterialTheme.shapes.large
                                )
                            } else {
                                Text(
                                    if (showHeader) appName.ifBlank { Strings.multiWebSiteList }
                                    else Strings.multiWebSiteCount.replace("%d", sites.size.toString()),
                                    modifier = Modifier.weight(1f),
                                    style = if (showHeader) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis
                                )
                            }
                            FilledTonalIconButton(onClick = {
                                searching = !searching
                                if (!searching) query = ""
                            }) {
                                if (searching) Icon(Icons.Outlined.Close, Strings.close)
                                else Icon(Icons.Outlined.Search, Strings.multiWebSearchSites)
                            }
                        }
                    }
                }
                if (visible.isEmpty()) item { Text(Strings.multiWebSearchEmpty) }

                grouped.forEach { (category, categorySites) ->
                    if (category == null || category.isNotBlank() || grouped.size > 1) {
                        item {
                            Text(
                                category?.ifBlank { Strings.uncategorized } ?: Strings.multiWebSavedSites,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = LocalContentColor.current,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }

                    val chunked = categorySites.chunked(gridColumns)
                    items(chunked) { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(gap)
                        ) {
                            pair.forEach { site ->
                                val legacy = site.artwork?.legacyPaletteIndex ?: sites.indexOf(site).takeIf { appearance == null }
                                val legacyColor = legacy?.takeIf {
                                    appearance?.customizedCards() != true && site.artwork?.cover == null && site.artwork?.accent.isNullOrBlank()
                                }?.let { cardColors[it.coerceAtLeast(0) % cardColors.size] }
                                MaterialSiteCard(
                                    site, showIcons, materialAspect, metrics,
                                    onClick = { onSiteClicked(site) },
                                    onEdit = { edit(site.id) },
                                    saved = site.id in actions.savedIds,
                                    onSavedChange = { actions.setSaved(site.id, it) },
                                    modifier = Modifier.weight(1f),
                                    legacyColor = legacyColor
                                )
                            }
                            repeat(gridColumns - pair.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

            }
        }
    }
}

data class FeedItem(
    val title: String,
    val url: String,
    val siteName: String,
    val siteId: String = ""
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeedMode(
    config: ShellConfig,
    multiWebConfig: MultiWebShellConfig,
    sites: List<MultiWebSiteShellConfig>,
    webViewConfig: WebViewConfig,
    webViewCallbacks: WebViewCallbacks,
    webViewManager: com.webtoapp.core.webview.WebViewManager,
    onWebViewCreated: (WebView) -> Unit,
    swipeRefreshEnabled: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onBrowserSurfaceCreated: (com.webtoapp.core.engine.BrowserSurface) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val sitesById = remember(sites) { sites.associateBy { it.id } }
    var feedItems by remember { mutableStateOf<List<FeedItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var openSiteId by rememberSaveable { mutableStateOf("") }
    var openUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var openTitle by rememberSaveable { mutableStateOf("") }
    var articleWebView by remember { mutableStateOf<WebView?>(null) }
    var articleSurface by remember { mutableStateOf<com.webtoapp.core.engine.BrowserSurface?>(null) }

    suspend fun refreshFeed() {
        val items = withContext(Dispatchers.IO) { fetchFeedItems(sites, webViewConfig) }
        if (items.isNotEmpty() || feedItems.isEmpty()) feedItems = items
    }

    LaunchedEffect(sites, multiWebConfig.refreshInterval) {
        isLoading = true
        refreshFeed()
        isLoading = false
        val intervalMin = multiWebConfig.refreshInterval.coerceIn(1, 24 * 60)
        while (true) {
            kotlinx.coroutines.delay(intervalMin * 60_000L)
            refreshFeed()
        }
    }

    fun closeArticle() {
        openUrl = null
        articleWebView = null
        articleSurface = null
        webViewCallbacks.onTitleChanged(config.appName)
    }

    BackHandler(enabled = openUrl != null && webViewConfig.effectiveBackBehavior != WebViewConfig.BACK_EXIT) {
        val wv = articleWebView
        val surface = articleSurface
        navigateDetailBack(config.androidTvMode, webViewConfig, wv, surface, ::closeArticle)
    }

    if (openUrl != null) {
        val site = sitesById[openSiteId]
        val plugins = config.pluginsForSite(site)
        val urlCfg = remember(openSiteId, openUrl, openTitle, config, plugins) {
            (if (config.androidTvMode) config else ShellConfig(packageName = config.packageName, engineType = config.engineType)).copy(
                appName = openTitle,
                siteId = site?.id.orEmpty(),
                appType = "WEB",
                targetUrl = openUrl ?: "",
                pluginsEnabled = plugins.pluginsEnabled,
                pluginIds = plugins.pluginIds,
                embeddedPlugins = plugins.embeddedPlugins,
                pluginEntryStyle = config.pluginEntryStyle,
                pluginPanelStyle = config.pluginPanelStyle
            )
        }
        LaunchedEffect(openUrl) {
            webViewCallbacks.onTitleChanged(openTitle)
        }
        key(openSiteId, openUrl) {
            MultiWebDetail(onClose = ::closeArticle) {
                WithSiteLogins(site?.id.orEmpty(), true) {
                    ShellContentRouter(
                        appType = "WEB",
                        config = urlCfg,
                        webViewRecreationKey = (openUrl ?: "").hashCode(),
                        webViewConfig = webViewConfig,
                        webViewCallbacks = webViewCallbacks,
                        webViewManager = lazyOf(rememberSiteManager(webViewManager, config, site, plugins, selected = true)),
                        deepLinkUrl = openUrl,
                        swipeRefreshEnabled = swipeRefreshEnabled,
                        isRefreshing = isRefreshing,
                        onRefresh = onRefresh,
                        onWebViewCreated = { wv ->
                            articleWebView = wv
                            onWebViewCreated(wv)
                        },
                        onWebViewRefUpdated = { },
                        onActivityFinish = { },
                        onBrowserSurfaceCreated = { surface ->
                            articleSurface = surface
                            onBrowserSurfaceCreated(surface)
                        }
                    )
                }
            }
        }
    } else {
        val chromeHost = LocalBrowserChromeHost.current
        val reload: () -> Unit = {
            scope.launch {
                isLoading = true
                refreshFeed()
                isLoading = false
            }
        }
        val latestReload by rememberUpdatedState(reload)
        DisposableEffect(chromeHost) {
            if (chromeHost == null) return@DisposableEffect onDispose {}
            val action = { latestReload() }
            chromeHost.refreshAction = action
            onDispose {
                if (chromeHost.refreshAction === action) chromeHost.refreshAction = null
            }
        }
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing.exclude(WindowInsets.ime),
            topBar = {
                if (chromeHost == null) {
                    TopAppBar(
                        title = { Text(Strings.multiWebModeFeed, fontWeight = FontWeight.Bold) },
                        expandedHeight = 64.dp,
                        actions = {
                            IconButton(onClick = reload) {
                                Icon(Icons.Default.Refresh, contentDescription = Strings.refresh)
                            }
                        }
                    )
                }
            }
        ) { padding ->
            val feedModifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)
            MultiWebBackdrop(Modifier.fillMaxSize()) {
                if (isLoading && feedItems.isEmpty()) {
                    Box(modifier = feedModifier, contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            WtaLoadingIndicator()
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(Strings.loading, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                } else if (feedItems.isEmpty()) {
                    Box(modifier = feedModifier, contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(Strings.multiWebFeedEmpty, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(Strings.multiWebFeedEmptyHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                            FilledTonalButton(onClick = reload, modifier = Modifier.padding(top = 12.dp)) {
                                Text(Strings.retry)
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = feedModifier,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Text(
                                Strings.multiWebFeedStats.format(feedItems.size, sites.size),
                                style = MaterialTheme.typography.labelLarge,
                                color = LocalContentColor.current.copy(alpha = 0.74f)
                            )
                        }
                        items(feedItems) { item ->
                            FeedItemCard(item = item, site = sitesById[item.siteId], onClick = {
                                openSiteId = item.siteId
                                openUrl = item.url
                                openTitle = item.title
                            })
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FeedItemCard(item: FeedItem, site: MultiWebSiteShellConfig?, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val style = LocalMultiWebStyle.current
    val tone = siteTone(site, colors.surfaceContainerLow)
    Surface(
        onClick = onClick, modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = colors.surfaceContainerLow,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.55f))
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (site != null && style.showSiteIcons) {
                    SitePlate(36.dp, tone) { SiteIconContent(site, 20.dp, tone.ink) }
                }
                Column(Modifier.weight(1f)) {
                    Text(item.siteName, style = MaterialTheme.typography.labelLarge, color = tone.ink,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                    val domain = extractDomain(item.url)
                    if (style.appearance?.showDomains != false && domain.isNotBlank() && domain != item.siteName) {
                        Text(domain, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, color = colors.onSurfaceVariant)
                    }
                }
                if (canCopyWebLink(item.url)) CopyWebLinkButton(item.url)
            }
            Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DrawerMode(
    config: ShellConfig,
    multiWebConfig: MultiWebShellConfig,
    sites: List<MultiWebSiteShellConfig>,
    webViewConfig: WebViewConfig,
    webViewCallbacks: WebViewCallbacks,
    webViewManager: com.webtoapp.core.webview.WebViewManager,
    onWebViewCreated: (WebView) -> Unit,
    swipeRefreshEnabled: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onBrowserSurfaceCreated: (com.webtoapp.core.engine.BrowserSurface) -> Unit,
    previewAppId: Long?
) {
    val (resumeStore, resumeKey) = rememberResumeStore(config)
    var selectedSiteId by rememberSaveable {
        mutableStateOf(
            resolveMultiWebStartSiteId(
                multiWebConfig.startTab,
                multiWebConfig.startSiteId,
                sites.map { it.id },
                resumeStore.resumeSiteId(resumeKey)
            ) ?: sites.firstOrNull()?.id
        )
    }
    LaunchedEffect(selectedSiteId) {
        resumeStore.persistSelectedSiteId(resumeKey, selectedSiteId)
    }
    val selectedSite = sites.find { it.id == selectedSiteId }
    val style = multiWebConfig.appearance ?: MultiWebAppearance()
    val direction = LocalLayoutDirection.current
    val left = (direction == LayoutDirection.Ltr) != style.drawerEnd
    var drawerVisible by remember { mutableStateOf(false) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val registry = remember { SiteRuntimeRegistry() }
    val drawerColumns = resolvedGridColumns(
        multiWebConfig.drawerColumns,
        MULTI_WEB_DEFAULT_DRAWER_COLUMNS,
        MULTI_WEB_MAX_DRAWER_COLUMNS
    )
    val actions = LocalSiteActions.current
    val savedIds = actions.savedIds
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    fun toggleSaved(siteId: String) = actions.setSaved(siteId, siteId !in savedIds)
    fun siteVisible(site: MultiWebSiteShellConfig): Boolean {
        val domain = extractDomain(site.url)
        return multiWebSiteMatchesQuery(
            name = site.name.ifBlank { domain },
            url = site.url,
            domain = domain,
            query = if (style.drawerSearch) searchQuery else ""
        )
    }
    val visibleSites = sites.filter(::siteVisible)
    val (savedSites, otherSites) = visibleSites.partition { style.drawerFavorites && it.id in savedIds }

    LaunchedEffect(drawerVisible) {
        if (drawerVisible) scope.launch { drawerState.open() } else scope.launch { drawerState.close() }
    }
    LaunchedEffect(drawerState.currentValue) {
        if (!drawerVisible && drawerState.currentValue == DrawerValue.Open) drawerVisible = true
        else if (drawerVisible && drawerState.currentValue == DrawerValue.Closed) drawerVisible = false
    }

    val chromeHost = LocalBrowserChromeHost.current
    val showOwnSiteBar = drawerSiteBarVisible(chromeHost != null)
    val floatingEntry = multiWebConfig.drawerEntry.equals("FLOATING", ignoreCase = true)
    val showFab = floatingEntry && chromeHost == null
    val drawerWidth = if (style.drawerWidth == 0) {
        drawerSheetWidthDp(drawerColumns, LocalConfiguration.current.screenWidthDp)
    } else style.drawerWidth.coerceIn(200, 420)
    val drawerWindowInsets = DrawerDefaults.windowInsets.exclude(WindowInsets.ime).only(WindowInsetsSides.Horizontal)
    val toggleDrawer = { drawerVisible = !drawerVisible }
    PublishMultiWebToolbarAction(chromeHost, Icons.Filled.Menu, Strings.more, toggleDrawer)

    TvSitePicker(config.androidTvMode, sites, selectedSiteId) { site -> selectedSiteId = site.id }

    CompositionLocalProvider(LocalLayoutDirection provides if (left) LayoutDirection.Ltr else LayoutDirection.Rtl) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ModalDrawerSheet(
                    modifier = Modifier.width(drawerWidth.dp),
                    windowInsets = drawerWindowInsets
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides direction) {
                        MultiWebBackdrop(Modifier.fillMaxSize()) {
                            Column {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .statusBarsPadding()
                                        .padding(start = 22.dp, top = 22.dp, end = 14.dp, bottom = 18.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                Strings.multiWebSiteList,
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                Strings.multiWebSiteCount.replace("%d", visibleSites.size.toString()),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = LocalContentColor.current.copy(alpha = 0.70f)
                                            )
                                        }
                                        if (style.drawerSearch) FilledTonalIconButton(onClick = {
                                            searchOpen = !searchOpen
                                            if (!searchOpen) searchQuery = ""
                                        }) {
                                            Icon(
                                                if (searchOpen) Icons.Filled.Close else Icons.Outlined.Search,
                                                contentDescription = Strings.multiWebSearchSites
                                            )
                                        }
                                    }
                                    AnimatedVisibility(
                                        visible = style.drawerSearch && searchOpen,
                                        enter = WtaExpandIn,
                                        exit = WtaShrinkOut
                                    ) {
                                        OutlinedTextField(
                                            value = searchQuery,
                                            onValueChange = { searchQuery = it },
                                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, end = 12.dp),
                                            singleLine = true,
                                            placeholder = { Text(Strings.multiWebSearchSites) },
                                            shape = RoundedCornerShape(18.dp),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                                unfocusedContainerColor = MaterialTheme.colorScheme.surface
                                            )
                                        )
                                    }
                                }
                                HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = LocalContentColor.current.copy(alpha = 0.12f))
                                LazyColumn(
                                    modifier = Modifier
                                        .weight(1f)
                                        .navigationBarsPadding(),
                                    contentPadding = PaddingValues(vertical = 12.dp)
                                ) {
                                    if (searchQuery.isNotBlank() && visibleSites.isEmpty()) {
                                        item(key = "search-empty") {
                                            Text(
                                                Strings.multiWebSearchEmpty,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = LocalContentColor.current,
                                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
                                            )
                                        }
                                    } else {
                                        if (savedSites.isNotEmpty()) {
                                            item(key = "saved-label") {
                                                Text(
                                                    Strings.multiWebSavedSites,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = LocalContentColor.current,
                                                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                                                )
                                            }
                                            drawerSiteBlocks(
                                                sites = savedSites,
                                                columns = drawerColumns,
                                                keyPrefix = "saved",
                                                selectedSiteId = selectedSiteId,
                                                savedIds = savedIds,
                                                onOpen = { selectedSiteId = it; drawerVisible = false },
                                                onToggleSaved = ::toggleSaved
                                            )
                                        }
                                        if (savedSites.isNotEmpty() && otherSites.isNotEmpty()) {
                                            item(key = "all-label") {
                                                Text(Strings.multiWebSiteList, style = MaterialTheme.typography.labelLarge,
                                                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp))
                                            }
                                        }
                                        drawerSiteBlocks(
                                            sites = otherSites,
                                            columns = drawerColumns,
                                            keyPrefix = "all",
                                            selectedSiteId = selectedSiteId,
                                            savedIds = savedIds,
                                            onOpen = { selectedSiteId = it; drawerVisible = false },
                                            onToggleSaved = ::toggleSaved
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            gesturesEnabled = drawerState.isOpen || style.drawerGesture == "FULL"
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                val currentSite = selectedSite ?: sites.firstOrNull()
                val visibleSites = setOfNotNull(currentSite?.id)
                val liveSites = rememberLiveSites(registry, currentSite?.id, visibleSites)

                LaunchedEffect(currentSite?.id, currentSite?.name) {
                    currentSite?.let { webViewCallbacks.onTitleChanged(it.name.ifBlank { extractDomain(it.url) }) }
                }
                LaunchedEffect(currentSite?.id) {
                    currentSite?.let { site ->
                        registry.surfaces.forEach { (id, surface) ->
                            if (id != site.id) runCatching { surface.onCovered() }
                        }
                        registry.surfaces[site.id]?.let { surface -> runCatching { surface.onResume() } }
                        registry.pushCurrent(site.id, onWebViewCreated, onBrowserSurfaceCreated)
                        webViewCallbacks.onUrlChanged(registry.webViews[site.id], registry.webViews[site.id]?.url ?: site.url)
                    }
                }

                Scaffold(
                    modifier = if (style.drawerGesture == "EDGE" && !drawerVisible) {
                        Modifier.observeSiteDrag(edge = if (left) 1 else -1) { drawerVisible = true }
                    } else Modifier,
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets(0),
                    topBar = {
                        if (showOwnSiteBar && !floatingEntry) {
                            BrowserChromeBar(
                                title = currentSite?.name?.ifBlank { currentSite?.url?.let { extractDomain(it) } ?: "" } ?: "",
                                showTitle = true,
                                url = "",
                                showUrl = false,
                                leadingAction = BrowserChromeAction(
                                    contentDescription = Strings.more,
                                    onClick = toggleDrawer
                                )
                            )
                        }
                    }
                ) { padding ->
                    Box(
                        modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)
                    ) {
                        var anySite = false
                        sites.forEach { site ->
                            if (site.id in visibleSites || site.id in liveSites) {
                                anySite = true
                                val isVisible = site.id == currentSite?.id
                                key(site.id) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .zIndex(if (isVisible) 1f else 0f)
                                            .then(if (isVisible) Modifier else Modifier.alpha(0f))
                                    ) {
                                        SiteContent(
                                            site = site,
                                            config = config,
                                            selected = isVisible,
                                            webViewConfig = webViewConfig,
                                            webViewCallbacks = webViewCallbacks,
                                            webViewManager = webViewManager,
                                            registry = registry,
                                            onWebViewCreated = { wv ->
                                                if (isVisible) onWebViewCreated(wv)
                                            },
                                            swipeRefreshEnabled = swipeRefreshEnabled,
                                            isRefreshing = isRefreshing,
                                            onRefresh = onRefresh,
                                            onBrowserSurfaceCreated = { surface ->
                                                if (isVisible) onBrowserSurfaceCreated(surface)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        if (!anySite) {
                            Column(modifier = Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(Strings.multiWebNoSiteSelected, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                FilledTonalButton(onClick = { drawerVisible = true }, modifier = Modifier.padding(top = 12.dp)) {
                                    Text(Strings.multiWebSiteList)
                                }
                            }
                        }
                        if (showFab) {
                            MultiWebDrawerButton(
                                modifier = Modifier.zIndex(2f),
                                anchor = multiWebConfig.drawerFabAnchor,
                                store = resumeStore,
                                appKey = previewAppId?.let { "preview/$it" } ?: "shell",
                                onClick = { drawerVisible = true }
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.drawerSiteBlocks(
    sites: List<MultiWebSiteShellConfig>,
    columns: Int,
    keyPrefix: String,
    selectedSiteId: String?,
    savedIds: Set<String>,
    onOpen: (String) -> Unit,
    onToggleSaved: (String) -> Unit
) {
    if (columns <= 1) {
        items(sites, key = { "$keyPrefix-${it.id}" }) { site ->
            DrawerSiteItem(
                site = site,
                isSelected = selectedSiteId == site.id,
                saved = site.id in savedIds,
                onClick = { onOpen(site.id) },
                onToggleSaved = { onToggleSaved(site.id) }
            )
        }
    } else {
        items(sites.chunked(columns), key = { row -> "$keyPrefix-" + row.joinToString("-") { it.id } }) { row ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEach { site ->
                    DrawerSiteTile(
                        site = site,
                        isSelected = selectedSiteId == site.id,
                        saved = site.id in savedIds,
                        onClick = { onOpen(site.id) },
                        onToggleSaved = { onToggleSaved(site.id) },
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(columns - row.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun DrawerSaveButton(saved: Boolean, onToggleSaved: () -> Unit) {
    if (LocalMultiWebStyle.current.appearance?.drawerFavorites == false) return
    SiteSaveButton(saved) { onToggleSaved() }
}

@Composable
internal fun SiteSaveButton(saved: Boolean, onSavedChange: (Boolean) -> Unit) {
    IconToggleButton(checked = saved, onCheckedChange = onSavedChange) {
        Icon(
            if (saved) Icons.Filled.Star else Icons.Outlined.StarBorder,
            contentDescription = if (saved) Strings.multiWebUnsaveSite else Strings.multiWebSaveSite,
            tint = LocalContentColor.current.copy(alpha = if (saved) 1f else 0.72f),
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun DrawerSiteIcon(site: MultiWebSiteShellConfig, diameter: Dp, glyphSize: Dp, tone: SiteTone) {
    Box(Modifier.size(diameter).clip(CircleShape).background(tone.panel)) {
        SiteIconContent(site, glyphSize, tone.ink, drawerDiameter = diameter)
    }
}

@Composable
internal fun DrawerSiteItem(
    site: MultiWebSiteShellConfig,
    isSelected: Boolean,
    saved: Boolean,
    onClick: () -> Unit,
    onToggleSaved: () -> Unit
) {
    val style = LocalMultiWebStyle.current
    val surface = MaterialTheme.colorScheme.surface
    val tone = siteTone(site, surface)
    val panel by animateColorAsState(if (isSelected) tone.panel else Color.Transparent, WtaMotion.standardTween(), label = "siteRow")
    val ink = if (isSelected) tone.ink else LocalContentColor.current
    Surface(
        selected = isSelected, onClick = onClick, color = panel, contentColor = ink,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp),
        shape = RoundedCornerShape(20.dp)
    ) {
        Row(Modifier.heightIn(min = 66.dp).padding(start = 10.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (style.appearance == null || style.showSiteIcons) {
                DrawerSiteIcon(site, 40.dp, 22.dp, if (isSelected) tone.copy(panel = surface) else tone)
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                val domain = extractDomain(site.url)
                Text(site.name.ifBlank { domain }, style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (style.appearance?.showDomains != false && domain.isNotBlank() && domain != site.name) {
                    Text(domain, style = MaterialTheme.typography.bodySmall,
                        color = ink.copy(alpha = 0.78f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            SiteEditButton(site)
            DrawerSaveButton(saved, onToggleSaved)
        }
    }
}

@Composable
internal fun DrawerSiteTile(
    site: MultiWebSiteShellConfig,
    isSelected: Boolean,
    saved: Boolean,
    onClick: () -> Unit,
    onToggleSaved: () -> Unit,
    modifier: Modifier = Modifier
) {
    val surface = MaterialTheme.colorScheme.surfaceContainerLow
    val tone = siteTone(site, surface)
    val panel by animateColorAsState(if (isSelected) tone.panel else surface, WtaMotion.standardTween(), label = "siteTile")
    val edit = LocalSiteEditor.current
    Surface(
        modifier = modifier, shape = RoundedCornerShape(18.dp),
        color = panel, contentColor = if (isSelected) tone.ink else MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, if (isSelected) tone.ink else MaterialTheme.colorScheme.outlineVariant)
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClickLabel = Strings.multiWebEditSite, onLongClick = { edit(site.id) })
            .semantics { selected = isSelected }) {
            val wide = maxWidth >= 108.dp
            Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val style = LocalMultiWebStyle.current
                site.artwork?.cover?.let { cover ->
                    MultiWebImage(cover, Modifier.fillMaxWidth().aspectRatio(1.8f).clip(MaterialTheme.shapes.small))
                }
                if (style.appearance == null || style.showSiteIcons) {
                    DrawerSiteIcon(site, 36.dp, 20.dp, if (isSelected) tone.copy(panel = surface) else tone)
                }
                Text(site.name.ifBlank { extractDomain(site.url) }, style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row {
                    if (wide || style.appearance?.drawerFavorites == false) SiteEditButton(site)
                    DrawerSaveButton(saved, onToggleSaved)
                }
            }
        }
    }
}

internal fun extractDomain(url: String): String {
    return try {
        if (url.startsWith("http")) URL(url).host.removePrefix("www.") else url.substringAfterLast("/")
    } catch (e: Exception) {
        url.removePrefix("https://").removePrefix("http://").substringBefore("/")
    }
}

internal fun fetchFeedItems(
    sites: List<MultiWebSiteShellConfig>,
    webViewConfig: WebViewConfig
): List<FeedItem> {
    val allItems = mutableListOf<FeedItem>()
    val proxy = if (webViewConfig.proxyMode == "STATIC" &&
        webViewConfig.proxyHost.isNotBlank() &&
        webViewConfig.proxyPort in 1..65535
    ) {
        val type = if (webViewConfig.proxyType.equals("SOCKS", ignoreCase = true))
            java.net.Proxy.Type.SOCKS else java.net.Proxy.Type.HTTP
        java.net.Proxy(type, java.net.InetSocketAddress(webViewConfig.proxyHost, webViewConfig.proxyPort))
    } else java.net.Proxy.NO_PROXY

    for (site in sites) {
        if (site.url.isBlank()) continue
        val siteName = site.name.ifBlank { extractDomain(site.url) }
        try {
            val connection = URL(site.url).openConnection(proxy)
            connection.connectTimeout = 8000
            connection.readTimeout = 8000
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
            val html = connection.getInputStream().bufferedReader().use { it.readText() }
            val pageUrl = connection.url.toString().toHttpUrlOrNull() ?: continue
            if (site.cssSelector.isNotBlank()) {
                val elements = extractElementsByCss(html, site.cssSelector)
                elements.forEach { element ->
                    val text = extractTextFromHtml(element).trim()
                    val href = extractHrefFromHtml(element)
                    if (text.isNotBlank() && text.length > 5) {
                        val fullUrl = pageUrl.resolve(href.orEmpty())?.toString() ?: return@forEach
                        allItems.add(FeedItem(title = text, url = fullUrl, siteName = siteName, siteId = site.id))
                    }
                }
            } else {
                val linkPattern = Regex("""<a\s[^>]*href\s*=\s*["']([^"']*)["'][^>]*>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
                linkPattern.findAll(html).forEach { match ->
                    val href = match.groupValues[1]
                    val text = extractTextFromHtml(match.groupValues[2]).trim()
                    if (text.length in 10..200 && !text.contains("<") && href.isNotBlank()) {
                        val fullUrl = pageUrl.resolve(href)?.toString() ?: return@forEach
                        allItems.add(FeedItem(title = text, url = fullUrl, siteName = siteName, siteId = site.id))
                    }
                }
            }
        } catch (e: Exception) {
            AppLogger.w("MultiWebFeed", "Failed to fetch ${site.url}: ${e.message}")
        }
    }
    return allItems.distinctBy { it.title }.take(100)
}

private fun extractElementsByCss(html: String, selector: String): List<String> {
    val parts = selector.trim().split(Regex("\\s+"))
    val targetSelector = parts.last()
    val tag: String?
    val className: String?
    val idName: String?
    when {
        targetSelector.contains(".") -> {
            val split = targetSelector.split(".", limit = 2)
            tag = split[0].ifBlank { null }
            className = split[1]
            idName = null
        }
        targetSelector.contains("#") -> {
            val split = targetSelector.split("#", limit = 2)
            tag = split[0].ifBlank { null }
            idName = split[1]
            className = null
        }
        else -> {
            tag = targetSelector
            className = null
            idName = null
        }
    }
    val results = mutableListOf<String>()
    val tagPattern = tag ?: "[a-zA-Z][a-zA-Z0-9]*"
    val attrPattern = buildString {
        append("""<$tagPattern\s""")
        if (className != null) {
            append("""[^>]*class\s*=\s*["'][^"']*\b${Regex.escape(className)}\b[^"']*["']""")
        } else if (idName != null) {
            append("""[^>]*id\s*=\s*["']${Regex.escape(idName)}["']""")
        } else {
            append("[^>]*")
        }
        append(""">.*?</$tagPattern>""")
    }
    try {
        val regex = Regex(attrPattern, setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        regex.findAll(html).take(50).forEach { match -> results.add(match.value) }
    } catch (e: Exception) {
        AppLogger.w("MultiWebFeed", "CSS selector regex failed: ${e.message}")
    }
    return results
}

private fun extractTextFromHtml(html: String): String {
    return html.replace(Regex("<[^>]*>"), "")
        .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&#39;", "'").replace("&nbsp;", " ")
        .replace(Regex("\\s+"), " ").trim()
}

private fun extractHrefFromHtml(html: String): String? {
    val match = Regex("""href\s*=\s*["']([^"']*)["']""").find(html)
    return match?.groupValues?.get(1)
}
