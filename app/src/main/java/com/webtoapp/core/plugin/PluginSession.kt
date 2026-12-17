package com.webtoapp.core.plugin

import android.webkit.WebView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.util.GsonProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object PluginHostState {

    data class Entry(
        val pluginId: String,
        val name: String,
        val icon: String,
        val kind: PluginKind,
        val matchesCurrentUrl: Boolean,
        val hasPanel: Boolean,
        val badge: String = "",
        val badgeColor: String = "",
        val entryStyle: PluginEntryStyle = PluginEntryStyle.TOOLBAR,
        val panelStyle: PluginPanelStyle = PluginPanelStyle.BOTTOM_SHEET,
        val menuCommands: List<String> = emptyList()
    )

    data class PanelRequest(
        val pluginId: String,
        val kind: PluginKind,
        val url: String,
        val html: String? = null,
        val baseUrl: String? = null,
        val panelStyle: PluginPanelStyle = PluginPanelStyle.BOTTOM_SHEET,
        val seq: Long = System.nanoTime()
    )

    private val _entries = MutableStateFlow<List<Entry>>(emptyList())
    val entries: StateFlow<List<Entry>> = _entries.asStateFlow()

    private val _panelRequest = MutableStateFlow<PanelRequest?>(null)
    val panelRequest: StateFlow<PanelRequest?> = _panelRequest.asStateFlow()

    private val _panelOpen = MutableStateFlow(false)
    val panelOpen: StateFlow<Boolean> = _panelOpen.asStateFlow()

    private val _sheetOpen = MutableStateFlow(false)
    val sheetOpen: StateFlow<Boolean> = _sheetOpen.asStateFlow()

    var session by mutableStateOf<PluginSession?>(null)
        private set

    @Synchronized
    internal fun publishSession(session: PluginSession?) {
        if (this.session === session) return
        dismissPanel()
        dismissPluginSheet()
        _panelRequest.value = null
        this.session = session
        _entries.value = emptyList()
    }

    fun openPluginSheet() {
        _sheetOpen.value = true
    }

    fun dismissPluginSheet() {
        _sheetOpen.value = false
    }

    @Synchronized
    internal fun publishEntries(owner: PluginSession, entries: List<Entry>) {
        if (session === owner) _entries.value = entries
    }

    internal fun updateBadge(pluginId: String, text: String, color: String) {
        session?.updateBadge(pluginId, text, color)
    }

    internal fun requestPanel(request: PanelRequest) {
        _panelRequest.value = request
        _panelOpen.value = true
    }

    fun dismissPanel() {
        val wasOpen = _panelOpen.value
        _panelOpen.value = false
        if (wasOpen) session?.onPanelClosed?.invoke()
    }

    internal fun clearPanelRequest() {
        _panelRequest.value = null
        _panelOpen.value = false
    }
}

