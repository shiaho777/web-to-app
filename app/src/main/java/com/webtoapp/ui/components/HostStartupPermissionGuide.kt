package com.webtoapp.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.webtoapp.core.host.HostPermission
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.onboarding.OnboardingPrefs
import com.webtoapp.ui.design.WtaAlertDialog
import kotlinx.coroutines.launch

@Composable
internal fun HostStartupPermissionGuide(preferences: OnboardingPrefs) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingPermission by remember { mutableStateOf<HostPermission?>(null) }
    var savingChoice by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}

    LaunchedEffect(preferences) {
        if (preferences.isStartupPermissionGuidePending()) {
            pendingPermission = HostPermission.manageable().firstOrNull {
                it.missingRuntimePermissions(context).isNotEmpty()
            }
            if (pendingPermission == null) preferences.finishStartupPermissionGuide()
        }
    }

    val permission = pendingPermission ?: return
    val reason = when (permission) {
        HostPermission.NOTIFICATIONS -> Strings.startupPermissionNotificationsMessage
        HostPermission.LEGACY_STORAGE -> Strings.startupPermissionStorageMessage
    }

    fun finishGuide(requestPermission: Boolean) {
        if (savingChoice) return
        savingChoice = true
        scope.launch {
            preferences.finishStartupPermissionGuide()
            pendingPermission = null
            if (requestPermission) {
                val missing = permission.missingRuntimePermissions(context)
                if (missing.isNotEmpty()) launcher.launch(missing.toTypedArray())
            }
        }
    }

    WtaAlertDialog(
        onDismissRequest = { finishGuide(requestPermission = false) },
        title = Strings.startupPermissionTitle,
        text = "$reason\n\n${Strings.startupPermissionManageLater}",
        confirmButton = {
            TextButton(enabled = !savingChoice, onClick = { finishGuide(requestPermission = true) }) {
                Text(Strings.startupPermissionContinue)
            }
        },
        dismissButton = {
            TextButton(enabled = !savingChoice, onClick = { finishGuide(requestPermission = false) }) {
                Text(Strings.startupPermissionLater)
            }
        }
    )
}
