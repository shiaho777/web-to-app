package com.webtoapp.core.desktopbuilder

import com.webtoapp.core.network.GitHubMirror
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import okhttp3.Response
import okio.ByteString.Companion.toByteString
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicInteger

internal class TemplateDownloadFailure(cause: IOException) : IOException(cause)

internal data class TemplateProgress(val host: String, val attempt: Int, val total: Int, val percent: Int, val component: String = "")

internal fun desktopAssetName(target: DesktopTarget, engine: String?) = when {
    engine == null -> "${target.name}.gz"
    engine.startsWith("llvm-") -> "$engine.wtr"
    else -> "${target.name}-$engine.wtr"
}

internal fun templateRoutes(release: String, target: DesktopTarget, preferChina: Boolean, engine: String? = null): List<HttpUrl> {
    val repo = "shiaho777/webtoapp-desktop-templates"
    val file = desktopAssetName(target, engine)
    val direct = "https://github.com/$repo/releases/download/$release/$file"
    val cdn = "https://cdn.jsdelivr.net/gh/$repo@$release/dist/$file"
    val mirror = "https://v6.gh-proxy.org/$direct"
    val alternate = GitHubMirror.CN_PROXIES.first().rewrite(direct)
    return (if (preferChina) listOf(mirror, cdn, direct, alternate) else listOf(direct, cdn, mirror, alternate))
        .filter { engine == null || it != cdn }
        .distinct().map { it.toHttpUrl() }
}

internal class TemplateDownloader(
    private val client: Call.Factory,
    private val firstByteMs: Long = 5000L,
    private val deadlineMs: Long = 45000L
) {
    suspend fun fetch(
        routes: List<HttpUrl>,
        size: Int,
        digest: String,
        progress: (TemplateProgress) -> Unit
    ): ByteArray {
        require(size in 1..32 * 1024 * 1024 && routes.isNotEmpty())
        var last: IOException? = null
        for ((index, url) in routes.withIndex()) {
            currentCoroutineContext().ensureActive()
            val state = TemplateProgress(url.host, index + 1, routes.size, 0)
            progress(state)
            try {
                val bytes = read(url, size) { progress(state.copy(percent = it)) }
                if (bytes.toByteString().sha256().hex() != digest) throw IOException("Template digest mismatch")
                currentCoroutineContext().ensureActive()
                progress(state.copy(percent = 100))
                return bytes
            } catch (failure: IOException) {
                currentCoroutineContext().ensureActive()
                last = failure
            }
        }
        throw TemplateDownloadFailure(checkNotNull(last))
    }

    private suspend fun read(url: HttpUrl, size: Int, progress: (Int) -> Unit): ByteArray {
        val request = Request.Builder().url(url).header("Accept-Encoding", "identity").build()
        val call = client.newCall(request)
        val first = CompletableDeferred<Unit>()
        val result = CompletableDeferred<ByteArray>()
        val received = AtomicInteger()
        val callback = object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                result.completeExceptionally(e)
                first.complete(Unit)
            }

            override fun onResponse(call: Call, response: Response) {
                try {
                    val bytes = response.use {
                        if (it.code != 200) throw IOException("HTTP ${it.code}")
                        val body = it.body ?: throw IOException("Empty template")
                        if (body.contentLength() !in listOf(-1L, size.toLong())) throw IOException("Wrong template length")
                        val input = body.byteStream()
                        val buffer = ByteArray(size)
                        var count = 0
                        while (count < size) {
                            val n = input.read(buffer, count, size - count)
                            if (n < 0) throw IOException("Truncated template")
                            count += n
                            received.set(count)
                            first.complete(Unit)
                        }
                        if (input.read() != -1) throw IOException("Oversized template")
                        buffer
                    }
                    result.complete(bytes)
                } catch (failure: IOException) {
                    onFailure(call, failure)
                }
            }
        }
        try {
            call.enqueue(callback)
            return withTimeoutOrNull(deadlineMs) {
                withTimeoutOrNull(firstByteMs) { first.await() }
                    ?: throw SocketTimeoutException("No template data from ${url.host}")
                while (!result.isCompleted) {
                    progress((received.get().toLong() * 100 / size).toInt().coerceAtMost(99))
                    withTimeoutOrNull(150) { result.join() }
                }
                result.await()
            } ?: throw SocketTimeoutException("Template timeout on ${url.host}")
        } finally {
            if (!result.isCompleted) call.cancel()
        }
    }
}
