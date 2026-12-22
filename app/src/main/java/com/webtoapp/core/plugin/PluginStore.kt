package com.webtoapp.core.plugin

import android.content.Context
import android.content.res.AssetManager
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.webtoapp.core.extension.ChromeExtensionContentScriptRegistry
import com.webtoapp.core.extension.ChromeExtensionParser
import com.webtoapp.core.extension.ExtensionFileManager
import com.webtoapp.core.i18n.AppLanguage
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.util.GsonProvider
import org.json.JSONObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

@Suppress("StaticFieldLeak")
class PluginStore private constructor(private val context: Context) {

    companion object {
        private const val TAG = "PluginStore"
        const val PLUGINS_DIR = "plugins"
        const val STATE_FILE = "plugin_state.json"
        const val BUILTIN_ASSET_DIR = "plugins"
        const val PANEL_FILE = "panel.html"
        const val MAIN_FILE = "main.js"
        const val PLUGIN_FILE = "plugin.html"
        const val CSS_FILE = "style.css"
        const val MANIFEST_FILE = "plugin.json"

        @Volatile
        private var INSTANCE: PluginStore? = null

        fun getInstance(context: Context): PluginStore =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: PluginStore(context.applicationContext).also { INSTANCE = it }
            }

        fun release() {
            synchronized(this) {
                INSTANCE?.shutdown()
                INSTANCE = null
            }
        }
    }

    private val gson: Gson = GsonBuilder().setLenient().serializeNulls().create()
    private val saveMutex = Mutex()

    private val pluginsDir: File by lazy {
        File(context.filesDir, PLUGINS_DIR).apply { mkdirs() }
    }
    private val stateFile: File get() = File(context.filesDir, STATE_FILE)

    private val _plugins = MutableStateFlow<List<Plugin>>(emptyList())
    val plugins: StateFlow<List<Plugin>> = _plugins.asStateFlow()

    private var builtInCatalog = emptyList<Plugin>()
    private val _hiddenPlugins = MutableStateFlow<List<Plugin>>(emptyList())
    val hiddenPlugins = _hiddenPlugins.asStateFlow()
    private val _builtInPlugins = MutableStateFlow<List<Plugin>>(emptyList())
    val builtInPlugins: StateFlow<List<Plugin>> = _builtInPlugins.asStateFlow()

    @Volatile
    private var allCache: List<Plugin> = emptyList()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var released = false

    @Volatile
    private var builtInsLanguage: AppLanguage? = null

    private val styleOverrides = java.util.concurrent.ConcurrentHashMap<String, StyleOverride>()

    private val _hiddenBuiltIns = MutableStateFlow<Set<String>>(emptySet())
    val hiddenBuiltIns: StateFlow<Set<String>> = _hiddenBuiltIns.asStateFlow()

    @Volatile
    private var chromeIdAliases: Map<String, String> = emptyMap()

    init {
        loadBuiltIns()
        rebuildCache()
        scope.launch {
            PluginMigrator(context).migrateIfNeeded()
            loadPackages()
            rebuildCache()
        }.invokeOnCompletion {
            _isLoading.value = false
        }
    }

    private fun shutdown() {
        released = true
        scope.cancel()
    }

    suspend fun awaitLoaded() {
        isLoading.first { !it }
    }

    private data class StyleOverride(val entry: String, val panel: String)

    private data class StateOverlay(
        val order: MutableList<String> = mutableListOf(),
        val chromeRecords: MutableList<Plugin> = mutableListOf(),
        val styles: MutableMap<String, StyleOverride> = mutableMapOf(),
        val hidden: MutableList<String> = mutableListOf(),
        val chromeIdAliases: MutableMap<String, String> = mutableMapOf()
    )

    private fun readOverlay(): StateOverlay {
        if (!stateFile.exists() && !File(stateFile.path + ".bak").exists()) return StateOverlay()
        return try {
            val obj = JsonParser.parseString(android.util.AtomicFile(stateFile).readFully().toString(Charsets.UTF_8)).asJsonObject
            val overlay = StateOverlay()
            obj.getAsJsonArray("order")?.forEach { overlay.order.add(it.asString) }
            obj.getAsJsonArray("hidden")?.forEach { overlay.hidden.add(it.asString) }
            obj.getAsJsonObject("styles")?.entrySet()?.forEach { (id, el) ->
                runCatching {
                    val s = el.asJsonObject
                    overlay.styles[id] = StyleOverride(
                        entry = s.get("entry")?.asString.orEmpty(),
                        panel = s.get("panel")?.asString.orEmpty()
                    )
                }
            }
            obj.getAsJsonArray("chromeRecords")?.forEach { el ->
                try {
                    gson.fromJson(el, Plugin::class.java)?.let {
                        overlay.chromeRecords.add(it.copy(kind = PluginKind.CHROME_EXTENSION))
                    }
                } catch (_: Exception) {
                }
            }
            obj.getAsJsonObject("chromeIdAliases")?.entrySet()?.forEach { (from, to) ->
                val target = to.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
                if (from.isNotBlank() && target.isNotBlank() && from != target) {
                    overlay.chromeIdAliases[from] = target
                }
            }
            overlay
        } catch (e: Exception) {
            AppLogger.e(TAG, "failed to read plugin state", e)
            StateOverlay()
        }
    }

    private fun writeOverlayLocked(
        installed: List<Plugin> = _plugins.value,
        catalog: List<Plugin> = builtInCatalog,
        hiddenIds: Set<String> = _hiddenBuiltIns.value,
        overrides: Map<String, StyleOverride> = styleOverrides
    ) {
        val overlay = JsonParser.parseString("{}").asJsonObject
        val order = com.google.gson.JsonArray()
        (installed + catalog).map { it.id }.distinct()
            .forEach { order.add(it) }
        overlay.add("order", order)
        val hidden = com.google.gson.JsonArray()
        hiddenIds.forEach { hidden.add(it) }
        overlay.add("hidden", hidden)
        val styles = com.google.gson.JsonObject()
        (installed + catalog).forEach { p ->
            overrides[p.id]?.let { o ->
                styles.add(p.id, com.google.gson.JsonObject().apply {
                    addProperty("entry", o.entry)
                    addProperty("panel", o.panel)
                })
            }
        }
        overlay.add("styles", styles)
        val chrome = com.google.gson.JsonArray()
        installed.filter { it.kind == PluginKind.CHROME_EXTENSION }
            .forEach { chrome.add(gson.toJsonTree(it)) }
        overlay.add("chromeRecords", chrome)
        val aliases = com.google.gson.JsonObject()
        chromeIdAliases.forEach { (from, to) ->
            if (from.isNotBlank() && to.isNotBlank() && from != to) aliases.addProperty(from, to)
        }
        overlay.add("chromeIdAliases", aliases)
        val file = android.util.AtomicFile(stateFile)
        val stream = file.startWrite()
        try {
            stream.write(gson.toJson(overlay).toByteArray())
            file.finishWrite(stream)
        } catch (failure: Exception) {
            file.failWrite(stream)
            throw failure
        }
    }

    private fun Plugin.withOverride(): Plugin =
        styleOverrides[id]?.let {
            copy(entryStyle = PluginEntryStyle.parse(it.entry), panelStyle = PluginPanelStyle.parse(it.panel))
        } ?: this

    private suspend fun loadPackages() = withContext(Dispatchers.IO) {
        saveMutex.withLock {
            try {
                recoverPluginPackageDirs(pluginsDir)
                val overlay = readOverlay()
                val loaded = mutableListOf<Plugin>()

                pluginsDir.listFiles()
                    ?.filter { it.isDirectory && isPluginPackageDirName(it.name) }
                    ?.forEach { dir ->
                        val manifestFile = File(dir, MANIFEST_FILE)
                        if (!manifestFile.exists()) return@forEach
                        val manifest = PluginManifest.fromJson(manifestFile.readText()) ?: return@forEach
                        val kind = PluginKind.parse(
                            try {
                                JsonParser.parseString(manifestFile.readText())
                                    .asJsonObject.get("kind")?.asString
                            } catch (e: Exception) {
                                null
                            }
                        )
                        loaded.add(
                            Plugin.fromManifest(
                                manifest = manifest,
                                packageDir = dir.name,
                                kind = kind,
                                hasPanel = dirHasPanel(dir),
                                hasCss = File(dir, CSS_FILE).exists(),
                                builtIn = false
                            )
                        )
                    }

                val diskIds = loaded.map { it.id }.toSet()
                for (current in _plugins.value) {
                    if (current.id in diskIds || current.kind == PluginKind.CHROME_EXTENSION) continue
                    val dirName = current.packageDir.ifBlank { current.id }
                    if (!isPluginPackageDirName(dirName)) continue
                    val dir = File(pluginsDir, dirName)
                    if (dir.isDirectory && File(dir, MANIFEST_FILE).isFile) loaded.add(current)
                }

                styleOverrides.putAll(overlay.styles)
                loaded.addAll(overlay.chromeRecords)

                val byId = loaded.associateBy { it.id }
                val ordered = overlay.order.distinct().mapNotNull { byId[it] } +
                    loaded.filter { it.id !in overlay.order }
                val collapsed = collapseChromePlugins(
                    ordered.map { it.withOverride() },
                    overlay.chromeIdAliases
                )
                val hydrated = collapsed.plugins.map { hydrateChromeMetadata(it) }
                _plugins.value = hydrated
                chromeIdAliases = collapsed.aliases
                refreshBuiltIns()
                if (collapsed.changed || hydrated != collapsed.plugins) {
                    try {
                        writeOverlayLocked()
                    } catch (error: java.io.IOException) {
                        AppLogger.e(TAG, "Could not persist refreshed plugin metadata", error)
                    }
                }
                AppLogger.d(TAG, "loaded ${hydrated.size} plugins")
            } catch (e: Exception) {
                AppLogger.e(TAG, "failed to load plugins", e)
                _plugins.value = emptyList()
            }
        }
    }

    private fun dirHasPanel(dir: File): Boolean =
        (File(dir, PLUGIN_FILE).takeIf { it.exists() }
            ?.let { runCatching { hasPanelMarkup(it.readText()) }.getOrDefault(false) }
            ?: false) || File(dir, PANEL_FILE).exists()

    private fun assetDirHasPanel(dir: String): Boolean =
        (assetText("$dir/$PLUGIN_FILE", expandPanel = false)?.let(::hasPanelMarkup) ?: false) ||
            assetExists("$dir/$PANEL_FILE")

    private fun loadBuiltIns() {
        builtInsLanguage = Strings.lang
        val overlay = readOverlay()
        styleOverrides.putAll(overlay.styles)
        _hiddenBuiltIns.value = overlay.hidden.toSet()
        val loaded = mutableListOf<Plugin>()
        try {
            val dirs = context.assets.pluginChildren(BUILTIN_ASSET_DIR)
            for (dirName in dirs) {
                val manifestPath = "$BUILTIN_ASSET_DIR/$dirName/$MANIFEST_FILE"
                val manifest = try {
                    context.assets.open(manifestPath).bufferedReader().use { it.readText() }
                        .let { PluginManifest.fromJson(it) }
                } catch (e: Exception) {
                    null
                } ?: continue
                loaded.add(
                    Plugin.fromManifest(
                        manifest = manifest,
                        packageDir = "$BUILTIN_ASSET_DIR/$dirName",
                        kind = PluginKind.HCJ,
                        hasPanel = assetDirHasPanel("$BUILTIN_ASSET_DIR/$dirName"),
                        hasCss = assetExists("$BUILTIN_ASSET_DIR/$dirName/$CSS_FILE"),
                        builtIn = true
                    )
                )
            }
        } catch (e: Exception) {
            AppLogger.e(TAG, "failed to load built-in plugins", e)
        }
        val byId = loaded.associateBy { it.id }
        builtInCatalog = (overlay.order.distinct().mapNotNull { byId[it] } +
            loaded.filter { it.id !in overlay.order }).map { it.withOverride() }
        refreshBuiltIns()
    }

    private fun refreshBuiltIns() {
        val installedIds = _plugins.value.mapTo(hashSetOf()) { it.id }
        val (hidden, visible) = builtInCatalog.filterNot { it.id in installedIds }
            .partition { it.id in _hiddenBuiltIns.value }
        _builtInPlugins.value = visible
        _hiddenPlugins.value = hidden
    }

    fun reloadBuiltInsIfLanguageChanged() {
        if (builtInCatalog.isNotEmpty() && builtInsLanguage == Strings.lang) return
        loadBuiltIns()
        rebuildCache()
    }

    private fun assetExists(path: String): Boolean = try {
        context.assets.open(path).close()
        true
    } catch (e: Exception) {
        false
    }

    private fun rebuildCache() {
        val userIds = _plugins.value.map { it.id }.toSet()
        allCache = _builtInPlugins.value
            .filter { it.id !in userIds && it.id !in _hiddenBuiltIns.value } + _plugins.value
    }

    fun getAllPlugins(): List<Plugin> = allCache

    fun canonicalPluginId(id: String): String {
        var current = id
        val seen = HashSet<String>()
        while (seen.add(current)) {
            current = chromeIdAliases[current] ?: return current
        }
        return id
    }

    fun getPlugin(id: String): Plugin? {
        val canonical = canonicalPluginId(id)
        return allCache.firstOrNull { it.id == canonical }
    }

    fun getPluginsByIds(ids: List<String>): List<Plugin> {
        val all = allCache
        val seen = HashSet<String>()
        val out = ArrayList<Plugin>(ids.size)
        for (raw in ids) {
            val id = canonicalPluginId(raw)
            if (!seen.add(id)) continue
            all.firstOrNull { it.id == id }?.let { out.add(it) }
        }
        return out
    }

    fun effectiveIds(pluginsEnabled: Boolean, attached: List<String>): List<String> =
        resolveAttachedPluginIds(pluginsEnabled, attached, allCache.map { it.id })
            .map { canonicalPluginId(it) }
            .distinct()

    data class PackageCode(
        val mainJs: String = "",
        val css: String = "",
        val panelHtml: String = ""
    )

    fun loadPackageCode(plugin: Plugin): PackageCode {
        return if (plugin.builtIn) loadAssetPackageCode(plugin) else loadDirPackageCode(plugin)
    }

    private fun loadDirPackageCode(plugin: Plugin): PackageCode {
        val dir = File(pluginsDir, plugin.packageDir)
        fun read(name: String) = try {
            File(dir, name).takeIf { it.exists() }?.readText().orEmpty()
        } catch (e: Exception) {
            ""
        }
        return combine(read(PLUGIN_FILE), read(MAIN_FILE), read(CSS_FILE), read(PANEL_FILE))
    }

    private fun loadAssetPackageCode(plugin: Plugin): PackageCode {
        fun read(name: String) = assetText("${plugin.packageDir}/$name").orEmpty()
        return combine(read(PLUGIN_FILE), read(MAIN_FILE), read(CSS_FILE), read(PANEL_FILE))
    }

    private fun combine(
        pluginHtml: String,
        legacyMainJs: String,
        css: String,
        legacyPanelHtml: String
    ): PackageCode = PackageCode(
        mainJs = listOf(extractPageJs(pluginHtml), legacyMainJs)
            .filter { it.isNotBlank() }
            .joinToString("\n"),
        css = css,
        panelHtml = pluginHtml.takeIf { hasPanelMarkup(it) } ?: legacyPanelHtml
    )

    fun resolveForInjection(ids: List<String>? = null): List<PluginSession.Resolved> {
        val attached = ids != null
        val base = if (ids == null) allCache else getPluginsByIds(ids)
        return base.map { plugin ->
            if (plugin.isScriptPlugin) {
                val code = loadPackageCode(plugin)
                PluginSession.Resolved(
                    plugin = plugin.copy(hasPanel = hasPanelMarkup(code.panelHtml)),
                    mainJs = code.mainJs,
                    css = code.css,
                    panelHtml = code.panelHtml,
                    attached = attached
                )
            } else {
                PluginSession.Resolved(plugin = plugin, attached = attached)
            }
        }
    }

    fun panelHtmlFor(plugin: Plugin): String? =
        loadPackageCode(plugin).panelHtml.takeIf { it.isNotBlank() }

    private fun assetText(path: String, expandPanel: Boolean = true): String? {
        val source = try {
            context.assets.open(path).bufferedReader().use { it.readText() }
        } catch (e: java.io.FileNotFoundException) {
            return null
        }
        return if (expandPanel && path.endsWith("/$PLUGIN_FILE")) context.assets.expandBuiltinPanel(source) else source
    }

    private fun assetFiles(dir: String): Map<String, String> {
        val out = mutableMapOf<String, String>()
        fun walk(path: String, rel: String) {
            val kids = context.assets.pluginChildren(path)
            if (kids.isEmpty()) {
                assetText(path)?.let { out[rel] = it }
                return
            }
            kids.forEach { walk("$path/$it", "$rel/$it") }
        }
        context.assets.pluginChildren(dir).forEach { walk("$dir/$it", it) }
        return out
    }

    suspend fun readPackageFile(pluginId: String, rel: String): String? =
        withContext(Dispatchers.IO) {
            if (rel.isBlank() || rel.contains("..")) return@withContext null
            val plugin = getPlugin(pluginId)
            if (plugin?.builtIn == true) {
                return@withContext assetText("${plugin.packageDir}/$rel")
            }
            val dirName = plugin?.packageDir?.takeIf { it.isNotBlank() } ?: pluginId
            val f = File(pluginsDir, dirName).resolve(rel)
            try {
                f.takeIf { it.isFile }?.readText()
            } catch (e: Exception) {
                null
            }
        }

    suspend fun readPackageFiles(pluginId: String): Map<String, String> =
        withContext(Dispatchers.IO) {
            val plugin = getPlugin(pluginId)
            if (plugin?.builtIn == true) return@withContext assetFiles(plugin.packageDir)
            val dirName = plugin?.packageDir?.takeIf { it.isNotBlank() } ?: pluginId
            val dir = File(pluginsDir, dirName)
            if (!dir.isDirectory) return@withContext emptyMap()
            dir.walkTopDown().filter { it.isFile }.associate { f ->
                f.relativeTo(dir).path to runCatching { f.readText() }.getOrDefault("")
            }
        }

    suspend fun reorder(orderedIds: List<String>, builtIn: Boolean) = withContext(Dispatchers.IO) {
        saveMutex.withLock {
            if (builtIn) {
                val next = orderPluginSubset(builtInCatalog, orderedIds)
                writeOverlayLocked(catalog = next)
                builtInCatalog = next
                refreshBuiltIns()
            } else {
                val next = orderPluginSubset(_plugins.value, orderedIds)
                writeOverlayLocked(installed = next)
                _plugins.value = next
            }
            rebuildCache()
        }
    }

    suspend fun setPluginStyle(id: String, entry: PluginEntryStyle, panel: PluginPanelStyle) = withContext(Dispatchers.IO) {
        saveMutex.withLock {
            check(getPlugin(id) != null)
            val next = StyleOverride(entry.name, panel.name)
            writeOverlayLocked(overrides = styleOverrides + (id to next))
            styleOverrides[id] = next
            _plugins.value = _plugins.value.map { if (it.id == id) it.withOverride() else it }
            builtInCatalog = builtInCatalog.map { if (it.id == id) it.withOverride() else it }
            refreshBuiltIns()
            rebuildCache()
        }
    }

    suspend fun removePlugin(id: String): Boolean = withContext(Dispatchers.IO) {
        saveMutex.withLock {
            val plugin = getPlugin(id)?.takeIf { !it.builtIn } ?: return@withLock false
            if (plugin.kind == PluginKind.CHROME_EXTENSION) {
                val extId = plugin.chromeExtId
                val removed = if (extId.isNotBlank()) {
                    _plugins.value.filter { it.chromeExtId == extId }.map { it.id }.toSet()
                } else {
                    setOf(plugin.id)
                }
                val aliasKeys = chromeIdAliases.filterValues { it in removed || it == plugin.id }.keys
                removeChromeIdsLocked(removed + aliasKeys + canonicalPluginId(id), extId)
            } else {
                val dir = File(pluginsDir, plugin.packageDir)
                if (dir.exists() && !dir.deleteRecursively()) return@withLock false
                _plugins.value = _plugins.value.filter { it.id != plugin.id }
                PluginConfigStore(context).clear(plugin.id)
                refreshBuiltIns()
                writeOverlayLocked()
                rebuildCache()
            }
            true
        }
    }

    suspend fun hideBuiltIn(id: String) = updateHidden { current ->
        check(_builtInPlugins.value.any { it.id == id })
        current + id
    }

    suspend fun restoreBuiltIns() = updateHidden { emptySet() }

    suspend fun restoreBuiltIn(id: String) = updateHidden { it - id }

    private suspend fun updateHidden(transform: (Set<String>) -> Set<String>) = withContext(Dispatchers.IO) {
        saveMutex.withLock {
            val next = transform(_hiddenBuiltIns.value)
            if (next == _hiddenBuiltIns.value) return@withLock
            writeOverlayLocked(hiddenIds = next)
            _hiddenBuiltIns.value = next
            refreshBuiltIns()
            rebuildCache()
        }
    }

    suspend fun installPackage(
        manifest: PluginManifest,
        kind: PluginKind = PluginKind.HCJ,
        files: Map<String, String>
    ): Result<Plugin> = writePackage(manifest, kind, files, editing = false, source = null)

    internal suspend fun openEditor(id: String): PluginEditSource = withContext(Dispatchers.IO) {
        awaitLoaded()
        saveMutex.withLock {
            val plugin = checkNotNull(getPlugin(id))
            readPluginSource(context.assets, File(pluginsDir, plugin.packageDir), plugin)
        }
    }

    internal suspend fun saveEditor(
        manifest: PluginManifest,
        files: Map<String, String>,
        source: PluginEditSource?
    ): Result<Plugin> = writePackage(manifest, source?.plugin?.kind ?: PluginKind.HCJ, files, editing = true, source = source)

    private suspend fun writePackage(
        manifest: PluginManifest,
        kind: PluginKind,
        files: Map<String, String>,
        editing: Boolean,
        source: PluginEditSource?
    ): Result<Plugin> = withContext(Dispatchers.IO) {
        saveMutex.withLock {
            try {
                val id = manifest.id.takeIf { it.isNotBlank() }
                    ?: "p" + java.util.UUID.randomUUID().toString().replace("-", "").take(12)
                if (!isPluginPackageDirName(id)) {
                    return@withLock Result.failure(
                        IllegalArgumentException("Invalid plugin directory name: $id")
                    )
                }
                if (editing) {
                    val current = getPlugin(id)
                    if (source == null || source.plugin.id != id) {
                        if (current != null || builtInCatalog.any { it.id == id } || File(pluginsDir, id).exists()) {
                            return@withLock Result.failure(PluginIdInUse())
                        }
                    } else if (current == null ||
                        !source.sameSource(readPluginSource(context.assets, File(pluginsDir, current.packageDir), current))) {
                        return@withLock Result.failure(PluginEditConflict())
                    }
                    require(files.keys.all { it in pluginSourceFiles })
                }
                val effectiveManifest = manifest.copy(id = id)
                val directory = source?.plugin?.takeIf { it.id == id && !it.builtIn }?.packageDir ?: id
                replacePluginPackageDir(pluginsDir, directory) { dir ->
                    source?.writeResources(dir)
                    File(dir, MANIFEST_FILE).writeText(
                        gson.toJson(
                            JsonParser.parseString(gson.toJson(effectiveManifest)).asJsonObject.apply {
                                addProperty("kind", kind.name)
                                source?.mergeMetadata(this)
                            }
                        )
                    )
                    files.forEach { (rel, content) ->
                        val safeRel = rel.removePrefix("/")
                        if (safeRel.isBlank() || safeRel.contains("..")) return@forEach
                        val f = File(dir, safeRel)
                        f.parentFile?.mkdirs()
                        f.writeText(content)
                    }
                }

                val live = File(pluginsDir, directory)
                val existing = _plugins.value.firstOrNull { it.id == id }
                val plugin = Plugin.fromManifest(
                    manifest = effectiveManifest,
                    packageDir = directory,
                    kind = kind,
                    hasPanel = (files[PLUGIN_FILE]?.let(::hasPanelMarkup) ?: false) ||
                        File(live, PANEL_FILE).exists(),
                    hasCss = File(live, CSS_FILE).exists(),
                    builtIn = false
                ).copy(
                    createdAt = existing?.createdAt ?: System.currentTimeMillis()
                ).withOverride()
                _plugins.value = if (existing == null) _plugins.value + plugin
                    else _plugins.value.map { if (it.id == id) plugin else it }
                refreshBuiltIns()
                writeOverlayLocked()
                rebuildCache()
                Result.success(plugin)
            } catch (e: Exception) {
                AppLogger.e(TAG, "installPackage failed", e)
                Result.failure(e)
            }
        }
    }

    suspend fun upsertChromeRecord(plugin: Plugin) = withContext(Dispatchers.IO) {
        saveMutex.withLock { upsertChromeRecordLocked(plugin) }
    }

    private fun upsertChromeRecordLocked(plugin: Plugin) {
        val stored = plugin.copy(
            kind = PluginKind.CHROME_EXTENSION,
            name = stripChromeContentScriptSuffix(plugin.name)
        )
        val extId = stored.chromeExtId
        val siblings = if (extId.isNotBlank()) {
            _plugins.value.filter {
                it.kind == PluginKind.CHROME_EXTENSION && it.chromeExtId == extId && it.id != stored.id
            }
        } else {
            emptyList()
        }
        val siblingIds = siblings.map { it.id }.toSet()
        _plugins.value = _plugins.value.filter { it.id != stored.id && it.id !in siblingIds } + stored
        refreshBuiltIns()
        chromeIdAliases = retargetChromeAliases(chromeIdAliases, siblingIds.associateWith { stored.id })
        siblingIds.forEach { PluginConfigStore(context).clear(it) }
        writeOverlayLocked()
        rebuildCache()
    }

    suspend fun removeChromeRecordsFor(extId: String) = withContext(Dispatchers.IO) {
        saveMutex.withLock {
            if (extId.isBlank()) return@withLock
            val removed = _plugins.value.filter { it.chromeExtId == extId }.map { it.id }.toSet()
            if (removed.isEmpty()) return@withLock
            val aliasKeys = chromeIdAliases.filterValues { it in removed }.keys
            removeChromeIdsLocked(removed + aliasKeys, extId)
        }
    }

    private fun removeChromeIdsLocked(removed: Set<String>, extId: String) {
        val ids = removed.filter { it.isNotBlank() }.toSet()
        _plugins.value = _plugins.value.filter { it.id !in ids }
        chromeIdAliases = chromeIdAliases.filterKeys { it !in ids }.filterValues { it !in ids }
        ids.forEach { PluginConfigStore(context).clear(it) }
        if (extId.isNotBlank()) {
            ExtensionFileManager(context).cleanupExtensionDir(extId)
            ChromeExtensionContentScriptRegistry.initialize(context)
            ChromeExtensionContentScriptRegistry.unregisterContentScripts(extId)
        }
        refreshBuiltIns()
        writeOverlayLocked()
        rebuildCache()
    }

    private fun hydrateChromeMetadata(plugin: Plugin): Plugin {
        if (plugin.kind != PluginKind.CHROME_EXTENSION || plugin.chromeExtId.isBlank()) return plugin
        if (plugin.manifestJson.isNotBlank() &&
            plugin.matches.isNotEmpty() &&
            (plugin.popupPath.isNotBlank() ||
                plugin.optionsPagePath.isNotBlank() ||
                plugin.backgroundScript.isNotBlank())
        ) {
            return plugin
        }
        val root = com.webtoapp.core.extension.ExtensionFileManager(context)
            .findChromeExtensionRoot(plugin.chromeExtId)
            ?: return plugin
        val manifestFile = root.walkTopDown()
            .maxDepth(4)
            .filter { it.isFile && it.name == "manifest.json" }
            .minByOrNull { it.relativeTo(root).path.count { ch -> ch == File.separatorChar } }
            ?: return plugin
        val text = runCatching { manifestFile.readText() }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: return plugin
        val manifest = runCatching { JSONObject(text) }.getOrNull() ?: return plugin
        return plugin.copy(
            manifestJson = plugin.manifestJson.ifBlank { text },
            backgroundScript = plugin.backgroundScript.ifBlank {
                ChromeExtensionParser.extractBackgroundScript(manifest)
            },
            popupPath = plugin.popupPath.ifBlank { ChromeExtensionParser.extractPopupPath(manifest) },
            optionsPagePath = plugin.optionsPagePath.ifBlank {
                ChromeExtensionParser.extractOptionsPagePath(manifest)
            },
            matches = plugin.matches.ifEmpty { chromeMatchRulesFromManifest(text) }
        )
    }

}

