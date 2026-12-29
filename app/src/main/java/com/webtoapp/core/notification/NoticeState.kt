package com.webtoapp.core.notification

import android.content.Context
import android.util.AtomicFile
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.RandomAccessFile
import java.nio.channels.OverlappingFileLockException
import java.security.MessageDigest

internal object NoticeState {
    fun hash(value: String) = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray()).joinToString("") { "%02x".format(it) }

    @Synchronized
    fun <T> update(context: Context, action: (JSONObject) -> T): T {
        val dir = context.noBackupFilesDir
        return RandomAccessFile(File(dir, "notice-state.lock"), "rw").use { handle ->
            val lock = handle.channel.lock()
            try {
                val file = AtomicFile(File(dir, "notice-state.json"))
                val state = try {
                    JSONObject(String(file.readFully(), Charsets.UTF_8))
                } catch (_: FileNotFoundException) {
                    val old = context.getSharedPreferences("smart-notification-receipts", Context.MODE_PRIVATE)
                    JSONObject().put("seen", old.getString("seen", "")).put("paused", old.getBoolean("paused", false))
                }
                val before = state.toString()
                val result = action(state)
                val after = state.toString()
                if (after != before) {
                    val output = file.startWrite()
                    try {
                        output.write(after.toByteArray())
                        file.finishWrite(output)
                    } catch (error: Exception) {
                        file.failWrite(output)
                        throw error
                    }
                }
                result
            } finally {
                lock.release()
            }
        }
    }

    fun paused(context: Context) = update(context) { it.optBoolean("paused") }

    fun acquire(context: Context): RandomAccessFile? {
        val handle = RandomAccessFile(File(context.noBackupFilesDir, "notice-stream.lock"), "rw")
        try {
            if (handle.channel.tryLock() != null) return handle
        } catch (_: OverlappingFileLockException) {
            handle.close()
            return null
        } catch (error: Exception) {
            handle.close()
            throw error
        }
        handle.close()
        return null
    }

    fun listening(context: Context): Boolean {
        val handle = acquire(context) ?: return true
        handle.close()
        return false
    }
}
