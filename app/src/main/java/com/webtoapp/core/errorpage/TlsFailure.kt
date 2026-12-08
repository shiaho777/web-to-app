package com.webtoapp.core.errorpage

import android.net.http.SslError
import android.webkit.WebViewClient
import com.webtoapp.core.i18n.Strings

internal enum class TlsFailure {
    HOSTNAME_MISMATCH,
    CERTIFICATE_DATE,
    UNTRUSTED_AUTHORITY,
    INVALID_CERTIFICATE,
    HANDSHAKE;

    fun message(): String = when (this) {
        HOSTNAME_MISMATCH -> Strings.tlsHostnameMismatch
        CERTIFICATE_DATE -> Strings.tlsCertificateDateInvalid
        UNTRUSTED_AUTHORITY -> Strings.tlsCertificateUntrusted
        INVALID_CERTIFICATE -> Strings.tlsCertificateInvalid
        HANDSHAKE -> Strings.tlsHandshakeFailed
    }

    companion object {
        fun fromCertificateError(error: SslError?): TlsFailure = when {
            error?.hasError(SslError.SSL_IDMISMATCH) == true -> HOSTNAME_MISMATCH
            error?.hasError(SslError.SSL_EXPIRED) == true ||
                error?.hasError(SslError.SSL_NOTYETVALID) == true ||
                error?.hasError(SslError.SSL_DATE_INVALID) == true -> CERTIFICATE_DATE
            error?.hasError(SslError.SSL_UNTRUSTED) == true -> UNTRUSTED_AUTHORITY
            else -> INVALID_CERTIFICATE
        }

        fun fromLoadError(code: Int, description: String): TlsFailure? =
            when (description.trim().removePrefix("net::")) {
                "ERR_CERT_COMMON_NAME_INVALID" -> HOSTNAME_MISMATCH
                "ERR_CERT_DATE_INVALID" -> CERTIFICATE_DATE
                "ERR_CERT_AUTHORITY_INVALID" -> UNTRUSTED_AUTHORITY
                "ERR_CERT_INVALID", "ERR_CERT_REVOKED", "ERR_CERT_WEAK_SIGNATURE_ALGORITHM" -> INVALID_CERTIFICATE
                "ERR_SSL_PROTOCOL_ERROR", "ERR_SSL_VERSION_OR_CIPHER_MISMATCH" -> HANDSHAKE
                else -> if (code == WebViewClient.ERROR_FAILED_SSL_HANDSHAKE) HANDSHAKE else null
            }
    }
}
