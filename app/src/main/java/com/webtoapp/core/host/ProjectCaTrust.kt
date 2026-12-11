package com.webtoapp.core.host

import com.webtoapp.data.model.CustomCaCertificate
import com.webtoapp.util.NetworkTrustStorage
import java.io.File
import java.security.KeyStore

internal object ProjectCaTrust {
    fun openDeviceStore(): KeyStore = KeyStore.getInstance("AndroidCAStore").apply { load(null) }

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
