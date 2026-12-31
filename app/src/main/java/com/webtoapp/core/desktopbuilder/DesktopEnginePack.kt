package com.webtoapp.core.desktopbuilder

import com.webtoapp.core.download.ArtifactDownload
import android.system.Os
import com.webtoapp.core.apkbuilder.BuildFileDigests
import com.webtoapp.core.i18n.Strings
import java.io.File
import java.io.IOException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.Call
import okhttp3.HttpUrl
import org.json.JSONObject

internal data class DesktopEnginePack(
    val kind: String,
    val target: DesktopTarget,
    val file: File,
    val digest: String,
    val size: Long,
    val expanded: Long,
    val python: String = "",
    val bindings: List<String> = emptyList(),
    val nodeAbi: Int = 0,
    val napi: Int = 0,
    val runtimeVersion: String = ""
) {
    init {
        require(kind in setOf("node", "python", "php", "go", "gecko", "godot", "llvm-arm64", "llvm-x64", "sdk-node", "sdk-python", "sdk-php") && digest.matches(Regex("[a-f0-9]{64}")) &&
            size in 1L..2_147_483_648L && expanded in 1L..2_147_483_648L) { Strings.desktopCorrupt }
    }

    fun ready() = file.isFile && file.length() == size && BuildFileDigests().hash(file) == digest

    private val partial get() = File(file.parentFile, "$digest.part")

    fun remainingBytes(): Long {
        val received = partial.length()
        return if (received in 1L until size) size - received else size
    }

    private suspend fun acceptPartial(pending: File): Boolean {
        if (pending.length() != size || BuildFileDigests().hash(pending) != digest) return false
        currentCoroutineContext().ensureActive()
        Os.rename(pending.absolutePath, file.absolutePath)
        clearStaleFiles()
        return true
    }

    private fun clearStaleFiles() {
        val previous = Regex("[a-f0-9]{64}(?:[.]part(?:[.]resume)?)?")
        file.parentFile?.listFiles()?.filter { it.isFile && it != file && previous.matches(it.name) }?.forEach { it.delete() }
    }

    suspend fun materialize(runtime: File): JSONObject {
        val destination = File(runtime, if (kind == "gecko") "gecko.wtr" else "engine.wtr")
        val hash = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            destination.outputStream().buffered().use { output ->
                val buffer = ByteArray(131072)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    hash.update(buffer, 0, count)
                    output.write(buffer, 0, count)
                }
            }
        }
        require(destination.length() == size && hash.digest().joinToString("") { "%02x".format(it) } == digest) {
            Strings.desktopCorrupt
        }
        return JSONObject().put("kind", kind).put("target", target.name)
            .put("digest", digest).put("bytes", size).put("expanded", expanded)
    }

    suspend fun acquire(client: Call.Factory, routes: List<HttpUrl>, progress: (TemplateProgress) -> Unit) {
        if (ready()) return
        val dir = requireNotNull(file.parentFile)
        check(dir.isDirectory || dir.mkdirs()) { Strings.desktopCacheError }
        val pending = partial
        if (acceptPartial(pending)) return
        if (pending.length() >= size) check(pending.delete()) { Strings.desktopCacheError }
        val label = when (kind) {
            "node" -> "Node.js"
            "python" -> "Python"
            "go" -> "Go"
            "godot" -> "Godot"
            "php" -> "PHP"
            "gecko" -> "Gecko"
            else -> kind
        }
        com.webtoapp.core.download.RuntimeDownloadConsent.requireDownload(label)
        try {
            var previous: TemplateProgress? = null
            ArtifactDownload.fetch(client, routes.map { it.toString() }, file, digest, size, partial = pending) {
                val state = TemplateProgress(routes[it.source].host, it.source + 1, routes.size,
                    (it.fraction * 99).toInt(), label)
                if (state != previous) progress(state)
                previous = state
            }
            previous?.let { progress(it.copy(percent = 100)) }
            clearStaleFiles()
        } catch (failure: IOException) {
            throw TemplateDownloadFailure(failure)
        }
    }
}
