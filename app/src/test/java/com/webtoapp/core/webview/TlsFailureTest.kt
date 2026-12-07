package com.webtoapp.core.webview

import android.net.http.SslCertificate
import android.net.http.SslError
import android.webkit.WebViewClient
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.errorpage.TlsFailure
import java.util.Date
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TlsFailureTest {
    @Test
    fun `hostname mismatch is reported even when Android prioritizes the untrusted CA`() {
        val error = certificateError(SslError.SSL_UNTRUSTED)
        error.addError(SslError.SSL_IDMISMATCH)

        assertThat(error.primaryError).isEqualTo(SslError.SSL_UNTRUSTED)
        assertThat(TlsFailure.fromCertificateError(error)).isEqualTo(TlsFailure.HOSTNAME_MISMATCH)
    }

    @Test
    fun `trust and validity failures have distinct messages`() {
        val untrusted = TlsFailure.fromCertificateError(certificateError(SslError.SSL_UNTRUSTED))
        assertThat(untrusted).isEqualTo(TlsFailure.UNTRUSTED_AUTHORITY)
        for (code in listOf(SslError.SSL_EXPIRED, SslError.SSL_NOTYETVALID, SslError.SSL_DATE_INVALID)) {
            val date = TlsFailure.fromCertificateError(certificateError(code))
            assertThat(date).isEqualTo(TlsFailure.CERTIFICATE_DATE)
            assertThat(date.message()).isNotEqualTo(untrusted.message())
        }
    }

    @Test
    fun `main resource load errors distinguish known TLS codes from ordinary network errors`() {
        val handshake = WebViewClient.ERROR_FAILED_SSL_HANDSHAKE
        assertThat(TlsFailure.fromLoadError(handshake, "net::ERR_CERT_COMMON_NAME_INVALID"))
            .isEqualTo(TlsFailure.HOSTNAME_MISMATCH)
        assertThat(TlsFailure.fromLoadError(handshake, "net::ERR_CERT_DATE_INVALID"))
            .isEqualTo(TlsFailure.CERTIFICATE_DATE)
        assertThat(TlsFailure.fromLoadError(handshake, "net::ERR_CERT_AUTHORITY_INVALID"))
            .isEqualTo(TlsFailure.UNTRUSTED_AUTHORITY)
        assertThat(TlsFailure.fromLoadError(handshake, "unexpected handshake failure"))
            .isEqualTo(TlsFailure.HANDSHAKE)
        assertThat(TlsFailure.fromLoadError(WebViewClient.ERROR_CONNECT, "net::ERR_CONNECTION_REFUSED"))
            .isNull()
    }

    @Suppress("DEPRECATION")
    private fun certificateError(code: Int): SslError = SslError(
        code,
        SslCertificate("Private site", "Private CA", Date(0), Date(86_400_000)),
        "https://192.168.1.20"
    )
}
