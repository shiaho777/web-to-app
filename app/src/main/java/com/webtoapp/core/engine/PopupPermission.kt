package com.webtoapp.core.engine

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import android.view.Window
import android.view.ViewGroup
import androidx.activity.ComponentDialog
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import com.webtoapp.ui.theme.RuntimeSurface
import android.net.Uri
import com.webtoapp.core.i18n.Strings
import java.util.WeakHashMap

internal object PopupPermission {
    private val pending = WeakHashMap<Activity, Boolean>()

    @OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
    fun request(activity: Activity?, origin: String?, decide: (Boolean) -> Unit): Boolean {
        if (activity == null || activity.isFinishing || activity.isDestroyed || activity in pending) return false
        val host = origin?.let { Uri.parse(it).host }
        var approved = false
        val dialog = ComponentDialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.window?.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
        dialog.setCanceledOnTouchOutside(true)
        dialog.setOnDismissListener {
            pending.remove(activity)
            decide(approved && !activity.isFinishing && !activity.isDestroyed)
        }
        dialog.setContentView(ComposeView(activity).apply {
            setContent {
                MaterialExpressiveTheme(colorScheme = RuntimeSurface.colors) {
                    val colors = MaterialTheme.colorScheme
                    Surface(
                        modifier = Modifier.widthIn(max = 380.dp).fillMaxWidth(.92f),
                        color = colors.surfaceContainerHigh, shape = MaterialTheme.shapes.extraLarge
                    ) {
                        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Icon(Icons.Outlined.OpenInNew, null, tint = colors.primary)
                                Text(Strings.jsCanOpenWindowsTitle, style = MaterialTheme.typography.titleMedium)
                            }
                            if (!host.isNullOrBlank()) {
                                Surface(color = colors.surfaceContainerLowest, shape = MaterialTheme.shapes.medium) {
                                    Text(host, Modifier.fillMaxWidth().padding(14.dp),
                                        style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            androidx.compose.foundation.layout.FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                            ) {
                                TextButton(onClick = { dialog.dismiss() }) { Text(Strings.jsOpenPolicyBlock) }
                                Button(onClick = { approved = true; dialog.dismiss() }) { Text(Strings.jsOpenPolicyAllow) }
                            }
                        }
                    }
                }
            }
        })
        pending[activity] = true
        dialog.show()
        dialog.window?.setLayout(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        return true
    }
}
