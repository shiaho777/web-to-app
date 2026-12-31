package com.webtoapp.ui.shell

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.WtaAlertDialog
import com.webtoapp.ui.design.WtaTextField

internal class RuntimePrompt {
    private var content by mutableStateOf<(@Composable () -> Unit)?>(null)

    @Composable
    fun Render() {
        content?.invoke()
    }

    fun clear() {
        content = null
    }

    fun location(open: () -> Unit, cancel: () -> Unit) {
        show(Icons.Outlined.LocationOn, Strings.geolocationLocationOffTitle, Strings.geolocationLocationOffMessage,
            Strings.geolocationLocationOffOpenSettings, Strings.geolocationLocationOffCancel, open, cancel)
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    fun show(icon: ImageVector, title: String, message: String, positive: String, negative: String,
        confirm: () -> Unit, decline: () -> Unit, dismiss: (() -> Unit)? = null) {
        fun finish(action: () -> Unit) {
            if (content == null) return
            clear()
            action()
        }
        content = {
            WtaAlertDialog(
                onDismissRequest = { dismiss?.let { finish(it) } },
                properties = DialogProperties(dismissOnBackPress = dismiss != null, dismissOnClickOutside = dismiss != null),
                icon = icon, title = title, text = message,
                confirmButton = { Button({ finish(confirm) }, shapes = ButtonDefaults.shapes()) { Text(positive) } },
                dismissButton = { TextButton({ finish(decline) }) { Text(negative) } }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PasswordPrompt(onExit: () -> Unit, unlock: (String) -> Unit) {
    var password by remember { mutableStateOf("") }
    fun submit() {
        if (password.isNotBlank()) unlock(password)
    }
    WtaAlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        icon = Icons.Outlined.Lock, title = Strings.passwordVerification,
        content = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(Strings.appEncryptedMessage)
                WtaTextField(password, { password = it }, Modifier.fillMaxWidth(),
                    singleLine = true, label = Strings.enterEncryptionPassword,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }))
            }
        },
        confirmButton = { Button(::submit, enabled = password.isNotBlank(), shapes = ButtonDefaults.shapes()) { Text(Strings.btnConfirm) } },
        dismissButton = { TextButton(onExit) { Text(Strings.btnExit) } }
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SaveLocationPrompt(title: String, name: String, choices: List<Pair<String, () -> Unit>>, cancel: () -> Unit) {
    WtaAlertDialog(
        onDismissRequest = cancel,
        icon = Icons.Outlined.Folder, title = title,
        content = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                androidx.compose.foundation.text.selection.SelectionContainer {
                    Text(name, Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                choices.forEachIndexed { index, (label, select) ->
                    ListItem(onClick = select, shapes = ListItemDefaults.segmentedShapes(index, choices.size),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                        trailingContent = { Icon(Icons.Outlined.KeyboardArrowRight, null) },
                        leadingContent = {
                            Icon(when (label) {
                                Strings.downloadChooseTree -> Icons.Outlined.FolderOpen
                                Strings.downloadPublicOnce -> Icons.Outlined.Download
                                else -> Icons.Outlined.Save
                            }, null, tint = MaterialTheme.colorScheme.primary)
                        }) { Text(label) }
                }
            }
        },
        confirmButton = { TextButton(cancel) { Text(Strings.cancel) } }
    )
}
