package com.webtoapp.core.shell

import android.content.Context
import com.webtoapp.core.crypto.AssetDecryptor
import com.webtoapp.core.crypto.CryptoConstants
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream
import java.util.zip.CRC32
import java.util.zip.CheckedInputStream

internal fun extractIndexedProject(
    context: Context,
    root: String,
    destination: File,
    installed: List<StartupAsset>? = null
): Boolean {
    val assets = context.assets
    val index = installed ?: try {
        assets.open(StartupAssetIndex.path(root)).use(StartupAssetIndex::read)
    } catch (_: FileNotFoundException) {
        return false
    } catch (_: java.io.IOException) {
        return false
    } catch (_: IllegalArgumentException) {
        return false
    }
    if (destination.exists() && destination.list().orEmpty().isNotEmpty()) return false
    val parent = requireNotNull(destination.parentFile)
    check(parent.isDirectory || parent.mkdirs())
    val staging = File.createTempFile(".wta-project-", ".staging", parent)
    check(staging.delete() && staging.mkdir())
    val decryptor by lazy { AssetDecryptor(context) }
    val buffer = ByteArray(64 * 1024)
    try {
        val targetPaths = HashSet<String>(index.size)
        for (entry in index) {
            val assetPath = "$root/${entry.path}"
            val encrypted = entry.path.endsWith(CryptoConstants.ENCRYPTED_EXTENSION)
            val targetPath = entry.path.removeSuffix(CryptoConstants.ENCRYPTED_EXTENSION)
            check(targetPaths.add(targetPath))
            val target = File(staging, targetPath)
            val folder = requireNotNull(target.parentFile)
            check(folder.isDirectory || folder.mkdirs())
            if (encrypted && decryptor.isEncrypted(assetPath.removeSuffix(CryptoConstants.ENCRYPTED_EXTENSION))) {
                val asset = checkNotNull(decryptor.openEncryptedAsset(assetPath, logMissing = false))
                asset.use {
                    val written = transferStartupAsset(asset.stream, target, buffer)
                    check(asset.length < 0 || asset.length == written)
                }
            } else {
                assets.open(assetPath, android.content.res.AssetManager.ACCESS_STREAMING).use { input ->
                    val checked = CheckedInputStream(input, CRC32())
                    val written = transferStartupAsset(checked, target, buffer)
                    check(written == entry.size && checked.checksum.value == entry.crc)
                }
            }
        }
        check(!destination.exists() || destination.delete())
        check(staging.renameTo(destination))
        return true
    } finally {
        if (staging.exists()) staging.deleteRecursively()
    }
}

private fun transferStartupAsset(input: InputStream, target: File, buffer: ByteArray): Long =
    target.outputStream().use { output ->
        var copied = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            output.write(buffer, 0, read)
            copied += read
        }
        copied
    }
