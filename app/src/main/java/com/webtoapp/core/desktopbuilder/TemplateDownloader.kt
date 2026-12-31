package com.webtoapp.core.desktopbuilder

import com.webtoapp.core.download.ArtifactDownload
import com.webtoapp.core.network.GitHubMirror
import java.io.File
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.io.IOException
import java.net.SocketTimeoutException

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
    private val deadlineMs: Long = 45000L,
    private val cache: File? = null
) {
    suspend fun fetch(
        routes: List<HttpUrl>,
        size: Int,
        digest: String,
        progress: (TemplateProgress) -> Unit
    ): ByteArray {
        require(size in 1..32 * 1024 * 1024 && routes.isNotEmpty())
        require(digest.matches(Regex("[a-f0-9]{64}")))
        val target = cache?.let { File(it, "$digest.gz") } ?: File.createTempFile("launcher-", ".gz")
        var last: IOException? = null
        try {
            for ((index, url) in routes.withIndex()) {
                currentCoroutineContext().ensureActive()
                val state = TemplateProgress(url.host, index + 1, routes.size, 0)
                progress(state)
                try {
                    withTimeoutOrNull(deadlineMs) {
                        coroutineScope {
                            var timer: kotlinx.coroutines.Job? = null
                            var previous = -1
                            try {
                                ArtifactDownload.fetch(client, listOf(url.toString()), target, digest, size.toLong(),
                                    attempts = if (routes.size == 1) 3 else 1,
                                    onCall = { call ->
                                        timer?.cancel()
                                        timer = launch {
                                            delay(firstByteMs)
                                            call.cancel()
                                        }
                                    }
                                ) {
                                    if (it.speed > 0) timer?.cancel()
                                    val percent = (it.fraction * 99).toInt()
                                    if (percent != previous) progress(state.copy(percent = percent))
                                    previous = percent
                                }
                            } finally {
                                timer?.cancel()
                            }
                        }
                    } ?: throw SocketTimeoutException("Template timeout on ${url.host}")
                    currentCoroutineContext().ensureActive()
                    progress(state.copy(percent = 100))
                    return target.readBytes()
                } catch (failure: IOException) {
                    currentCoroutineContext().ensureActive()
                    last = failure
                }
            }
            throw TemplateDownloadFailure(checkNotNull(last))
        } finally {
            target.delete()
            if (cache == null) {
                File(target.path + ".part").delete()
                File(target.path + ".part.resume").delete()
            }
        }
    }
}
