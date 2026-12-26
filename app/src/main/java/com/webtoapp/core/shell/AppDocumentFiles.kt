package com.webtoapp.core.shell

import android.os.ParcelFileDescriptor
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants.*
import android.system.StructStat
import java.io.File
import java.io.FileNotFoundException

internal class AppDocumentFiles(
    val base: File,
    val folders: List<String>,
    val logs: Boolean = false,
    val runtime: Boolean = false
) {
    fun accepts(name: String): Boolean {
        if (name.isBlank() || name.startsWith('.') || name.any { it == '/' || it == '\\' || it.isISOControl() }) return false
        if (name.toByteArray().size > 255) return false
        if (logs) return name.startsWith("run_") && name.endsWith(".log")
        if (!runtime) return true
        val lower = name.lowercase()
        return databaseSuffixes.none { lower.endsWith(it) }
    }

    private fun pin(directory: File): ParcelFileDescriptor {
        val fd = Os.open(directory.path, O_RDONLY or O_CLOEXEC or O_NONBLOCK or O_NOFOLLOW, 0)
        return try {
            if (!S_ISDIR(Os.fstat(fd).st_mode)) throw FileNotFoundException()
            ParcelFileDescriptor.dup(fd)
        } finally {
            Os.close(fd)
        }
    }

    private fun ParcelFileDescriptor.directory() = File("/proc/self/fd/$fd")

    fun <T> directory(parts: List<String>, action: (File) -> T): T {
        var current = pin(base)
        try {
            for ((index, name) in (folders + parts).withIndex()) {
                val child = File(current.directory(), name)
                if (index < folders.size) {
                    try {
                        Os.mkdir(child.path, S_IRWXU)
                    } catch (error: ErrnoException) {
                        if (error.errno != EEXIST) throw error
                    }
                } else if (logs || !accepts(name)) {
                    throw FileNotFoundException()
                }
                val next = pin(child)
                current.close()
                current = next
            }
            return action(current.directory())
        } finally {
            current.close()
        }
    }

    fun stat(file: File): StructStat? {
        if (!accepts(file.name)) return null
        val info = try {
            Os.lstat(file.path)
        } catch (error: ErrnoException) {
            if (error.errno == ENOENT) return null
            throw error
        }
        return info.takeIf { (S_ISREG(it.st_mode) && it.st_nlink == 1L) || (!logs && S_ISDIR(it.st_mode)) }
    }

    fun <T> entry(parts: List<String>, action: (File, StructStat) -> T): T {
        if (parts.isEmpty()) return directory(parts) { action(it, Os.stat(it.path)) }
        return directory(parts.dropLast(1)) { parent ->
            val file = File(parent, parts.last())
            action(file, stat(file) ?: throw FileNotFoundException())
        }
    }

    fun open(file: File, mode: String): ParcelFileDescriptor {
        val flags = when (mode) {
            "r" -> O_RDONLY
            "w", "wt" -> O_WRONLY
            "wa" -> O_WRONLY or O_APPEND
            "rw", "rwt" -> O_RDWR
            else -> throw FileNotFoundException()
        }
        val fd = Os.open(file.path, flags or O_NOFOLLOW or O_CLOEXEC or O_NONBLOCK, 0)
        return try {
            val stat = Os.fstat(fd)
            if (!S_ISREG(stat.st_mode) || stat.st_nlink != 1L) throw FileNotFoundException()
            if (mode == "w" || mode == "wt" || mode == "rwt") Os.ftruncate(fd, 0)
            ParcelFileDescriptor.dup(fd)
        } finally {
            Os.close(fd)
        }
    }

    fun create(parent: File, name: String, directory: Boolean): String {
        require(accepts(name))
        val dot = if (directory) -1 else name.lastIndexOf('.')
        for (index in 0..9999) {
            val candidate = when {
                index == 0 -> name
                dot > 0 -> name.take(dot) + " ($index)" + name.substring(dot)
                else -> "$name ($index)"
            }
            val file = File(parent, candidate)
            if (if (directory) file.mkdir() else file.createNewFile()) return candidate
            if (!exists(file)) throw FileNotFoundException()
        }
        throw FileNotFoundException()
    }

    fun rename(file: File, name: String) {
        require(accepts(name))
        if (file.name == name) return
        val target = File(file.parentFile, name)
        if (exists(target)) throw FileNotFoundException()
        Os.rename(file.path, target.path)
    }

    private fun exists(file: File): Boolean = try {
        Os.lstat(file.path)
        true
    } catch (error: ErrnoException) {
        if (error.errno != ENOENT) throw error
        false
    }

    fun delete(file: File, info: StructStat) {
        if (S_ISDIR(info.st_mode)) {
            pin(file).use { pinned ->
                val children = pinned.directory().listFiles() ?: throw FileNotFoundException()
                for (child in children) delete(child, stat(child) ?: throw FileNotFoundException())
            }
            Os.remove(file.path)
        } else {
            Os.remove(file.path)
        }
    }

    private companion object {
        val databaseSuffixes = listOf(".sqlite", ".sqlite3", ".db", ".db3", "-wal", "-shm", "-journal")
    }
}
