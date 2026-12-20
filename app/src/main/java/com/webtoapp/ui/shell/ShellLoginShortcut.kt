package com.webtoapp.ui.shell

import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.util.Consumer
import androidx.lifecycle.withResumed
import com.webtoapp.core.engine.GeckoLoginDialogs
import com.webtoapp.core.engine.LoginOwner
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val LOGIN_SHORTCUT = "manage_gecko_logins"
private const val LOGIN_ACTION = "com.webtoapp.action.MANAGE_GECKO_LOGINS"

@Composable
internal fun ShellLoginShortcut(activity: ComponentActivity, enabled: Boolean, activated: Boolean) {
    if (Build.VERSION.SDK_INT < 25) return
    LaunchedEffect(enabled) {
        withContext(Dispatchers.IO) { updateLoginShortcut(activity, enabled) }
    }
    if (!enabled) return
    var requested by remember(activity) { mutableStateOf(activity.intent?.action == LOGIN_ACTION) }
    DisposableEffect(activity) {
        val listener = Consumer<Intent> { if (it.action == LOGIN_ACTION) requested = true }
        activity.addOnNewIntentListener(listener)
        onDispose { activity.removeOnNewIntentListener(listener) }
    }
    LaunchedEffect(requested, activated) {
        if (requested && activated) {
            activity.lifecycle.withResumed {
                requested = false
                if (activity.intent?.action == LOGIN_ACTION) activity.intent.action = Intent.ACTION_MAIN
                GeckoLoginDialogs.manage(activity, LoginOwner.shell)
            }
        }
    }
}

@RequiresApi(25)
private fun updateLoginShortcut(activity: ComponentActivity, enabled: Boolean) {
    val manager = activity.getSystemService(ShortcutManager::class.java) ?: return
    try {
        val previous = manager.dynamicShortcuts.firstOrNull { it.id == LOGIN_SHORTCUT }
        if (!enabled) {
            if (previous != null) manager.removeDynamicShortcuts(listOf(LOGIN_SHORTCUT))
            return
        }
        if (previous?.longLabel == Strings.manageGeckoLogins && previous.shortLabel == Strings.savedLoginsTitle) return
        val shortcut = ShortcutInfo.Builder(activity, LOGIN_SHORTCUT)
            .setShortLabel(Strings.savedLoginsTitle)
            .setLongLabel(Strings.manageGeckoLogins)
            .setIcon(Icon.createWithResource(activity, android.R.drawable.ic_lock_lock))
            .setIntent(Intent(activity, activity.javaClass).setAction(LOGIN_ACTION))
            .build()
        manager.addDynamicShortcuts(listOf(shortcut))
    } catch (error: RuntimeException) {
        AppLogger.w("ShellLoginShortcut", "Unable to update login shortcut", error)
    }
}
