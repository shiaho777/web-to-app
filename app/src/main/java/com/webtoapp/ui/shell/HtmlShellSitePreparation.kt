package com.webtoapp.ui.shell

import android.content.Context
import android.os.Trace
import com.webtoapp.WebToAppApplication
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.shell.ShellConfig
import com.webtoapp.core.webview.LocalHttpServer
import java.io.File

internal data class PreparedHtmlShellSite(
    val directory: File,
    val entry: String,
    val usesFileScheme: Boolean,
    val isolateOrigins: Boolean,
    val packaged: PackagedWebSite? = null,
    val nativeVideos: Map<String, String> = emptyMap(),
    val nativeDocuments: Map<String, String> = emptyMap()
)

private val htmlExtractionLock = Any()

internal fun prepareHtmlShellSite(context: Context, config: ShellConfig): PreparedHtmlShellSite {
    Trace.beginSection("WebToApp.PrepareHtmlSite")
    try {
        val siteDir = File(context.filesDir, config.siteDirName.ifBlank { "html_shell_site" })
        val entry = config.htmlConfig.getValidEntryFile()
        val assetBase = config.siteAssetBase.ifBlank { "html" }
        val root = if (config.siteId.isBlank()) assetBase else "multiweb_sites/${config.siteId}/$assetBase"
        val usesFileScheme = config.htmlUsesFileScheme
        val isolation = config.webViewConfig.enableCrossOriginIsolation
        val packaged = if (!usesFileScheme || WebToAppApplication.shellMode.hasEncryptedConfig()) {
            PackagedWebSite.open(context, root, entry)
        } else null

        if (packaged != null && (packaged.encrypted || !usesFileScheme)) {
            if (packaged.encrypted) synchronized(htmlExtractionLock) {
                if (siteDir.exists()) siteDir.deleteRecursively()
            }
            val nativeVideos = if (packaged.encrypted) emptyMap()
                else PackagedNativeVideoCatalog.read(context.assets, root)
            val nativeDocuments = if (packaged.encrypted) emptyMap()
                else PackagedAssetCatalog.read(context.assets, root, "wta-native-pdf.json", ".pdf")
            return PreparedHtmlShellSite(
                siteDir, packaged.entry, false, isolation || packaged.isolation, packaged, nativeVideos, nativeDocuments
            )
        }

        return synchronized(htmlExtractionLock) {
            val marker = File(siteDir, ".html_extracted")
            val token = buildExtractionToken(
                context = context,
                scope = config.siteId.ifBlank { "html" },
                configVersionCode = config.versionCode,
                extra = "${config.appType}|$entry|coi=$isolation"
            )
            if (shouldReextractAssets(marker, token) && !context.assets.list(root).isNullOrEmpty()) {
                AppLogger.i("HtmlShell", "Extracting HTML assets to ${siteDir.absolutePath}")
                siteDir.deleteRecursively()
                extractAssetsRecursive(context, root, siteDir)
                writeExtractionMarker(marker, token)
            }
            PreparedHtmlShellSite(
                siteDir,
                resolveExtractedHtmlEntry(siteDir, entry),
                usesFileScheme,
                !usesFileScheme && (isolation || LocalHttpServer.shouldEnableCrossOriginIsolation(siteDir))
            )
        }
    } finally {
        Trace.endSection()
    }
}

internal fun resolveExtractedHtmlEntry(siteDir: File, configuredEntry: String): String {
    val normalizedConfiguredEntry = configuredEntry.removePrefix("/")
    if (normalizedConfiguredEntry.isNotBlank() && File(siteDir, normalizedConfiguredEntry).exists()) {
        return normalizedConfiguredEntry
    }

    val preferredFallbacks = listOf("index.html", "index.htm", "main.html")
    preferredFallbacks.firstOrNull { File(siteDir, it).exists() }?.let { return it }

    return siteDir.walkTopDown()
        .filter { it.isFile }
        .firstOrNull {
            it.extension.equals("html", ignoreCase = true) ||
                it.extension.equals("htm", ignoreCase = true)
        }
        ?.relativeTo(siteDir)
        ?.invariantSeparatorsPath
        ?: normalizedConfiguredEntry.ifBlank { "index.html" }
}
