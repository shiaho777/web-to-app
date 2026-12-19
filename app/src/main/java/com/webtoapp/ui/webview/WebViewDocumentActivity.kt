package com.webtoapp.ui.webview

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.core.content.ContextCompat
import com.webtoapp.WebToAppApplication
import com.webtoapp.core.logging.AppLogger

open class WebViewDocumentActivity : WebViewActivity() {

    companion object {
        private const val CLOSE_DOCUMENTS = "com.webtoapp.CLOSE_PREVIEW_DOCUMENTS"

        internal fun removeEmptyDocumentTasks(context: Context) {
            val manager = context.getSystemService(ActivityManager::class.java) ?: return
            val documents = PreviewTrust.entries.map { ComponentName(context, it.activity(document = true)) }
            val tasks = try {
                manager.appTasks
            } catch (e: SecurityException) {
                AppLogger.w("WebViewDocumentActivity", "Cannot list preview tasks", e)
                return
            }
            for (task in tasks) {
                try {
                    val info = task.taskInfo ?: continue
                    if (info.numActivities == 0 && info.baseIntent?.component in documents) {
                        task.finishAndRemoveTask()
                    }
                } catch (e: IllegalArgumentException) {
                    AppLogger.d("WebViewDocumentActivity", "Preview task no longer available: ${e.message}")
                } catch (e: SecurityException) {
                    AppLogger.w("WebViewDocumentActivity", "Cannot clean up preview task", e)
                }
            }
        }

        fun finishAllDocumentTasks() {
            val context = WebToAppApplication.getInstance()
            context.sendBroadcast(Intent(CLOSE_DOCUMENTS).setPackage(context.packageName))
        }
    }

    internal var launchedFromShortcut: Boolean = false
        private set

    private val closeDocuments = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!launchedFromShortcut && !isFinishing) finishAndRemoveTask()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        launchedFromShortcut = intent.getBooleanExtra(EXTRA_SHORTCUT_TASK, false)
        super.onCreate(savedInstanceState)
        ContextCompat.registerReceiver(this, closeDocuments, IntentFilter(CLOSE_DOCUMENTS), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onDestroy() {
        unregisterReceiver(closeDocuments)
        super.onDestroy()
    }
}
