package com.webtoapp.core.network

import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.network.GitHubMirror.MirrorChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Request
import java.util.concurrent.TimeUnit

object CnMirrorProbe {

    private const val TAG = "CnMirrorProbe"
    private const val CACHE_TTL_MS = 30L * 60 * 1000

    private const val ACCEPTABLE_LATENCY_MS = 1000L

    private const val PROBE_TARGET =
        "https://github.com/git-lfs/git-lfs/releases/download/v3.7.0/git-lfs-linux-amd64-v3.7.0.tar.gz"

    private const val PROBE_RANGE_BYTES = 1024
    private const val PROBE_TIMEOUT_MS = 2500L
    private const val PROBE_BUDGET_MS = 4000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    @Volatile
    private var cachedOrder: List<MirrorChannel> = emptyList()

    @Volatile
    private var cachedAt: Long = 0L

    private val probeClient by lazy {
        NetworkModule.customClient {
            connectTimeout(PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            readTimeout(PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            writeTimeout(PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            retryOnConnectionFailure(false)
        }
    }

    fun peekChannels(): List<MirrorChannel> {
        val now = System.currentTimeMillis()
        if (cachedOrder.isNotEmpty() && (now - cachedAt) < CACHE_TTL_MS) {
            return mergeNewChannels(cachedOrder)
        }
        scope.launch { runCatching { probe() }.onFailure { AppLogger.w(TAG, "Mirror probe failed: $it") } }
        return mergeNewChannels(cachedOrder)
    }

    private suspend fun probe() {
        mutex.withLock {
            val now = System.currentTimeMillis()
            if (cachedOrder.isNotEmpty() && (now - cachedAt) < CACHE_TTL_MS) {
                return
            }
            val channels = GitHubMirror.ALL_CHANNELS
            val started = System.currentTimeMillis()
            val results = coroutineScope {
                channels.map { channel ->
                    async { channel to measureLatency(channel) }
                }.awaitAll()
            }
            val usable = results
                .filter { (_, latency) -> latency in 1..ACCEPTABLE_LATENCY_MS }
                .sortedBy { (_, latency) -> latency }
                .map { (channel, _) -> channel }

            val report = results.joinToString(", ") { (channel, latency) ->
                "${channel.id}=${if (latency < 0) "dead" else "${latency}ms"}"
            }
            AppLogger.i(TAG, "Probe round took ${System.currentTimeMillis() - started}ms — $report")

            if (usable.isEmpty()) {
                AppLogger.w(TAG, "No channel answered within ${ACCEPTABLE_LATENCY_MS}ms; using declaration order")
                return
            }
            cachedOrder = usable
            cachedAt = System.currentTimeMillis()
            AppLogger.i(TAG, "Usable channels: ${usable.joinToString(" > ") { it.id }}")
        }
    }

    private fun mergeNewChannels(order: List<MirrorChannel>): List<MirrorChannel> {
        if (order.isEmpty()) return GitHubMirror.ALL_CHANNELS
        val extras = GitHubMirror.ALL_CHANNELS.filter { it !in order }
        return if (extras.isEmpty()) order else order + extras
    }

    private fun measureLatency(channel: MirrorChannel): Long {
        val url = channel.rewrite(PROBE_TARGET)
        return try {
            val req = Request.Builder()
                .url(url)
                .header("Range", "bytes=0-${PROBE_RANGE_BYTES - 1}")
                .build()
            val start = System.nanoTime()
            probeClient.newCall(req).execute().use { resp ->
                if (resp.code !in 200..399) return -1
                val body = resp.body ?: return -1
                body.byteStream().use { input ->
                    var read = 0
                    val buffer = ByteArray(PROBE_RANGE_BYTES)
                    while (read < PROBE_RANGE_BYTES) {
                        val n = input.read(buffer, read, PROBE_RANGE_BYTES - read)
                        if (n == -1) break
                        read += n
                    }
                    if (read < PROBE_RANGE_BYTES) return -1
                }
                val elapsedMs = (System.nanoTime() - start) / 1_000_000
                if (elapsedMs > PROBE_BUDGET_MS) -1 else elapsedMs
            }
        } catch (_: Exception) {
            -1
        }
    }
}