private fun retargetChromeAliases(
    current: Map<String, String>,
    removedToKept: Map<String, String>
): Map<String, String> {
    if (removedToKept.isEmpty()) return current
    val out = LinkedHashMap<String, String>()
    for ((from, to) in current) {
        if (from.isBlank() || from in removedToKept) continue
        val target = removedToKept[to] ?: to
        if (from != target && target.isNotBlank()) out[from] = target
    }
    for ((from, to) in removedToKept) {
        if (from.isNotBlank() && from != to) out[from] = to
    }
    return out
}

internal const val PLUGIN_PACKAGE_TMP_SUFFIX = ".tmp"
internal const val PLUGIN_PACKAGE_BAK_SUFFIX = ".bak"

internal fun isPluginPackageDirName(name: String): Boolean =
    name.isNotBlank() &&
        '/' !in name && '\\' !in name &&
        name != "." &&
        name != ".." &&
        !name.endsWith(PLUGIN_PACKAGE_TMP_SUFFIX) &&
        !name.endsWith(PLUGIN_PACKAGE_BAK_SUFFIX)

internal fun recoverPluginPackageDirs(pluginsDir: File) {
    if (!pluginsDir.isDirectory) return
    val dirs = pluginsDir.listFiles()?.filter { it.isDirectory }.orEmpty()
    for (dir in dirs) {
        val name = dir.name
        if (name.endsWith(PLUGIN_PACKAGE_TMP_SUFFIX)) {
            dir.deleteRecursively()
            continue
        }
        if (!name.endsWith(PLUGIN_PACKAGE_BAK_SUFFIX)) continue
        val id = name.removeSuffix(PLUGIN_PACKAGE_BAK_SUFFIX)
        if (!isPluginPackageDirName(id)) continue
        val live = File(pluginsDir, id)
        if (live.exists()) {
            dir.deleteRecursively()
        } else if (!dir.renameTo(live)) {
            AppLogger.w("PluginStore", "could not restore plugin package $id from backup")
        }
    }
}

