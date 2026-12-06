package com.webtoapp.ui.shell

import android.content.Context
import android.os.Trace
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewStartUpConfig
import com.webtoapp.BuildConfig
import com.webtoapp.WebToAppApplication
import com.webtoapp.core.logging.AppLogger
import java.util.concurrent.Executor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor

internal object ShellWebViewStartup {
    private var scheduled = false

    @androidx.annotation.OptIn(WebViewCompat.ExperimentalAsyncStartUp::class)
    fun schedule(context: Context) {
        if (!BuildConfig.SHELL_RUNTIME_ONLY || scheduled) return
        val config = WebToAppApplication.shellMode.getConfig() ?: return
        if (config.appType.trim().uppercase() !in setOf("WEB", "HTML", "FRONTEND")) return
        if (!config.engineType.equals("SYSTEM_WEBVIEW", ignoreCase = true) || config.webViewConfig.dnsConfig.echEnabled) return

        scheduled = true
        val worker = Dispatchers.IO.asExecutor()
        val executor = Executor { task ->
            worker.execute {
                Trace.beginSection("WebToApp.WebViewStartup")
                try {
                    task.run()
                } catch (error: RuntimeException) {
                    AppLogger.w("ShellWebViewStartup", "Unable to initialize WebView provider in the background", error)
                } finally {
                    Trace.endSection()
                }
            }
        }
        val startupConfig = WebViewStartUpConfig.Builder(executor).build()
        WebViewCompat.startUpWebView(context.applicationContext, startupConfig) { }
    }
}
