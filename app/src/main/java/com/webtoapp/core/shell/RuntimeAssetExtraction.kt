package com.webtoapp.core.shell

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.io.File

internal fun shouldReextractAssets(marker: File, expectedToken: String): Boolean {
    if (!marker.exists()) return true
    return try {
        marker.readText() != expectedToken
    } catch (_: Exception) {
        true
    }
}

internal fun writeExtractionMarker(marker: File, token: String) {
    marker.parentFile?.mkdirs()
    marker.writeText(token)
}

internal fun buildExtractionToken(
    context: Context,
    scope: String,
    configVersionCode: Int,
    extra: String = ""
): String {
    val packageInfo = try {
        val pm = context.packageManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, 0)
        }
    } catch (_: Exception) {
        null
    }

    val apkVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        packageInfo?.longVersionCode ?: 0L
    } else {
        @Suppress("DEPRECATION")
        (packageInfo?.versionCode ?: 0).toLong()
    }

    return listOf(
        scope,
        "cfg=$configVersionCode",
        "apkVer=$apkVersionCode",
        "extra=$extra"
    ).joinToString("|")
}

internal fun refreshRuntimeAssetsPreservingData(
    context: Context,
    assetPath: String,
    destDir: File,
    preservedRelPaths: Set<String>,
    extract: (Context, String, File) -> Unit = { ctx, path, dest ->
        extractAssetsRecursive(ctx, path, dest)
    }
) {
    RuntimeProjectFiles(destDir).replace { replacement ->
        extract(context, assetPath, replacement)
        for (relative in preservedRelPaths) {
            val source = File(destDir, relative)
            if (!source.exists()) continue
            val target = File(replacement, relative)
            if (target.exists()) check(target.deleteRecursively())
            check(source.copyRecursively(target, overwrite = true))
        }
    }
}

internal fun extractAssetsRecursive(context: Context, assetPath: String, destDir: File, useIndex: Boolean = true) {
    if (useIndex && extractIndexedProject(context, assetPath, destDir)) return
    val extractor = ProjectAssetExtractor(context, assetPath, destDir)

    fun extractDirectory(path: String) {
        val children = context.assets.list(path).orEmpty()
        if (children.isEmpty()) throw java.io.FileNotFoundException("No assets found at $path")
        for (child in children) {
            val childPath = "$path/$child"
            val input = try {
                context.assets.open(childPath, android.content.res.AssetManager.ACCESS_STREAMING)
            } catch (_: java.io.FileNotFoundException) {
                null
            }
            if (input == null) extractDirectory(childPath)
            else input.use { extractor.extract(childPath.removePrefix("$assetPath/"), source = it) }
        }
    }

    extractDirectory(assetPath)
}
