package com.webtoapp.core.pwa

import com.webtoapp.BuildConfig
import com.webtoapp.core.host.ProjectCaTrust
import com.webtoapp.core.network.NetworkModule
import com.webtoapp.data.model.NetworkTrustConfig
import okhttp3.OkHttpClient
import java.security.KeyStore
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

internal object PwaHttpClient {
    fun create(
        trust: NetworkTrustConfig,
        antiCapture: Boolean,
        userAgent: String,
        loadDeviceStore: () -> KeyStore = ProjectCaTrust::openDeviceStore
    ): OkHttpClient {
        val trustUserCa = trust.trustUserCa && !antiCapture
        return NetworkModule.customClient {
            connectTimeout(10, TimeUnit.SECONDS)
            readTimeout(15, TimeUnit.SECONDS)
            callTimeout(20, TimeUnit.SECONDS)
            addInterceptor { chain ->
                chain.proceed(chain.request().newBuilder().header("User-Agent", userAgent).build())
            }
            if (BuildConfig.DEBUG || !trust.trustSystemCa || trustUserCa || trust.customCaCertificates.isNotEmpty()) {
                val anchors = ProjectCaTrust.anchors(trust.trustSystemCa, trustUserCa, trust.customCaCertificates, loadDeviceStore())
                val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
                factory.init(anchors)
                val manager = factory.trustManagers.filterIsInstance<X509TrustManager>().single()
                val context = SSLContext.getInstance("TLS")
                context.init(null, arrayOf(manager), null)
                sslSocketFactory(context.socketFactory, manager)
            }
        }
    }
}
