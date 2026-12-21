package com.webtoapp.core.errorpage

import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.logging.redactAuthParameters
import com.webtoapp.core.webview.MainFrameHttpRetry
import com.webtoapp.core.webview.mainFrameHttpRetryHeaders
import org.junit.Test

class AuthorizationCallbackTest {
    private val host = "https://dashboard.example.test:11111"
    private val callback = "$host/nb-auth?code=temporary&state=correlation"

    @Test
    fun `preserves an HTML 404 for a code flow on any HTTPS host or path`() {
        assertThat(HttpErrorPolicy.shouldPreserveCallback(404, "GET", callback, "text/html")).isTrue()
        assertThat(
            HttpErrorPolicy.shouldPreserveCallback(
                404, "GET", "https://example.org/sign-in?state=x&iss=issuer&code=a%2Fb", "Text/HTML; charset=utf-8"
            )
        ).isTrue()
    }

    @Test
    fun `ordinary pages and malformed responses still use the error policy`() {
        for (url in listOf(
            null, "$host/missing", "$host/nb-auth?code=only", "$host/?state=only",
            "$host/?state=x&code=", "$host/?code=a&state=%20", "$callback&code=another",
            "$host/?discount_code=foo&state=x", "$host/#?code=a&state=x",
            "$host/?next=%3Fcode%3Da%26state%3Db", callback.replace("https:", "http:")
        )) {
            assertThat(HttpErrorPolicy.shouldPreserveCallback(404, "GET", url, "text/html")).isFalse()
        }
        for (status in listOf(200, 400, 401, 403, 429, 500, 503)) {
            assertThat(HttpErrorPolicy.shouldPreserveCallback(status, "GET", callback, "text/html")).isFalse()
        }
        assertThat(HttpErrorPolicy.shouldPreserveCallback(404, "POST", callback, "text/html")).isFalse()
        assertThat(HttpErrorPolicy.shouldPreserveCallback(404, "GET", callback, "application/json")).isFalse()
    }

    @Test
    fun `a failed callback is not silently replayed or sent as a retry referer`() {
        val retry = MainFrameHttpRetry()
        assertThat(retry.shouldSilentRetry(callback, 403, "GET")).isFalse()
        assertThat(retry.shouldSilentRetry("$host/article", 403, "GET")).isTrue()
        assertThat(mainFrameHttpRetryHeaders("https://cdn.example.test", callback)).isEmpty()
        for (style in ErrorPageStyle.entries) {
            val page = ErrorPageManager(ErrorPageConfig(builtInStyle = style))
            val html = requireNotNull(page.generateErrorPage(403, "Forbidden", callback))
            assertThat(html).doesNotContain("setInterval(")
            assertThat(requireNotNull(page.generateErrorPage(404, "Missing", "$host/article"))).contains("setInterval(")
        }
    }

    @Test
    fun `the optional game cannot restart a disabled callback retry timer`() {
        val page = ErrorPageManager(ErrorPageConfig(showMiniGame = true))
        val html = requireNotNull(page.generateErrorPage(500, "Error", callback))
        assertThat(html).contains("function showGame()")
        assertThat(html).doesNotContain("__startAutoRetry")
        assertThat(html).doesNotContain("__stopAutoRetry")
    }

    @Test
    fun `the visible and copied report remove secrets including URLs in the description`() {
        val html = requireNotNull(
            ErrorPageManager(ErrorPageConfig()).generateErrorPage(
                403, "Denied", "Denied $host/?access_token=hidden", callback
            )
        )
        val details = html.substringAfter("<pre class=\"wta-err-details\"").substringBefore("</pre>")
        val copy = html.substringAfter("var __wtaReport=`").substringBefore("`;")
        for (report in listOf(details, copy)) {
            assertThat(report).contains("$host/nb-auth?code=[redacted]")
            assertThat(report).contains("access_token=[redacted]")
            assertThat(report).doesNotContain("temporary")
            assertThat(report).doesNotContain("correlation")
            assertThat(report).doesNotContain("hidden")
        }
    }

    @Test
    fun `diagnostic text masks repeated encoded and fragment parameters without losing unrelated values`() {
        val text = "GET $host/?lang=en&%63ode=abc&code=def#id_token=xyz&STATE=q\nnext $host/#access_token=secret"
        assertThat(redactAuthParameters(text)).isEqualTo(
            "GET $host/?lang=en&%63ode=[redacted]&code=[redacted]#id_token=[redacted]&STATE=[redacted]\nnext $host/#access_token=[redacted]"
        )
        assertThat(redactAuthParameters("code=404 $host/?zipcode=123&%zz=bad")).isEqualTo("code=404 $host/?zipcode=123&%zz=bad")
    }
}
