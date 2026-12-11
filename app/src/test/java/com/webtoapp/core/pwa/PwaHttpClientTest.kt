package com.webtoapp.core.pwa

import com.google.common.truth.Truth.assertThat
import com.webtoapp.data.model.CustomCaCertificate
import com.webtoapp.data.model.NetworkTrustConfig
import okhttp3.Dns
import okhttp3.Request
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
import java.math.BigInteger
import java.net.InetAddress
import java.net.Proxy
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.util.Date
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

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
        val managers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply {
            init(serverKeys, password)
        }
        val tls = SSLContext.getInstance("TLS").apply { init(managers.keyManagers, null, null) }
        fun fetch(host: String, trustUserCa: Boolean): Int {
            val loopback = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
            val client = PwaHttpClient.create(NetworkTrustConfig(trustUserCa = trustUserCa), false, "test") { device }
                .newBuilder()
                .proxy(Proxy.NO_PROXY)
                .dns(object : Dns {
                    override fun lookup(hostname: String): List<InetAddress> = listOf(loopback)
                })
                .build()
            tls.serverSocketFactory.createServerSocket(0, 1, loopback).use { server ->
                server.soTimeout = 5_000
                val executor = Executors.newSingleThreadExecutor()
                try {
                    val served = executor.submit {
                        server.accept().use { socket ->
                            socket.soTimeout = 5_000
                            val reader = socket.getInputStream().bufferedReader(Charsets.US_ASCII)
                            while (true) {
                                val line = reader.readLine() ?: return@submit
                                if (line.isEmpty()) break
                            }
                            socket.getOutputStream().write(
                                "HTTP/1.1 204 No Content\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII)
                            )
                        }
                    }
                    val request = Request.Builder().url("https://$host:${server.localPort}/").build()
                    val code = client.newCall(request).execute().use { it.code }
                    served.get(5, TimeUnit.SECONDS)
                    return code
                } finally {
                    executor.shutdownNow()
                }
            }
        }
        assertThat(fetch("project.test", true)).isEqualTo(204)
        assertThrows(SSLHandshakeException::class.java) { fetch("project.test", false) }
        assertThrows(SSLPeerUnverifiedException::class.java) { fetch("other.test", true) }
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
