package com.webtoapp.core.php

import android.content.Context
import android.app.ActivityManager
import com.webtoapp.WebToAppApplication
import com.webtoapp.core.logging.AppLogger
import java.io.File

object PhpServerLaunch {

    private const val TAG = "PhpServerLaunch"

    const val ROUTER_ASSET = "php_router_server.php"

    const val LISTEN_HOST = "127.0.0.1"

    const val ENTRY_FILE_ENV = "WEBTOAPP_PHP_ENTRY_FILE"

    const val WORKERS_ENV = "PHP_CLI_SERVER_WORKERS"

    const val DEFAULT_WORKERS = 6

    const val DEFAULT_ENTRY_FILE = "index.php"

    fun serverArgs(port: Int, documentRoot: String, routerScript: String): List<String> =
        listOf("-S", "$LISTEN_HOST:$port", "-t", documentRoot, routerScript)

    fun serverEnv(entryFile: String, context: Context? = null): Map<String, String> = mapOf(
        WORKERS_ENV to workerCount(context).toString(),
        ENTRY_FILE_ENV to entryFile.ifBlank { DEFAULT_ENTRY_FILE }
    )

    private fun workerCount(context: Context?): Int {
        if (context == null || !WebToAppApplication.shellMode.isShellMode()) return DEFAULT_WORKERS
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: return DEFAULT_WORKERS
        val memory = ActivityManager.MemoryInfo().also(manager::getMemoryInfo)
        val memoryBudget = (memory.totalMem / (1L shl 30)).coerceAtMost(DEFAULT_WORKERS.toLong()).toInt()
        return minOf(DEFAULT_WORKERS, Runtime.getRuntime().availableProcessors(), memoryBudget)
            .coerceAtLeast(2)
    }

    fun extractRouterScript(context: Context): String {
        val revision = File(context.applicationInfo.sourceDir).lastModified()
        val scriptFile = File(context.cacheDir, "$ROUTER_ASSET.$revision")
        if (scriptFile.isFile && scriptFile.length() > 0) return scriptFile.absolutePath
        val staging = File(context.cacheDir, "$ROUTER_ASSET.${System.nanoTime()}.tmp")
        try {
            context.assets.open(ROUTER_ASSET).use { input ->
                staging.outputStream().use { output -> input.copyTo(output) }
            }
            if (!staging.renameTo(scriptFile)) {
                staging.copyTo(scriptFile, overwrite = true)
            }
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to extract $ROUTER_ASSET", e)
        } finally {
            staging.delete()
        }
        return scriptFile.absolutePath
    }
}
