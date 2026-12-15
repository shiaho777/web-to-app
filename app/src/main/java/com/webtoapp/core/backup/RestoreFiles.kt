package com.webtoapp.core.backup

import com.webtoapp.core.logging.AppLogger
import java.io.File
import java.io.IOException

internal class RestoreFiles {
    private val previous = mutableListOf<Pair<File, File?>>()
    val changed get() = previous.isNotEmpty()

    fun replace(source: File, target: File) {
        val parent = requireNotNull(target.parentFile)
        if (!parent.isDirectory && !parent.mkdirs()) throw IOException(parent.path)
        if (target.exists() && !target.isFile) throw IOException(target.path)
        val saved = if (target.exists()) {
            val copy = File.createTempFile(".restore-", ".previous", parent)
            if (!target.renameTo(copy)) {
                copy.delete()
                throw IOException(target.path)
            }
            copy
        } else null
        previous += target to saved
        if (!source.renameTo(target)) source.copyTo(target)
    }

    fun rollback() {
        for ((target, saved) in previous.asReversed()) {
            val restored = if (saved == null) !target.exists() || target.delete() else saved.renameTo(target)
            if (!restored) AppLogger.e("RestoreFiles", "Failed to roll back ${target.name}")
        }
    }

    fun finish() {
        for ((_, saved) in previous) {
            if (saved != null && !saved.delete()) AppLogger.w("RestoreFiles", "Could not remove ${saved.name}")
        }
    }
}
