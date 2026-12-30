package com.webtoapp.core.engine.download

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
    private val fileManager: EngineFileManager
) {
    companion object {
        private const val TAG = "GeckoEngineDownloader"
        private const val MAVEN_BASE_URL = "https://maven.mozilla.org/maven2/org/mozilla/geckoview"
        const val DEFAULT_VERSION = "142.0.20250827004350"
        val SUPPORTED_ABIS = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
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
                        val archive = File.createTempFile("geckoview-", ".aar", context.cacheDir)
                        try {
                            fetch(getDownloadUrl(target, candidate), archive)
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

    private suspend fun fetch(url: String, archive: File) {
        val call = NetworkModule.downloadClient.newCall(Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build())
        request = call
        checkActive()
        call.execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val body = response.body ?: throw IOException("HTTP ${response.code}")
            val total = body.contentLength()
            val started = System.nanoTime()
            var last = started
            var received = 0L
            state.value = DownloadState.Downloading(0, total, 0)
            archive.outputStream().buffered().use { output ->
                val input = body.byteStream()
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    checkActive()
                    val n = input.read(buffer)
                    if (n < 0) break
                    output.write(buffer, 0, n)
                    received += n
                    val now = System.nanoTime()
                    if (now - last >= 200_000_000L || received == total) {
                        val speed = (received * 1e9 / (now - started).coerceAtLeast(1)).toLong()
                        state.value = DownloadState.Downloading(received, total, speed)
                        last = now
                    }
                }
            }
            if (received == 0L || total > 0 && received != total) throw IOException("$received / $total B")
        }
        request = null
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
