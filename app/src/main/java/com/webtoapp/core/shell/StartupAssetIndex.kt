package com.webtoapp.core.shell

import com.webtoapp.core.crypto.CryptoConstants
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream

internal data class StartupAsset(
    val path: String,
    val size: Long,
    val crc: Long,
    val sha256: String? = null,
    val seekable: Boolean = false,
    val encrypted: Boolean? = null
)

internal object StartupAssetIndex {
    private const val VERSION = 3
    private const val FLAG_HASH = 1
    private const val FLAG_SEEKABLE = 2
    private const val FLAG_ENCRYPTED = 4
    private const val MAX_ENTRIES = 200_000
    private val sha256Pattern = Regex("[a-f0-9]{64}")
    private val projectRoots = setOf("html", "frontend_app", "wordpress", "nodejs_app", "php_app", "python_app", "go_app")

    fun rootFor(apkPath: String): String? {
        if (!apkPath.startsWith("assets/") || apkPath.endsWith('/')) return null
        val path = apkPath.removePrefix("assets/")
        if (path.startsWith("python_runtime/lib/")) return "python_runtime/lib"
        val first = path.substringBefore('/')
        val root = if (first == "multiweb_sites") {
            val components = path.split('/', limit = 4)
            if (components.size < 4 || components[2] !in projectRoots) return null
            components.take(3).joinToString("/")
        } else {
            if (first !in projectRoots || path == first) return null
            first
        }
        return root.takeIf(::validPath)
    }

    fun path(root: String): String = "wta_startup/assets/$root.bin"

    fun digestPath(root: String): String = "wta_startup/digests/$root.sha256"

    fun write(output: OutputStream, entries: List<StartupAsset>) {
        require(entries.size in 1..MAX_ENTRIES)
        DataOutputStream(output).apply {
            writeByte(VERSION)
            writeInt(entries.size)
            entries.forEach { entry ->
                require(validPath(entry.path))
                writeUTF(entry.path)
                writeLong(entry.size)
                writeInt(entry.crc.toInt())
                val hash = entry.sha256
                var flags = if (hash != null) FLAG_HASH else 0
                if (entry.seekable) flags = flags or FLAG_SEEKABLE
                if (entry.encrypted == true) {
                    require(flags == 0 && entry.path.endsWith(CryptoConstants.ENCRYPTED_EXTENSION))
                    flags = FLAG_ENCRYPTED
                }
                writeByte(flags)
                if (hash != null) {
                    require(sha256Pattern.matches(hash))
                    writeUTF(hash)
                }
            }
        }
    }

    fun read(input: InputStream): List<StartupAsset> {
        val source = DataInputStream(input.buffered())
        val version = source.readUnsignedByte()
        require(version in 1..VERSION)
        val count = source.readInt()
        require(count in 1..MAX_ENTRIES)
        val entries = List(count) {
            val path = source.readUTF()
            require(validPath(path))
            val size = source.readLong()
            require(size >= 0)
            val crc = source.readInt().toLong() and 0xffffffff
            val flags = if (version >= 2) source.readUnsignedByte() else 0
            val hash = if (flags and FLAG_HASH != 0) source.readUTF().also { require(sha256Pattern.matches(it)) } else null
            val encrypted = if (version >= 3) flags and FLAG_ENCRYPTED != 0 else null
            if (encrypted == true) require(flags == FLAG_ENCRYPTED && path.endsWith(CryptoConstants.ENCRYPTED_EXTENSION))
            StartupAsset(path, size, crc, hash, flags and FLAG_SEEKABLE != 0, encrypted)
        }
        require(source.read() == -1)
        require(entries.map { it.path }.toSet().size == entries.size)
        return entries
    }

    internal fun validPath(value: String): Boolean =
        value.length in 1..2048 && value.none { it == '\\' || it == '\u0000' } &&
            value.split('/').none { it.isEmpty() || it == "." || it == ".." }
}
