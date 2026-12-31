package com.webtoapp.core.apkbuilder

import androidx.test.core.app.ApplicationProvider
import com.android.apksig.ApkVerifier
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.playstore.aab.axml.AxmlBuilder
import com.webtoapp.core.playstore.aab.axml.AxmlConstants
import java.io.File
import java.security.InvalidKeyException
import java.security.KeyStoreException
import java.security.NoSuchAlgorithmException
import java.security.PrivateKey
import java.security.UnrecoverableKeyException
import java.security.cert.CertificateException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class JarSignerSchemeLadderTest {

    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Before
    fun cleanPersistedSigningState() {
        listOf(
            "signing_scheme_options.json",
            "custom_keystore.p12",
            "custom_keystore_password.txt",
            "custom_keystore_alias.txt",
            "custom_keystore_keypass.txt",
            "webtoapp_keystore.p12",
            ".ks_credential"
        ).forEach { File(context.filesDir, it).delete() }
    }

    @Test
    fun `reading editor signing settings does not initialize an identity`() {
        assertThat(JarSigner.readSigningSchemeOptions(context)).isEqualTo(JarSigner.SigningSchemeOptions())
        File(context.filesDir, "signing_scheme_options.json").writeText(
            """{"v1Enabled":false,"v2Enabled":true,"v3Enabled":true,"autoFallback":false,"v1SignerName":"TEST"}"""
        )
        assertThat(JarSigner.readSigningSchemeOptions(context)).isEqualTo(
            JarSigner.SigningSchemeOptions(v1Enabled = false, autoFallback = false, v1SignerName = "TEST")
        )
        assertThat(File(context.filesDir, JarSigner.DEFAULT_PKCS12_FILE).exists()).isFalse()
        assertThat(File(context.filesDir, JarSigner.DEFAULT_PASSWORD_FILE).exists()).isFalse()
    }

    @Test
    fun `required schemes force v1 below api 24 and v2 below api 28 or target 30 plus`() {
        assertThat(JarSigner.requiredSigningSchemes(23, 35)).containsExactly(1, 2)
        assertThat(JarSigner.requiredSigningSchemes(23, 28)).containsExactly(1, 2)
        assertThat(JarSigner.requiredSigningSchemes(24, 35)).containsExactly(2)
        assertThat(JarSigner.requiredSigningSchemes(24, 28)).containsExactly(2)
        assertThat(JarSigner.requiredSigningSchemes(28, 28)).isEmpty()
    }

    @Test
    fun `fallback ladder never drops forced schemes`() {
        val ladder = JarSigner.schemeFallbackLadder(listOf(1, 2, 3), setOf(1, 2), autoFallback = true)

        assertThat(ladder).isEqualTo(listOf(listOf(1, 2, 3), listOf(1, 2)))
        ladder.forEach { config ->
            assertThat(config).containsAtLeast(1, 2)
        }
    }

    @Test
    fun `fallback ladder keeps forced v2 when v1 is optional`() {
        val ladder = JarSigner.schemeFallbackLadder(listOf(1, 2, 3), setOf(2), autoFallback = true)

        assertThat(ladder).isEqualTo(listOf(listOf(1, 2, 3), listOf(1, 2), listOf(2)))
        ladder.forEach { config -> assertThat(config).contains(2) }
    }

    @Test
    fun `fallback ladder without forced schemes still reaches single scheme`() {
        val ladder = JarSigner.schemeFallbackLadder(listOf(1, 2, 3), emptySet(), autoFallback = true)

        assertThat(ladder).isEqualTo(
            listOf(listOf(1, 2, 3), listOf(1, 2), listOf(1))
        )
    }

    @Test
    fun `fallback disabled yields exactly the selected config`() {
        val ladder = JarSigner.schemeFallbackLadder(listOf(1, 2, 3), setOf(2), autoFallback = false)

        assertThat(ladder).isEqualTo(listOf(listOf(1, 2, 3)))
    }

    @Test
    fun `keystore unusable classifier accepts structural failures but not password errors`() {
        assertThat(JarSigner.isKeystoreUnusableFailure(KeyStoreException("corrupt store"))).isTrue()
        assertThat(JarSigner.isKeystoreUnusableFailure(CertificateException("bad cert"))).isTrue()
        assertThat(JarSigner.isKeystoreUnusableFailure(NoSuchAlgorithmException("no algo"))).isTrue()
        assertThat(JarSigner.isKeystoreUnusableFailure(InvalidKeyException("unsupported key"))).isTrue()
        assertThat(
            JarSigner.isKeystoreUnusableFailure(
                RuntimeException("load failed", java.io.IOException("wrapper", KeyStoreException("root")))
            )
        ).isTrue()
        assertThat(JarSigner.isKeystoreUnusableFailure(UnrecoverableKeyException("bad password"))).isFalse()
        assertThat(JarSigner.isKeystoreUnusableFailure(java.io.IOException("keystore password was incorrect"))).isFalse()
        assertThat(
            JarSigner.isKeystoreUnusableFailure(KeyStoreException("failed to decrypt safe contents: password invalid"))
        ).isFalse()
    }

    @Test
    fun `keystore unusable classifier rejects signing failures that merely mention keys`() {
        assertThat(
            JarSigner.isKeystoreUnusableFailure(RuntimeException("Failed to sign APK: certificate problem"))
        ).isFalse()
        assertThat(
            JarSigner.isKeystoreUnusableFailure(java.io.IOException("Failed to read key entry from APK"))
        ).isFalse()
        assertThat(
            JarSigner.isKeystoreUnusableFailure(IllegalStateException("signature verification failed"))
        ).isFalse()
        assertThat(
            JarSigner.isKeystoreUnusableFailure(
                com.android.apksig.apk.ApkFormatException("bad manifest")
            )
        ).isFalse()
        assertThat(
            JarSigner.isKeystoreUnusableFailure(
                com.android.apksig.apk.ApkFormatException("bad manifest", NoSuchAlgorithmException("digest"))
            )
        ).isFalse()
        assertThat(
            JarSigner.isKeystoreUnusableFailure(
                InvalidKeyException("Failed to sign using signer \"CERT\"", InvalidKeyException("unsupported key encoding"))
            )
        ).isFalse()
    }

    private fun minimalApk(minSdk: Int, targetSdk: Int): File {
        val strings = listOf(
            "package",
            "com.test.signer",
            "versionCode",
            "1",
            "minSdkVersion",
            minSdk.toString(),
            "targetSdkVersion",
            targetSdk.toString(),
            "android",
            "http://schemas.android.com/apk/res/android",
            "manifest",
            "uses-sdk",
            "application"
        )
        val axml = AxmlBuilder()
            .stringPool(strings)
            .resourceMap(
                intArrayOf(
                    0, 0, 0x0101021b, 0,
                    0x0101020c, 0, 0x01010270, 0,
                    0, 0, 0, 0, 0
                )
            )
            .startNamespace(prefixIdx = 8, uriIdx = 9)
            .startElement(
                namespaceIdx = -1,
                nameIdx = 10,
                attributes = listOf(
                    AxmlBuilder.Attr(-1, 0, 1, AxmlConstants.TYPE_STRING, 1),
                    AxmlBuilder.Attr(8, 2, 3, AxmlConstants.TYPE_INT_DEC, 1)
                )
            )
            .startElement(
                namespaceIdx = -1,
                nameIdx = 11,
                attributes = listOf(
                    AxmlBuilder.Attr(8, 4, 5, AxmlConstants.TYPE_INT_DEC, minSdk),
                    AxmlBuilder.Attr(8, 6, 7, AxmlConstants.TYPE_INT_DEC, targetSdk)
                )
            )
            .endElement(namespaceIdx = -1, nameIdx = 11)
            .startElement(namespaceIdx = -1, nameIdx = 12, attributes = emptyList())
            .endElement(namespaceIdx = -1, nameIdx = 12)
            .endElement(namespaceIdx = -1, nameIdx = 10)
            .endNamespace(prefixIdx = 8, uriIdx = 9)
            .build()

        val apk = File(context.cacheDir, "ladder-input-$minSdk-$targetSdk.apk")
        ZipOutputStream(apk.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("AndroidManifest.xml"))
            zip.write(axml)
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("assets/dummy.txt"))
            zip.write("payload".toByteArray())
            zip.closeEntry()
        }
        return apk
    }

    private fun verifyDetailed(signer: JarSigner, apk: File, minSdk: Int, targetSdk: Int): Boolean {
        val method = JarSigner::class.java.getDeclaredMethod(
            "verifyApkDetailed",
            File::class.java, String::class.java, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType
        )
        method.isAccessible = true
        return method.invoke(signer, apk, "test", minSdk, targetSdk) as Boolean
    }

    @Test
    fun `v2 is forced for android 11 plus targets even when the user disables it`() {
        val signer = JarSigner(context)
        signer.setSigningSchemeOptions(
            JarSigner.SigningSchemeOptions(v1Enabled = true, v2Enabled = false, v3Enabled = false, autoFallback = false)
        )
        val input = minimalApk(minSdk = 24, targetSdk = 35)
        val output = File(context.cacheDir, "ladder-forced-v2-no-fallback.apk")

        assertThat(signer.sign(input, output, targetSdk = 35, minSdk = 24)).isTrue()

        assertThat(verifyDetailed(signer, output, minSdk = 24, targetSdk = 35)).isTrue()
        val result = ApkVerifier.Builder(output)
            .setMinCheckedPlatformVersion(24)
            .setMaxCheckedPlatformVersion(35)
            .build()
            .verify()
        assertThat(result.isVerifiedUsingV2Scheme).isTrue()
    }

    @Test
    fun `forced v2 survives when the user disables it for a target 35 app`() {
        val signer = JarSigner(context)
        signer.setSigningSchemeOptions(
            JarSigner.SigningSchemeOptions(v1Enabled = true, v2Enabled = false, v3Enabled = false, autoFallback = true)
        )
        val input = minimalApk(minSdk = 23, targetSdk = 35)
        val output = File(context.cacheDir, "ladder-forced-v2.apk")

        assertThat(signer.sign(input, output, targetSdk = 35, minSdk = 23)).isTrue()

        val result = ApkVerifier.Builder(output)
            .setMinCheckedPlatformVersion(23)
            .setMaxCheckedPlatformVersion(35)
            .build()
            .verify()
        assertThat(result.isVerified).isTrue()
        assertThat(result.isVerifiedUsingV1Scheme).isTrue()
        assertThat(result.isVerifiedUsingV2Scheme).isTrue()
    }

    @Test
    fun `corrupt auto keystore is preserved until explicit recovery`() {
        val originalHash = JarSigner(context).getCertificateSignatureHash()
        val store = File(context.filesDir, JarSigner.DEFAULT_PKCS12_FILE)
        val original = store.readBytes()
        val damaged = byteArrayOf(1, 2, 3, 4)
        store.writeBytes(damaged)
        val signer = JarSigner(context)
        val input = minimalApk(minSdk = 23, targetSdk = 35)
        val output = File(context.cacheDir, "ladder-damaged.apk")
        val failure = runCatching { signer.sign(input, output, targetSdk = 35, minSdk = 23) }.exceptionOrNull()
        assertThat(failure).isInstanceOf(IllegalStateException::class.java)
        assertThat(output.exists()).isFalse()
        assertThat(store.readBytes()).isEqualTo(damaged)
        store.writeBytes(original)
        assertThat(JarSigner(context).getCertificateSignatureHash()).isEqualTo(originalHash)
    }

    @Test
    fun `wrong credential never destroys a good auto keystore`() {
        val first = JarSigner(context)
        val keystoreFile = File(context.filesDir, "webtoapp_keystore.p12")
        val credentialFile = File(context.filesDir, ".ks_credential")
        val originalBytes = keystoreFile.readBytes()
        val originalHash = first.getCertificateSignatureHash()
        val originalPassword = credentialFile.readText()

        credentialFile.writeText("definitely-the-wrong-password")

        JarSigner(context)
        assertThat(keystoreFile.readBytes()).isEqualTo(originalBytes)

        credentialFile.writeText(originalPassword)
        val third = JarSigner(context)
        assertThat(third.getCertificateSignatureHash()).isEqualTo(originalHash)
    }

    @Test
    fun `unreadable credential leaves the auto keystore untouched`() {
        JarSigner(context)
        val keystoreFile = File(context.filesDir, "webtoapp_keystore.p12")
        val originalBytes = keystoreFile.readBytes()
        val credentialFile = File(context.filesDir, ".ks_credential")
        assertThat(credentialFile.delete()).isTrue()
        assertThat(credentialFile.mkdirs()).isTrue()

        JarSigner(context)
        assertThat(keystoreFile.readBytes()).isEqualTo(originalBytes)
        assertThat(credentialFile.isDirectory).isTrue()
    }

    @Test
    fun `v3 only selection still carries v2 for api 24 to 27 devices`() {
        val signer = JarSigner(context)
        signer.setSigningSchemeOptions(
            JarSigner.SigningSchemeOptions(v1Enabled = false, v2Enabled = false, v3Enabled = true, autoFallback = false)
        )
        val input = minimalApk(minSdk = 24, targetSdk = 28)
        val output = File(context.cacheDir, "ladder-v3-only.apk")

        assertThat(signer.sign(input, output, targetSdk = 28, minSdk = 24)).isTrue()

        val result = ApkVerifier.Builder(output)
            .setMinCheckedPlatformVersion(24)
            .setMaxCheckedPlatformVersion(28)
            .build()
            .verify()
        assertThat(result.isVerified).isTrue()
        assertThat(result.isVerifiedUsingV2Scheme).isTrue()
    }

    @Test
    fun `non-keystore signing failure never touches the auto keystore`() {
        val signer = JarSigner(context)
        signer.setSigningSchemeOptions(
            JarSigner.SigningSchemeOptions(v1Enabled = true, v2Enabled = true, v3Enabled = false, autoFallback = true)
        )
        val keystoreFile = File(context.filesDir, "webtoapp_keystore.p12")
        val originalBytes = keystoreFile.readBytes()
        val originalHash = signer.getCertificateSignatureHash()

        val signingFailureKey = object : PrivateKey {
            override fun getAlgorithm(): String = "RSA"
            override fun getFormat(): String = "RAW"
            override fun getEncoded(): ByteArray = throw InvalidKeyException("unsupported key encoding")
        }
        val keyField = JarSigner::class.java.getDeclaredField("privateKey")
        keyField.isAccessible = true
        keyField.set(signer, signingFailureKey)

        val input = minimalApk(minSdk = 23, targetSdk = 35)
        val output = File(context.cacheDir, "ladder-signing-failure.apk")

        var thrown: Throwable? = null
        try {
            signer.sign(input, output, targetSdk = 35, minSdk = 23)
        } catch (e: Throwable) {
            thrown = e
        }

        assertThat(thrown).isInstanceOf(RuntimeException::class.java)
        assertThat(thrown!!.message).isNotEqualTo(Strings.signKeyRegeneratedRetry)
        assertThat(keystoreFile.readBytes()).isEqualTo(originalBytes)
        assertThat(signer.getCertificateSignatureHash()).isEqualTo(originalHash)
    }
}
