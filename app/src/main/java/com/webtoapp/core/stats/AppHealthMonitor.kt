package com.webtoapp.core.stats

import com.webtoapp.core.errorpage.HttpErrorPolicy
import com.webtoapp.core.errorpage.HttpErrorPolicy.LuCiLogin
import com.webtoapp.core.host.ProjectCaTrust
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.data.dao.WebAppStartupCandidate
import com.webtoapp.data.model.NetworkTrustConfig
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.UnknownHostException
import java.security.KeyStore
import java.security.cert.CertPathValidatorException
import java.security.cert.CertificateException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import javax.net.ssl.SSLPeerUnverifiedException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@OptIn(ExperimentalCoroutinesApi::class)
class AppHealthMonitor(
    private val repository: AppStatsRepository,
    projects: Flow<List<WebAppStartupCandidate>>,
    autoHealthChecks: Flow<Boolean>,
    hostUpdatedAt: Long = 0L,
    private val loadDeviceStore: () -> KeyStore = ProjectCaTrust::openDeviceStore
) {
    companion object {
        private const val TAG = "AppHealthMonitor"

        private const val MAX_CONCURRENT_CHECKS = 5
        private const val SLOW_THRESHOLD_MS = 2000L
        private const val TIMEOUT_MS = 5000L

        private fun Response.isBasicChallenge() = code == 401 && challenges().any {
            it.scheme.equals("Basic", ignoreCase = true)
        }

        private fun Response.luciLogin() = HttpErrorPolicy.luciLogin(
            code, request.url.encodedPath, header("Content-Type"), header("X-LuCI-Login-Required")
        )

        private fun Response.needsGet() = code == 405 || code == 501 ||
            (luciLogin() == LuCiLogin.MISSING_CONTENT_TYPE && !isBasicChallenge())

        internal fun healthStatus(response: Response, responseTimeMs: Long): HealthStatus {
            val reachable = response.code in 200..399 || response.isBasicChallenge() ||
                response.luciLogin() == LuCiLogin.IDENTIFIED
            return when {
                !reachable -> HealthStatus.OFFLINE
                responseTimeMs >= SLOW_THRESHOLD_MS -> HealthStatus.SLOW
                else -> HealthStatus.ONLINE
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

    internal val targets = projects.map { it.healthTargets() }.distinctUntilChanged().flowOn(Dispatchers.Default)
    private val allHealthRecords = repository.getAllLatestHealthRecords()
    internal val sites = combine(targets, allHealthRecords, ::healthSites).flowOn(Dispatchers.Default)

    private val automaticEnabled = autoHealthChecks.distinctUntilChanged()
    internal val homeSites = automaticEnabled.flatMapLatest { enabled ->
        if (enabled) sites else flowOf(emptyList())
    }

    private val automatic = AutomaticHealthChecks(
        latest = { allHealthRecords.first() },
        check = { checkUrls(it) },
        hostUpdatedAt = hostUpdatedAt
    )
    private val slots = Semaphore(MAX_CONCURRENT_CHECKS)

    internal suspend fun checkUrl(key: HealthKey, target: HealthTarget): AppHealthRecord? =
        slots.withPermit {
            withContext(Dispatchers.IO) {
                val settings = repository.healthSettings(key.appId, target) ?: return@withContext null
                val record = probe(key, target, settings)
                ensureActive()
                if (repository.saveHealthRecord(record, target)) record else null
            }
        }

    private suspend fun Call.awaitHeaders(): Response = suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                continuation.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                val headers = response.use { it.newBuilder().body(null).build() }
                continuation.resume(headers)
            }
        })
    }

    private suspend fun probe(key: HealthKey, target: HealthTarget, settings: HealthSettings): AppHealthRecord {
        val url = target.url
        fun offline(reason: String) = AppHealthRecord(
            appId = key.appId,
            siteId = key.siteId,
            url = url,
            status = HealthStatus.OFFLINE,
            responseTimeMs = -1,
            errorMessage = reason
        )

        val client = try {
            val trust = settings.apkExportConfig?.networkTrustConfig ?: NetworkTrustConfig()
            httpClient.newBuilder().apply {
                ProjectCaTrust.configure(this, trust, settings.webViewConfig.antiCapture || target.siteAntiCapture, loadDeviceStore)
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

            currentCoroutineContext().ensureActive()
            val head = client.newCall(request).awaitHeaders()
            val response = if (head.needsGet()) {
                currentCoroutineContext().ensureActive()
                client.newCall(request.newBuilder().get().build()).awaitHeaders()
            } else head
            val responseTime = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startTime)
            AppHealthRecord(
                appId = key.appId,
                siteId = key.siteId,
                url = url,
                status = healthStatus(response, responseTime),
                responseTimeMs = responseTime,
                httpStatusCode = response.code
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

    internal suspend fun checkHomeUrls(urls: Map<HealthKey, HealthTarget>) {
        automaticEnabled.mapLatest { enabled ->
            if (enabled) automaticCheck { automatic.run(urls) } else null
        }.first()
    }

    internal suspend fun checkUrls(
        urls: Map<HealthKey, HealthTarget>,
        onChecked: (HealthKey, AppHealthRecord?) -> Unit = { _, _ -> }
    ) {
        if (urls.isEmpty()) return
        AppLogger.i(TAG, "开始批量健康检测: ${urls.size} 个网站")

        val iterator = urls.entries.iterator()
        coroutineScope {
            repeat(minOf(MAX_CONCURRENT_CHECKS, urls.size)) {
                launch(Dispatchers.IO) {
                    while (true) {
                        ensureActive()
                        val (key, target) = synchronized(iterator) {
                            if (iterator.hasNext()) iterator.next() else null
                        } ?: break
                        onChecked(key, checkUrl(key, target))
                    }
                }
            }
        }

        repository.cleanupOldHealthRecords()
        AppLogger.i(TAG, "批量健康检测完成")
    }

    fun startMonitoring() {
        stopMonitoring()
        monitorJob = scope.launch {
            automaticEnabled.collectLatest { enabled ->
                if (!enabled) return@collectLatest
                while (currentCoroutineContext().isActive) {
                    val wait = automaticCheck {
                        automatic.run(targets.first())
                    }
                    delay(wait)
                }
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

    suspend fun getHealthSummary(appId: Long, siteId: String = ""): AppHealthSummary? {
        val latest = repository.getLatestHealthRecord(appId, siteId).first() ?: return null
        val uptime = repository.getUptimePercent(appId, siteId)
        return AppHealthSummary(
            appId = appId,
            latestStatus = latest.status,
            latestResponseTimeMs = latest.responseTimeMs,
            lastCheckedAt = latest.checkedAt,
            uptimePercent = uptime
        )
    }
}
