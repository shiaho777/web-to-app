package com.webtoapp.core.adblock

import android.content.Context
import com.webtoapp.core.logging.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.*
import java.security.MessageDigest

object AdBlockFilterCache {

    private const val TAG = "AdBlockFilterCache"
    private const val CACHE_DIR = "adblock_cache"
    private const val URL_CACHE_DIR = "url_cache"
    private const val SOURCE_CONTENT_DIR = "source_content"
    private const val COMPILED_STATE_FILE = "compiled_state.bin"
    private const val CONTENT_HASH_FILE = "content_hash.txt"
    private const val CACHE_VERSION = 6
    private const val URL_CACHE_TTL_MS = 24 * 60 * 60 * 1000L

    suspend fun getCachedUrlContent(context: Context, url: String): String? = withContext(Dispatchers.IO) {
        try {
            val urlHash = md5(url)
            val cacheDir = File(context.filesDir, "$CACHE_DIR/$URL_CACHE_DIR")
            val contentFile = File(cacheDir, "$urlHash.txt")
            val metaFile = File(cacheDir, "$urlHash.meta")

            if (!contentFile.exists() || !metaFile.exists()) return@withContext null

            val meta = metaFile.readText().split("\n")
            val timestamp = meta.getOrNull(1)?.toLongOrNull() ?: 0L
            if (System.currentTimeMillis() - timestamp > URL_CACHE_TTL_MS) {
                AppLogger.d(TAG, "URL cache expired for: $url")
                return@withContext null
            }

            AppLogger.d(TAG, "URL cache hit: $url (${contentFile.length() / 1024}KB)")
            contentFile.readText()
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to read URL cache", e)
            null
        }
    }

    suspend fun cacheUrlContent(context: Context, url: String, content: String) = withContext(Dispatchers.IO) {
        try {
            val urlHash = md5(url)
            val cacheDir = File(context.filesDir, "$CACHE_DIR/$URL_CACHE_DIR").also { it.mkdirs() }

            File(cacheDir, "$urlHash.txt").writeText(content)
            File(cacheDir, "$urlHash.meta").writeText("$url\n${System.currentTimeMillis()}")

            AppLogger.d(TAG, "Cached URL content: $url (${content.length / 1024}KB)")
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to cache URL content", e)
        }
    }

    suspend fun saveSourceContent(context: Context, sourceKey: String, content: String) = withContext(Dispatchers.IO) {
        try {
            val keyHash = md5(sourceKey)
            val dir = File(context.filesDir, "$CACHE_DIR/$SOURCE_CONTENT_DIR").also { it.mkdirs() }
            File(dir, "$keyHash.txt").writeText(content)
            AppLogger.d(TAG, "Saved source content: $sourceKey (${content.length / 1024}KB)")
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to save source content", e)
        }
    }

    suspend fun getSourceContent(context: Context, sourceKey: String): String? = withContext(Dispatchers.IO) {
        try {
            val keyHash = md5(sourceKey)
            val file = File(context.filesDir, "$CACHE_DIR/$SOURCE_CONTENT_DIR/$keyHash.txt")
            if (!file.exists()) return@withContext null
            file.readText()
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to read source content", e)
            null
        }
    }

    suspend fun removeSourceContent(context: Context, sourceKey: String) = withContext(Dispatchers.IO) {
        try {
            val keyHash = md5(sourceKey)
            File(context.filesDir, "$CACHE_DIR/$SOURCE_CONTENT_DIR/$keyHash.txt").delete()
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to remove source content", e)
        }
    }

    /**
     * Evict the 24h URL cache entry for a source. Must run on source removal
     * (issue #1076): without it, delete-and-re-add of the same URL silently
     * restored the stale cached copy within the TTL window.
     */
    suspend fun removeUrlContent(context: Context, url: String) = withContext(Dispatchers.IO) {
        try {
            val urlHash = md5(url)
            val cacheDir = File(context.filesDir, "$CACHE_DIR/$URL_CACHE_DIR")
            File(cacheDir, "$urlHash.txt").delete()
            File(cacheDir, "$urlHash.meta").delete()
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to remove URL cache", e)
        }
    }

