package com.webtoapp.ui.screens

import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.appmodifier.InstalledAppInfo
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.Announcement
import com.webtoapp.data.model.SplashConfig
import org.junit.Test

class AppModifierEditStateTest {
    private val original = InstalledAppInfo("org.example.notes", "Notes", "1", 1, null, "", false, 0, 0, 0)
    private val draft = AppModifierEditState(newAppName = "  Reading  ", newPackageName = "org.example.reading")

    @Test
    fun switchingOutputKeepsDraftAndIsolatesShortcutOnlyOptions() {
        val edited = draft.copy(
            newIconPath = "/custom.png",
            splashEnabled = true,
            splashConfig = SplashConfig(mediaPath = "/intro.png"),
            announcementEnabled = true,
            announcement = Announcement(title = "Welcome")
        )
        val clone = edited.toConfig(original, clone = true)
        assertThat(clone.newAppName).isEqualTo("Reading")
        assertThat(clone.newPackageName).isEqualTo("org.example.reading")
        assertThat(clone.newIconPath).isNull()
        assertThat(clone.announcementEnabled).isFalse()
        assertThat(clone.splashEnabled).isFalse()
        val shortcut = edited.toConfig(original, clone = false)
        assertThat(shortcut.newIconPath).isEqualTo("/custom.png")
        assertThat(shortcut.newPackageName).isNull()
        assertThat(shortcut.announcement.title).isEqualTo("Welcome")
        assertThat(shortcut.splashConfig.mediaPath).isEqualTo("/intro.png")
    }

    @Test
    fun incompleteOptionsGiveAnActionableProblemOnlyWhenEnabled() {
        assertThat(draft.shortcutProblem()).isNull()
        assertThat(draft.copy(splashEnabled = true).shortcutProblem()).isEqualTo(Strings.modifierNeedMedia)
        assertThat(draft.copy(activationEnabled = true).shortcutProblem()).isEqualTo(Strings.modifierNeedCode)
        assertThat(draft.copy(announcementEnabled = true).shortcutProblem()).isEqualTo(Strings.modifierNeedTitle)
        val remote = draft.activationRemoteConfig.copy(enabled = true, verifyUrl = "http://example.org")
        assertThat(draft.copy(activationEnabled = true, activationRemoteConfig = remote).shortcutProblem())
            .isEqualTo(Strings.remoteActivationInsecureUrl)
        assertThat(draft.copy(activationRemoteConfig = remote).shortcutProblem()).isNull()
    }
}
