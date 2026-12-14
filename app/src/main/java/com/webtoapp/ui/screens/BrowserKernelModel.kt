package com.webtoapp.ui.screens

import android.app.Application
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.res.Resources
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.webtoapp.core.engine.EngineManager
import com.webtoapp.core.engine.EngineType
import com.webtoapp.core.engine.download.DownloadState
import com.webtoapp.core.engine.download.EngineFileManager
import com.webtoapp.core.engine.download.GeckoEngineDownloader
import com.webtoapp.core.i18n.Strings
import com.webtoapp.util.BoundedBitmaps.toBoundedBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser

internal data class KernelProvider(
    val name: String,
    val packageName: String,
    val version: String?,
    val updated: Long,
    val icon: ImageBitmap?
)

internal enum class KernelFeature(val api: String) {
    DARK(WebViewFeature.ALGORITHMIC_DARKENING),
    PROXY(WebViewFeature.PROXY_OVERRIDE),
    MESSAGES(WebViewFeature.WEB_MESSAGE_LISTENER),
    METADATA(WebViewFeature.USER_AGENT_METADATA);

    val label get() = when (this) {
        DARK -> Strings.kernelDarkening
        PROXY -> Strings.kernelProxy
        MESSAGES -> Strings.kernelMessaging
        METADATA -> Strings.kernelMetadata
    }
}

internal data class GeckoStorage(
    val version: String?,
    val downloadedAt: Long?,
    val size: Long,
    val free: Long,
    val abi: String,
    val installed: List<String>
) {
    val ready get() = version == GeckoEngineDownloader.DEFAULT_VERSION && abi in installed
    val hasFiles get() = size > 0L || version != null
    val supported get() = abi in GeckoEngineDownloader.SUPPORTED_ABIS
    val status get() = when {
        !supported -> Strings.kernelUnsupported
        ready -> Strings.engineDownloaded
        !hasFiles -> Strings.engineNotDownloaded
        version != null && version != GeckoEngineDownloader.DEFAULT_VERSION -> Strings.kernelNeedsUpdate
        else -> Strings.kernelIncomplete
    }
}

internal data class KernelReport(
    val current: KernelProvider?,
    val others: List<KernelProvider>,
    val checks: Map<KernelFeature, Boolean?>,
    val gecko: GeckoStorage?
) {
    fun describe(): String = buildString {
        appendLine("Android ${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT} · ${Build.SUPPORTED_ABIS.joinToString()}")
        appendLine(current?.name ?: Strings.kernelProviderUnknown)
        if (current != null) appendLine("${current.packageName} · ${current.version ?: Strings.healthUnknown}")
        checks.forEach { (feature, available) -> appendLine("${feature.label} · ${available.featureStatus()}") }
        if (gecko != null) {
            appendLine("${Strings.engineGeckoView} · ${gecko.status}")
            appendLine("${Strings.engineVersionLabel} · ${GeckoEngineDownloader.DEFAULT_VERSION}")
            gecko.version?.let { appendLine("${Strings.engineDownloaded} · $it · ${gecko.installed.joinToString()}") }
        }
    }.trimEnd()
}

internal fun Boolean?.featureStatus() = when (this) {
    true -> Strings.kernelSupported
    false -> Strings.kernelUnsupported
    null -> Strings.healthUnknown
}

internal class BrowserKernelModel(private val app: Application) : AndroidViewModel(app) {
    private val manager = EngineManager.getInstance(app)
    private val files = manager.fileManager
    private val downloader = GeckoEngineDownloader(app, files)
    val downloadState = downloader.downloadState
    private var scan: Job? = null
    private var transfer: Job? = null
    var report by mutableStateOf<KernelReport?>(null)
        private set
    var refreshing by mutableStateOf(true)
        private set
    var busy by mutableStateOf(false)
        private set
    var target by mutableStateOf<String?>(null)
        private set
    var message by mutableStateOf<String?>(null)

