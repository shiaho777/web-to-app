package com.webtoapp.core.engine.download

import com.webtoapp.core.crypto.toHexString
import com.webtoapp.util.SafeZip
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

internal object GeckoOmni {
    private const val LOCAL_HEADER = 0x504b0304
    private const val CENTRAL_HEADER = 0x504b0102
    private const val MAX_INDEX = 4 * 1024 * 1024
    private const val MAX_PREF = 1024L * 1024
    private val commonPrefs142 = listOf(
        "0c39e3f506fa6584c7918753c76b4debedf7ccfac00d7428af89ff954a5cbca6",
        "5bafa5fa46762b3bb148f6fa5758b79b18ee6eee4eec0bdc0d86c175ab2b9eae"
    )

    fun preferences(abi: String) = listOf("$abi/greprefs.js", "defaults/pref/$abi/geckoview-prefs.js")

    private val names = GeckoEngineDownloader.SUPPORTED_ABIS.flatMap(::preferences).toSet()

    private fun supported(entries: Set<String>) =
        GeckoEngineDownloader.SUPPORTED_ABIS.filterTo(mutableSetOf()) { entries.containsAll(preferences(it)) }

    private fun DataInputStream.localEntries() {
        mark(50)
        if (readInt() == LOCAL_HEADER) {
            reset()
            return
        }
        if (readInt() != CENTRAL_HEADER || skipBytes(38) != 38) throw IOException("Invalid omni.ja")
        val offset = Integer.reverseBytes(readInt())
        if (offset !in 72..MAX_INDEX || skipBytes(offset - 50) != offset - 50) {
            throw IOException("Invalid omni.ja directory")
        }
    }

    private fun extract(input: InputStream, common: ZipOutputStream? = null): Map<String, ByteArray> {
        val guard = SafeZip.EntryGuard(maxTotalBytes = 192L * 1024 * 1024)
        val prefs = linkedMapOf<String, ByteArray>()
        val buffer = ByteArray(65536)
        DataInputStream(input.buffered(buffer.size)).use { data ->
            data.localEntries()
            ZipInputStream(data).use { zip ->
                while (true) {
                    val name = zip.nextEntry?.name ?: break
                    guard.onEntry()
                    if (name in names) {
                        val bytes = guard.readBytes(zip, MAX_PREF)
                        if (bytes.isEmpty() || prefs.put(name, bytes) != null) throw IOException(name)
                    } else {
                        common?.putNextEntry(ZipEntry(name).apply { time = 0L })
                        while (true) {
                            val read = zip.read(buffer)
                            if (read < 0) break
                            guard.onBytes(read)
                            common?.write(buffer, 0, read)
                        }
                        common?.closeEntry()
                    }
                }
            }
        }
        return prefs
    }

    fun packaged(input: InputStream): Set<String> = supported(extract(input).keys)

    fun installed(file: File): Set<String> {
        if (!file.isFile) return emptySet()
        return try {
            if (optimized(file)) return optimizedAbis(file)
            ZipFile(file).use { zip ->
                supported(names.filterTo(mutableSetOf()) { (zip.getEntry(it)?.size ?: 0) in 1..MAX_PREF })
            }
        } catch (_: IOException) {
            emptySet()
        }
    }

    fun optimized(file: File) = DataInputStream(file.inputStream()).use { it.readInt() != LOCAL_HEADER }

    private fun optimizedAbis(file: File): Set<String> {
        val entries = mutableSetOf<String>()
        DataInputStream(file.inputStream().buffered(65536)).use { data ->
            fun short() = java.lang.Short.reverseBytes(data.readShort()).toInt() and 0xffff
            data.readInt()
            var offset = 4
            while (offset < MAX_INDEX) {
                val header = data.readInt()
                if (header == 0x504b0506) return supported(entries)
                if (header != CENTRAL_HEADER || data.skipBytes(20) != 20) break
                val size = Integer.reverseBytes(data.readInt())
                val length = short()
                val trailing = short() + short()
                if (data.skipBytes(12) != 12) break
                val name = ByteArray(length)
                data.readFully(name)
                if (size in 1..MAX_PREF) {
                    val path = name.toString(Charsets.UTF_8)
                    if (path in names) entries.add(path)
                }
                if (data.skipBytes(trailing) != trailing) break
                offset += 46 + length + trailing
            }
        }
        throw IOException("Invalid omni.ja directory")
    }

    fun merge(previous: File?, incoming: File, abi: String, output: File, version: String) {
        val retained = if (previous != null && installed(previous).isNotEmpty()) {
            extract(previous.inputStream())
        } else emptyMap()
        ZipOutputStream(output.outputStream().buffered(65536)).use { out ->
            val incomingPrefs = extract(incoming.inputStream(), out)
            val paths = preferences(abi)
            if (!incomingPrefs.keys.containsAll(paths)) throw IOException("omni.ja: $abi")
            val prefs = (retained + incomingPrefs).toMutableMap()
            val hashes = paths.map { MessageDigest.getInstance("SHA-256").digest(incomingPrefs.getValue(it)).toHexString() }
            if (version == "142.0.20250827004350" && hashes == commonPrefs142) {
                for (target in GeckoEngineDownloader.SUPPORTED_ABIS) {
                    preferences(target).forEachIndexed { index, name ->
                        if (name !in prefs) prefs[name] = incomingPrefs.getValue(paths[index])
                    }
                }
            }
            for ((name, bytes) in prefs.toSortedMap()) {
                out.putNextEntry(ZipEntry(name).apply { time = 0L })
                out.write(bytes)
                out.closeEntry()
            }
        }
        if (abi !in installed(output)) throw IOException("omni.ja: $abi")
    }
}
