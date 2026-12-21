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
    fun `LuCI login headers preserve initial and rejected sign ins behind a proxy`() {
        val url = "https://gateway.test:11111/router/"
        val headers = mapOf("x-LuCI-login-REQUIRED" to " Yes ")
        for (method in listOf("GET", "POST")) {
            assertThat(HttpErrorPolicy.shouldPreserveDocument(403, method, url, headers)).isTrue()
            assertThat(HttpErrorPolicy.shouldPreserveDocument(403, method, url, headers, "text/html")).isTrue()
        }
        for (status in listOf(200, 404, 429, 500, 503)) {
            assertThat(HttpErrorPolicy.shouldPreserveDocument(status, "GET", url, headers, "text/html")).isFalse()
        }
        assertThat(HttpErrorPolicy.shouldPreserveDocument(403, "GET", url, headers, "application/json")).isFalse()
    }

    @Test
    fun `LuCI entry points preserve HTML with either engine's content type`() {
        val base = "http://192.168.1.1/cgi-bin/luci"
        val headers = mapOf("content-type" to "Text/HTML; charset=UTF-8")
        for (path in listOf("", "/", "/admin", "/admin/quickstart/?tab=1#network")) {
            assertThat(HttpErrorPolicy.shouldPreserveDocument(403, "GET", base + path, headers)).isTrue()
            assertThat(HttpErrorPolicy.shouldPreserveDocument(403, "POST", base + path, null, "application/xhtml+xml")).isTrue()
        }
        val url = "$base/admin/"
        assertThat(HttpErrorPolicy.shouldPreserveDocument(403, "GET", url, null)).isFalse()
        assertThat(HttpErrorPolicy.shouldPreserveDocument(403, "GET", url, mapOf("Content-Type" to "application/json"), "text/html")).isFalse()
        assertThat(HttpErrorPolicy.shouldPreserveDocument(403, "GET", url, headers + ("X-LuCI-Login-Required" to "no"))).isFalse()
        assertThat(HttpErrorPolicy.shouldPreserveDocument(500, "GET", url, headers)).isFalse()
    }

    @Test
    fun `unrelated denials and misleading paths still use normal error handling`() {
        for (path in listOf("/private", "/login", "/cgi-bin/luci/rpc", "/cgi-bin/luci/administer", "/?next=/cgi-bin/luci/admin/")) {
            assertThat(HttpErrorPolicy.shouldPreserveDocument(403, "GET", "https://example.org$path", null, "text/html")).isFalse()
        }
    }

    @Test
    fun `explicit HTTP challenges preserve HTML and OAuth still requires GET`() {
        val headers = mapOf("WWW-Authenticate" to "Basic realm=router", "Content-Type" to "text/html")
        val url = "https://example.org/login"
        assertThat(HttpErrorPolicy.shouldPreserveDocument(401, "GET", url, headers)).isTrue()
        assertThat(HttpErrorPolicy.shouldPreserveDocument(403, "POST", url, headers)).isTrue()
        assertThat(HttpErrorPolicy.shouldPreserveDocument(401, "GET", url, headers + ("Content-Type" to "application/json"))).isFalse()
        val callback = "$url?code=abc&state=xyz"
        assertThat(HttpErrorPolicy.shouldPreserveDocument(404, "GET", callback, headers)).isTrue()
        assertThat(HttpErrorPolicy.shouldPreserveDocument(404, "POST", callback, headers)).isFalse()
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
