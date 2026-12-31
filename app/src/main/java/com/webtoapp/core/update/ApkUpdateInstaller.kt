package com.webtoapp.core.update

import com.webtoapp.core.download.ArtifactDownload
import android.os.SystemClock
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.network.NetworkModule
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(
        val downloadedBytes: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long
    ) : UpdateDownloadState
    data object Verifying : UpdateDownloadState
    data class Done(val file: File) : UpdateDownloadState
    data class Failed(val message: String) : UpdateDownloadState
}

object ApkUpdateInstaller {

    private const val TAG = "ApkUpdateInstaller"

    const val UPDATE_APK_DIR = "update_apks"

    private const val MIN_ROUTE_SPEED_BPS = 64L * 1024
    private const val STALL_GRACE_MS = 10_000L
    private const val ROUTE_WARMUP_MS = 8_000L

    private const val ROUTE_READ_TIMEOUT_MS = 30_000L

    private class RouteStallException(val speedBps: Long) :
        IOException("route too slow (${speedBps / 1024} KB/s)")

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var activeJob: Job? = null

    private fun targetDir(context: android.content.Context): File {
        val base = context.getExternalFilesDir(null)
            ?: File(context.filesDir, "external").apply { mkdirs() }
        return File(base, UPDATE_APK_DIR).apply { mkdirs() }
    }

    fun download(
        context: android.content.Context,
        url: String,
        version: String,
        expectedSha256: String? = null,
        onState: (UpdateDownloadState) -> Unit
    ): Job {
        activeJob?.cancel()
        val appContext = context.applicationContext
        val job = scope.launch {
            try {
                val target = File(targetDir(appContext), "web-to-app-$version.apk")
                downloadToFile(url, target, expectedSha256, NetworkModule.downloadClient, onState)
                ensureActive()
                onState(UpdateDownloadState.Done(target))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.e(TAG, "Update download failed", e)
                onState(UpdateDownloadState.Failed(e.message ?: e.javaClass.simpleName))
            }
        }
        activeJob = job
        return job
    }

    internal suspend fun downloadToFile(
        url: String,
        target: File,
        expectedSha256: String?,
        client: OkHttpClient,
        onState: (UpdateDownloadState) -> Unit
    ) {
        val routes = requireNotNull(UpdateRoutes.apk(url)) { "Invalid APK download URL" }
        routes.fetch { candidate, isMirror ->
            val downloadClient = client.newBuilder()
                .readTimeout(ROUTE_READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                .connectTimeout(6, TimeUnit.SECONDS)
                .followRedirects(!isMirror)
                .build()
            onState(UpdateDownloadState.Downloading(0L, -1L, 0L))
            var started = SystemClock.elapsedRealtime()
            var window = started
            var previous = 0L
            var slowSince: Long? = null
            ArtifactDownload.fetch(
                downloadClient, listOf(candidate), target, expectedSha256, attempts = 1,
                verifying = { onState(UpdateDownloadState.Verifying) },
                validate = { file ->
                    expectedSha256 != null || java.util.zip.ZipFile(file).use { it.getEntry("AndroidManifest.xml") != null }
                }
            ) {
                val now = SystemClock.elapsedRealtime()
                val elapsed = now - window
                if (it.speed == 0L && it.received != it.total) {
                    started = now
                    window = now
                    previous = it.received
                    slowSince = null
                } else if (elapsed >= 1000L || it.received == it.total) {
                    val speed = (it.received - previous) * 1000L / elapsed.coerceAtLeast(1)
                    onState(UpdateDownloadState.Downloading(it.received, it.total, speed))
                    window = now
                    previous = it.received
                    if (!isMirror && it.received != it.total && now - started > ROUTE_WARMUP_MS) {
                        if (speed < MIN_ROUTE_SPEED_BPS) {
                            val since = slowSince ?: now
                            slowSince = since
                            if (now - since >= STALL_GRACE_MS) throw RouteStallException(speed)
                        } else {
                            slowSince = null
                        }
                    }
                }
            }
        }
    }

    fun cancel() {
        activeJob?.cancel()
        activeJob = null
    }
}
