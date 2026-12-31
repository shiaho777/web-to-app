package com.webtoapp

import android.app.Application
import android.content.ComponentCallbacks2
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.webtoapp.core.activation.ActivationManager
import com.webtoapp.core.adblock.AdBlocker
import com.webtoapp.core.announcement.AnnouncementManager
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.shell.ShellModeManager
import com.webtoapp.core.webview.WebViewMemoryTrimmer

class WebToAppApplication : Application(), ImageLoaderFactory {

    private val shellActivationManager by lazy { ActivationManager(this) }
    private val shellAnnouncementManager by lazy { AnnouncementManager(this) }
    private val shellAdBlocker by lazy { AdBlocker() }
    private val shellModeManagerLocal by lazy { ShellModeManager(this) }

    override fun onCreate() {
        super.onCreate()
        instance = this
        if (android.os.Build.VERSION.SDK_INT >= 28 && Application.getProcessName() == "$packageName:systempalette") return

        com.webtoapp.core.i18n.Strings.initialize(this)

        if (isNodeJsProcess()) {
            try {
                AppLogger.init(this)
                AppLogger.system("Application", ":nodejs 子进程 onCreate (跳过 shell 重型 init)")
            } catch (e: Exception) {
                android.util.Log.e("WebToAppApplication", ":nodejs 子进程 logger init 失败", e)
            }
            return
        }

        if (android.os.Build.VERSION.SDK_INT >= 31 && Application.getProcessName() == packageName) {
            com.webtoapp.ui.appearance.SystemPaletteUpdates.observe(this, kotlinx.coroutines.MainScope())
        }

        val fileLoggingEnabled = try {
            shellModeManagerLocal.getConfig()?.loggingEnabled ?: false
        } catch (e: Exception) {
            false
        }

        try {
            AppLogger.init(this, fileLoggingEnabled = fileLoggingEnabled)
            AppLogger.system("Application", "onCreate started (shell)")
        } catch (e: Exception) {
            android.util.Log.e("WebToAppApplication", "AppLogger initialization failed", e)
        }

        AppLogger.system("Application", "onCreate completed (shell)")
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this).build().also(WebViewMemoryTrimmer::onImageLoaderCreated)

    private fun isNodeJsProcess(): Boolean {
        return try {
            val processName = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                Application.getProcessName()
            } else {
                runCatching {
                    val am = getSystemService(android.content.Context.ACTIVITY_SERVICE)
                        as android.app.ActivityManager
                    val pid = android.os.Process.myPid()
                    am.runningAppProcesses?.firstOrNull { it.pid == pid }?.processName
                }.getOrNull()
            }
            processName?.endsWith(":nodejs") == true
        } catch (_: Exception) {
            false
        }
    }

    override fun onTerminate() {
        AppLogger.system("Application", "onTerminate started (shell)")
        cleanupSingletons()
        AppLogger.shutdown()
        super.onTerminate()
    }

    override fun onLowMemory() {
        super.onLowMemory()
        AppLogger.w("WebToAppApplication", "onLowMemory triggered")
        clearAppCaches()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        val levelName = when (level) {
            ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE -> "RUNNING_MODERATE"
            ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> "RUNNING_LOW"
            ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> "RUNNING_CRITICAL"
            ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> "UI_HIDDEN"
            ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> "BACKGROUND"
            ComponentCallbacks2.TRIM_MEMORY_MODERATE -> "MODERATE"
            ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> "COMPLETE"
            else -> "UNKNOWN($level)"
        }
        AppLogger.d("WebToAppApplication", "onTrimMemory: $levelName")

        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            clearAppCaches()
        }
    }

    private fun clearAppCaches() {
        try {
            com.webtoapp.core.crypto.AesCryptoEngine.clearKeyCache()
            com.webtoapp.util.HtmlProjectProcessor.clearEncodingCache()
            AppLogger.i("WebToAppApplication", "App caches cleared")
        } catch (e: Exception) {
            AppLogger.e("WebToAppApplication", "Failed to clear app caches", e)
        }
    }

    private fun cleanupSingletons() {
        try {
            AppLogger.d("WebToAppApplication", "Cleaning up singleton resources...")
            com.webtoapp.core.crypto.AesCryptoEngine.clearKeyCache()
            com.webtoapp.core.webview.WebViewPool.release()
            com.webtoapp.core.port.PortManager.releaseAll()
            com.webtoapp.util.DownloadNotificationManager.release()

            AppLogger.i("WebToAppApplication", "Shell runtime resources cleaned up")
        } catch (e: Exception) {
            AppLogger.e("WebToAppApplication", "Failed to cleanup singleton resources", e)
        }
    }

    companion object {
        private lateinit var instance: WebToAppApplication

        fun getInstance(): WebToAppApplication = instance

        val activation: ActivationManager
            get() = instance.shellActivationManager

        val announcement: AnnouncementManager
            get() = instance.shellAnnouncementManager

        val adBlock: AdBlocker
            get() = instance.shellAdBlocker

        val shellMode: ShellModeManager
            get() = instance.shellModeManagerLocal
    }
}
