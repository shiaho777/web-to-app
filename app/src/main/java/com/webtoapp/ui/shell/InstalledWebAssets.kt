package com.webtoapp.ui.shell

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.shell.StartupAsset
import com.webtoapp.core.webview.safeSiteRelativePath
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

internal class InstalledWebAssets(
    private val paths: List<String>,
    private val cache: SharedPreferences? = null
) : Closeable {
    constructor(context: Context) : this(
        listOf(context.applicationInfo.sourceDir) + context.applicationInfo.splitSourceDirs.orEmpty(),
        context.getSharedPreferences("packaged_web_cache", Context.MODE_PRIVATE)
    )

    private val archives = mutableMapOf<String, ZipFile>()
    private var closed = false

    val revision by lazy {
        paths.joinToString("|") { path ->
            val file = File(path)
            "$path:${file.length()}:${file.lastModified()}"
        }
    }

    private val versionTag by lazy {
        val bytes = MessageDigest.getInstance("SHA-256").digest(revision.toByteArray())
        Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    fun validator(asset: StartupAsset): String =
        asset.sha256?.let { "\"sha256-$it\"" } ?: "\"apk-$versionTag-${asset.size}-${asset.crc}\""

    fun prepareCache(context: Context): Boolean {
        val previous = cache?.getString("revision", null)
        if (previous == revision) return false
        if (previous == null) {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            if (info.firstInstallTime != info.lastUpdateTime) return true
        } else if (cache?.getBoolean("immutable", false) == true) {
            return true
        }
        cache?.edit()?.putString("revision", revision)?.apply()
        return false
    }

    fun refreshCacheIfNeeded(clear: () -> Unit) {
        if (cache?.getString("revision", null) == revision) return
        clear()
        cache?.edit()?.putString("revision", revision)?.remove("immutable")?.apply()
    }

    fun noteImmutableResponse() {
        if (cache != null && !cache.getBoolean("immutable", false)) {
            cache.edit().putBoolean("immutable", true).apply()
        }
    }

    private fun archive(path: String): ZipFile {
        if (closed) throw IOException("Web site closed")
        return archives.getOrPut(path) { ZipFile(path) }
    }

    @Synchronized
    fun resolve(root: String, asset: StartupAsset): StartupAsset? {
        val name = "assets/$root/${asset.path}"
        return try {
            for (path in paths.asReversed()) {
                val entry = archive(path).getEntry(name) ?: continue
                if (entry.isDirectory || entry.size < 0 || entry.crc < 0) return null
                val stored = entry.method == ZipEntry.STORED
                if (entry.size == asset.size && entry.crc == asset.crc) {
                    return if (stored == asset.seekable) asset else asset.copy(seekable = stored)
                }
                return StartupAsset(asset.path, entry.size, entry.crc, seekable = stored)
            }
            null
        } catch (e: IOException) {
            AppLogger.w("InstalledWebAssets", "Cannot resolve packaged asset metadata", e)
            null
        }
    }

    @Synchronized
    fun extractionIndex(root: String): List<StartupAsset>? {
        val prefix = "assets/$root/"
        val entries = linkedMapOf<String, StartupAsset>()
        try {
            for (path in paths) {
                val files = archive(path).entries()
                while (files.hasMoreElements()) {
                    val entry = files.nextElement()
                    if (entry.isDirectory || !entry.name.startsWith(prefix)) continue
                    val relative = entry.name.substring(prefix.length)
                    if (relative.isEmpty() || safeSiteRelativePath(relative) != relative || '\\' in relative) return null
                    entries[relative] = StartupAsset(relative, entry.size, entry.crc)
                }
            }
        } catch (e: IOException) {
            AppLogger.w("InstalledWebAssets", "Cannot enumerate packaged site", e)
            return null
        }
        return entries.values.toList().takeIf { it.isNotEmpty() }
    }

    @Synchronized
    override fun close() {
        closed = true
        for (archive in archives.values) {
            try {
                archive.close()
            } catch (e: IOException) {
                AppLogger.w("InstalledWebAssets", "Cannot close archive", e)
            }
        }
        archives.clear()
    }
}
