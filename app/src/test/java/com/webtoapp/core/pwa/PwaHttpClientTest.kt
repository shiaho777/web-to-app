package com.webtoapp.core.pwa

import android.app.Application
import com.google.common.truth.Truth.assertThat
import com.webtoapp.data.model.CustomCaCertificate
import com.webtoapp.data.model.NetworkTrustConfig
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.GeneralName
import org.bouncycastle.asn1.x509.GeneralNames
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import java.math.BigInteger
import java.net.InetAddress
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.util.Date
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class PwaHttpClientTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val roots = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).run {
        init(null as KeyStore?)
        trustManagers.filterIsInstance<X509TrustManager>().single().acceptedIssuers
    }
    private val device = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
        load(null, null)
        setCertificateEntry("system:test", roots[0])
        setCertificateEntry("user:test", roots[1])
    }

    private fun trusted(config: NetworkTrustConfig, antiCapture: Boolean = false) =
        PwaHttpClient.create(config, antiCapture, "test") { device }.x509TrustManager!!.acceptedIssuers.toSet()

    @Test
    fun `private HTTPS requires the selected anchor and a matching hostname`() {
        val keys = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val name = X500Name("CN=project.test")
        val now = System.currentTimeMillis()
        val builder = JcaX509v3CertificateBuilder(
            name, BigInteger.ONE, Date(now - 60_000), Date(now + 3_600_000), name, keys.public
        )
        builder.addExtension(Extension.subjectAlternativeName, false, GeneralNames(GeneralName(GeneralName.dNSName, "project.test")))
        val certificate = JcaX509CertificateConverter().getCertificate(
            builder.build(JcaContentSignerBuilder("SHA256withRSA").build(keys.private))
        )
        device.setCertificateEntry("user:site", certificate)
        val password = charArrayOf()
        val serverKeys = KeyStore.getInstance("PKCS12").apply {
            load(null, null)
            setKeyEntry("site", keys.private, password, arrayOf(certificate))
        }
        val managers = KeyManagerFactory.getInstance("SunX509", "SunJSSE").apply {
            init(serverKeys, password)
        }
        val tls = SSLContext.getInstance("TLS", "SunJSSE").apply { init(managers.keyManagers, null, null) }
        val loopback = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
        fun handshake(trustUserCa: Boolean): Boolean {
            val client = PwaHttpClient.create(NetworkTrustConfig(trustUserCa = trustUserCa), false, "test") { device }
            tls.serverSocketFactory.createServerSocket(0, 1, loopback).use { server ->
                server.soTimeout = 5_000
                val executor = Executors.newSingleThreadExecutor()
                try {
                    val peer = executor.submit {
                        (server.accept() as SSLSocket).use { socket ->
                            socket.soTimeout = 5_000
                            socket.startHandshake()
                            socket.getInputStream().read()
                        }
                    }
                    val matches = (client.sslSocketFactory.createSocket(loopback, server.localPort) as SSLSocket).use { socket ->
                        socket.soTimeout = 5_000
                        socket.startHandshake()
                        assertThat(client.hostnameVerifier.verify("other.test", socket.session)).isFalse()
                        client.hostnameVerifier.verify("project.test", socket.session)
                    }
                    peer.get(5, TimeUnit.SECONDS)
                    return matches
                } finally {
                    executor.shutdownNow()
                }
            }
        }
        assertThat(handshake(true)).isTrue()
        assertThrows(SSLHandshakeException::class.java) { handshake(false) }
    }

    @Test
    fun `user trust is scoped to the request and anti-capture takes precedence`() {
        val userOnly = NetworkTrustConfig(trustSystemCa = false, trustUserCa = true)
        assertThat(trusted(userOnly)).containsExactly(roots[1])
        assertThat(trusted(userOnly, antiCapture = true)).isEmpty()
        assertThat(trusted(userOnly.copy(trustUserCa = false))).isEmpty()
        assertThat(trusted(userOnly.copy(trustSystemCa = true))).containsExactly(roots[0], roots[1])
        assertThat(trusted(userOnly)).containsExactly(roots[1])
    }

    @Test
    fun `imported anchors compose with the selected device roots without modifying the device store`() {
        val file = temp.newFile().apply { writeBytes(roots[2].encoded) }
        val custom = CustomCaCertificate("test", "Test CA", file.absolutePath, "")
        val config = NetworkTrustConfig(trustUserCa = true, customCaCertificates = listOf(custom))
        assertThat(trusted(config)).containsExactly(roots[0], roots[1], roots[2])
        assertThat(trusted(config, antiCapture = true)).containsExactly(roots[0], roots[2])
        assertThat(trusted(config.copy(trustSystemCa = false, trustUserCa = false))).containsExactly(roots[2])
        assertThat(device.size()).isEqualTo(2)
    }
}
