package com.webtoapp.core.engine.download

import com.webtoapp.core.download.ArtifactDownload
import android.content.Context
import com.webtoapp.core.engine.EngineType
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.network.NetworkModule
import com.webtoapp.util.SafeZip
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.zip.ZipInputStream

sealed class DownloadState {
    data object Idle : DownloadState()
    data class Downloading(val received: Long, val total: Long, val bytesPerSecond: Long) : DownloadState()
    data object Extracting : DownloadState()
    data object Completed : DownloadState()
    data class Error(val message: String) : DownloadState()
}

class GeckoEngineDownloader(
    private val context: Context,
    private val fileManager: EngineFileManager,
    private val client: Call.Factory = NetworkModule.downloadClient
) {
    companion object {
        private const val TAG = "GeckoEngineDownloader"
        private const val MAVEN_ORIGIN = "https://maven-default-s3-serving-bucket-7i7fa3jmv07w.s3.amazonaws.com"
        private const val MAVEN_BASE_URL = "https://maven.mozilla.org/maven2/org/mozilla/geckoview"
        const val DEFAULT_VERSION = "142.0.20250827004350"
        private val artifacts = mapOf(
            "arm64-v8a" to (83122688L to "d888c4e1671a398025c247498175660ba37c4e4940023e20ac63a04f8741b3c5"),
            "armeabi-v7a" to (80593176L to "3ef34a457f8ef80fc5572598571296011084a5063dd00680c3a892c137b32010"),
            "x86_64" to (88241030L to "19d3360ae5907fac173fa3dc46d81004d0b8bbe58786eaf88a46c15fa22ff20f"),
            "x86" to (92639074L to "521f992320a55ffb469bdcb20deaa44ec905b8de2cceadc24f7a399e6818d397")
        )
        val SUPPORTED_ABIS = artifacts.keys.toList()
        private val installLock = Mutex()
    }

    private val state = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val downloadState: StateFlow<DownloadState> = state.asStateFlow()

    @Volatile private var cancelRequested = false
    @Volatile private var request: Call? = null
    private val type = EngineType.GECKOVIEW

    internal suspend fun migrateLegacyOmni() = installLock.withLock {
        val existing = fileManager.getOmniJaFile(type)
        if (fileManager.getDownloadedVersion(type) != DEFAULT_VERSION ||
            !existing.isFile || existing.length() < 50 || !GeckoOmni.optimized(existing)) return@withLock
        val abi = GeckoOmni.installed(existing).firstOrNull() ?: return@withLock
        val combined = File.createTempFile("gecko-", ".ja", context.cacheDir)
        try {
            GeckoOmni.merge(null, existing, abi, combined, DEFAULT_VERSION)
            checkActive()
            if (!combined.renameTo(existing)) throw IOException(existing.name)
        } finally {
            combined.delete()
        }
    }

    suspend fun download(abi: String? = null, version: String = DEFAULT_VERSION): Boolean {
        if (!type.supported) return false
        val target = abi ?: fileManager.getDevicePrimaryAbi()
        cancelRequested = false
        state.value = DownloadState.Downloading(0, -1, 0)
        return try {
            withContext(Dispatchers.IO) {
                installLock.withLock {
                    require(target in SUPPORTED_ABIS) { "Unsupported ABI: $target" }
                    val candidates = listOf(version, DEFAULT_VERSION).distinct()
                    for (candidate in candidates) {
                        checkActive()
                        if (fileManager.getDownloadedVersion(type) == candidate && fileManager.isAbiDownloaded(type, target)) {
                            state.value = DownloadState.Completed
                            return@withLock true
                        }
                        val archive = File(context.cacheDir, "geckoview-$target.aar")
                        try {
                            fetch(target, candidate, archive)
                            checkActive()
                            state.value = DownloadState.Extracting
                            installArchive(archive, target, candidate)
                            state.value = DownloadState.Completed
                            return@withLock true
                        } catch (error: IOException) {
                            checkActive()
                            if (candidate == candidates.last()) throw error
                        } finally {
                            archive.delete()
                        }
                    }
                    false
                }
            }
        } catch (cancelled: CancellationException) {
            state.value = DownloadState.Idle
            currentCoroutineContext().ensureActive()
            false
        } catch (error: Exception) {
            AppLogger.e(TAG, "GeckoView installation failed", error)
            state.value = DownloadState.Error(error.message ?: error.javaClass.simpleName)
            false
        } finally {
            request = null
        }
    }

    fun cancelDownload() {
        cancelRequested = true
        request?.cancel()
    }

    fun resetState() {
        state.value = DownloadState.Idle
    }

    fun getDownloadUrl(abi: String, version: String = DEFAULT_VERSION): String {
        require(abi in SUPPORTED_ABIS) { "Unsupported ABI: $abi" }
        val artifact = "geckoview-$abi"
        return "$MAVEN_BASE_URL/$artifact/$version/$artifact-$version.aar"
    }

    private suspend fun checkActive() {
        currentCoroutineContext().ensureActive()
        if (cancelRequested) throw CancellationException()
    }

    private suspend fun fetch(abi: String, version: String, archive: File) {
        val pin = artifacts[abi].takeIf { version == DEFAULT_VERSION }
        val direct = getDownloadUrl(abi, version)
        val routes = if (pin == null) listOf(direct) else listOf(
            direct, MAVEN_ORIGIN + direct.removePrefix("https://maven.mozilla.org")
        )
        var last = 0L
        ArtifactDownload.fetch(
            client, routes, archive,
            sha256 = pin?.second, size = pin?.first, limit = 256L * 1024 * 1024,
            onCall = { request = it }, checkActive = ::checkActive
        ) {
            val now = System.nanoTime()
            if (now - last >= 200_000_000L || it.received == it.total) {
                state.value = DownloadState.Downloading(it.received, it.total, it.speed)
                last = now
            }
        }
    }

    internal suspend fun installArchive(archive: File, abi: String, version: String) {
        require(abi in SUPPORTED_ABIS)
        val stage = File.createTempFile("gecko-", ".stage", context.cacheDir)
        try {
            if (!stage.delete() || !stage.mkdir()) throw IOException(stage.name)
            val libs = File(stage, "lib/$abi")
            if (!libs.mkdirs()) throw IOException(libs.name)
            val omni = File(stage, "incoming.ja")
            val prefix = "jni/$abi/"
            val guard = SafeZip.EntryGuard()
            ZipInputStream(archive.inputStream().buffered()).use { zip ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    checkActive()
                    val entry = zip.nextEntry ?: break
                    guard.onEntry()
                    val name = entry.name
                    val destination = when {
                        entry.isDirectory -> null
                        name == "assets/${EngineFileManager.GECKO_OMNI_JA}" -> omni
                        name.startsWith(prefix) && name.endsWith(".so") -> {
                            val leaf = name.removePrefix(prefix)
                            if ('/' in leaf || '\\' in leaf) throw IOException(name)
                            SafeZip.safeChild(libs, leaf) ?: throw IOException(name)
                        }
                        else -> null
                    }
                    if (destination != null) {
                        if (destination.exists()) throw IOException(name)
                        destination.outputStream().buffered().use { output ->
                            while (true) {
                                checkActive()
                                val n = zip.read(buffer)
                                if (n < 0) break
                                guard.onBytes(n)
                                output.write(buffer, 0, n)
                            }
                        }
                        if (destination.length() == 0L) throw IOException(name)
                    }
                    zip.closeEntry()
                }
            }
            for (required in listOf(omni) + EngineFileManager.requiredGeckoLibraries.map { File(libs, it) }) {
                if (!required.isFile) throw IOException(required.name)
            }
            checkActive()
            val engine = fileManager.getEngineDir(type)
            val existing = fileManager.getOmniJaFile(type)
            val adding = fileManager.getDownloadedVersion(type) == version
            val combined = File(stage, EngineFileManager.GECKO_OMNI_JA)
            GeckoOmni.merge(existing.takeIf { adding }, omni, abi, combined, version)
            if (!omni.delete()) throw IOException(omni.name)
            checkActive()
            if (adding) {
                if (!combined.renameTo(existing)) throw IOException(existing.name)
                replace(libs, File(engine, "lib/$abi"))
            } else {
                replace(stage, engine)
            }
            fileManager.setDownloadedVersion(type, version)
        } finally {
            stage.deleteRecursively()
        }
    }

    private fun replace(source: File, target: File) {
        val parent = requireNotNull(target.parentFile)
        if (!parent.isDirectory && !parent.mkdirs()) throw IOException(parent.name)
        val previous = File(parent, ".${target.name}.previous")
        if (previous.exists() && !previous.deleteRecursively()) throw IOException(previous.name)
        if (target.exists() && !target.renameTo(previous)) throw IOException(target.name)
        if (!source.renameTo(target)) {
            if (previous.exists() && !previous.renameTo(target)) throw IOException(previous.name)
            throw IOException(source.name)
        }
        if (previous.exists() && !previous.deleteRecursively()) AppLogger.w(TAG, previous.name)
    }
}
