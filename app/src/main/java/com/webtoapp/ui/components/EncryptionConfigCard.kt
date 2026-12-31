package com.webtoapp.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.ApkEncryptionConfig
import com.webtoapp.ui.design.*

@Composable
fun EncryptionConfigCard(
    config: ApkEncryptionConfig,
    onConfigChange: (ApkEncryptionConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    WtaSettingCard(modifier = modifier) {
        WtaToggleRow(
            title = Strings.resourceEncryption,
            checked = config.enabled,
            icon = if (config.enabled) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
            onCheckedChange = { onConfigChange(config.copy(enabled = it)) }
        )
        AnimatedVisibility(config.enabled, enter = WtaExpandIn, exit = WtaShrinkOut) {
            Column(
                Modifier.padding(horizontal = WtaSpacing.RowHorizontal).padding(bottom = WtaSpacing.Medium),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
            ) {
                val modes = listOf(ApkEncryptionConfig.KEY_MODE_SIGNATURE, ApkEncryptionConfig.KEY_MODE_EMBEDDED)
                Text(Strings.encryptionKeyMode, style = MaterialTheme.typography.labelLarge)
                WtaAdaptiveChoices(
                    listOf(Strings.encryptionKeyModeSignature, Strings.encryptionKeyModeEmbedded),
                    modes.indexOf(config.keyMode ?: ApkEncryptionConfig.KEY_MODE_SIGNATURE), true
                ) { onConfigChange(config.copy(keyMode = modes[it])) }
                val responses = listOf(
                    ApkEncryptionConfig.ThreatResponse.LOG_ONLY,
                    ApkEncryptionConfig.ThreatResponse.SILENT_EXIT,
                    ApkEncryptionConfig.ThreatResponse.CRASH_RANDOM
                )
                Text(Strings.threatResponse, style = MaterialTheme.typography.labelLarge)
                WtaAdaptiveChoices(
                    listOf(Strings.threatResponseLogOnly, Strings.threatResponseSilentExit, Strings.threatResponseCrashRandom),
                    responses.indexOf(config.threatResponse), true
                ) { onConfigChange(config.copy(threatResponse = responses[it])) }
            }
        }
    }
}
