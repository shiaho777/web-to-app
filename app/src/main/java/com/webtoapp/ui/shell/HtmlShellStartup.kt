package com.webtoapp.ui.shell

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.port.PortManager
import com.webtoapp.core.shell.ShellConfig
import com.webtoapp.core.webview.LocalHttpServer
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal sealed interface HtmlShellRoute {
    data object Loading : HtmlShellRoute
    data class Ready(
        val url: String,
        val encrypted: Boolean,
        val nativeVideos: Map<String, String>,
        val nativeDocuments: Map<String, String>
    ) : HtmlShellRoute
    data class Failed(val error: Exception) : HtmlShellRoute
}

internal class HtmlShellStartup(context: Context, private val config: ShellConfig) {
    private val appContext = context.applicationContext
    private val portOwner = if (config.siteId.isBlank()) config.packageName else "${config.packageName}_${config.siteId}"
    private val preferredPort = config.htmlConfig.port.takeIf { it > 0 }
        ?: LocalHttpServer.stablePortForPackageName(portOwner)
    private val installed = InstalledWebAssets(appContext)
    private val lock = Any()
    private var job: Job? = null

    val server = LocalHttpServer(appContext, preferredPort)
    private var refreshCache = false

    fun prepareWebView(view: android.webkit.WebView) {
        if (refreshCache) {
            installed.refreshCacheIfNeeded { view.clearCache(true) }
            refreshCache = false
        }
    }

    @Volatile
    var closed = false
        private set

    var route by mutableStateOf<HtmlShellRoute>(HtmlShellRoute.Loading)
        private set

    fun start(scope: CoroutineScope) {
        if (closed || job != null) return
        job = scope.launch {
            route = try {
                withContext(Dispatchers.IO) {
                    val prepared = prepareHtmlShellSite(appContext, config, installed)
                    ensureActive()
                    synchronized(lock) {
                        if (closed) throw CancellationException()
                        startRoute(prepared)
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                AppLogger.e("HtmlShell", "HTML Shell Launch failed", error)
                HtmlShellRoute.Failed(error)
            }
        }
    }

    fun close() {
        job?.cancel()
        synchronized(lock) {
            if (closed) return
            closed = true
            server.stop()
            installed.close()
        }
    }

    private fun startRoute(site: PreparedHtmlShellSite): HtmlShellRoute.Ready {
        if (site.packaged != null && !site.packaged.encrypted) {
            refreshCache = installed.prepareCache(appContext)
        }
        val url = if (site.usesFileScheme) {
            Uri.fromFile(File(site.directory, site.entry.removePrefix("/"))).toString()
        } else {
            val baseUrl = server.start(
                rootDir = site.directory,
                enableCrossOriginIsolation = site.isolateOrigins,
                owner = portOwner,
                conflictPolicy = PortManager.ConflictPolicy.fromName(config.htmlConfig.portConflictMode),
                preferredPort = preferredPort,
                memorySite = site.packaged?.source
            )
            buildLocalHttpTargetUrl(baseUrl, site.entry)
        }
        AppLogger.i("HtmlShell", "HTML ready: url=$url, packaged=${site.packaged != null}")
        return HtmlShellRoute.Ready(url, site.packaged?.encrypted == true, site.nativeVideos, site.nativeDocuments)
    }
}
