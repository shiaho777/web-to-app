package com.webtoapp.core.host

import com.webtoapp.BuildConfig
import com.webtoapp.data.model.CustomCaCertificate
import com.webtoapp.data.model.NetworkTrustConfig
import com.webtoapp.util.NetworkTrustStorage
import okhttp3.OkHttpClient
import java.io.File
import java.security.KeyStore
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

internal object ProjectCaTrust {
    fun openDeviceStore(): KeyStore = KeyStore.getInstance("AndroidCAStore").apply { load(null) }

    fun configure(
        builder: OkHttpClient.Builder,
        trust: NetworkTrustConfig,
        antiCapture: Boolean,
        loadDeviceStore: () -> KeyStore = ::openDeviceStore
    ) {
        val trustUserCa = trust.trustUserCa && !antiCapture
        if (!BuildConfig.DEBUG && trust.trustSystemCa && !trustUserCa && trust.customCaCertificates.isEmpty()) return
        val store = anchors(trust.trustSystemCa, trustUserCa, trust.customCaCertificates, loadDeviceStore())
        val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        factory.init(store)
        val manager = factory.trustManagers.filterIsInstance<X509TrustManager>().single()
        val context = SSLContext.getInstance("TLS")
        context.init(null, arrayOf(manager), null)
        builder.sslSocketFactory(context.socketFactory, manager)
    }

    fun anchors(
        trustSystemCa: Boolean,
        trustUserCa: Boolean,
        customCertificates: List<CustomCaCertificate> = emptyList(),
        deviceStore: KeyStore = openDeviceStore()
    ): KeyStore {
        if (trustSystemCa && trustUserCa && customCertificates.isEmpty()) return deviceStore
        val selected = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null) }
        for (alias in deviceStore.aliases()) {
            if ((trustSystemCa && alias.startsWith("system:")) || (trustUserCa && alias.startsWith("user:"))) {
                selected.setCertificateEntry(alias, deviceStore.getCertificate(alias))
            }
        }
        for ((index, custom) in customCertificates.withIndex()) {
            val certificates = NetworkTrustStorage.parseCertificates(File(custom.filePath).readBytes())
            certificates.forEachIndexed { part, certificate ->
                selected.setCertificateEntry("custom:$index:$part", certificate)
            }
        }
        return selected
    }
}
