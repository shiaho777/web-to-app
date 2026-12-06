package com.webtoapp.core.apkbuilder

import com.webtoapp.core.shell.StartupAsset
import com.webtoapp.core.shell.StartupAssetIndex
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal class StartupIndexedZipOutputStream(output: OutputStream) : ZipOutputStream(output) {
    private var recorded: Pair<String, ZipEntry>? = null
    private val indices = linkedMapOf<String, MutableList<StartupAsset>>()
    private val sha256 by lazy { MessageDigest.getInstance("SHA-256") }
    private var hashEntry = false

    override fun putNextEntry(entry: ZipEntry) {
        super.putNextEntry(entry)
        recorded = StartupAssetIndex.rootFor(entry.name)?.let { it to entry }
        hashEntry = recorded?.first?.let(StartupAssetIndex::isWebRoot) == true && !entry.name.endsWith(".enc")
        if (hashEntry) sha256.reset()
    }

    override fun write(bytes: ByteArray, offset: Int, count: Int) {
        super.write(bytes, offset, count)
        if (hashEntry) sha256.update(bytes, offset, count)
    }

    override fun closeEntry() {
        super.closeEntry()
        val (root, entry) = recorded ?: return
        recorded = null
        val hash = if (hashEntry) sha256.digest().toHexString() else null
        hashEntry = false
        indices.getOrPut(root, ::mutableListOf).add(StartupAsset(
            entry.name.removePrefix("assets/$root/"), entry.size, entry.crc,
            sha256 = hash, seekable = hash != null && entry.method == ZipEntry.STORED
        ))
    }

    fun writeStartupIndices() {
        closeEntry()
        for ((root, entries) in indices) {
            if (entries.size > 200_000 || entries.sumOf { 15L + it.path.length * 3L + (it.sha256?.length ?: 0) + 2 } > 8 * 1024 * 1024 ||
                entries.any { entry ->
                    entry.path.length !in 1..2048 || entry.path.any { it == '\\' || it == '\u0000' } ||
                        entry.path.split('/').any { it.isEmpty() || it == "." || it == ".." }
                }
            ) continue
            val entry = ZipEntry("assets/${StartupAssetIndex.path(root)}")
            putNextEntry(entry)
            StartupAssetIndex.write(this, entries)
            closeEntry()
        }
    }
}
