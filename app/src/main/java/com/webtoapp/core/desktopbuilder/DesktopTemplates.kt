package com.webtoapp.core.desktopbuilder

import android.content.Context
import com.webtoapp.core.apkbuilder.BuildFileDigests
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.network.DownloadMirrorPreference
import com.webtoapp.core.network.NetworkModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import okio.ByteString.Companion.toByteString
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

internal data class TemplateState(val cached: Boolean, val bytes: Long, val serverRuntime: Boolean = false, val hasCache: Boolean = cached,
    val bundledGecko: Boolean = false, val browserBytes: Long = 0L)

internal class DesktopTemplates(context: Context) {
    private val app = context.applicationContext
    private val assets = context.assets
    private val downloader by lazy {
        TemplateDownloader(NetworkModule.downloadClient.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .callTimeout(45, TimeUnit.SECONDS)
            .followSslRedirects(false)
            .build(), cache = directory)
    }
    private val engineClient by lazy {
        NetworkModule.downloadClient.newBuilder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.MINUTES)
            .build()
    }
    private val directory = File(context.noBackupFilesDir, "desktop-templates")
    private val manifest by lazy {
        assets.open("desktop/templates.json").bufferedReader().use { JSONObject(it.readText()) }.also {
            check(it.getInt("schema") == DesktopProject.SCHEMA)
        }
    }

    private class Pin(private val root: File, manifest: JSONObject, val target: DesktopTarget) {
        val release = manifest.getString("release")
        val runtimeRelease = manifest.optString("runtimeRelease", release)
        private val item = manifest.getJSONObject("templates").getJSONObject(target.name)
        val serverRuntime = item.optBoolean("serverRuntime")
        val compatible = item.optInt("webPolicy") >= 6
        val delta = item.optJSONObject("delta")
        val originalSize = item.getLong("bytes")
        val originalHash = item.getString("sha256")
        val size = delta?.getLong("bytes") ?: originalSize
        val compressed = item.getLong("compressed")
        val digest = delta?.getString("result") ?: originalHash
        val compressedDigest = item.getString("compressedSha256")
        val directory = File(root, target.name)
        val binary = File(directory, digest)
        val original = File(directory, originalHash)
        fun baseReady() = delta != null && original.isFile && original.length() == originalSize &&
            BuildFileDigests().hash(original) == originalHash

        fun engine(kind: String?): DesktopEnginePack? {
            if (!serverRuntime || kind == null) return null
            val meta = item.optJSONObject("engines")?.optJSONObject(kind) ?: return null
            val digest = meta.getString("sha256")
            val file = if (kind.startsWith("llvm-")) File(root, "shared/$kind/$digest")
                else File(directory, "engines/$kind/$digest")
            return DesktopEnginePack(kind, target, file, digest,
                meta.getLong("bytes"), meta.getLong("expanded"), meta.optString("python"),
                meta.optJSONArray("bindings")?.let { names -> List(names.length()) { names.getString(it) } }.orEmpty(),
                meta.optInt("nodeAbi"), meta.optInt("napi"), meta.optString("runtimeVersion"))
        }

        fun validated() = binary.isFile && binary.length() == size && BuildFileDigests().hash(binary) == digest
    }

    fun buildPack(target: DesktopTarget, kind: String) = Pin(directory, manifest, target).engine(kind)

    suspend fun acquireBuildPack(asset: DesktopEnginePack, progress: (String) -> Unit) {
        val routes = templateRoutes(manifest.optString("runtimeRelease", manifest.getString("release")), asset.target,
            DownloadMirrorPreference.prefersChina(app), asset.kind)
        asset.acquire(engineClient, routes) {
            progress(Strings.downloading + " " + asset.kind + " " + it.percent + "% · " + it.host)
        }
    }

    suspend fun state(target: DesktopTarget, engine: String? = null, gecko: Boolean = false): TemplateState = withContext(Dispatchers.IO) {
        lock(target).withLock {
            val pin = Pin(directory, manifest, target)
            val pack = pin.engine(engine)
            val browser = if (gecko) pin.engine("gecko") else null
            val shellReady = pin.validated()
            val selected = listOfNotNull(pack, browser)
            val missing = selected.filterNot { it.ready() }
            val available = pin.compatible && (engine == null || pack != null) && (!gecko || !pin.serverRuntime || browser != null)
            val remaining = (if (shellReady || pin.baseReady()) 0L else pin.compressed) + missing.sumOf { it.remainingBytes() }
            TemplateState(shellReady && available && missing.isEmpty(), remaining, available && pin.serverRuntime,
                pin.directory.isDirectory && pin.directory.walkTopDown().any { it.isFile }, browser != null, browser?.size ?: 0L)
        }
    }

    suspend fun <T> use(
        target: DesktopTarget,
        onProgress: (TemplateProgress) -> Unit,
        engine: String? = null,
        gecko: Boolean = false,
        block: suspend (DesktopTemplate) -> T
    ): T = withContext(Dispatchers.IO) {
        lock(target).withLock {
            val pin = Pin(directory, manifest, target)
            val pack = pin.engine(engine)
            val browser = if (gecko) pin.engine("gecko") else null
            require(pin.compatible) { Strings.desktopServerTemplateRequired }
            require(!gecko || !pin.serverRuntime || browser != null) { Strings.desktopServerTemplateRequired }
            require(engine == null || pack != null) { Strings.desktopServerTemplateRequired }
            if (!pin.validated()) {
                download(target, pin, onProgress)
            }
            currentCoroutineContext().ensureActive()
            for (asset in listOfNotNull(pack, browser)) {
                val routes = templateRoutes(pin.runtimeRelease, target, DownloadMirrorPreference.prefersChina(app), asset.kind)
                asset.acquire(engineClient, routes, onProgress)
            }
            block(DesktopTemplate(target, pin.binary, pin.digest, pin.serverRuntime, pack, browser))
        }
    }

    suspend fun clear(target: DesktopTarget) = withContext(Dispatchers.IO) {
        lock(target).withLock {
            compilerLock.withLock {
                check(File(directory, target.name).deleteRecursively()) { Strings.desktopCacheError }
                if (DesktopTarget.entries.none { File(directory, it.name).isDirectory }) {
                    check(File(directory, "shared").deleteRecursively()) { Strings.desktopCacheError }
                }
            }
        }
    }

    private suspend fun download(target: DesktopTarget, pin: Pin, progress: (TemplateProgress) -> Unit) {
        check(pin.directory.isDirectory || pin.directory.mkdirs()) { Strings.desktopCacheError }
        if (!pin.baseReady()) {
            com.webtoapp.core.download.RuntimeDownloadConsent.requireDownload("WebToApp · ${target.name}")
            val routes = templateRoutes(pin.release, target, DownloadMirrorPreference.prefersChina(app))
            val bytes = downloader.fetch(routes, pin.compressed.toInt(), pin.compressedDigest, progress)
            val base = File.createTempFile("base-", ".part", pin.directory)
            try {
                GZIPInputStream(bytes.inputStream()).use { gzip ->
                    base.outputStream().buffered().use { output ->
                        var written = 0L
                        val buffer = ByteArray(65536)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = gzip.read(buffer)
                            if (read < 0) break
                            written += read
                            check(written <= pin.originalSize) { Strings.desktopCorrupt }
                            output.write(buffer, 0, read)
                        }
                    }
                }
                check(base.length() == pin.originalSize && BuildFileDigests().hash(base) == pin.originalHash) { Strings.desktopCorrupt }
                currentCoroutineContext().ensureActive()
                android.system.Os.rename(base.path, pin.original.path)
            } finally {
                base.delete()
            }
        }
        if (pin.delta != null) {
            val patch = assets.open("desktop/${target.name}.bsdiff").use { it.readBytes() }
            check(patch.toByteString().sha256().hex() == pin.delta.getString("sha256")) { Strings.desktopCorrupt }
            val pending = File.createTempFile("runtime-", ".part", pin.directory)
            try {
                DesktopLauncherDelta.apply(pin.original, patch, pending, pin.size)
                check(pending.length() == pin.size && BuildFileDigests().hash(pending) == pin.digest) { Strings.desktopCorrupt }
                currentCoroutineContext().ensureActive()
                android.system.Os.rename(pending.path, pin.binary.path)
            } finally {
                pending.delete()
            }
        }
        pin.directory.listFiles()?.filter { it != pin.binary && it.isFile }?.forEach { it.delete() }
    }

    companion object {
        val compilerLock = Mutex()
        private val locks = DesktopTarget.entries.associateWith { Mutex() }
        private fun lock(target: DesktopTarget) = locks.getValue(target)
    }
}
