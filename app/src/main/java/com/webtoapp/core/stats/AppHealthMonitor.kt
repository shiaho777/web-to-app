package com.webtoapp.core.stats

import com.webtoapp.core.host.ProjectCaTrust
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.data.dao.WebAppStartupCandidate
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.NetworkTrustConfig
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.UnknownHostException
import java.security.KeyStore
import java.security.cert.CertPathValidatorException
import java.security.cert.CertificateException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import javax.net.ssl.SSLPeerUnverifiedException

class AppHealthMonitor(
    private val repository: AppStatsRepository,
    private val loadDeviceStore: () -> KeyStore = ProjectCaTrust::openDeviceStore
) {
    companion object {
        private const val TAG = "AppHealthMonitor"

        private const val MAX_CONCURRENT_CHECKS = 5
        private const val SLOW_THRESHOLD_MS = 2000L
        private const val TIMEOUT_MS = 5000L

        internal fun canMonitor(type: AppType, url: String): Boolean =
            type == AppType.WEB && url.toHttpUrlOrNull() != null
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .callTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .connectTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    val allHealthRecords: Flow<List<AppHealthRecord>> = repository.getAllLatestHealthRecords()

    private val automatic = AutomaticHealthChecks(
        latest = { allHealthRecords.first() },
        check = { checkUrls(it) }
    )
    private val slots = Semaphore(MAX_CONCURRENT_CHECKS)

    internal suspend fun checkUrl(appId: Long, target: HealthTarget): AppHealthRecord? =
        slots.withPermit {
            withContext(Dispatchers.IO) {
                val settings = repository.healthSettings(appId, target) ?: return@withContext null
                val record = probe(appId, target.url, settings)
                ensureActive()
                if (repository.saveHealthRecord(record, target)) record else null
            }
        }

    private suspend fun probe(appId: Long, url: String, settings: HealthSettings): AppHealthRecord {
        fun offline(reason: String) = AppHealthRecord(
            appId = appId,
            url = url,
            status = HealthStatus.OFFLINE,
            responseTimeMs = -1,
            errorMessage = reason
        )

        val client = try {
            val trust = settings.apkExportConfig?.networkTrustConfig ?: NetworkTrustConfig()
            httpClient.newBuilder().apply {
                ProjectCaTrust.configure(this, trust, settings.webViewConfig.antiCapture, loadDeviceStore)
            }.build()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return offline("ca_config")
        }

        return try {
            val startTime = System.nanoTime()
            val request = Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36")
                .build()

            val headStatus = client.newCall(request).execute().use { it.code }
            val statusCode = if (headStatus == 405 || headStatus == 501) {
                currentCoroutineContext().ensureActive()
                client.newCall(request.newBuilder().get().build()).execute().use { it.code }
            } else headStatus
            currentCoroutineContext().ensureActive()
            val responseTime = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startTime)

            val status = when {
                statusCode in 200..399 && responseTime < SLOW_THRESHOLD_MS -> HealthStatus.ONLINE
                statusCode in 200..399 -> HealthStatus.SLOW
                else -> HealthStatus.OFFLINE
            }

            AppHealthRecord(
                appId = appId,
                url = url,
                status = status,
                responseTimeMs = responseTime,
                httpStatusCode = statusCode
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            offline(healthFailureCode(e))
        }
    }

    private fun healthFailureCode(error: Exception): String = when {
        error is InterruptedIOException -> "timeout"
        error is UnknownHostException -> "dns"
        error is ConnectException -> "connect"
        error is SSLPeerUnverifiedException -> "hostname"
        generateSequence<Throwable>(error) { it.cause }.any {
            it is CertificateException || it is CertPathValidatorException
        } -> "certificate"
        error is SSLException -> "tls"
        else -> "network"
    }

    private suspend fun automaticCheck(block: suspend () -> Long): Long {
        return try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            AppLogger.e(TAG, "Automatic health check failed", failure)
            AutomaticHealthChecks.INTERVAL_MS
        }
    }

    internal suspend fun checkHomeUrls(urls: Map<Long, HealthTarget>) {
        automaticCheck { automatic.run(urls) }
    }

    internal suspend fun checkUrls(urls: Map<Long, HealthTarget>, onChecked: (Long) -> Unit = {}) {
        if (urls.isEmpty()) return
        AppLogger.i(TAG, "开始批量健康检测: ${urls.size} 个应用")

        val iterator = urls.entries.iterator()
        coroutineScope {
            repeat(minOf(MAX_CONCURRENT_CHECKS, urls.size)) {
                launch(Dispatchers.IO) {
                    while (true) {
                        ensureActive()
                        val (id, target) = synchronized(iterator) {
                            if (iterator.hasNext()) iterator.next() else null
                        } ?: break
                        checkUrl(id, target)
                        onChecked(id)
                    }
                }
            }
        }

        repository.cleanupOldHealthRecords()
        AppLogger.i(TAG, "批量健康检测完成")
    }

    fun startMonitoring(appsFlow: Flow<List<WebAppStartupCandidate>>) {
        stopMonitoring()
        monitorJob = scope.launch {
            while (isActive) {
                val wait = automaticCheck {
                    val targets = appsFlow.first().filter { it.url.toHttpUrlOrNull() != null }
                        .associate { it.id to HealthTarget(it.url, it.updatedAt) }
                    automatic.run(targets)
                }
                delay(wait)
            }
        }
        AppLogger.i(TAG, "健康监控已启动")
    }

    fun stopMonitoring() {
        monitorJob?.cancel()
        monitorJob = null
    }

    fun destroy() {
        stopMonitoring()
        scope.cancel()
    }

    suspend fun getHealthSummary(appId: Long): AppHealthSummary? {
        val latest = repository.getLatestHealthRecord(appId).first() ?: return null
        val uptime = repository.getUptimePercent(appId)
        return AppHealthSummary(
            appId = appId,
            latestStatus = latest.status,
            latestResponseTimeMs = latest.responseTimeMs,
            lastCheckedAt = latest.checkedAt,
            uptimePercent = uptime
        )
    }
}
