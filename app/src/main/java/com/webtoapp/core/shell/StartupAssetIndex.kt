package com.webtoapp.core.shell

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream

internal data class StartupAsset(val path: String, val size: Long, val crc: Long)

internal object StartupAssetIndex {
    private const val VERSION = 1
    private const val MAX_ENTRIES = 200_000
    private val projectRoots = setOf("html", "frontend_app", "wordpress", "nodejs_app", "php_app", "python_app", "go_app")

    fun rootFor(apkPath: String): String? {
        if (!apkPath.startsWith("assets/") || apkPath.endsWith('/')) return null
        val path = apkPath.removePrefix("assets/")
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
            }
        }
    }

    fun read(input: InputStream): List<StartupAsset> {
        val source = DataInputStream(input.buffered())
        require(source.readUnsignedByte() == VERSION)
        val count = source.readInt()
        require(count in 1..MAX_ENTRIES)
        val entries = List(count) {
            val path = source.readUTF()
            require(validPath(path))
            val size = source.readLong()
            require(size >= 0)
            StartupAsset(path, size, source.readInt().toLong() and 0xffffffff)
        }
        require(source.read() == -1)
        require(entries.map { it.path }.toSet().size == entries.size)
        return entries
    }

    private fun validPath(value: String): Boolean =
        value.length in 1..2048 && value.none { it == '\\' || it == '\u0000' } &&
            value.split('/').none { it.isEmpty() || it == "." || it == ".." }
}
