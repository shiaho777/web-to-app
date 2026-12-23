package com.webtoapp.ui.shell

import android.content.Context
import android.content.res.AssetManager
import com.webtoapp.core.crypto.AssetDecryptor
import com.webtoapp.core.crypto.CryptoConstants
import com.webtoapp.core.shell.StartupAssetIndex
import com.webtoapp.core.webview.LocalHttpServer
import com.webtoapp.core.webview.PackagedWebEntryScan
import com.webtoapp.core.webview.PackagedWebMetadata
import com.webtoapp.core.webview.normalizePackagedWebEntry
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipFile

internal class PackagedWebSite private constructor(
    val entry: String,
    val encrypted: Boolean,
    val isolation: Boolean,
    val source: LocalHttpServer.MemorySite,
) {
    companion object {
        fun open(context: Context, root: String, configuredEntry: String, installed: InstalledWebAssets): PackagedWebSite? {
            val metadata = try {
                context.assets.open(PackagedWebMetadata.path(root)).use(PackagedWebMetadata::decode)
            } catch (_: IOException) {
                null
            }
            if (metadata != null && metadata.requested == normalizePackagedWebEntry(configuredEntry)) {
                return fromMetadata(context, installed, root, metadata)
            }
            val info = context.applicationInfo
            val prefix = "assets/$root/"
            val scan = PackagedWebEntryScan(configuredEntry)
            val apkPaths = listOf(info.sourceDir) + info.splitSourceDirs.orEmpty()
            val indexed = try {
                for (path in apkPaths) {
                    ZipFile(path).use { zip ->
                        val entries = zip.entries()
                        while (entries.hasMoreElements()) {
                            val entry = entries.nextElement()
                            if (!entry.isDirectory && entry.name.startsWith(prefix)) {
                                scan.add(entry.name.substring(prefix.length))
                            }
                        }
                    }
                }
                true
            } catch (_: IOException) {
                false
            }
            if (!indexed || !scan.hasFiles) {
                val catalog = catalogAssetTree(root) { context.assets.list(it) }
                if (catalog.files.isEmpty()) return null
                return PackagedWebSite(
                    catalog.resolveEntry(configuredEntry), catalog.encrypted, catalog.needsCrossOriginIsolation(),
                    source(context, installed, root, catalog.encrypted) { catalog.directories.contains(it) }
                )
            }

            return fromMetadata(context, installed, root, scan.metadata())
        }

        private fun fromMetadata(context: Context, installed: InstalledWebAssets, root: String, metadata: PackagedWebMetadata) =
            PackagedWebSite(
                metadata.entry, metadata.encrypted, metadata.isolation,
                source(context, installed, root, metadata.encrypted) { path -> context.assets.list("$root/$path").orEmpty().isNotEmpty() }
            )

        private fun source(
            context: Context,
            installed: InstalledWebAssets,
            root: String,
            encrypted: Boolean,
            containsDirectory: (String) -> Boolean,
        ): LocalHttpServer.MemorySite {
            val assets = context.assets
            val decryptor by lazy { AssetDecryptor(context) }
            val suffix = CryptoConstants.ENCRYPTED_EXTENSION
            val index by lazy {
                if (encrypted) emptyMap() else try {
                    assets.open(StartupAssetIndex.path(root)).use(StartupAssetIndex::read).associateBy { it.path }
                } catch (_: IOException) {
                    emptyMap()
                } catch (_: IllegalArgumentException) {
                    emptyMap()
                }
            }
            val resolved = ConcurrentHashMap<String, LocalHttpServer.MemorySite.MemoryEntry>()
            return LocalHttpServer.MemorySite(
                openFile = { path ->
                    resolved[path]?.let { return@MemorySite it }
                    val assetPath = "$root/$path"
                    val indexed = index[path]?.let { installed.resolve(root, it) }
                    val encryptedAsset = if (encrypted) decryptor.openEncryptedAsset(assetPath + suffix, logMissing = false) else null
                    when {
                        encryptedAsset != null -> LocalHttpServer.MemorySite.MemoryEntry(encryptedAsset.length) { encryptedAsset.stream }
                        indexed != null -> LocalHttpServer.MemorySite.MemoryEntry(
                            indexed.size,
                            etag = installed.validator(indexed),
                            immutable = indexed.sha256 != null && hasContentHashInFileName(path, indexed.sha256),
                            openAt = if (indexed.seekable) { offset -> openStoredAsset(assets, assetPath, offset) } else null
                        ) { assets.open(assetPath, AssetManager.ACCESS_STREAMING) }.also {
                            if (it.immutable) installed.noteImmutableResponse()
                            resolved[path] = it
                        }
                        else -> {
                            val stream = try {
                                assets.open(assetPath)
                            } catch (_: FileNotFoundException) {
                                null
                            }
                            stream?.let { LocalHttpServer.MemorySite.MemoryEntry(it.available().toLong()) { it } }
                        }
                    }
                },
                containsDirectory = containsDirectory,
                cacheControl = if (encrypted) "no-store" else "no-cache",
            )
        }

        private val fileHash = Regex("[a-f0-9]{16,64}")

        private fun hasContentHashInFileName(path: String, hash: String): Boolean =
            path.substringAfterLast('/').substringBeforeLast('.').split('.', '-', '_').any {
                fileHash.matches(it) && hash.startsWith(it)
            }

        private fun openStoredAsset(assets: AssetManager, path: String, offset: Long): InputStream {
            val descriptor = assets.openFd(path)
            return try {
                descriptor.createInputStream().apply { channel.position(descriptor.startOffset + offset) }
            } catch (error: IOException) {
                descriptor.close()
                throw error
            }
        }
    }
}
