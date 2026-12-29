package com.webtoapp.core.engine

import android.app.Activity
import android.app.AlertDialog
import android.net.Uri
import com.webtoapp.core.i18n.Strings
import java.util.WeakHashMap

internal object PopupPermission {
    private val pending = WeakHashMap<Activity, Boolean>()

    fun request(activity: Activity?, origin: String?, decide: (Boolean) -> Unit): Boolean {
        if (activity == null || activity.isFinishing || activity.isDestroyed || activity in pending) return false
        val host = origin?.let { Uri.parse(it).host }
        var approved = false
        val dialog = AlertDialog.Builder(activity)
            .setTitle(Strings.jsCanOpenWindowsTitle)
            .setMessage(host)
            .setPositiveButton(Strings.jsOpenPolicyAllow) { _, _ -> approved = true }
            .setNegativeButton(Strings.jsOpenPolicyBlock, null)
            .setOnDismissListener {
                pending.remove(activity)
                decide(approved && !activity.isFinishing && !activity.isDestroyed)
            }
            .create()
        pending[activity] = true
        dialog.show()
        return true
    }
}
