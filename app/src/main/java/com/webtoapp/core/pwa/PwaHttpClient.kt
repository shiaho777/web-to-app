package com.webtoapp.core.pwa

import com.webtoapp.core.host.ProjectCaTrust
import com.webtoapp.core.network.NetworkModule
import com.webtoapp.data.model.NetworkTrustConfig
import okhttp3.OkHttpClient
import java.security.KeyStore
import java.util.concurrent.TimeUnit

internal object PwaHttpClient {
    fun create(
        trust: NetworkTrustConfig,
        antiCapture: Boolean,
        userAgent: String,
        loadDeviceStore: () -> KeyStore = ProjectCaTrust::openDeviceStore
    ): OkHttpClient {
        return NetworkModule.customClient {
            connectTimeout(10, TimeUnit.SECONDS)
            readTimeout(15, TimeUnit.SECONDS)
            callTimeout(20, TimeUnit.SECONDS)
            addInterceptor { chain ->
                chain.proceed(chain.request().newBuilder().header("User-Agent", userAgent).build())
            }
            ProjectCaTrust.configure(this, trust, antiCapture, loadDeviceStore)
        }
    }
}
