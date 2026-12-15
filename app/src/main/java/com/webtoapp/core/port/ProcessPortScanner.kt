package com.webtoapp.core.port

import android.content.Context
import com.webtoapp.core.logging.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

object ProcessPortScanner {

    private const val TAG = "ProcessPortScanner"

    private const val HEALTH_CHECK_TIMEOUT_MS = 800

    data class RunningService(
        val port: Int,
        val pid: Long,
        val type: ServiceType,
        val owner: String,
        val url: String,
        val isResponding: Boolean,
        val processName: String = "",
        val allocatedAt: Long = 0,
        val responseTimeMs: Long = -1,
        val httpStatus: Int? = null,
        val allocation: PortManager.PortAllocation
    )

    enum class ServiceType(val color: Long) {
        LOCAL_HTTP(0xFF4CAF50),
        NODEJS(0xFF8BC34A),
        PHP(0xFF9C27B0),
        PYTHON(0xFF2196F3),
        GO(0xFF00BCD4),
        UNKNOWN(0xFF9E9E9E);

        val label: String
            get() = when (this) {
                LOCAL_HTTP -> com.webtoapp.core.i18n.Strings.portManagerTypeLocalHttp
                NODEJS -> com.webtoapp.core.i18n.Strings.portManagerTypeNodeJs
                PHP -> com.webtoapp.core.i18n.Strings.portManagerTypePhp
                PYTHON -> com.webtoapp.core.i18n.Strings.portManagerTypePython
                GO -> com.webtoapp.core.i18n.Strings.portManagerTypeGo
                UNKNOWN -> com.webtoapp.core.i18n.Strings.portManagerTypeUnknown
            }
    }

    private data class HealthCheckResult(
        val port: Int,
        val status: Int?,
        val responseTimeMs: Long
    )

    suspend fun scanAllPorts(context: Context): List<RunningService> = withContext(Dispatchers.IO) {
        val allocations = PortManager.getAllAllocations()
        if (allocations.isEmpty()) return@withContext emptyList()

        val healthResults: Map<Int, HealthCheckResult> = coroutineScope {
            allocations.keys.map { port ->
                async { checkPortHealth(port) }
            }.awaitAll().associateBy { it.port }
        }

        allocations.map { (port, allocation) ->
            val health = healthResults[port]
            val processAlive = PortManager.isProcessAlive(port)
            val hasStopHandler = PortManager.hasStopHandler(port)
            val type = inferServiceType(allocation.owner)
            val managed = processAlive || hasStopHandler || allocation.external

            RunningService(
                port = port,
                pid = allocation.pid,
                type = type,
                owner = extractOwnerName(allocation.owner),
                url = "http://127.0.0.1:$port",
                isResponding = health?.status != null,
                httpStatus = health?.status,
                allocation = allocation,
                processName = if (managed) getProcessNameFromType(type) else "",
                allocatedAt = allocation.allocatedAt,
                responseTimeMs = health?.responseTimeMs ?: -1
            )
        }.sortedBy { it.port }
    }

    private fun getProcessNameFromType(type: ServiceType): String {
        return when (type) {
            ServiceType.NODEJS -> "node"
            ServiceType.PHP -> "php"
            ServiceType.PYTHON -> "python"
            ServiceType.GO -> "go"
            ServiceType.LOCAL_HTTP -> "http-server"
            ServiceType.UNKNOWN -> ""
        }
    }

    private fun checkPortHealth(port: Int): HealthCheckResult {
        var conn: HttpURLConnection? = null
        return try {
            val start = System.nanoTime()
            val url = URL("http://127.0.0.1:$port/")
            conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = HEALTH_CHECK_TIMEOUT_MS
                readTimeout = HEALTH_CHECK_TIMEOUT_MS
                requestMethod = "HEAD"
                instanceFollowRedirects = false
            }
            val code = conn.responseCode
            val elapsed = (System.nanoTime() - start) / 1_000_000
            HealthCheckResult(port, code.takeIf { it in 100..599 }, elapsed)
        } catch (_: Exception) {
            HealthCheckResult(port, null, -1)
        } finally {
            try { conn?.disconnect() } catch (_: Exception) {}
        }
    }

    private fun inferServiceType(owner: String): ServiceType {
        return when {
            owner.startsWith("localhttp:") -> ServiceType.LOCAL_HTTP
            owner.startsWith("nodejs:") -> ServiceType.NODEJS
            owner.startsWith("php:") -> ServiceType.PHP
            owner.startsWith("python:") -> ServiceType.PYTHON
            owner.startsWith("go:") -> ServiceType.GO
            else -> ServiceType.UNKNOWN
        }
    }

    private fun extractOwnerName(owner: String): String {
        return owner.substringAfter(":", owner)
    }

    suspend fun killProcess(port: Int): Boolean = withContext(Dispatchers.IO) {
        try {
            val stopped = PortManager.release(port)
            if (stopped) {
                AppLogger.i(TAG, "已释放端口 $port")
            } else {
                AppLogger.w(TAG, "端口 $port 已释放，但 stop handler 失败，运行时可能仍在运行")
            }
            stopped
        } catch (e: Exception) {
            AppLogger.e(TAG, "终止端口 $port 的进程失败", e)
            false
        }
    }

    suspend fun killAllProcesses(context: Context): Pair<Int, List<Int>> = withContext(Dispatchers.IO) {
        val allocations = PortManager.getAllAllocations()
        val count = allocations.size

        val failed = PortManager.releaseSnapshot(allocations.values)

        AppLogger.i(TAG, "已终止 $count 个服务 (stop handler 失败: ${failed.size})")
        count to failed
    }
}
