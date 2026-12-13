package com.webtoapp.ui.viewmodel

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class EditorWebUrlTest {
    @Test
    fun authorityWithPortIsNotMistakenForAScheme() {
        for (host in listOf("10.0.2.2:8765", "example.org:8080", "localhost:3000", "[::1]:8080")) {
            val url = "$host/path?q=a%2Fb&x=2#here"
            assertThat(editorWebUrl(" $url ")).isEqualTo("http://$url")
        }
    }

    @Test
    fun preserveExplicitProtocolAndSignedPath() {
        assertThat(editorWebUrl("HTTPS://site/path?a=1+b%2B2")).isEqualTo("https://site/path?a=1+b%2B2")
        assertThat(editorWebUrl("//example.org/a")).isEqualTo("http://example.org/a")
    }

    @Test
    fun rejectBadAuthorityAndUnsupportedSchemes() {
        for (url in listOf("", "ftp://example.org", "file:///test", "example.org:70000", "http://",
            "https:///missing", "example.org:", "exa mple.org", "https://ex\nample.org", "oops", "user@example.org")) {
            assertThat(editorWebUrl(url)).isNull()
        }
    }
}