internal fun replacePluginPackageDir(pluginsDir: File, id: String, write: (File) -> Unit) {
    check(isPluginPackageDirName(id)) { "Invalid plugin directory name: $id" }
    pluginsDir.mkdirs()
    val staging = File(pluginsDir, id + PLUGIN_PACKAGE_TMP_SUFFIX)
    if (staging.exists()) staging.deleteRecursively()
    staging.mkdirs()
    val live = File(pluginsDir, id)
    val bak = File(pluginsDir, id + PLUGIN_PACKAGE_BAK_SUFFIX)
    try {
        write(staging)
        if (bak.exists()) bak.deleteRecursively()
        if (live.exists() && !live.renameTo(bak)) {
            throw java.io.IOException("could not move existing plugin package aside: $id")
        }
        if (!staging.renameTo(live)) {
            if (!live.exists() && bak.exists()) bak.renameTo(live)
            throw java.io.IOException("could not publish plugin package: $id")
        }
        if (bak.exists()) bak.deleteRecursively()
    } catch (e: Exception) {
        if (staging.exists()) staging.deleteRecursively()
        if (!live.exists() && bak.exists()) bak.renameTo(live)
        throw e
    }
}

internal fun orderPluginSubset(all: List<Plugin>, orderedIds: List<String>): List<Plugin> {
    val byId = all.associateBy { it.id }
    val requested = orderedIds.toCollection(linkedSetOf())
    val next = requested.mapNotNull(byId::get).iterator()
    return all.map { if (it.id in requested && next.hasNext()) next.next() else it }
}

