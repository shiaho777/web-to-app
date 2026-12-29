package com.webtoapp.data.model

fun String?.asDownloadLocation(): DownloadLocationMode =
    DownloadLocationMode.entries.firstOrNull { it.name == this } ?: DownloadLocationMode.SYSTEM_DOWNLOAD

enum class BlobHandling { NATIVE, ALL, LARGE }

val WebViewConfig.blobHandling: BlobHandling
    get() = when {
        !downloadEnabled || !enableBlobDownloadInterception -> BlobHandling.NATIVE
        blobInterceptScope == BlobInterceptScope.SIZE_OVER_THRESHOLD -> BlobHandling.LARGE
        else -> BlobHandling.ALL
    }

fun WebViewConfig.withBlobHandling(mode: BlobHandling) = copy(
    enableBlobDownloadInterception = mode != BlobHandling.NATIVE,
    blobInterceptScope = when (mode) {
        BlobHandling.NATIVE -> blobInterceptScope
        BlobHandling.ALL -> BlobInterceptScope.ALL
        BlobHandling.LARGE -> BlobInterceptScope.SIZE_OVER_THRESHOLD
    }
)

val WebViewConfig.blobLimitBytes: Long?
    get() = when (blobHandling) {
        BlobHandling.NATIVE -> null
        BlobHandling.ALL -> 0L
        BlobHandling.LARGE -> blobInterceptThresholdMb.coerceIn(1, 1024) * 1048576L
    }

enum class OfflineMode(val runtime: Boolean, val bundled: Boolean) {
    OFF(false, false), VISITED(true, false), BUNDLED(false, true), BOTH(true, true)
}

enum class OfflineStrategy { NETWORK_FIRST, CACHE_FIRST, STALE_WHILE_REVALIDATE }

data class OfflinePolicy(
    val mode: OfflineMode,
    val strategy: OfflineStrategy,
    val runtimeAvailable: Boolean,
    val bundleAvailable: Boolean,
    val maxDays: Int,
    val megabytes: Int
) {
    fun applyTo(config: WebViewConfig, choice: OfflineMode): WebViewConfig = config.copy(
        pwaOfflineEnabled = if (runtimeAvailable) choice.runtime else config.pwaOfflineEnabled,
        staticAssetPackEnabled = if (bundleAvailable) choice.bundled else config.staticAssetPackEnabled
    )
}

fun WebViewConfig.offlinePolicy(
    runtimeAllowed: Boolean = true,
    bundleAllowed: Boolean = true
): OfflinePolicy {
    val runtime = runtimeAllowed && !clearBrowsingDataOnLaunch && cacheEnabled && javaScriptEnabled
    val visited = runtime && pwaOfflineEnabled
    val bundled = bundleAllowed && staticAssetPackEnabled
    return OfflinePolicy(
        OfflineMode.entries.first { it.runtime == visited && it.bundled == bundled },
        OfflineStrategy.entries.firstOrNull { it.name == pwaOfflineStrategy } ?: OfflineStrategy.NETWORK_FIRST,
        runtime, bundleAllowed,
        staticAssetPackMaxAgeDays.coerceIn(0, 365),
        staticAssetPackMaxTotalSizeMb.coerceIn(1, 512)
    )
}

fun WebViewConfig.desktopOfflinePolicy(
    website: Boolean,
    javaScript: Boolean,
    gecko: Boolean,
    locked: Boolean,
    remoteUrl: Boolean
): OfflinePolicy = offlinePolicy(
    runtimeAllowed = website && javaScript && !locked && domStorageEnabled && enableCookiePersistence,
    bundleAllowed = website && !remoteUrl && (javaScript || !gecko)
)

enum class ReadingMode(val onReturn: Boolean, val onLaunch: Boolean) {
    OFF(false, false), RETURN(true, false), LAUNCH(false, true), BOTH(true, true)
}

data class ReadingPolicy(val mode: ReadingMode, val canReturn: Boolean, val canLaunch: Boolean) {
    fun applyTo(web: WebViewConfig, choice: ReadingMode): WebViewConfig = web.copy(
        enableScrollMemory = if (canReturn) choice.onReturn else web.enableScrollMemory,
        resumeLastPageOnLaunch = if (canLaunch) choice.onLaunch else web.resumeLastPageOnLaunch
    )
}

fun WebViewConfig.readingPolicy(
    website: Boolean,
    desktop: Boolean = false,
    scripts: Boolean = javaScriptEnabled,
    storage: Boolean = domStorageEnabled
): ReadingPolicy {
    val canReturn = scripts && storage
    val canLaunch = website && !clearBrowsingDataOnLaunch && (!desktop || canReturn && enableCookiePersistence)
    val mode = ReadingMode.entries.first {
        it.onReturn == (canReturn && enableScrollMemory) && it.onLaunch == (canLaunch && resumeLastPageOnLaunch)
    }
    return ReadingPolicy(mode, canReturn, canLaunch)
}
