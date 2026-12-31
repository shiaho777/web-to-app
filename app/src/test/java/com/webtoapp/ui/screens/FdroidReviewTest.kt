package com.webtoapp.ui.screens

import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.i18n.AppLanguage
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.appearance.UiFont
import com.webtoapp.util.ZipProjectImporter.ResourceType
import org.junit.Test

class FdroidReviewTest {
    @Test
    fun systemAndImportedFontsRemainAvailableWhenTheBundledFontIsExcluded() {
        assertThat(UiFont.resolve("MISANS", true)).isEqualTo(UiFont.SYSTEM)
        assertThat(UiFont.resolve(null, true)).isEqualTo(UiFont.SYSTEM)
        assertThat(UiFont.resolve(null, false)).isEqualTo(UiFont.MISANS)
        assertThat(UiFont.resolve("IMPORTED", true)).isEqualTo(UiFont.IMPORTED)
        assertThat(UiFont.available(true, true)).containsExactly(UiFont.SYSTEM, UiFont.IMPORTED).inOrder()
        assertThat(UiFont.available(false, false)).containsExactly(UiFont.MISANS, UiFont.SYSTEM).inOrder()
    }

    @Test
    fun zipStatsFollowLanguageChanges() {
        val original = Strings.lang
        try {
            for (language in AppLanguage.entries) {
                Strings.setLanguage(language)
                assertThat(Strings.fdroidDownloadPrompt.format("Python")).contains("Python")
                assertThat(Strings.fdroidDownloadPrompt).contains("F-Droid")
                assertThat(ResourceType.entries.none { it.label.isBlank() }).isTrue()
            }
            Strings.setLanguage(AppLanguage.ENGLISH)
            assertThat(ResourceType.entries.map { it.label }).containsExactly(
                "HTML", "CSS", "JavaScript", "Image", "Font", "Audio", "Video", "Data", "Other"
            ).inOrder()
            Strings.setLanguage(AppLanguage.CHINESE)
            assertThat(ResourceType.IMAGE.label).isEqualTo("图片")
            assertThat(ResourceType.DATA.label).isEqualTo("数据")
        } finally {
            Strings.setLanguage(original)
        }
    }

    @Test
    fun typingAnAddressKeepsUpdatingTheSuggestedName() {
        val address = "https://www.example.org:443/path?query=1#fragment"
        val names = address.indices.map { offlinePackName(address.take(it + 1)) }
        assertThat(names.first()).isEmpty()
        assertThat(names.last()).isEqualTo("example.org")
        assertThat(offlinePackName(" www.example.org/test ")).isEqualTo("example.org")
        assertThat(offlinePackName("")).isEmpty()
    }
}
