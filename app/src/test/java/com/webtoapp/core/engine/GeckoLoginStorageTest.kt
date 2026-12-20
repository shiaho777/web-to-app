package com.webtoapp.core.engine

import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.webview.WebViewUnitTestApplication
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.geckoview.GeckoSession
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = WebViewUnitTestApplication::class)
class GeckoLoginStorageTest {
    @Test
    fun sharedRuntimeReturnsOnlyAnOpaquePickerForEachActiveOrigin() {
        GeckoViewEngine.ensureGeckoHandlerSeeded()
        val first = GeckoSession()
        val other = GeckoSession()
        val origin = "https://login.example.org"
        val storage = GeckoLoginStorage
        try {
            storage.navigate(first, origin)
            storage.navigate(other, origin)
            assertThat(storage.onLoginFetch().poll(0)).isEmpty()
            assertThat(storage.onLoginFetch("other.example").poll(0)).isEmpty()
            val picker = storage.onLoginFetch("example.org").poll(0)!!.single()
            assertThat(picker.origin).isEqualTo(origin)
            assertThat(picker.formActionOrigin).isEqualTo(origin)
            assertThat(picker.username).isNotEmpty()
            assertThat(picker.password).isEmpty()
            storage.navigate(first, null)
            assertThat(storage.onLoginFetch("example.org").poll(0)).hasLength(1)
            storage.navigate(other, "https://elsewhere.test")
            assertThat(storage.onLoginFetch("example.org").poll(0)).isEmpty()
        } finally {
            storage.navigate(first, null)
            storage.navigate(other, null)
            org.mozilla.gecko.util.ThreadUtils.sGeckoHandler = null
        }
    }
}
