package com.webtoapp.core.shell

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.webtoapp.core.crypto.AssetDecryptor
import com.webtoapp.core.crypto.CryptoConstants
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
    val buffer = ByteArray(64 * 1024)
    val decryptor = lazy { AssetDecryptor(context) }

    fun extractDirectory(path: String, directory: File) {
        val children = context.assets.list(path).orEmpty()
        if (children.isEmpty()) {
            throw java.io.FileNotFoundException("No assets found at $path")
        }
        check(directory.isDirectory || directory.mkdirs()) { "Cannot create ${directory.absolutePath}" }
        for (child in children) {
            val childPath = "$path/$child"
            val input = try {
                context.assets.open(childPath)
            } catch (_: java.io.FileNotFoundException) {
                null
            }
            if (input == null) {
                extractDirectory(childPath, File(directory, child))
            } else {
                val target = File(directory, child.removeSuffix(CryptoConstants.ENCRYPTED_EXTENSION))
                input.use { source ->
                    val decrypted = if (child.endsWith(CryptoConstants.ENCRYPTED_EXTENSION)) {
                        decryptor.value.openEncryptedAsset(childPath)
                    } else {
                        null
                    }
                    if (decrypted == null) {
                        target.outputStream().use { source.copyTo(it, buffer) }
                    } else {
                        try {
                            decrypted.use { asset ->
                                val bytes = target.outputStream().use { asset.stream.copyTo(it, buffer) }
                                check(asset.length < 0 || bytes == asset.length) { "Decrypted size differs for $childPath" }
                            }
                        } catch (e: Exception) {
                            target.delete()
                            throw e
                        }
                    }
                }
            }
        }
    }

    extractDirectory(assetPath, destDir)
}

private fun java.io.InputStream.copyTo(output: java.io.OutputStream, buffer: ByteArray): Long {
    var total = 0L
    while (true) {
        val read = read(buffer)
        if (read < 0) return total
        output.write(buffer, 0, read)
        total += read
    }
}
