package com.webtoapp.core.apkbuilder

import com.webtoapp.core.shell.StartupAsset
import com.webtoapp.core.shell.StartupAssetIndex
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal class StartupIndexedZipOutputStream(output: OutputStream) : ZipOutputStream(output) {
    private var recorded: Pair<String, ZipEntry>? = null
    private val indices = linkedMapOf<String, MutableList<StartupAsset>>()

    override fun putNextEntry(entry: ZipEntry) {
        super.putNextEntry(entry)
        recorded = StartupAssetIndex.rootFor(entry.name)?.let { it to entry }
    }

    override fun closeEntry() {
        super.closeEntry()
        val (root, entry) = recorded ?: return
        recorded = null
        indices.getOrPut(root, ::mutableListOf).add(
            StartupAsset(entry.name.removePrefix("assets/$root/"), entry.size, entry.crc)
        )
    }

    fun writeStartupIndices() {
        closeEntry()
        for ((root, entries) in indices) {
            if (entries.size > 200_000 || entries.sumOf { 14L + it.path.length * 3L } > 8 * 1024 * 1024 ||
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
