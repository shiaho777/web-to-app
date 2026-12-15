package com.webtoapp.core.stats

import android.content.Context
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.data.dao.WebAppStartupCandidate
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.WebApp
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.withPermit
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class AppHealthMonitor(
    private val context: Context,
    private val repository: AppStatsRepository
) {
    companion object {
        private const val TAG = "AppHealthMonitor"

        private const val MAX_CONCURRENT_CHECKS = 5
        private const val SLOW_THRESHOLD_MS = 2000L
        private const val TIMEOUT_MS = 5000L

        internal fun canMonitor(type: AppType, url: String): Boolean =
            type == AppType.WEB && url.toHttpUrlOrNull() != null

        @Volatile
        private var INSTANCE: AppHealthMonitor? = null

        fun getInstance(context: Context, repository: AppStatsRepository): AppHealthMonitor {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AppHealthMonitor(context.applicationContext, repository).also { INSTANCE = it }
            }
        }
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
        check = { urls -> checkUrls(urls.filterValues { it.toHttpUrlOrNull() != null }) }
    )
    private val slots = kotlinx.coroutines.sync.Semaphore(MAX_CONCURRENT_CHECKS)

    suspend fun checkUrl(appId: Long, url: String): AppHealthRecord {
        return withContext(Dispatchers.IO) {
            val record = try {
                val startTime = System.nanoTime()
                val request = Request.Builder()
                    .url(url)
                    .head()
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36")
                    .build()

                val headStatus = httpClient.newCall(request).execute().use { it.code }
                val statusCode = if (headStatus == 405 || headStatus == 501) {
                    ensureActive()
                    httpClient.newCall(request.newBuilder().get().build()).execute().use { it.code }
                } else headStatus
                ensureActive()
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
                ensureActive()
                AppHealthRecord(
                    appId = appId,
                    url = url,
                    status = HealthStatus.OFFLINE,
                    responseTimeMs = -1,
                    errorMessage = if (e is java.io.InterruptedIOException) "timeout" else e.javaClass.simpleName
                )
            }
            repository.saveHealthRecord(record)
            record
        }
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

    suspend fun checkApps(apps: List<WebApp>) {
        checkUrls(apps.filter { canMonitor(it.appType, it.url) }
            .associate { it.id to it.url })
    }

    internal suspend fun checkHomeUrls(urls: Map<Long, String>) {
        automaticCheck { automatic.run(urls) }
    }

    internal suspend fun checkUrls(urls: Map<Long, String>, onChecked: (Long) -> Unit = {}) {
        if (urls.isEmpty()) return
        AppLogger.i(TAG, "开始批量健康检测: ${urls.size} 个应用")

        val iterator = urls.entries.iterator()
        coroutineScope {
            repeat(minOf(MAX_CONCURRENT_CHECKS, urls.size)) {
                launch(Dispatchers.IO) {
                    while (true) {
                        ensureActive()
                        val (id, url) = synchronized(iterator) {
                            if (iterator.hasNext()) iterator.next() else null
                        } ?: break
                        slots.withPermit { checkUrl(id, url) }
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
                    automatic.run(appsFlow.first().associate { it.id to it.url })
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
        scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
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