    suspend fun saveCompiledState(
        context: Context,
        exactHosts: Set<String>,
        hostsFileHosts: Set<String>,
        enabledSources: Set<String>,
        disabledSources: Set<String>,
        networkBlockPatterns: List<SerializableNetworkFilter>,
        networkExceptionPatterns: List<SerializableNetworkFilter>,
        cosmeticBlockFilters: List<AdBlocker.CosmeticFilter>,
        cosmeticExceptionFilters: List<AdBlocker.CosmeticFilter>,
        scriptletRules: List<Pair<Set<String>, String>>,
        imageLiterals: Set<String> = emptySet()
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val startTime = System.currentTimeMillis()
            val cacheDir = File(context.filesDir, CACHE_DIR).also { it.mkdirs() }
            val stateFile = File(cacheDir, COMPILED_STATE_FILE)

            DataOutputStream(BufferedOutputStream(FileOutputStream(stateFile))).use { out ->

                out.writeInt(CACHE_VERSION)

                val hash = computeContentHash(exactHosts, hostsFileHosts)
                out.writeUTF(hash)

                out.writeInt(exactHosts.size)
                exactHosts.forEach { out.writeUTF(it) }

                out.writeInt(hostsFileHosts.size)
                hostsFileHosts.forEach { out.writeUTF(it) }

                out.writeInt(enabledSources.size)
                enabledSources.forEach { out.writeUTF(it) }

                out.writeInt(disabledSources.size)
                disabledSources.forEach { out.writeUTF(it) }

                out.writeInt(networkBlockPatterns.size)
                networkBlockPatterns.forEach { writeNetworkFilter(out, it) }

                out.writeInt(networkExceptionPatterns.size)
                networkExceptionPatterns.forEach { writeNetworkFilter(out, it) }

                out.writeInt(cosmeticBlockFilters.size)
                cosmeticBlockFilters.forEach { writeCosmeticFilter(out, it) }

                out.writeInt(cosmeticExceptionFilters.size)
                cosmeticExceptionFilters.forEach { writeCosmeticFilter(out, it) }

                out.writeInt(scriptletRules.size)
                scriptletRules.forEach { (domains, script) ->
                    out.writeInt(domains.size)
                    domains.forEach { out.writeUTF(it) }
                    out.writeUTF(script)
                }
                out.writeInt(imageLiterals.size)
                imageLiterals.forEach(out::writeUTF)
            }

            File(cacheDir, CONTENT_HASH_FILE).writeText(computeContentHash(exactHosts, hostsFileHosts))

            val elapsed = System.currentTimeMillis() - startTime
            val sizeKB = stateFile.length() / 1024
            AppLogger.i(TAG, "Saved compiled state: ${sizeKB}KB in ${elapsed}ms " +
                "(${exactHosts.size} exact, ${hostsFileHosts.size} hosts, " +
                "${networkBlockPatterns.size} block, ${networkExceptionPatterns.size} exception, " +
                "${cosmeticBlockFilters.size}+${cosmeticExceptionFilters.size} cosmetic, " +
                "${scriptletRules.size} scriptlets)")
            true
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to save compiled state", e)
            false
        }
    }

    suspend fun loadCompiledState(context: Context): CompiledState? = withContext(Dispatchers.IO) {
        try {
            val startTime = System.currentTimeMillis()
            val stateFile = File(context.filesDir, "$CACHE_DIR/$COMPILED_STATE_FILE")
            if (!stateFile.exists()) {
                AppLogger.d(TAG, "No compiled state cache found")
                return@withContext null
            }

            DataInputStream(BufferedInputStream(FileInputStream(stateFile))).use { input ->

                val version = input.readInt()
                if (version !in 5..CACHE_VERSION) {
                    AppLogger.w(TAG, "Cache version mismatch: $version != $CACHE_VERSION, invalidating")
                    stateFile.delete()
                    return@withContext null
                }

                val contentHash = input.readUTF()

                val exactHostsCount = input.readInt()
                val exactHosts = LinkedHashSet<String>(exactHostsCount)
                repeat(exactHostsCount) { exactHosts.add(input.readUTF()) }

                val hostsCount = input.readInt()
                val hostsFileHosts = LinkedHashSet<String>(hostsCount)
                repeat(hostsCount) { hostsFileHosts.add(input.readUTF()) }

                val sourcesCount = input.readInt()
                val enabledSources = LinkedHashSet<String>(sourcesCount)
                repeat(sourcesCount) { enabledSources.add(input.readUTF()) }

                val disabledCount = input.readInt()
                val disabledSources = LinkedHashSet<String>(disabledCount)
                repeat(disabledCount) { disabledSources.add(input.readUTF()) }

                val blockCount = input.readInt()
                val networkBlockFilters = ArrayList<SerializableNetworkFilter>(blockCount)
                repeat(blockCount) { networkBlockFilters.add(readNetworkFilter(input)) }

                val exceptionCount = input.readInt()
                val networkExceptionFilters = ArrayList<SerializableNetworkFilter>(exceptionCount)
                repeat(exceptionCount) { networkExceptionFilters.add(readNetworkFilter(input)) }

                val cosBlockCount = input.readInt()
                val cosmeticBlockFilters = ArrayList<AdBlocker.CosmeticFilter>(cosBlockCount)
                repeat(cosBlockCount) { cosmeticBlockFilters.add(readCosmeticFilter(input)) }

                val cosExCount = input.readInt()
                val cosmeticExceptionFilters = ArrayList<AdBlocker.CosmeticFilter>(cosExCount)
                repeat(cosExCount) { cosmeticExceptionFilters.add(readCosmeticFilter(input)) }

                val scriptletCount = input.readInt()
                val scriptletRules = ArrayList<Pair<Set<String>, String>>(scriptletCount)
                repeat(scriptletCount) {
                    val domainCount = input.readInt()
                    val domains = LinkedHashSet<String>(domainCount)
                    repeat(domainCount) { domains.add(input.readUTF()) }
                    val script = input.readUTF()
                    scriptletRules.add(domains to script)
                }

                val elapsed = System.currentTimeMillis() - startTime
                AppLogger.i(TAG, "Loaded compiled state in ${elapsed}ms: " +
                    "${exactHosts.size} exact, ${hostsFileHosts.size} hosts, " +
                    "${networkBlockFilters.size} block, ${networkExceptionFilters.size} exception")

                CompiledState(
                    contentHash = contentHash,
                    exactHosts = exactHosts,
                    hostsFileHosts = hostsFileHosts,
                    enabledSources = enabledSources,
                    disabledSources = disabledSources,
                    networkBlockFilters = networkBlockFilters,
                    networkExceptionFilters = networkExceptionFilters,
                    cosmeticBlockFilters = cosmeticBlockFilters,
                    cosmeticExceptionFilters = cosmeticExceptionFilters,
                    scriptletRules = scriptletRules,
                    imageLiterals = if (version >= 6) readStringSet(input) else emptySet()
                )
            }
        } catch (oom: OutOfMemoryError) {
            // The compiled rule set can exceed the heap on devices with many large filter
            // lists. OutOfMemoryError is an Error (not Exception), so without this branch it
            // would escape and the on-disk cache would survive — re-triggering the same OOM on
            // every cold start until app data is wiped. Invalidate the cache to break the loop.
            runCatching { System.gc() }
            AppLogger.e(TAG, "OutOfMemoryError loading compiled state; invalidating cache to break crash loop", oom)
            File(context.filesDir, "$CACHE_DIR/$COMPILED_STATE_FILE").delete()
            null
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to load compiled state (will re-parse)", e)

            File(context.filesDir, "$CACHE_DIR/$COMPILED_STATE_FILE").delete()
            null
        }
    }

    fun clearCache(context: Context) {
        try {
            File(context.filesDir, CACHE_DIR).deleteRecursively()
            AppLogger.i(TAG, "Cache cleared")
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to clear cache", e)
        }
    }

    fun getCacheSize(context: Context): Long {
        val cacheDir = File(context.filesDir, CACHE_DIR)
        if (!cacheDir.exists()) return 0
        return cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun writeNetworkFilter(out: DataOutputStream, filter: SerializableNetworkFilter) {
        out.writeUTF(filter.pattern)
        out.writeBoolean(filter.isException)
        out.writeBoolean(filter.matchCase)
        writeStringSet(out, filter.domains)
        writeStringSet(out, filter.excludedDomains)

        out.writeBoolean(filter.allowedTypeNames != null)
        if (filter.allowedTypeNames != null) writeStringSet(out, filter.allowedTypeNames)
        writeStringSet(out, filter.excludedTypeNames)
        out.writeBoolean(filter.thirdPartyOnly)
        out.writeBoolean(filter.firstPartyOnly)
        out.writeBoolean(filter.anchorDomain != null)
        if (filter.anchorDomain != null) out.writeUTF(filter.anchorDomain)
    }

    private fun readNetworkFilter(input: DataInputStream): SerializableNetworkFilter {
        val pattern = input.readUTF()
        val isException = input.readBoolean()
        val matchCase = input.readBoolean()
        val domains = readStringSet(input)
        val excludedDomains = readStringSet(input)
        val hasAllowedTypes = input.readBoolean()
        val allowedTypeNames = if (hasAllowedTypes) readStringSet(input) else null
        val excludedTypeNames = readStringSet(input)
        val thirdPartyOnly = input.readBoolean()
        val firstPartyOnly = input.readBoolean()
        val hasAnchorDomain = input.readBoolean()
        val anchorDomain = if (hasAnchorDomain) input.readUTF() else null

        return SerializableNetworkFilter(
            pattern = pattern,
            isException = isException,
            matchCase = matchCase,
            domains = domains,
            excludedDomains = excludedDomains,
            allowedTypeNames = allowedTypeNames,
            excludedTypeNames = excludedTypeNames,
            thirdPartyOnly = thirdPartyOnly,
            firstPartyOnly = firstPartyOnly,
            anchorDomain = anchorDomain
        )
    }

    private fun writeCosmeticFilter(out: DataOutputStream, filter: AdBlocker.CosmeticFilter) {
        out.writeUTF(filter.selector)
        out.writeBoolean(filter.isException)
        writeStringSet(out, filter.domains)
        writeStringSet(out, filter.excludedDomains)
        out.writeBoolean(filter.styleOverride != null)
        if (filter.styleOverride != null) out.writeUTF(filter.styleOverride)
        out.writeBoolean(filter.injectedCss != null)
        if (filter.injectedCss != null) out.writeUTF(filter.injectedCss)
        out.writeBoolean(filter.proceduralOps != null)
        if (filter.proceduralOps != null) writeStringSet(out, filter.proceduralOps.toSet())
        out.writeBoolean(filter.proceduralRaw != null)
        if (filter.proceduralRaw != null) out.writeUTF(filter.proceduralRaw)
    }

    private fun readCosmeticFilter(input: DataInputStream): AdBlocker.CosmeticFilter {
        val selector = input.readUTF()
        val isException = input.readBoolean()
        val domains = readStringSet(input)
        val excludedDomains = readStringSet(input)
        val styleOverride = if (input.readBoolean()) input.readUTF() else null
        val injectedCss = if (input.readBoolean()) input.readUTF() else null
        // Ops order matters (the chain applies left to right); readStringSet keeps it.
        val proceduralOps = if (input.readBoolean()) readStringSet(input).toList() else null
        val proceduralRaw = if (input.readBoolean()) input.readUTF() else null
        return AdBlocker.CosmeticFilter(
            selector = selector,
            isException = isException,
            domains = domains,
            excludedDomains = excludedDomains,
            styleOverride = styleOverride,
            injectedCss = injectedCss,
            proceduralOps = proceduralOps,
            proceduralRaw = proceduralRaw
        )
    }

    private fun writeStringSet(out: DataOutputStream, set: Set<String>) {
        out.writeInt(set.size)
        set.forEach { out.writeUTF(it) }
    }

    private fun readStringSet(input: DataInputStream): Set<String> {
        val count = input.readInt()
        val set = LinkedHashSet<String>(count)
        repeat(count) { set.add(input.readUTF()) }
        return set
    }

    private fun computeContentHash(exactHosts: Set<String>, hostsFileHosts: Set<String>): String {
        val digest = MessageDigest.getInstance("MD5")
        digest.update("exact:${exactHosts.size}".toByteArray())
        digest.update("hosts:${hostsFileHosts.size}".toByteArray())
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun md5(input: String): String {
        val digest = MessageDigest.getInstance("MD5")
        return digest.digest(input.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    data class SerializableNetworkFilter(
        val pattern: String,
        val isException: Boolean,
        val matchCase: Boolean,
        val domains: Set<String>,
        val excludedDomains: Set<String>,
        val allowedTypeNames: Set<String>?,
        val excludedTypeNames: Set<String>,
        val thirdPartyOnly: Boolean,
        val firstPartyOnly: Boolean,
        val anchorDomain: String?
    )

    data class CompiledState(
        val contentHash: String,
        val exactHosts: Set<String>,
        val hostsFileHosts: Set<String>,
        val enabledSources: Set<String>,
        val disabledSources: Set<String>,
        val networkBlockFilters: List<SerializableNetworkFilter>,
        val networkExceptionFilters: List<SerializableNetworkFilter>,
        val cosmeticBlockFilters: List<AdBlocker.CosmeticFilter>,
        val cosmeticExceptionFilters: List<AdBlocker.CosmeticFilter>,
        val scriptletRules: List<Pair<Set<String>, String>>,
        val imageLiterals: Set<String> = emptySet()
    )
}
