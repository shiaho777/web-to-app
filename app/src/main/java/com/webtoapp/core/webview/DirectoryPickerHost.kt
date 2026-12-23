package com.webtoapp.core.webview

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.webtoapp.core.logging.AppLogger

class DirectoryPickerHost(private val activity: ComponentActivity) {
    private var pending: ((Uri?) -> Unit)? = null

    private val launcher = activity.registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        val callback = pending
        pending = null
        callback?.invoke(uri)
    }

    private var permissionPending: (() -> Unit)? = null
    private val permissions = activity.registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val callback = permissionPending
        permissionPending = null
        callback?.invoke()
    }

    fun requestMedia(names: Array<String>, onResult: () -> Unit): Boolean {
        if (activity.isDestroyed || activity.isFinishing || pending != null || permissionPending != null) return false
        permissionPending = onResult
        return try {
            permissions.launch(names)
            true
        } catch (e: Exception) {
            AppLogger.w(TAG, "Media permission request failed", e)
            permissionPending = null
            false
        }
    }

    fun pick(onResult: (Uri?) -> Unit) = activity.runOnUiThread {
        if (activity.isDestroyed || activity.isFinishing || pending != null || permissionPending != null) {
            onResult(null)
            return@runOnUiThread
        }
        pending = onResult
        try {
            launcher.launch(null)
        } catch (e: Exception) {
            AppLogger.w(TAG, "Folder picker failed to open", e)
            pending = null
            onResult(null)
        }
    }

    fun cancelPending() {
        val request = permissionPending
        permissionPending = null
        request?.invoke()
        val callback = pending
        pending = null
        callback?.invoke(null)
    }

    private companion object {
        private const val TAG = "DirectoryPicker"
    }
}

object DirectoryPickerRegistry {
    @Volatile
    var host: DirectoryPickerHost? = null
        private set

    fun install(host: DirectoryPickerHost) {
        this.host = host
    }

    fun uninstall(host: DirectoryPickerHost) {
        if (this.host === host) this.host = null
    }
}
