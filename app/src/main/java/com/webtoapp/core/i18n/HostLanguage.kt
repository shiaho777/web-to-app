package com.webtoapp.core.i18n

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

object HostLanguage {

    private const val TAG = "HostLanguage"

    fun apply(context: Context, language: AppLanguage) {
        Strings.setLanguage(language)
        Strings.attachContext(context, language)
    }

    internal suspend fun load(context: Context): AppLanguage =
        LanguageManager.getInstance(context).getCurrentLanguage()

    fun applyBlocking(context: Context, pending: Deferred<AppLanguage>? = null) {
        try {
            val language = if (pending != null) {
                runBlocking { pending.await() }
            } else {
                runBlocking(Dispatchers.IO) { load(context) }
            }
            apply(context, language)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to apply saved language", e)
        }
    }
}