internal class PluginIdInUse : IllegalStateException()
internal class PluginEditConflict : IllegalStateException()

internal val pluginSourceFiles = listOf(
    PluginStore.PLUGIN_FILE, PluginStore.MAIN_FILE, PluginStore.PANEL_FILE, PluginStore.CSS_FILE
)

internal data class PluginEditSource(
    val plugin: Plugin,
    val rawManifest: String,
    val files: Map<String, String>,
    val resources: Map<String, ByteArray>
) {
    val manifest = requireNotNull(PluginManifest.fromJson(rawManifest)).copy(id = plugin.id)

    fun mergeMetadata(next: JsonObject) {
        JsonParser.parseString(rawManifest).asJsonObject.entrySet().forEach { (key, value) ->
            if (!next.has(key)) next.add(key, value)
        }
    }

    fun sameSource(other: PluginEditSource): Boolean =
        plugin.id == other.plugin.id && plugin.builtIn == other.plugin.builtIn &&
            plugin.kind == other.plugin.kind && rawManifest == other.rawManifest && files == other.files &&
            resources.keys == other.resources.keys && resources.all { (key, value) -> value.contentEquals(other.resources[key]) }

    fun writeResources(directory: File) {
        resources.forEach { (path, bytes) ->
            val file = directory.resolve(path)
            file.parentFile?.mkdirs()
            file.writeBytes(bytes)
        }
    }
}

