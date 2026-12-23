package com.webtoapp.core.shell

import com.google.common.truth.Truth.assertThat
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.util.GsonProvider
import org.junit.Test

class WebViewShellConfigDefaultsParityTest {

    @Test
    fun `shell config defaults match the model for every same-named boolean field`() {
        val model = WebViewConfig()
        val shell = WebViewShellConfig()
        val shellFields = WebViewShellConfig::class.java.declaredFields.associateBy { it.name }

        val mismatches = mutableListOf<String>()
        for (field in WebViewConfig::class.java.declaredFields) {
            if (field.type != java.lang.Boolean.TYPE) continue
            val shellField = shellFields[field.name] ?: continue
            if (shellField.type != java.lang.Boolean.TYPE) continue
            field.isAccessible = true
            shellField.isAccessible = true
            val modelDefault = field.getBoolean(model)
            val shellDefault = shellField.getBoolean(shell)
            if (modelDefault != shellDefault) {
                mismatches += "${field.name}: model=$modelDefault shell=$shellDefault"
            }
        }
        assertThat(mismatches).isEmpty()
    }

    @Test
    fun `geolocation accuracy default matches the model`() {
        assertThat(WebViewShellConfig().geolocationAccuracy).isEqualTo(WebViewConfig().geolocationAccuracy.name)
    }

    @Test
    fun `saved activation choices override the default in the editor and shell`() {
        val gson = GsonProvider.gson
        for (enabled in listOf(false, true)) {
            val json = """{"primeUserActivation":$enabled}"""
            assertThat(gson.fromJson(json, WebViewConfig::class.java).primeUserActivation).isEqualTo(enabled)
            assertThat(gson.fromJson(json, WebViewShellConfig::class.java).primeUserActivation).isEqualTo(enabled)
        }
    }

    @Test
    fun `legacy json without keys deserializes to model-aligned defaults`() {
        val legacy = GsonProvider.gson.fromJson("{}", WebViewShellConfig::class.java)
        assertThat(GsonProvider.gson.fromJson("{}", WebViewConfig::class.java).primeUserActivation).isFalse()
        assertThat(legacy.enableScrollMemory).isTrue()
        assertThat(legacy.enableNativeBridge).isTrue()
        assertThat(legacy.primeUserActivation).isFalse()
        assertThat(legacy.nativeBridgeNotification).isFalse()
        assertThat(legacy.geolocationAccuracy).isEqualTo("FINE")
    }
}
