package com.webtoapp.core.shell

import com.webtoapp.ui.design.WtaNativeDialog
import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.widget.Toast
import com.webtoapp.core.i18n.Strings

class AppDocumentsSettingsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val label = applicationInfo.loadLabel(packageManager)
        val dialog = WtaNativeDialog(this, com.webtoapp.WebToAppApplication.shellMode.getConfig())
            .setTitle("$label · ${Strings.documentsRevoke}")
            .setMessage(Strings.documentsRevokeHint)
            .setNegativeButton(Strings.cancel, null)
            .setPositiveButton(Strings.confirm) { _, _ ->
                AppDocumentsProvider.revoke(this)
                Toast.makeText(this, Strings.documentsRevoked, Toast.LENGTH_SHORT).show()
            }
            .setOnDismissListener { finish() }
            .show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).filterTouchesWhenObscured = true
    }
}
