package com.webtoapp.core.shell

import android.content.Context
import android.content.res.AssetManager
import com.webtoapp.core.crypto.AssetDecryptor
import com.webtoapp.core.i18n.Strings
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.CRC32
import java.util.zip.CheckedInputStream

internal fun extractIndexedProject(
    context: Context,
    root: String,
    destination: File,
    installed: List<StartupAsset>? = null
): Boolean {
    val layout = ProjectAssetLayout(context.assets, root)
    val index = installed ?: layout.index ?: return false
    if (destination.exists() && destination.list().orEmpty().isNotEmpty()) return false
    val parent = requireNotNull(destination.parentFile)
    check(parent.isDirectory || parent.mkdirs())
    val staging = File.createTempFile(".wta-project-", ".staging", parent)
    check(staging.delete() && staging.mkdir())
    try {
        val extractor = ProjectAssetExtractor(context, root, staging, layout)
        for (entry in index) extractor.extract(entry.path, entry)
        check(!destination.exists() || destination.delete())
        check(staging.renameTo(destination))
        return true
    } finally {
        if (staging.exists()) staging.deleteRecursively()
    }
}

internal class ProjectAssetExtractor(
    private val context: Context,
    private val root: String,
    private val destination: File,
    private val layout: ProjectAssetLayout = ProjectAssetLayout(context.assets, root)
) {
    private val decryptor by lazy { AssetDecryptor(context) }
    private val buffer = ByteArray(64 * 1024)
    private val targets = HashSet<String>()

    fun extract(path: String, entry: StartupAsset? = null, source: InputStream? = null) {
        val assetPath = "$root/$path"
        val encrypted = layout.encrypted(path, entry?.encrypted)
        val name = layout.target(path, encrypted)
        check(targets.add(name)) { "Duplicate project asset: $assetPath" }
        val target = File(destination, name)
        val folder = requireNotNull(target.parentFile)
        check(folder.isDirectory || folder.mkdirs()) { "Cannot create directory for $assetPath" }
        try {
            if (encrypted) {
                val asset = decryptor.openEncryptedAsset(assetPath, logMissing = false)
                    ?: throw IOException(Strings.cryptoDecryptFailed.format(assetPath))
                asset.use {
                    val written = transfer(asset.stream, target)
                    if (asset.length >= 0 && written != asset.length) throw IOException("Length mismatch")
                }
            } else {
                fun write(input: InputStream) {
                    if (entry == null) {
                        transfer(input, target)
                        return
                    }
                    val checked = CheckedInputStream(input, CRC32())
                    val written = transfer(checked, target)
                    if (written != entry.size || checked.checksum.value != entry.crc) {
                        throw IOException("Size or CRC mismatch")
                    }
                }
                if (source != null) write(source)
                else context.assets.open(assetPath, AssetManager.ACCESS_STREAMING).use(::write)
            }
        } catch (error: java.security.GeneralSecurityException) {
            target.delete()
            throw IOException(Strings.cryptoDecryptFailed.format(assetPath), error)
        } catch (error: IOException) {
            target.delete()
            throw IOException("${Strings.readFileFailed} ($assetPath) ${error.message}", error)
        }
    }

    private fun transfer(input: InputStream, target: File): Long = target.outputStream().use { output ->
        var copied = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            output.write(buffer, 0, read)
            copied += read
        }
        copied
    }
}
