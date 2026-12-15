package com.webtoapp.core.apkbuilder

import com.webtoapp.core.logging.AppLogger
import com.webtoapp.util.AppConstants
import java.io.Closeable
import java.io.File
import java.util.UUID
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal class ApkPublication(directory: File, name: String, version: String) : Closeable {
    private val id = UUID.randomUUID().toString()
    private val safeVersion = version.replace(Regex("[^A-Za-z0-9._+-]"), "_").take(48)
    private val base = "${AppConstants.sanitizeFileName(name)}_v${safeVersion}_$id"
    val apk = File(directory, "$base.APK")
    val metadata = File(directory, "$base.build.json")
    private val staging = File(directory, ".pending-$id").apply { check(mkdir()) }
    val stagedApk = File(staging, apk.name)

    suspend fun publish(stagedMetadata: File, recordIdentity: suspend () -> Unit) {
        currentCoroutineContext().ensureActive()
        check(stagedApk.isFile && stagedApk.length() > 0 && !apk.exists() && !metadata.exists())
        check(stagedMetadata.renameTo(metadata))
        var moved = false
        var committed = false
        try {
            check(stagedApk.renameTo(apk))
            moved = true
            recordIdentity()
            committed = true
        } finally {
            if (!committed) {
                if (moved && !apk.delete()) AppLogger.w("ApkPublication", "Could not roll back ${apk.name}")
                if (!metadata.delete()) AppLogger.w("ApkPublication", "Could not roll back ${metadata.name}")
            }
        }
    }

    override fun close() {
        if (!staging.deleteRecursively()) AppLogger.w("ApkPublication", "Could not remove ${staging.name}")
    }
}
