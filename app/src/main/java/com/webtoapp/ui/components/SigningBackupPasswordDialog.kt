package com.webtoapp.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.webtoapp.core.backup.PerAppSigningBackup
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.*

@Composable
internal fun SigningBackupPasswordDialog(
    exporting: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    invalidPassword: Boolean = false,
    onWithoutKeys: (() -> Unit)? = null
) {
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var showInvalidPassword by remember(invalidPassword) { mutableStateOf(invalidPassword) }
    val mismatch = confirmation.isNotEmpty() && confirmation != password
    val ready = if (exporting) {
        password.length >= PerAppSigningBackup.MIN_PASSWORD_LENGTH &&
            password.isNotBlank() && confirmation == password
    } else password.isNotBlank()

    WtaAlertDialog(
        onDismissRequest = onDismiss,
        title = if (exporting) Strings.signingBackupTitle else Strings.signingBackupUnlock,
        confirmButton = {
            WtaButton(
                onClick = { onConfirm(password) },
                text = if (exporting) Strings.signingBackupExport else Strings.importData,
                enabled = ready
            )
        },
        dismissButton = {
            WtaButton(
                onClick = onWithoutKeys ?: onDismiss,
                text = if (onWithoutKeys != null) Strings.signingBackupWithoutKeys else Strings.cancel,
                variant = WtaButtonVariant.Text
            )
        },
        content = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
            ) {
                if (exporting) {
                    Text(Strings.signingBackupPasswordHint, style = MaterialTheme.typography.bodyMedium)
                }
                WtaTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        showInvalidPassword = false
                    },
                    label = { Text(Strings.signingBackupPassword) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    isError = showInvalidPassword,
                    supportingText = if (showInvalidPassword) {
                        { Text(Strings.signingBackupUnreadable) }
                    } else null
                )
                if (exporting) {
                    WtaTextField(
                        value = confirmation,
                        onValueChange = { confirmation = it },
                        label = { Text(Strings.signingBackupConfirmPassword) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        isError = mismatch,
                        supportingText = if (mismatch) {
                            { Text(Strings.backupPasswordMismatch) }
                        } else null
                    )
                }
            }
        }
    )
}