internal fun readPluginSource(assets: AssetManager, directory: File, plugin: Plugin): PluginEditSource {
    require(plugin.isScriptPlugin)
    val all = mutableMapOf<String, ByteArray>()
    if (plugin.builtIn) {
        fun visit(path: String) {
            val asset = "${plugin.packageDir}/$path"
            val children = assets.pluginChildren(asset)
            if (children.isEmpty()) all[path] = assets.readPluginAsset(asset)
            else children.forEach { visit("$path/$it") }
        }
        assets.pluginChildren(plugin.packageDir).forEach(::visit)
    } else {
        directory.walkTopDown().onFail { _, error -> throw error }.filter { it.isFile }.forEach {
            all[it.relativeTo(directory).path] = it.readBytes()
        }
    }
    fun text(key: String) = requireNotNull(all.remove(key)).decodeToString(throwOnInvalidSequence = true)
    val raw = text(PluginStore.MANIFEST_FILE)
    val files = pluginSourceFiles.filter { it in all }.associateWith(::text)
    return PluginEditSource(plugin, raw, files, all)
}

internal fun AssetManager.pluginChildren(path: String): List<String> =
    list(path).orEmpty().map { it.substringBefore('/') }.distinct()

internal fun AssetManager.readPluginAsset(path: String): ByteArray {
    val bytes = open(path).use { it.readBytes() }
    if (!path.endsWith("/${PluginStore.PLUGIN_FILE}")) return bytes
    return expandBuiltinPanel(bytes.decodeToString()).encodeToByteArray()
}

private fun AssetManager.expandBuiltinPanel(source: String): String =
    inlineBuiltinPanel(source) { name ->
        open("plugin-ui/$name").bufferedReader().use { it.readText() }
    }

internal fun inlineBuiltinPanel(html: String, read: (String) -> String): String {
    val css = """<link rel="stylesheet" href="../../plugin-ui/panel.css">"""
    val js = """<script src="../../plugin-ui/panel.js"></script>"""
    if (css !in html && js !in html) return html
    require(css in html && js in html)
    return html.replace(css, "<style>${read("panel.css")}</style>")
        .replace(js, "<script>${read("panel.js")}</script>")
}
