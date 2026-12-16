package com.webtoapp.ui.components

import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.i18n.AppLanguage
import com.webtoapp.core.i18n.Strings
import org.junit.Test
import java.util.Locale

class LanguagePickerTest {
    @Test
    fun usesFirstSupportedPreferenceIncludingRegionalVariants() {
        val locales = listOf(Locale.ITALY, Locale.forLanguageTag("pt-BR"), Locale.US)
        assertThat(preferredLanguage(locales)).isEqualTo(AppLanguage.PORTUGUESE)
        assertThat(preferredLanguage(listOf(Locale.TAIWAN))).isEqualTo(AppLanguage.CHINESE)
        assertThat(preferredLanguage(listOf(Locale.ITALY))).isNull()
        assertThat(preferredLanguage(emptyList())).isNull()
    }

    @Test
    fun pinningKeepsEveryOtherLanguageInItsOriginalOrder() {
        for (first in AppLanguage.entries) {
            val ordered = languageOrder(first)
            assertThat(ordered.first()).isEqualTo(first)
            assertThat(ordered.drop(1)).containsExactlyElementsIn(AppLanguage.entries - first).inOrder()
        }
    }

    @Test
    fun previewDoesNotChangeTheApplicationOrRepeatNativeNames() {
        val original = Strings.lang
        for (language in AppLanguage.entries) {
            assertThat(language.localizedName(language)).isNull()
            val preview = languagePreview(language)
            assertThat(preview.title).isNotEmpty()
            assertThat(preview.hint).isNotEmpty()
            assertThat(preview.deviceLabel).isNotEmpty()
            assertThat(preview.action).isNotEmpty()
            assertThat(Strings.lang).isEqualTo(original)
        }
        assertThat(AppLanguage.entries.map { languagePreview(it).action }.distinct()).hasSize(AppLanguage.entries.size)
        assertThat(AppLanguage.CHINESE.localizedName(AppLanguage.ENGLISH)).isEqualTo("Chinese")
        assertThat(AppLanguage.ENGLISH.localizedName(AppLanguage.CHINESE)).isEqualTo("英语")
    }
}
