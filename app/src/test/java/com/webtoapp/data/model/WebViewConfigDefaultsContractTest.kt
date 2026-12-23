package com.webtoapp.data.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class WebViewConfigDefaultsContractTest {

    private val defaultOff = setOf(
        "popupBlockerEnabled",
        "mediaAutoplayEnabled",
        "primeUserActivation",
        "enableKernelDisguise",
        "allowMixedContent",
        "acceptThirdPartyCookies",
        "enableCrossOriginIsolation",
        "hideUrlPreview",
        "failoverEnabled",
        "followSystemDarkMode",
        "longPressMenuEnabled",
        "longPressHapticOnActionOnly",
        "landscapeMode",
        "clearBrowsingDataOnLaunch",
        "autoRefreshEnabled",
        "keepScreenOn",
        "showFloatingBackButton",
        "hostsMappingEnabled",
        "tlsFingerprintEnabled",
        "forceHttp3",
        "enableNotificationPolyfill",
        "geolocationEnabled"
    )

    private val defaultOn = setOf(
        "javaScriptEnabled",
        "domStorageEnabled",
        "databaseEnabled",
        "enableCookiePersistence",
        "enablePaymentSchemes",
        "enableShareBridge",
        "enableZoomPolyfill",
        "enableCloudflareCompat",
        "enableCorsBypass",
        "enableBlobDownloadInterception",
        "enablePrintBridge",
        "decodeBase64DeepLinks",
        "javaScriptCanOpenWindows",
        "enableImageRepair",
        "enableScrollMemory",
        "overscrollEffectEnabled",
        "enableBackStatePreservation",
        "enablePrivateNetworkBridge",
        "enableClipboardPolyfill",
        "enableOrientationPolyfill",
        "enableCompatPolyfills",
        "enableMediaSession"
    )

    @Test
    fun `enable-by-default feature batch keeps its ON defaults`() {
        val config = WebViewConfig()
        val fields = WebViewConfig::class.java.declaredFields.associateBy { it.name }

        val actualOn = defaultOn.mapNotNull { name ->
            fields[name]?.let { field ->
                field.isAccessible = true
                name to (field.get(config) as? Boolean)
            }
        }
        val missing = defaultOn - actualOn.map { it.first }.toSet()
        assertThat(missing).isEmpty()

        val notOn = actualOn.filter { it.second != true }.map { it.first }
        assertThat(notOn).isEmpty()
    }

    @Test
    fun `trade-off features keep their OFF defaults`() {
        val config = WebViewConfig()
        val fields = WebViewConfig::class.java.declaredFields.associateBy { it.name }

        val actualOff = defaultOff.mapNotNull { name ->
            fields[name]?.let { field ->
                field.isAccessible = true
                name to (field.get(config) as? Boolean)
            }
        }
        val missing = defaultOff - actualOff.map { it.first }.toSet()
        assertThat(missing).isEmpty()

        val notOff = actualOff.filter { it.second != false }.map { it.first }
        assertThat(notOff).isEmpty()
    }

    @Test
    fun `geolocation stays default-off and keeps ask-first policy when enabled`() {
        val config = WebViewConfig()

        assertThat(config.geolocationEnabled).isFalse()
        assertThat(config.geolocationPolicy).isEqualTo(GeolocationPolicy.ALWAYS_ASK)
    }

    @Test
    fun `private network bridge default stays scoped to local networks`() {
        val config = WebViewConfig()
        assertThat(config.enablePrivateNetworkBridge).isTrue()
        assertThat(config.privateNetworkScope).isEqualTo(PrivateNetworkScope.LOCAL_ONLY)
    }

    @Test
    fun `base64 deep link default stays gesture-gated`() {
        val config = WebViewConfig()
        assertThat(config.decodeBase64DeepLinks).isTrue()
        assertThat(config.decodeBase64Mode).isEqualTo(Base64DeepLinkMode.GESTURE_ONLY)
    }

    @Test
    fun `js open windows default stays on the allow policy`() {
        val config = WebViewConfig()
        assertThat(config.javaScriptCanOpenWindows).isTrue()
        assertThat(config.jsOpenWindowsPolicy).isEqualTo(JsOpenWindowsPolicy.ALLOW)
    }

    @Test
    fun `simulated input is off by default with a single tap after loading when enabled`() {
        val config = WebViewConfig()
        assertThat(config.primeUserActivation).isFalse()
        assertThat(config.primeUserActivationMode).isEqualTo(PrimeUserActivationMode.SYNTHETIC_TAP)
        assertThat(config.primeUserActivationTiming).isEqualTo(PrimeUserActivationTiming.ON_PAGE_FINISHED)
    }
}
