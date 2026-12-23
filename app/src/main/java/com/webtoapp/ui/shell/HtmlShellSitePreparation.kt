package com.webtoapp.ui.shell

import com.webtoapp.core.shell.buildExtractionToken
import com.webtoapp.core.shell.extractAssetsRecursive
import com.webtoapp.core.shell.extractIndexedProject
import com.webtoapp.core.shell.packagedAssetDigest
import com.webtoapp.core.shell.refreshRuntimeAssetsPreservingData
import com.webtoapp.core.shell.shouldReextractAssets
import com.webtoapp.core.shell.writeExtractionMarker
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

internal fun prepareHtmlShellSite(context: Context, config: ShellConfig, installed: InstalledWebAssets): PreparedHtmlShellSite {
    Trace.beginSection("WebToApp.PrepareHtmlSite")
    try {
        val siteDir = File(context.filesDir, config.siteDirName.ifBlank { "html_shell_site" })
        val entry = config.htmlConfig.getValidEntryFile()
        val assetBase = config.siteAssetBase.ifBlank { "html" }
        val root = if (config.siteId.isBlank()) assetBase else "multiweb_sites/${config.siteId}/$assetBase"
        val usesFileScheme = config.htmlUsesFileScheme
        val isolation = config.webViewConfig.enableCrossOriginIsolation
        val packaged = if (!usesFileScheme || WebToAppApplication.shellMode.hasEncryptedConfig()) {
            PackagedWebSite.open(context, root, entry, installed)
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
            if (!context.assets.list(root).isNullOrEmpty()) {
                val token = buildExtractionToken(
                    context = context,
                    scope = config.siteId.ifBlank { "html" },
                    configVersionCode = config.versionCode,
                    extra = "${config.appType}|$entry|coi=$isolation|${packagedAssetDigest(context, root)}|${installed.revision}"
                )
                if (shouldReextractAssets(marker, token)) {
                    AppLogger.i("HtmlShell", "Extracting HTML assets to ${siteDir.absolutePath}")
                    refreshRuntimeAssetsPreservingData(context, root, siteDir, emptySet()) { ctx, path, next ->
                        val current = installed.extractionIndex(path)
                        if (current == null || !extractIndexedProject(ctx, path, next, current)) {
                            extractAssetsRecursive(ctx, path, next, useIndex = false)
                        }
                        writeExtractionMarker(File(next, marker.name), token)
                    }
                }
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
