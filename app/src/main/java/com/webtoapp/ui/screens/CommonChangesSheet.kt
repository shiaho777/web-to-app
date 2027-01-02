package com.webtoapp.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.viewmodel.EditState

internal fun EditorConfigCard.commonIcon(): ImageVector = when (this) {
    EditorConfigCard.BASIC_INFO -> Icons.Outlined.Badge
    EditorConfigCard.PWA, EditorConfigCard.WEB_LAUNCH -> Icons.Outlined.Language
    EditorConfigCard.BROWSER_TOOLBAR -> Icons.Outlined.Web
    EditorConfigCard.FULLSCREEN -> Icons.Outlined.Fullscreen
    EditorConfigCard.ORIENTATION -> Icons.Outlined.ScreenRotation
    EditorConfigCard.KEEP_SCREEN_ON -> Icons.Outlined.BrightnessMedium
    EditorConfigCard.CONTROL_ACCENT -> Icons.Outlined.Palette
    EditorConfigCard.CONTROLLER -> Icons.Outlined.SportsEsports
    EditorConfigCard.FLOATING_WINDOW -> Icons.Outlined.PictureInPicture
    EditorConfigCard.LONG_PRESS_MENU -> Icons.Outlined.TouchApp
    EditorConfigCard.SPLASH -> Icons.Outlined.Image
    EditorConfigCard.MUSIC -> Icons.Outlined.MusicNote
    EditorConfigCard.ANNOUNCEMENT -> Icons.Outlined.Campaign
    EditorConfigCard.TRANSLATION -> Icons.Outlined.Translate
    EditorConfigCard.PLUGINS -> Icons.Outlined.Extension
    EditorConfigCard.AD_BLOCK -> Icons.Outlined.Block
    EditorConfigCard.ACTIVATION -> Icons.Outlined.Key
    EditorConfigCard.DNS -> Icons.Outlined.Dns
    EditorConfigCard.DEVICE_DISGUISE -> Icons.Outlined.PhonelinkSetup
    EditorConfigCard.NOTIFICATIONS -> Icons.Outlined.Notifications
    EditorConfigCard.AUTO_START -> Icons.Outlined.Schedule
    EditorConfigCard.BROWSER_ADVANCED -> Icons.Outlined.Tune
    EditorConfigCard.SPECIAL -> Icons.Outlined.SettingsSuggest
    EditorConfigCard.APP_BUILD -> Icons.Outlined.SettingsApplications
    EditorConfigCard.RUNTIME_PERMISSIONS -> Icons.Outlined.AdminPanelSettings
}

@Composable
internal fun CommonChangesSheet(
    saved: EditState,
    draft: EditState,
    onDismiss: () -> Unit,
    onRestore: (CommonChange?) -> Unit
) {
    val changes = remember(saved, draft, Strings.lang) { commonChanges(saved, draft) }
    HostModalSheet(onDismiss) { closeWith ->
        fun restore(change: CommonChange?) {
            closeWith {
                onDismiss()
                onRestore(change)
            }
        }
        val inset = Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.ScreenHorizontal)
        Row(inset, verticalAlignment = Alignment.CenterVertically) {
            Text(
                Strings.unsavedChangesTitle,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f).semantics { heading() }
            )
            WtaIconButton({ closeWith(onDismiss) }, Icons.Outlined.Close, Strings.close)
        }
        if (LocalShowDescriptions.current) {
            Text(
                Strings.editorReviewHint, modifier = inset.padding(bottom = WtaSpacing.Small),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LazyColumn(
            modifier = inset.weight(1f, fill = false),
            contentPadding = PaddingValues(vertical = WtaSpacing.Small),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
        ) {
            items(changes) { change ->
                WtaSettingCard {
                    WtaSettingRow(
                        title = change.title, subtitle = change.detail,
                        icon = change.card.commonIcon()
                    ) {
                        WtaButton(
                            { restore(change) }, Strings.editorRestoreGroup,
                            variant = WtaButtonVariant.Tonal, size = WtaButtonSize.Small
                        )
                    }
                }
            }
        }
        if (changes.size > 1) {
            WtaButton(
                { restore(null) }, Strings.editorRestoreAll,
                modifier = inset.padding(vertical = WtaSpacing.Small),
                leadingIcon = Icons.AutoMirrored.Outlined.Undo,
                variant = WtaButtonVariant.Outlined
            )
        }
        Spacer(Modifier.height(WtaSpacing.Medium))
    }
}
