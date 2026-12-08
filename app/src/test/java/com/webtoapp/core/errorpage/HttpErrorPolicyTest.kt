package com.webtoapp.core.errorpage

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class HttpErrorPolicyTest {

    private fun config(
        showHttp4xxErrorUi: Boolean = true,
        showHttp5xxErrorUi: Boolean = true
    ) = ErrorPageConfig(
        showHttp4xxErrorUi = showHttp4xxErrorUi,
        showHttp5xxErrorUi = showHttp5xxErrorUi
    )

    @Test
    fun `error ui follows the configured status ranges`() {
        assertThat(HttpErrorPolicy.errorUiEnabled(config(), 404)).isTrue()
        assertThat(HttpErrorPolicy.errorUiEnabled(config(showHttp4xxErrorUi = false), 404)).isFalse()
        assertThat(HttpErrorPolicy.errorUiEnabled(config(showHttp4xxErrorUi = false), 500)).isTrue()

        assertThat(HttpErrorPolicy.errorUiEnabled(config(), 503)).isTrue()
        assertThat(HttpErrorPolicy.errorUiEnabled(config(showHttp5xxErrorUi = false), 503)).isFalse()
        assertThat(HttpErrorPolicy.errorUiEnabled(config(showHttp5xxErrorUi = false), 403)).isTrue()
    }

    @Test
    fun `error ui stays enabled outside the configured ranges`() {
        assertThat(HttpErrorPolicy.errorUiEnabled(config(showHttp4xxErrorUi = false, showHttp5xxErrorUi = false), 302))
            .isTrue()
        assertThat(HttpErrorPolicy.errorUiEnabled(config(showHttp4xxErrorUi = false, showHttp5xxErrorUi = false), 0))
            .isTrue()
    }

    @Test
    fun `cloudflare challenge responses keep the server body`() {
        assertThat(
            HttpErrorPolicy.keepsServerResponse(
                statusCode = 403,
                url = "https://example.com/",
                reasonPhrase = "Forbidden",
                responseHeaders = mapOf("cf-mitigated" to "challenge")
            )
        ).isTrue()

        assertThat(
            HttpErrorPolicy.keepsServerResponse(
                statusCode = 503,
                url = "https://example.com/cdn-cgi/challenge-platform/h/b",
                reasonPhrase = "Service Unavailable",
                responseHeaders = null
            )
        ).isTrue()
    }

    @Test
    fun `plain error responses are replaced`() {
        assertThat(
            HttpErrorPolicy.keepsServerResponse(
                statusCode = 404,
                url = "https://example.com/missing",
                reasonPhrase = "Not Found",
                responseHeaders = mapOf("content-type" to "text/html")
            )
        ).isFalse()

        assertThat(
            HttpErrorPolicy.keepsServerResponse(
                statusCode = 500,
                url = "https://example.com/",
                reasonPhrase = "Internal Server Error",
                responseHeaders = mapOf("server" to "nginx")
            )
        ).isFalse()
    }

    @Test
    fun `successful responses never keep the server body`() {
        assertThat(
            HttpErrorPolicy.keepsServerResponse(
                statusCode = 200,
                url = "https://challenges.cloudflare.com/turnstile/v0/api.js",
                reasonPhrase = "OK",
                responseHeaders = mapOf("server" to "cloudflare")
            )
        ).isFalse()
    }

    @Test
    fun `reason phrase is parsed from the status line`() {
        assertThat(HttpErrorPolicy.reasonPhrase("HTTP/1.1 404 Not Found")).isEqualTo("Not Found")
        assertThat(HttpErrorPolicy.reasonPhrase("HTTP/2.0 503 Service Unavailable")).isEqualTo("Service Unavailable")
        assertThat(HttpErrorPolicy.reasonPhrase("HTTP/2 503")).isNull()
        assertThat(HttpErrorPolicy.reasonPhrase("404 Not Found")).isNull()
        assertThat(HttpErrorPolicy.reasonPhrase("   ")).isNull()
        assertThat(HttpErrorPolicy.reasonPhrase(null)).isNull()
    }

    @Test
    fun `description falls back when the reason phrase is missing`() {
        assertThat(HttpErrorPolicy.describe(404, "Not Found")).isEqualTo("HTTP 404 Not Found")
        assertThat(HttpErrorPolicy.describe(500, null)).isEqualTo("HTTP 500 HTTP Error")
        assertThat(HttpErrorPolicy.describe(0, null)).isEqualTo("HTTP Error")
    }
}
