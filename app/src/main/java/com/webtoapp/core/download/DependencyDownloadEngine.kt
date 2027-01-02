package com.webtoapp.core.download

import android.content.Context
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import com.webtoapp.core.network.NetworkModule
import okhttp3.OkHttpClient
import okhttp3.Call
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

typealias TaskId = String

object DependencyDownloadEngine {

    private const val TAG = "DependencyDownloadEngine"

    private const val SPEED_WINDOW_MS = 3000L

    private const val THROTTLE_MS = 500L

    private const val PAUSE_CHECK_MS = 200L

    private const val SLOW_THRESHOLD_BYTES_PER_SEC = 64L * 1024
    private const val SLOW_GRACE_MS = 15_000L
    private const val SLOW_MIN_TOTAL_BYTES = 2L * 1024 * 1024
    private const val SLOW_POLL_MS = 2_000L

    private const val STALL_TIMEOUT_MS = 30_000L

    enum class Outcome { SUCCESS, FAILED, SOURCE_REJECTED, SLOW, CORRUPT, CANCELLED }

    internal class Transfer {
        val cancelled = AtomicBoolean(false)
        val call = AtomicReference<Call?>()
    }

    private val activeTransfer = AtomicReference<Transfer?>()

    val DEFAULT_TASK: TaskId = "__default__"

    sealed class State {
        object Idle : State()

        data class Downloading(

            val url: String,

            val displayName: String,

            val fileName: String,

            val bytesDownloaded: Long,

            val totalBytes: Long,

            val progress: Float,

            val speedBytesPerSec: Long,

            val etaSeconds: Long,

            val startTimeMillis: Long,

            val isPaused: Boolean
        ) : State()

        data class Extracting(val displayName: String) : State()
        data class Verifying(val displayName: String) : State()
        object Complete : State()
        data class Error(val message: String, val retryable: Boolean = true) : State()

        data class Paused(
            val url: String,
            val displayName: String,
            val fileName: String,
            val bytesDownloaded: Long,
            val totalBytes: Long,
            val progress: Float,
            val startTimeMillis: Long
        ) : State()
    }

    private val _states = MutableStateFlow<Map<TaskId, State>>(emptyMap())
    val states: StateFlow<Map<TaskId, State>> = _states.asStateFlow()

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state

    fun stateFor(taskId: TaskId): State = _states.value[taskId] ?: State.Idle

    fun publishState(newState: State, taskId: TaskId = DEFAULT_TASK) {
        emit(taskId, newState)
    }

    private fun emit(taskId: TaskId, newState: State) {
        _states.value = _states.value + (taskId to newState)
        if (taskId == DEFAULT_TASK) {
            _state.value = newState
        }
    }

    private val _paused = AtomicBoolean(false)
    private val downloadMutex = Mutex()

    val isActive: Boolean get() = _state.value is State.Downloading || _state.value is State.Paused

    private const val USER_AGENT = "WebToApp/1.0 (Android; DependencyDownloadEngine)"

