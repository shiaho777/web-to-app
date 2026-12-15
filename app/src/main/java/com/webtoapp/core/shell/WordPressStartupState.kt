package com.webtoapp.core.shell

import android.database.sqlite.SQLiteDatabase
import java.io.File

internal fun hasInstalledWordPressDatabase(directory: File): Boolean {
    val database = File(directory, "wp-content/database/.ht.sqlite")
    if (!database.isFile || database.length() == 0L) return false
    return runCatching {
        SQLiteDatabase.openDatabase(
            database.absolutePath, null,
            SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
        ).use { db ->
            db.rawQuery(
                "SELECT option_value FROM wp_options WHERE option_name = 'siteurl' AND option_value <> '' LIMIT 1",
                null
            ).use { cursor ->
                cursor.moveToFirst() && db.rawQuery("SELECT ID FROM wp_users LIMIT 1", null).use { it.moveToFirst() }
            }
        }
    }.getOrDefault(false)
}