    fun refresh() {
        if (busy || scan?.isActive == true) return
        refreshing = true
        scan = viewModelScope.launch {
            try {
                report = withContext(Dispatchers.IO) { readKernelReport(app, files) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                message = Strings.loadFailed
            } finally {
                refreshing = false
            }
        }
    }

    fun download(abi: String) {
        val storage = report?.gecko ?: return
        if (busy || refreshing || abi !in GeckoEngineDownloader.SUPPORTED_ABIS) return
        if (abi != storage.abi && !storage.ready) return
        busy = true
        target = abi
        downloader.resetState()
        transfer = viewModelScope.launch {
            try {
                if (downloader.download(abi)) message = "${Strings.engineDownloaded} · $abi"
            } finally {
                busy = false
                if (downloadState.value !is DownloadState.Error) target = null
                refresh()
            }
        }
    }

    fun cancel() {
        if (!busy || target == null) return
        downloader.cancelDownload()
        transfer?.cancel()
        message = Strings.downloadCanceled
    }

    fun remove() {
        if (busy || refreshing) return
        busy = true
        target = null
        viewModelScope.launch {
            try {
                val deleted = withContext(Dispatchers.IO) { manager.deleteEngine(EngineType.GECKOVIEW) }
                downloader.resetState()
                message = if (deleted) Strings.deleted else Strings.deleteFailed
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                message = Strings.deleteFailed
            } finally {
                busy = false
                refresh()
            }
        }
    }

    override fun onCleared() {
        downloader.cancelDownload()
    }
}

private fun readKernelReport(context: Context, files: EngineFileManager): KernelReport {
    val pm = context.packageManager
    val current = runCatching { WebViewCompat.getCurrentWebViewPackage(context) }.getOrNull()?.toProvider(pm)
    val others = providerCandidates().filterNot { it == current?.packageName }.mapNotNull { name ->
        try {
            @Suppress("DEPRECATION")
            val pkg = pm.getPackageInfo(name, PackageManager.GET_META_DATA)
            if (pkg.applicationInfo?.metaData?.getString("com.android.webview.WebViewLibrary").isNullOrBlank()) null
            else pkg.toProvider(pm)
        } catch (missing: PackageManager.NameNotFoundException) {
            null
        } catch (restricted: SecurityException) {
            null
        }
    }.sortedBy { it.name }
    val checks = KernelFeature.entries.associateWith { feature ->
        if (current == null) null else runCatching { WebViewFeature.isFeatureSupported(feature.api) }.getOrNull()
    }
    val type = EngineType.GECKOVIEW
    val gecko = if (type.supported) GeckoStorage(
        version = files.getDownloadedVersion(type),
        downloadedAt = files.getDownloadTime(type),
        size = files.getEngineSize(type),
        free = context.filesDir.usableSpace,
        abi = files.getDevicePrimaryAbi(),
        installed = GeckoEngineDownloader.SUPPORTED_ABIS.filter { files.isAbiDownloaded(type, it) }
    ) else null
    return KernelReport(current, others, checks, gecko)
}

private fun PackageInfo.toProvider(pm: PackageManager): KernelProvider {
    val app = applicationInfo
    return KernelProvider(
        name = app?.loadLabel(pm)?.toString() ?: packageName,
        packageName = packageName,
        version = versionName,
        updated = lastUpdateTime,
        icon = app?.loadIcon(pm)?.toBoundedBitmap(144)?.asImageBitmap()
    )
}

private fun providerCandidates(): Set<String> = buildSet {
    val resources = Resources.getSystem()
    val xml = resources.getIdentifier("config_webview_packages", "xml", "android")
    if (xml != 0) {
        try {
            resources.getXml(xml).use { parser ->
                while (parser.next() != XmlPullParser.END_DOCUMENT) {
                    if (parser.eventType == XmlPullParser.START_TAG && parser.name == "webviewprovider") {
                        parser.getAttributeValue(null, "packageName")?.let { add(it) }
                    }
                }
            }
        } catch (unavailable: Resources.NotFoundException) {
            clear()
        }
    }
    if (isEmpty()) {
        addAll(listOf("com.android.webview", "com.google.android.webview", "com.google.android.webview.beta",
            "com.google.android.webview.dev", "com.google.android.webview.canary"))
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            addAll(listOf("com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary"))
        }
    }
}