    private val httpClient: OkHttpClient by lazy {
        NetworkModule.downloadClient.newBuilder()
            .addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .header("User-Agent", USER_AGENT)
                        .build()
                )
            }
            .build()
    }

    private class SpeedTracker {
        private val samples = java.util.concurrent.ConcurrentLinkedDeque<Pair<Long, Long>>()

        fun recordSample(totalDownloaded: Long) {
            val now = System.currentTimeMillis()
            samples.addLast(now to totalDownloaded)
            while (true) {
                val head = samples.peekFirst() ?: break
                if (now - head.first > SPEED_WINDOW_MS) samples.pollFirst() else break
            }
        }

        fun calculateSpeed(): Long {
            val first = samples.peekFirst() ?: return 0L
            val last = samples.peekLast() ?: return 0L
            val timeDelta = last.first - first.first
            if (timeDelta <= 0) return 0L
            val bytesDelta = last.second - first.second
            return (bytesDelta * 1000 / timeDelta).coerceAtLeast(0)
        }

    }

    private fun calculateEta(remaining: Long, speed: Long): Long {
        if (speed <= 0 || remaining <= 0) return -1
        return remaining / speed
    }

    fun pause(taskId: TaskId = DEFAULT_TASK) {
        val dl = stateFor(taskId) as? State.Downloading ?: return
        _paused.set(true)
        emit(taskId, State.Paused(
            url = dl.url,
            displayName = dl.displayName,
            fileName = dl.fileName,
            bytesDownloaded = dl.bytesDownloaded,
            totalBytes = dl.totalBytes,
            progress = dl.progress,
            startTimeMillis = dl.startTimeMillis
        ))
        AppLogger.i(TAG, "下载已暂停 [task=$taskId]: ${dl.displayName}")
    }

    fun resume(taskId: TaskId = DEFAULT_TASK) {
        _paused.set(false)
        AppLogger.i(TAG, "下载已继续 [task=$taskId]")
    }

    fun reset(taskId: TaskId = DEFAULT_TASK) {
        _paused.set(false)
        emit(taskId, State.Idle)
    }

    fun cancel(taskId: TaskId = DEFAULT_TASK) {
        activeTransfer.get()?.let {
            it.cancelled.set(true)
            it.call.get()?.cancel()
        }
        _paused.set(false)
        emit(taskId, State.Idle)
        _states.value = _states.value - taskId
        AppLogger.i(TAG, "下载已取消 [task=$taskId]")
    }

    internal suspend fun downloadFileEx(
        url: String,
        destFile: File,
        displayName: String,
        context: Context? = null,
        taskId: TaskId = DEFAULT_TASK,
        expectedSha256: String? = null,
        switchWhenSlow: Boolean = false,
        client: OkHttpClient = httpClient,
        transfer: Transfer = Transfer(),
    ): Outcome = withContext(Dispatchers.IO) {
        downloadMutex.withLock {
            if (transfer.cancelled.get()) return@withLock Outcome.CANCELLED
            activeTransfer.set(transfer)
            val activeCall = transfer.call
            val fileName = url.substringAfterLast("/")
            val tempFile = File(destFile.parentFile, "${destFile.name}.tmp")
            val startTime = System.currentTimeMillis()
            val speedTracker = SpeedTracker()
            val totalHint = java.util.concurrent.atomic.AtomicLong(-1L)
            val slowAbort = java.util.concurrent.atomic.AtomicBoolean(false)
            val watchdogDone = java.util.concurrent.atomic.AtomicBoolean(false)
            val lastProgressAt = java.util.concurrent.atomic.AtomicLong(startTime)

            _paused.set(false)

            try {

                val watchdog = Thread {
                    try {
                        while (!watchdogDone.get()) {
                            Thread.sleep(SLOW_POLL_MS)
                            if (watchdogDone.get() || _paused.get() || transfer.cancelled.get()) continue
                            val now = System.currentTimeMillis()
                            if (now - lastProgressAt.get() > STALL_TIMEOUT_MS) {
                                slowAbort.set(true)
                                AppLogger.w(
                                    TAG,
                                    "$displayName 源 ${(now - lastProgressAt.get()) / 1000}s 无数据，放弃该源 [task=$taskId]"
                                )
                                activeCall.get()?.cancel()
                                break
                            }
                            if (!switchWhenSlow) continue
                            val total = totalHint.get()
                            if (total in 1 until SLOW_MIN_TOTAL_BYTES) continue
                            val elapsed = now - startTime
                            val speed = speedTracker.calculateSpeed()
                            if (elapsed > SLOW_GRACE_MS &&
                                speed < SLOW_THRESHOLD_BYTES_PER_SEC
                            ) {
                                slowAbort.set(true)
                                AppLogger.w(
                                    TAG,
                                    "$displayName 源速度 ${formatSpeed(speed)} 持续低于 ${formatSpeed(SLOW_THRESHOLD_BYTES_PER_SEC)}，放弃该源 [task=$taskId]"
                                )
                                activeCall.get()?.cancel()
                                break
                            }
                        }
                    } catch (_: InterruptedException) {
                    }
                }.apply { isDaemon = true; name = "wta-dl-watchdog"; start() }

                try {
                    var lastThrottleTime = 0L
                    ArtifactDownload.fetch(
                        client, listOf(url), destFile, expectedSha256, partial = tempFile, attempts = 1,
                        onCall = { activeCall.set(it) },
                        checkActive = {
                            while (_paused.get() && !transfer.cancelled.get()) {
                                lastProgressAt.set(System.currentTimeMillis())
                                delay(PAUSE_CHECK_MS)
                            }
                            if (transfer.cancelled.get()) throw kotlinx.coroutines.CancellationException()
                            if (slowAbort.get()) throw IOException("Slow source")
                        },
                        verifying = { emit(taskId, State.Verifying(displayName)) }
                    ) {
                        val now = System.currentTimeMillis()
                        totalHint.set(it.total)
                        speedTracker.recordSample(it.received)
                        lastProgressAt.set(now)
                        if (now - lastThrottleTime >= THROTTLE_MS || it.received == it.total) {
                            lastThrottleTime = now
                            val speed = speedTracker.calculateSpeed()
                            emit(taskId, State.Downloading(
                                url, displayName, fileName, it.received, it.total, it.fraction,
                                speed, calculateEta(it.total - it.received, speed), startTime, false
                            ))
                        }
                    }
                    Outcome.SUCCESS
                } finally {
                    activeCall.set(null)
                    watchdogDone.set(true)
                    watchdog.interrupt()
                }

            } catch (e: kotlinx.coroutines.CancellationException) {
                AppLogger.i(TAG, "$displayName 被取消,保留临时文件以便断点续传 [task=$taskId]")
                _states.value = _states.value - taskId
                coroutineContext.ensureActive()
                if (!transfer.cancelled.get()) throw e
                Outcome.CANCELLED
            } catch (e: Exception) {
                coroutineContext.ensureActive()
                if (transfer.cancelled.get()) {
                    Outcome.CANCELLED
                } else if (e is ArtifactDownload.Corrupt) {
                    Outcome.CORRUPT
                } else if (e is ArtifactDownload.HttpFailure && e.permanent) {
                    if (!switchWhenSlow) emit(taskId, State.Error(e.message.orEmpty()))
                    Outcome.SOURCE_REJECTED
                } else if (slowAbort.get()) {
                    AppLogger.w(TAG, "$displayName 源过慢已中断，交由调用方切换源 [task=$taskId]")
                    Outcome.SLOW
                } else {
                    AppLogger.e(TAG, "下载 $displayName 失败 [task=$taskId]", e)
                    emit(taskId, State.Error(Strings.downloadNameFailed.replaceFirst("%s", displayName).replaceFirst("%s", e.message ?: "")))
                    Outcome.FAILED
                }
            }
        }
    }

    suspend fun downloadFileWithFallback(
        urls: List<String>,
        destFile: File,
        displayName: String,
        context: Context? = null,
        maxRetryPerUrl: Int = 2,
        retryDelayMs: Long = 2_000L,
        expectedSha256For: ((url: String) -> String?)? = null,
        fetch: (suspend (url: String, sourceName: String) -> Outcome)? = null,
    ): Boolean {
        val transfer = Transfer()
        if (urls.isNotEmpty() && !RuntimeDownloadConsent.allowed(displayName)) {
            publishState(State.Idle)
            return false
        }
        fun discardUnverifiedPartial(url: String) {
            if (expectedSha256For?.invoke(url) == null) {
                File(destFile.parentFile, "${destFile.name}.tmp").delete()
                File(destFile.parentFile, "${destFile.name}.tmp.resume").delete()
            }
        }
        for ((urlIndex, url) in urls.withIndex()) {
            val hasMoreSources = urlIndex < urls.lastIndex
            val sourceName = if (urls.size > 1) {
                String.format(Strings.pyDownloadSourceLabel, displayName, urlIndex + 1, urls.size)
            } else displayName
            AppLogger.i(TAG, "Attempting to download $sourceName")

            var attempt = 0
            while (true) {
                if (transfer.cancelled.get()) return false
                val lastOutcome = fetch?.invoke(url, sourceName) ?: downloadFileEx(
                    url, destFile, sourceName, context,
                    expectedSha256 = expectedSha256For?.invoke(url),
                    switchWhenSlow = hasMoreSources,
                    transfer = transfer
                )
                if (transfer.cancelled.get() || lastOutcome == Outcome.CANCELLED) return false
                if (lastOutcome == Outcome.SUCCESS) return true

                if (lastOutcome == Outcome.SOURCE_REJECTED) {
                    if (hasMoreSources) {
                        discardUnverifiedPartial(url)
                        AppLogger.i(TAG, "$sourceName rejected the request, switching to next source")
                        publishState(State.Idle)
                    }
                    break
                }

                if (lastOutcome == Outcome.CORRUPT) {
                    File(destFile.parentFile, "${destFile.name}.tmp").delete()
                    if (hasMoreSources) {
                        AppLogger.w(TAG, "$sourceName 内容校验失败，切换下一源")
                        publishState(State.Idle)
                        break
                    }
                    emit(DEFAULT_TASK, State.Error(
                        Strings.downloadIntegrityFailed.replaceFirst("%s", displayName)
                    ))
                    return false
                }

                if (lastOutcome == Outcome.SLOW) {
                    if (hasMoreSources) {
                        AppLogger.i(TAG, "$sourceName 过慢，切换下一源（保留断点）")
                        break
                    }
                    if (++attempt >= maxRetryPerUrl) {
                        emit(DEFAULT_TASK, State.Error(
                            Strings.downloadNameFailed
                                .replaceFirst("%s", displayName)
                                .replaceFirst("%s", Strings.loadingTimeout)
                        ))
                        return false
                    }
                    AppLogger.i(TAG, "$sourceName 过慢，保留断点重试 ($attempt/$maxRetryPerUrl)")
                    continue
                }

                if (++attempt < maxRetryPerUrl) {
                    AppLogger.i(TAG, "$sourceName download failed, retrying in ${retryDelayMs / 1000}s ($attempt/$maxRetryPerUrl)")
                    delay(retryDelayMs)
                    if (transfer.cancelled.get()) return false
                    publishState(State.Idle)
                } else {
                    if (hasMoreSources) {
                        discardUnverifiedPartial(url)
                        AppLogger.i(TAG, "$sourceName failed, switching to next source...")
                        publishState(State.Idle)
                    }
                    break
                }
            }
        }
        return false
    }

    internal fun sha256Of(file: File): String? = try {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    } catch (_: Exception) {
        null
    }


    fun formatSpeed(bytesPerSec: Long): String {
        return when {
            bytesPerSec < 1024 -> "$bytesPerSec B/s"
            bytesPerSec < 1024 * 1024 -> "${bytesPerSec / 1024} KB/s"
            else -> String.format(java.util.Locale.getDefault(), "%.1f MB/s", bytesPerSec / (1024.0 * 1024.0))
        }
    }

    fun formatSize(bytes: Long): String {
        return when {
            bytes < 0 -> Strings.sizeUnknown
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> "${bytes / 1024} KB"
            bytes < 1024L * 1024 * 1024 -> String.format(java.util.Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0))
            else -> String.format(java.util.Locale.getDefault(), "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }

    fun formatEta(seconds: Long): String {
        if (seconds < 0) return "--:--"
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (h > 0) {
            String.format(java.util.Locale.getDefault(), "%d:%02d:%02d", h, m, s)
        } else {
            String.format(java.util.Locale.getDefault(), "%d:%02d", m, s)
        }
    }

    fun formatTime(millis: Long): String {
        val sdf = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault())
        return sdf.format(java.util.Date(millis))
    }
}
