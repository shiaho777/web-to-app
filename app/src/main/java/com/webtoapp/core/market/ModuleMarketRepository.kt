package com.webtoapp.core.market

import android.content.Context
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.webtoapp.BuildConfig
import com.webtoapp.core.extension.ExtensionFileManager
import com.webtoapp.core.plugin.Plugin
import com.webtoapp.core.plugin.PluginKind
import com.webtoapp.core.plugin.PluginManifest
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.network.NetworkModule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import java.io.File
import java.io.IOException

class ModuleMarketRepository private constructor(
    private val context: Context
) {

    companion object {
        private const val TAG = "ModuleMarket"

        private const val OWNER = "shiaho777"
        private const val REPO = "web-to-app"
        private const val BRANCH = "main"
        private const val MODULES_DIR = "modules"

        private const val REGISTRY_TTL_MS = 60 * 60 * 1000L

        private const val FETCH_RACE_TIMEOUT_MS = 20_000L

        private const val CACHE_DIR_NAME = "module_market"
        private const val REGISTRY_CACHE_FILE = "registry.json"
        private const val SUBMISSIONS_CACHE_FILE = "submissions.json"

        @Volatile
        private var INSTANCE: ModuleMarketRepository? = null

        fun getInstance(context: Context): ModuleMarketRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: ModuleMarketRepository(context.applicationContext).also { INSTANCE = it }
            }
        }

        private val SOURCES: List<String> = listOf(
            "https://raw.githubusercontent.com/$OWNER/$REPO/$BRANCH/$MODULES_DIR",

            "https://cdn.jsdelivr.net/gh/$OWNER/$REPO@$BRANCH/$MODULES_DIR"
        )

    }

    private val gson: Gson = GsonBuilder().setLenient().create()
    private val httpClient = NetworkModule.defaultClient
    private val raceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val cacheDir: File by lazy {
        File(context.cacheDir, CACHE_DIR_NAME).apply { mkdirs() }
    }

    private val _state = MutableStateFlow<MarketState>(MarketState.Idle)
    val state: StateFlow<MarketState> = _state.asStateFlow()

    private val refreshMutex = Mutex()

    suspend fun refresh(force: Boolean = false) = withContext(Dispatchers.IO) {
        refreshMutex.withLock {
            val cachedRegistry = readCachedRegistry()
            val cachedSubmissions = readCachedSubmissions()
            val cached = if (cachedRegistry != null && cachedSubmissions != null) {
                MarketState.Loaded(filterEntries(cachedRegistry.modules), cachedSubmissions.submissions, fromCache = true)
            } else null
            if (!force && cached != null && cacheAgeMs() in 0 until REGISTRY_TTL_MS) {
                _state.value = cached
                return@withLock
            }
            val previous = (_state.value as? MarketState.Loaded) ?: cached
            _state.value = previous?.copy(refreshing = true, stale = false) ?: MarketState.Loading
            val registryJob = async { fetchRaw("registry.json") }
            val submissionsJob = async { fetchRaw("submissions.json") }
            val registry = registryJob.await()
            val submissions = submissionsJob.await()
            val fresh = if (registry != null && submissions != null) {
                try {
                    val catalog = gson.fromJson(registry, ModuleMarketRegistry::class.java)
                    val authors = gson.fromJson(submissions, ModuleSubmissionsRegistry::class.java)
                    MarketState.Loaded(filterEntries(catalog.modules), authors.submissions, fromCache = false)
                } catch (error: Exception) {
                    AppLogger.e(TAG, "Invalid market catalog", error)
                    null
                }
            } else null
            if (fresh != null) {
                writeCachedRegistry(requireNotNull(registry))
                writeCachedSubmissions(requireNotNull(submissions))
                _state.value = fresh
            } else {
                _state.value = previous?.copy(refreshing = false, stale = true) ?: MarketState.Error
            }
        }
    }

    suspend fun install(
        entry: ModuleMarketEntry,
        onProgress: (InstallProgress) -> Unit = {}
    ): Result<Plugin> = withContext(Dispatchers.IO) {
        try {
            if (entry.sourceType == "CHROME_EXTENSION" && entry.storeId != null) {
                return@withContext installChromeExtension(entry, onProgress)
            }

            val pluginJson = fetchRaw("${entry.path}/plugin.json")
                ?: return@withContext Result.failure(IOException("plugin.json download failed"))
            installPluginPackage(entry, pluginJson, onProgress)
        } catch (e: Exception) {
            AppLogger.e(TAG, "Install failed for ${entry.id}", e)
            Result.failure(e)
        }
    }

    private suspend fun installPluginPackage(
        entry: ModuleMarketEntry,
        pluginJson: String,
        onProgress: (InstallProgress) -> Unit
    ): Result<Plugin> {
        val manifest = PluginManifest.fromJson(pluginJson)
            ?: return Result.failure(IllegalStateException("plugin.json is malformed"))

        onProgress(InstallProgress(Strings.moduleMarketDlCode, 1, 3))
        val files = linkedMapOf<String, String>()
        val pluginHtml = fetchRaw("${entry.path}/plugin.html").orEmpty()
        if (pluginHtml.isNotBlank()) {
            files[com.webtoapp.core.plugin.PluginStore.PLUGIN_FILE] = pluginHtml
        } else {
            val mainJs = fetchRaw("${entry.path}/main.js")
                ?: return Result.failure(IOException("plugin code download failed"))
            files[com.webtoapp.core.plugin.PluginStore.MAIN_FILE] = mainJs
            onProgress(InstallProgress(Strings.moduleMarketDlStyle, 2, 3))
            fetchRaw("${entry.path}/style.css")?.takeIf { it.isNotBlank() }
                ?.let { files[com.webtoapp.core.plugin.PluginStore.CSS_FILE] = it }
            fetchRaw("${entry.path}/panel.html")?.takeIf { it.isNotBlank() }
                ?.let { files[com.webtoapp.core.plugin.PluginStore.PANEL_FILE] = it }
        }

        onProgress(InstallProgress(Strings.moduleMarketInstalling, 3, 3))

        require(manifest.id.isBlank() || manifest.id == entry.id)
        val effective = manifest.copy(id = entry.id)
        return com.webtoapp.core.plugin.PluginStore.getInstance(context)
            .installPackage(effective, PluginKind.HCJ, files)
    }

    private suspend fun installChromeExtension(
        entry: ModuleMarketEntry,
        onProgress: (InstallProgress) -> Unit
    ): Result<Plugin> {
        val fileManager = ExtensionFileManager(context)
        val result = fileManager.installChromeExtensionFromStore(entry.storeId!!) { dl ->
            onProgress(
                InstallProgress(
                    label = dl.phase,
                    current = 1,
                    total = 1,
                    downloadedBytes = dl.downloadedBytes,
                    totalBytes = dl.totalBytes,
                    speedBytesPerSec = dl.speedBytesPerSec
                )
            )
        }
        return when (result) {
            is ExtensionFileManager.ImportResult.ChromeExtension -> {
                val modules = result.parseResult.modules
                if (modules.isEmpty()) {
                    Result.failure(IllegalStateException("No modules parsed from extension"))
                } else {
                    onProgress(InstallProgress(Strings.cwsDlTags, 1, 1))
                    when (val r = com.webtoapp.core.plugin.PluginImporter(context)
                        .installChromeRecords(modules)
                    ) {
                        is com.webtoapp.core.plugin.PluginImporter.ImportResult.Success ->
                            Result.success(r.plugin)
                        is com.webtoapp.core.plugin.PluginImporter.ImportResult.Error ->
                            Result.failure(IllegalStateException(r.message))
                    }
                }
            }
            is ExtensionFileManager.ImportResult.Error -> {
                Result.failure(IllegalStateException(result.message))
            }
            else -> {
                Result.failure(IllegalStateException("Unexpected import result"))
            }
        }
    }

    fun githubUrl(entry: ModuleMarketEntry): String =
        if (entry.sourceType == "CHROME_EXTENSION" && entry.storeId != null) {
            "https://chromewebstore.google.com/detail/${entry.storeId}"
        } else {
            "https://github.com/$OWNER/$REPO/tree/$BRANCH/$MODULES_DIR/${entry.path}"
        }

    fun resolveIconUrl(entry: ModuleMarketEntry): String? {
        val raw = entry.iconUrl?.trim().orEmpty()
        if (raw.isEmpty()) return null
        if (raw.startsWith("https://") || raw.startsWith("http://")) return raw

        val normalised = raw.removePrefix("./").removePrefix("/")
        val direct = "${SOURCES.first()}/${entry.path}/$normalised"
        return com.webtoapp.core.network.GitHubMirror.proxiedCnGitHubHost(direct).first()
    }

    val contributingUrl: String =
        "https://github.com/$OWNER/$REPO/blob/$BRANCH/$MODULES_DIR/README.md"

    private suspend fun fetchRaw(relativePath: String): String? {
        val candidates = SOURCES
            .flatMap { base ->
                com.webtoapp.core.network.GitHubMirror.proxiedCnGitHubHost("$base/$relativePath")
            }
            .distinct()
        val results = Channel<Pair<String, String?>>(candidates.size)
        candidates.forEach { url ->
            raceScope.launch { results.send(url to fetchOnce(url)) }
        }
        var remaining = candidates.size
        return withTimeoutOrNull(FETCH_RACE_TIMEOUT_MS) {
            var winner: String? = null
            while (remaining > 0 && winner == null) {
                remaining--
                val (url, body) = results.receive()
                if (body != null) {
                    AppLogger.d(TAG, "fetch $relativePath won via $url")
                    winner = body
                }
            }
            winner
        }
    }

    private fun fetchOnce(url: String): String? {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "WebToApp/${BuildConfig.VERSION_NAME}")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    resp.body?.string()
                } else {
                    AppLogger.w(TAG, "fetch $url -> HTTP ${resp.code}")
                    null
                }
            }
        } catch (e: Exception) {
            AppLogger.w(TAG, "fetch $url failed: ${e.message}")
            null
        }
    }

    internal suspend fun localListings(): List<MarketModuleView> = withContext(Dispatchers.IO) {
        val local = state.value as? MarketState.Loaded ?: MarketState.Loaded(
            filterEntries(readCachedRegistry()?.modules.orEmpty()),
            readCachedSubmissions()?.submissions.orEmpty(),
            fromCache = true
        )
        local.communityListings()
    }

    private fun readCachedRegistry(): ModuleMarketRegistry? {
        val file = File(cacheDir, REGISTRY_CACHE_FILE)
        if (!file.exists()) return null
        return try {
            gson.fromJson(file.readText(), ModuleMarketRegistry::class.java)
        } catch (e: Exception) {
            null
        }
    }

    private fun writeCachedRegistry(raw: String) {
        try {
            File(cacheDir, REGISTRY_CACHE_FILE).writeText(raw)
        } catch (e: Exception) {
            AppLogger.w(TAG, "Failed to write registry cache: ${e.message}")
        }
    }

    private fun readCachedSubmissions(): ModuleSubmissionsRegistry? {
        val file = File(cacheDir, SUBMISSIONS_CACHE_FILE)
        if (!file.exists()) return null
        return try {
            gson.fromJson(file.readText(), ModuleSubmissionsRegistry::class.java)
        } catch (e: Exception) {
            null
        }
    }

    private fun writeCachedSubmissions(raw: String) {
        try {
            File(cacheDir, SUBMISSIONS_CACHE_FILE).writeText(raw)
        } catch (e: Exception) {
            AppLogger.w(TAG, "Failed to write submissions cache: ${e.message}")
        }
    }

    private fun cacheAgeMs(): Long {
        val file = File(cacheDir, REGISTRY_CACHE_FILE)
        if (!file.exists()) return Long.MAX_VALUE
        return System.currentTimeMillis() - file.lastModified()
    }

    private fun filterEntries(entries: List<ModuleMarketEntry>): List<ModuleMarketEntry> {

        return entries.filter { it.minAppVersion <= BuildConfig.VERSION_CODE && it.id.isNotBlank() && it.name.isNotBlank() }.distinctBy { it.id }
    }

}

sealed class MarketState {
    object Idle : MarketState()
    object Loading : MarketState()
    data class Loaded(
        val entries: List<ModuleMarketEntry>,
        val submissions: Map<String, ModuleSubmission>,
        val fromCache: Boolean,
        val refreshing: Boolean = false,
        val stale: Boolean = false
    ) : MarketState()
    object Error : MarketState()
}

internal fun compareSemver(a: String, b: String): Int {
    val ap = a.split(".").mapNotNull { it.toIntOrNull() }
    val bp = b.split(".").mapNotNull { it.toIntOrNull() }
    if (ap.isEmpty() || bp.isEmpty()) return a.compareTo(b)
    val len = maxOf(ap.size, bp.size)
    for (i in 0 until len) {
        val av = ap.getOrElse(i) { 0 }
        val bv = bp.getOrElse(i) { 0 }
        if (av != bv) return av - bv
    }
    return 0
}

