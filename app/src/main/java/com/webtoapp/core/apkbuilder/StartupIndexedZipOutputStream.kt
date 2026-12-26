package com.webtoapp.core.apkbuilder

import com.webtoapp.core.crypto.CryptoConstants
import com.webtoapp.core.shell.StartupAsset
import com.webtoapp.core.shell.StartupAssetIndex
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal class EncryptedAssetEntry(path: String) : ZipEntry(path + CryptoConstants.ENCRYPTED_EXTENSION) {
    init {
        method = DEFLATED
    }
}

private class ArchiveOutput(private val output: OutputStream) : OutputStream() {
    var position = 0L
        private set

    override fun write(value: Int) {
        output.write(value)
        position++
    }

    override fun write(bytes: ByteArray, offset: Int, count: Int) {
        output.write(bytes, offset, count)
        position += count
    }

    override fun flush() = output.flush()
    override fun close() = output.close()
}

internal class StartupIndexedZipOutputStream private constructor(
    private val archive: ArchiveOutput
) : ZipOutputStream(archive) {
    constructor(output: OutputStream) : this(ArchiveOutput(output))

    private var entryOpen = false
    val transferBuffer = ByteArray(64 * 1024)
    private var recorded: Pair<String, ZipEntry>? = null
    private val indices = linkedMapOf<String, MutableList<StartupAsset>>()
    private val sha256 by lazy { MessageDigest.getInstance("SHA-256") }

    private fun alignStored(entry: ZipEntry) {
        val alignment = if (entry.name.startsWith("lib/") && entry.name.endsWith(".so")) 16384 else 4
        val extra = entry.extra ?: byteArrayOf()
        val offset = archive.position + 30 + entry.name.toByteArray(Charsets.UTF_8).size + extra.size
        if (offset % alignment == 0L) return
        val padding = (alignment - (offset + 6) % alignment).toInt() % alignment
        val field = ByteBuffer.allocate(extra.size + 6 + padding).order(ByteOrder.LITTLE_ENDIAN)
        field.put(extra)
        field.putShort(0xd935.toShort())
        field.putShort((padding + 2).toShort())
        field.putShort(alignment.toShort())
        entry.extra = field.array()
    }

    override fun putNextEntry(entry: ZipEntry) {
        if (entryOpen) closeEntry()
        if (entry.method == ZipEntry.STORED && !entry.isDirectory) alignStored(entry)
        super.putNextEntry(entry)
        entryOpen = true
        recorded = StartupAssetIndex.rootFor(entry.name)?.let { it to entry }
        if (recorded != null) sha256.reset()
    }

    override fun write(bytes: ByteArray, offset: Int, count: Int) {
        super.write(bytes, offset, count)
        if (recorded != null) sha256.update(bytes, offset, count)
    }

    override fun closeEntry() {
        super.closeEntry()
        entryOpen = false
        val (root, entry) = recorded ?: return
        recorded = null
        val hash = sha256.digest().toHexString()
        indices.getOrPut(root, ::mutableListOf).add(StartupAsset(
            entry.name.removePrefix("assets/$root/"), entry.size, entry.crc,
            sha256 = hash,
            seekable = entry !is EncryptedAssetEntry && entry.method == ZipEntry.STORED,
            encrypted = entry is EncryptedAssetEntry
        ))
    }

    fun writeStartupIndices() {
        closeEntry()
        for ((root, entries) in indices) {
            sha256.reset()
            for (asset in entries.sortedBy { it.path }) {
                sha256.update(asset.path.toByteArray())
                sha256.update(0)
                if (asset.path.endsWith(CryptoConstants.ENCRYPTED_EXTENSION)) {
                    sha256.update(if (asset.encrypted == true) 1.toByte() else 0.toByte())
                }
                sha256.update(requireNotNull(asset.sha256).toByteArray())
            }
            val digest = sha256.digest().toHexString()
            putNextEntry(ZipEntry("assets/${StartupAssetIndex.digestPath(root)}"))
            write(digest.toByteArray())
            closeEntry()
            if (entries.size > 200_000 || entries.sumOf { 15L + it.path.length * 3L + (it.sha256?.length ?: 0) + 2 } > 8 * 1024 * 1024 ||
                entries.any { entry ->
                    entry.path.length !in 1..2048 || entry.path.any { it == '\\' || it == '\u0000' } ||
                        entry.path.split('/').any { it.isEmpty() || it == "." || it == ".." }
                }
            ) continue
            val entry = ZipEntry("assets/${StartupAssetIndex.path(root)}")
            putNextEntry(entry)
            StartupAssetIndex.write(this, entries.map {
                if (it.encrypted == true) it.copy(sha256 = null) else it
            })
            closeEntry()
        }
    }
}
