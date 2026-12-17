package com.webtoapp.ui.components

import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.webview.formatPageZoom
import com.webtoapp.data.model.WebViewConfig
import org.junit.Test

class PageZoomInputTest {
    @Test
    fun customValuesKeepPrecisionAndPresetsClearIt() {
        val original = WebViewConfig()
        val precise = original.withPageZoom(9999)
        assertThat(precise.pageZoomPercent).isEqualTo(100)
        assertThat(precise.pageZoomBasisPoints).isEqualTo(9999)
        assertThat(original.withPageZoom(10100).pageZoomBasisPoints).isEqualTo(10100)
        assertThat(precise.withPageZoom(7500)).isEqualTo(original.copy(pageZoomPercent = 75))
        assertThat(precise.withPageZoom(10000)).isEqualTo(original)
    }

    @Test
    fun parsesLocalizedInputAndFormatsWithoutRounding() {
        for ((input, expected) in mapOf(
            "25" to 2500, "99" to 9900, "99,9" to 9990, "٩٩٫٩٩" to 9999,
            "100.01" to 10001, "１０１．１０" to 10110, " 500.00 " to 50000
        )) {
            assertThat(parsePageZoom(input)).isEqualTo(expected)
            assertThat(parsePageZoom(formatPageZoom(expected))).isEqualTo(expected)
        }
        assertThat(formatPageZoom(10000)).isEqualTo("100")
        assertThat(formatPageZoom(9990)).isEqualTo("99.9")
    }

    @Test
    fun rejectsOutOfRangeMalformedAndOverpreciseInput() {
        for (input in listOf("", "0", "-10", "24.99", "500.01", "99.999", "100.", "1e2", "99,9.9", "NaN")) {
            assertThat(parsePageZoom(input)).isNull()
        }
    }
}
