package com.webtoapp.ui.shell

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.webtoapp.core.crypto.AssetDecryptor
import com.webtoapp.core.crypto.CryptoConstants
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.util.ensureWebUrlScheme
import com.webtoapp.util.normalizeExternalIntentUrl
import java.io.File

internal fun formatTimeMs(ms: Long): String {
    val seconds = (ms / 1000) % 60
    val minutes = (ms / 1000 / 60) % 60
    val hours = ms / 1000 / 60 / 60
    return if (hours > 0) {
        String.format(java.util.Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(java.util.Locale.getDefault(), "%02d:%02d", minutes, seconds)
    }
}

internal fun normalizeShellTargetUrlForSecurity(rawUrl: String): String {
    val trimmed = rawUrl.trim()

    val withScheme = if (!trimmed.startsWith("http://", ignoreCase = true) &&
                          !trimmed.startsWith("https://", ignoreCase = true)) {

        "http://$trimmed"
    } else {
        trimmed
    }
    return withScheme
}

internal fun resolveShellDeepLinkUrl(
    rawUrl: String,
    config: com.webtoapp.core.shell.ShellConfig
): String {
    val trimmed = rawUrl.trim()
    val parsed = runCatching { Uri.parse(trimmed) }.getOrNull()
    val scheme = parsed?.scheme?.lowercase()
    val allowedSchemes = config.deepLinkSchemes.map { it.lowercase() }.toSet()
    if (!scheme.isNullOrBlank() && scheme in allowedSchemes) {
        val embeddedUrl = parsed.getQueryParameter("url")
            ?: parsed.getQueryParameter("target")
            ?: parsed.getQueryParameter("redirect")
            ?: parsed.getQueryParameter("redirect_url")
            ?: parsed.getQueryParameter("returnUrl")
            ?: parsed.getQueryParameter("return_url")
        val candidate = embeddedUrl?.takeIf { it.isNotBlank() } ?: buildUrlFromCustomScheme(parsed, config.targetUrl)
        val safeCandidate = normalizeShellTargetUrlForSecurity(candidate)
        return validateDeepLinkUrl(safeCandidate, config.deepLinkHosts, config.targetUrl)
    }

    val safeUrl = normalizeShellTargetUrlForSecurity(trimmed)
    return if (config.deepLinkEnabled || config.deepLinkHosts.isNotEmpty()) {
        validateDeepLinkUrl(safeUrl, config.deepLinkHosts, config.targetUrl)
    } else {
        safeUrl
    }
}

private fun buildUrlFromCustomScheme(uri: Uri, targetUrl: String): String {
    val targetUri = runCatching { Uri.parse(normalizeShellTargetUrlForSecurity(targetUrl)) }.getOrNull()
    val base = targetUri?.buildUpon()?.encodedPath(null)?.encodedQuery(null)?.fragment(null)?.build()?.toString()?.trimEnd('/')
        ?: normalizeShellTargetUrlForSecurity(targetUrl).trimEnd('/')
    val hostPart = uri.host?.takeIf { it.isNotBlank() }
    val pathPart = uri.encodedPath?.takeIf { it.isNotBlank() } ?: ""
    val queryPart = uri.encodedQuery?.takeIf { it.isNotBlank() }?.let { "?$it" } ?: ""
    val fragmentPart = uri.encodedFragment?.takeIf { it.isNotBlank() }?.let { "#$it" } ?: ""
    val encodedPath = buildString {
        if (!hostPart.isNullOrBlank() && hostPart != "oauth-return") {
            append("/")
            append(Uri.encode(hostPart))
        }
        append(pathPart)
    }.ifBlank { "/" }
    return base + encodedPath + queryPart + fragmentPart
}

internal fun buildPackagedHtmlShellBaseUrl(packageName: String): String {
    val stablePort = com.webtoapp.core.webview.LocalHttpServer.stablePortForPackageName(packageName)
    return "http://127.0.0.1:$stablePort"
}

internal fun buildPackagedHtmlShellEntryUrl(packageName: String, entryFile: String): String {
    val normalizedEntry = entryFile.removePrefix("/").ifBlank { "index.html" }
    return "${buildPackagedHtmlShellBaseUrl(packageName)}/${android.net.Uri.encode(normalizedEntry, "/")}"
}

internal fun buildPackagedHtmlFileSchemeEntryUrl(entryFile: String): String {
    val normalizedEntry = entryFile.removePrefix("/").ifBlank { "index.html" }
    return "file:///android_asset/html/${android.net.Uri.encode(normalizedEntry, "/")}"
}

internal fun validateDeepLinkUrl(url: String, allowedHosts: List<String>, targetUrl: String): String {
    val effectiveHosts = if (allowedHosts.isEmpty()) {
        runCatching { java.net.URL(targetUrl).host?.lowercase() }.getOrNull()
            ?.let { listOf(it) }
            ?: emptyList()
    } else {
        allowedHosts
    }
    if (effectiveHosts.isEmpty()) return url

    val urlHost = try {
        java.net.URL(url).host?.lowercase()
    } catch (e: Exception) {
        AppLogger.w("ShellActivity", "Invalid deep link URL: $url")
        return targetUrl
    }

    if (urlHost.isNullOrBlank()) {
        AppLogger.w("ShellActivity", "Deep link URL has no host: $url")
        return targetUrl
    }

    val configHost = try {
        java.net.URL(normalizeShellTargetUrlForSecurity(targetUrl)).host?.lowercase()
    } catch (e: Exception) { null }

    val allAllowed = buildSet {
        addAll(effectiveHosts.map { it.lowercase() })
        configHost?.let { add(it) }
    }

    val isAllowed = allAllowed.any { allowedHost ->
        urlHost == allowedHost || urlHost.endsWith(".$allowedHost")
    }

    if (!isAllowed) {
        AppLogger.w("ShellActivity", "Deep link URL host '$urlHost' not in allowed list: $allAllowed, redirecting to target URL")
        return targetUrl
    }

    return url
}

internal fun normalizeExternalUrlForIntent(rawUrl: String): String {
    val safeUrl = normalizeExternalIntentUrl(rawUrl)
    if (safeUrl.isEmpty()) {
        AppLogger.w("ShellActivity", "Blocked invalid or dangerous external URL: $rawUrl")
        return ""
    }
    return normalizeShellTargetUrlForSecurity(safeUrl)
}

internal fun resolveShellPortConflictMode(name: String?): com.webtoapp.data.model.PortConflictMode {
    return try {
        com.webtoapp.data.model.PortConflictMode.valueOf(name ?: "AUTO_KILL")
    } catch (_: Exception) {
        com.webtoapp.data.model.PortConflictMode.AUTO_KILL
    }
}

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
    val parent = requireNotNull(destDir.parentFile)
    check(parent.isDirectory || parent.mkdirs())
    val stagingRoot = File.createTempFile(".wta-refresh-", ".staging", parent)
    check(stagingRoot.delete() && stagingRoot.mkdir())
    val replacement = File(stagingRoot, "replacement")
    val previous = File(stagingRoot, "previous")
    try {
        extract(context, assetPath, replacement)
        for (relative in preservedRelPaths) {
            val source = File(destDir, relative)
            if (!source.exists()) continue
            val target = File(replacement, relative)
            if (target.exists()) check(target.deleteRecursively())
            check(source.copyRecursively(target, overwrite = true))
        }
        if (destDir.exists()) check(destDir.renameTo(previous))
        if (!replacement.renameTo(destDir)) {
            if (previous.exists()) check(previous.renameTo(destDir))
            error("Could not publish extracted runtime")
        }
    } finally {
        if (destDir.exists() || !previous.exists()) stagingRoot.deleteRecursively()
    }
}

internal fun extractAssetsRecursive(context: Context, assetPath: String, destDir: File) {
    if (extractIndexedProject(context, assetPath, destDir)) return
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