class PluginSession(
    private val configStore: PluginConfigStore,
    private val appLang: () -> String,
    private val pageEvaluator: (String) -> Unit,
    private val notifySink: (pluginId: String, title: String, body: String) -> Unit = { _, _, _ -> }
) {

    data class Resolved(
        val plugin: Plugin,
        val mainJs: String = "",
        val css: String = "",
        val panelHtml: String = "",
        val requireContents: Map<String, String> = emptyMap(),
        val attached: Boolean = true
    )

    val bridge = PluginBridge(configStore, BridgeHost())

    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    private fun evalOnPage(js: String) {
        mainHandler.post { pageEvaluator(js) }
    }

    private fun evalOnPanel(js: String) {
        mainHandler.post { panelEvaluator?.invoke(js) }
    }

    @Volatile
    var panelEvaluator: ((String) -> Unit)? = null

    @Volatile
    var onPanelClosed: (() -> Unit)? = null

    @Volatile
    private var resolvedPlugins: List<Resolved> = emptyList()

    @Volatile
    private var currentUrl: String = ""

    fun setPlugins(plugins: List<Resolved>) {
        resolvedPlugins = plugins
        bridge.revokeAll()
        issuedTokens.clear()
        publishEntries()
    }

    fun onUrlChanged(url: String) {
        currentUrl = url
        publishEntries()
        if (url != lastNavEmittedUrl) {
            lastNavEmittedUrl = url
            val payload = org.json.JSONObject().put("url", url).toString()
            resolvedPlugins.forEach { r ->
                if (r.plugin.kind != PluginKind.CHROME_EXTENSION && r.plugin.matchesUrl(url)) {
                    evalOnPage(PluginInjection.emitEvent(r.plugin.id, "navigate", payload))
                }
            }
        }
    }

    private var lastNavEmittedUrl: String? = null

    fun pluginFor(id: String): Plugin? = resolvedPlugins.firstOrNull { it.plugin.id == id }?.plugin

    fun resolvedFor(id: String): Resolved? = resolvedPlugins.firstOrNull { it.plugin.id == id }

    private var entries: List<PluginHostState.Entry> = emptyList()

    @Synchronized
    private fun publishEntries() {
        entries = resolvedPlugins
            .filter { it.plugin.showInToolbar }
            .map { r ->
                PluginHostState.Entry(
                    pluginId = r.plugin.id,
                    name = r.plugin.localizedName(),
                    icon = r.plugin.icon,
                    kind = r.plugin.kind,
                    matchesCurrentUrl = r.plugin.matchesUrl(currentUrl),
                    hasPanel = r.plugin.hasPanel,
                    entryStyle = r.plugin.entryStyle,
                    panelStyle = r.plugin.panelStyle
                )
            }
        PluginHostState.publishEntries(this, entries)
    }

    fun activeFor(url: String, appAttachedOnly: Boolean = false): List<Resolved> =
        resolvedPlugins.filter { !appAttachedOnly || it.attached }

    fun chromeExtIds(url: String, appAttachedOnly: Boolean = false): List<String> =
        activeFor(url, appAttachedOnly)
            .filter { it.plugin.kind == PluginKind.CHROME_EXTENSION && it.plugin.chromeExtId.isNotEmpty() }
            .map { it.plugin.chromeExtId }
            .distinct()

    fun injectionFor(runAt: PluginRunAt, url: String, appAttachedOnly: Boolean = false): String {
        val matching = activeFor(url, appAttachedOnly).filter { resolved ->
            val plugin = resolved.plugin
            plugin.isScriptPlugin && plugin.runAt == runAt && plugin.matchesUrl(url)
        }
        if (matching.isEmpty()) return ""
        return buildString {
            for (resolved in matching) {
                if (resolved.css.isNotBlank()) {
                    appendLine(PluginInjection.wrapCss(resolved.plugin.id, resolved.css))
                }
            }
            val scripts = matching.filter { it.plugin.kind == PluginKind.HCJ && it.mainJs.isNotBlank() }
            if (scripts.isNotEmpty()) appendLine(PluginInjection.BOOTSTRAP_JS)
            for (resolved in scripts) {
                appendLine(PluginInjection.wrapPluginCode(
                    plugin = resolved.plugin,
                    code = resolved.mainJs,
                    token = tokenFor(resolved.plugin.id),
                    appLang = appLang()
                ))
            }
        }
    }

    private fun tokenFor(pluginId: String): String {
        return issuedTokens.getOrPut(pluginId) { bridge.issueToken(pluginId) }
    }

    private val issuedTokens = mutableMapOf<String, String>()

    fun emitAction(pluginId: String) {
        evalOnPage(PluginInjection.emitEvent(pluginId, "action", "null"))
    }

    var onChromeEntry: ((Plugin) -> Unit)? = null

    var userscriptAliasFor: ((String) -> String)? = null

    var popupWebViewFactory: ((String) -> WebView?)? = null

    var shareHandler: ((title: String, text: String, url: String) -> Unit)? = null

    var openExternalHandler: ((url: String) -> Unit)? = null

    var clearDataHandler: (() -> Boolean)? = null

    var exitAppHandler: (() -> Unit)? = null

    fun activateEntry(pluginId: String) {
        if (PluginHostState.session !== this) return
        val resolved = resolvedFor(pluginId) ?: return
        when {
            resolved.plugin.kind == PluginKind.CHROME_EXTENSION -> {
                val req = panelRequestOverride?.invoke(resolved)
                if (req != null) PluginHostState.requestPanel(req)
                else onChromeEntry?.invoke(resolved.plugin)
            }
            resolved.plugin.hasPanel -> openPanelRequest(resolved)
            else -> emitAction(pluginId)
        }
    }

    fun invokeMenuCommand(pluginId: String, name: String) {
        val alias = userscriptAliasFor?.invoke(pluginId) ?: pluginId
        evalOnPage(
            "(function(){var m=window.__WTA_GM_MENU__&&window.__WTA_GM_MENU__[" +
                org.json.JSONObject.quote(alias) + "];var f=m&&m[" +
                org.json.JSONObject.quote(name) + "];if(f)try{f()}catch(e){console.error('[GM menu]',e)}})();"
        )
    }

    @Synchronized
    internal fun updateBadge(pluginId: String, text: String, color: String) {
        entries = entries.map {
            if (it.pluginId == pluginId) it.copy(badge = text, badgeColor = color) else it
        }
        PluginHostState.publishEntries(this, entries)
    }

    @Synchronized
    fun updateMenuCommands(scriptId: String, names: List<String>) {
        entries = entries.map {
            if (it.pluginId == scriptId) it.copy(menuCommands = names) else it
        }
        PluginHostState.publishEntries(this, entries)
    }

    fun userscriptsFor(runAt: PluginRunAt, url: String, appAttachedOnly: Boolean = false): List<Resolved> =
        activeFor(url, appAttachedOnly).filter { r ->
            r.plugin.kind == PluginKind.USERSCRIPT && r.plugin.runAt == runAt && r.plugin.matchesUrl(url)
        }

    fun deliverPanelMessageToPage(pluginId: String, json: String) {
        evalOnPage(PluginInjection.emitEvent(pluginId, "panel", json))
    }

    fun deliverPanelMessageToPanel(json: String) {
        evalOnPanel("window.__hcjPanelOnMsg && window.__hcjPanelOnMsg($json);")
    }

    fun destroy() {
        bridge.revokeAll()
        issuedTokens.clear()
        resolvedPlugins = emptyList()
        panelEvaluator = null
        detach()
    }

    fun detach() {
        if (PluginHostState.session === this) {
            PluginHostState.publishSession(null)
        }
    }

    private inner class BridgeHost : PluginBridge.Host {
        override fun evaluatePageJs(js: String) = evalOnPage(js)
        override fun pluginFor(pluginId: String): Plugin? = this@PluginSession.pluginFor(pluginId)

        override fun onBadge(pluginId: String, text: String, color: String) {
            updateBadge(pluginId, text, color)
        }

        override fun onPanelOpen(pluginId: String) {
            val resolved = resolvedFor(pluginId) ?: return
            openPanelRequest(resolved)
        }

        override fun onPanelClose(pluginId: String) {
            if (PluginHostState.session === this@PluginSession) PluginHostState.dismissPanel()
        }

        override fun onPanelMessage(pluginId: String, json: String) {
            deliverPanelMessageToPanel(json)
        }

        override fun onNotify(pluginId: String, title: String, body: String) {
            notifySink(pluginId, title, body)
        }

        override fun onShare(pluginId: String, title: String, text: String, url: String) {
            shareHandler?.invoke(title, text, url)
        }

        override fun onOpenExternal(pluginId: String, url: String) {
            openExternalHandler?.invoke(url)
        }

        override fun onClearData(pluginId: String): Boolean =
            clearDataHandler?.invoke() ?: false

        override fun onExitApp(pluginId: String) {
            exitAppHandler?.invoke()
        }
    }

    @Synchronized
    fun attach() {
        PluginHostState.publishSession(this)
        PluginHostState.publishEntries(this, entries)
    }

    var panelRequestOverride: ((Resolved) -> PluginHostState.PanelRequest?)? = null

    fun createPanelBridge(pluginId: String): PluginPanelBridge =
        PluginPanelBridge(
            pluginId = pluginId,
            configStore = configStore,
            hasPermission = { p -> pluginFor(pluginId)?.hasPermission(p) == true },
            host = object : PluginPanelBridge.Host {
                override fun onPanelSend(pluginId: String, json: String) {
                    deliverPanelMessageToPage(pluginId, json)
                }

                override fun onPanelClose(pluginId: String) {
                    if (PluginHostState.session === this@PluginSession) PluginHostState.dismissPanel()
                }
            }
        )

    private fun openPanelRequest(resolved: Resolved) {
        if (PluginHostState.session !== this) return
        val req = (panelRequestOverride?.invoke(resolved)
            ?: PluginHostState.PanelRequest(
                pluginId = resolved.plugin.id,
                kind = resolved.plugin.kind,
                url = "",
                html = resolved.panelHtml.takeIf { it.isNotBlank() },
                baseUrl = "hcj-plugin://${resolved.plugin.id}/"
            )).copy(panelStyle = resolved.plugin.panelStyle)
        PluginHostState.requestPanel(req)
    }
}
