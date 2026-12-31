package com.webtoapp.core.desktopbuilder

import android.system.Os
import com.webtoapp.core.apkbuilder.BuildFileDigests
import com.webtoapp.core.i18n.Strings
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.Request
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
        val previous = Regex("[a-f0-9]{64}(?:[.]part)?")
        file.parentFile?.listFiles()?.filter { it.isFile && it != file && previous.matches(it.name) }?.forEach { it.delete() }
        return true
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
        var last: IOException? = null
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
        for ((index, url) in routes.withIndex()) {
            currentCoroutineContext().ensureActive()
            val offset = pending.length()
            val state = TemplateProgress(url.host, index + 1, routes.size, (offset * 99 / size).toInt(), label)
            progress(state)
            try {
                var restarted = false
                var segments = 0
                while (true) {
                    if (++segments > 512) throw IOException("Too many runtime segments")
                    try {
                        transfer(client, url, pending) { progress(state.copy(percent = it)) }
                    } catch (error: InvalidRange) {
                        if (restarted || pending.length() == 0L) throw error
                        check(pending.delete()) { Strings.desktopCacheError }
                        restarted = true
                        continue
                    }
                    currentCoroutineContext().ensureActive()
                    if (pending.length() < size) continue
                    if (acceptPartial(pending)) break
                    check(pending.delete()) { Strings.desktopCacheError }
                    if (restarted || offset == 0L) throw IOException("Unexpected runtime digest")
                    restarted = true
                }
                progress(state.copy(percent = 100))
                return
            } catch (failure: IOException) {
                currentCoroutineContext().ensureActive()
                if (acceptPartial(pending)) {
                    progress(state.copy(percent = 100))
                    return
                }
                last = failure
            }
        }
        throw TemplateDownloadFailure(last ?: IOException("Runtime unavailable"))
    }

    private class InvalidRange : IOException("Invalid runtime range")

    private suspend fun transfer(
        client: Call.Factory,
        url: HttpUrl,
        pending: File,
        progress: (Int) -> Unit
    ): Unit = coroutineScope {
        val offset = pending.length()
        val request = Request.Builder().url(url).header("Accept-Encoding", "identity")
        if (offset > 0) request.header("Range", "bytes=$offset-")
        val call = client.newCall(request.build())
        call.timeout().timeout(15, TimeUnit.MINUTES)
        val operation = async(Dispatchers.IO) {
            call.execute().use { response ->
                val append = response.code == 206
                val end = if (append) {
                    val range = Regex("bytes ([0-9]+)-([0-9]+)/([0-9]+)").matchEntire(response.header("Content-Range").orEmpty())
                        ?: throw InvalidRange()
                    val last = range.groupValues[2].toLongOrNull() ?: throw InvalidRange()
                    if (range.groupValues[1].toLongOrNull() != offset || range.groupValues[3].toLongOrNull() != size ||
                        last !in offset until size) throw InvalidRange()
                    last + 1
                } else size
                if (response.code == 416) throw InvalidRange()
                if (!append && response.code != 200) throw IOException("Runtime HTTP ${response.code}")
                val body = response.body ?: throw IOException("Missing runtime")
                var count = if (append) offset else 0L
                if (body.contentLength() !in listOf(-1L, end - count)) throw IOException("Wrong runtime length")
                val stream = body.byteStream()
                val buffer = ByteArray(131072)
                var percent = -1
                java.io.FileOutputStream(pending, append).buffered().use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = stream.read(buffer)
                        if (n < 0) break
                        count += n
                        if (count > end) throw IOException("Oversized runtime")
                        output.write(buffer, 0, n)
                        val next = (count * 99 / size).toInt()
                        if (percent != next) {
                            percent = next
                            progress(next)
                        }
                    }
                }
                if (count != end) throw IOException("Incomplete runtime")
            }
        }
        try {
            operation.await()
        } finally {
            call.cancel()
        }
    }
}
