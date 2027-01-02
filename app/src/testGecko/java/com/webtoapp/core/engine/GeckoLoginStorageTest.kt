package com.webtoapp.core.engine

import android.app.Activity
import android.app.KeyguardManager
import androidx.activity.ComponentActivity
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.webview.WebViewUnitTestApplication
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.geckoview.GeckoSession
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = WebViewUnitTestApplication::class)
class GeckoLoginStorageTest {
    @Test
    @Config(sdk = [29])
    fun screenLockRequiresSecureDeviceAndFreshSuccessfulResult() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val lock = shadowOf(activity.getSystemService(KeyguardManager::class.java)!!)
        val origin = "https://login.example.org"
        try {
            runBlocking {
                lock.setIsDeviceSecure(false)
                assertThat(activity.verifyLogin(origin)).isFalse()
                lock.setIsDeviceSecure(true)
                for (result in listOf(Activity.RESULT_CANCELED, Activity.RESULT_OK)) {
                    val verification = async(start = CoroutineStart.UNDISPATCHED) { activity.verifyLogin(origin) }
                    assertThat(activity.verifyingLogin()).isTrue()
                    assertThat(activity.verifyLogin(origin)).isFalse()
                    val request = shadowOf(activity).nextStartedActivityForResult
                    assertThat(request.intent.action).isEqualTo("android.app.action.CONFIRM_DEVICE_CREDENTIAL")
                    activity.activityResultRegistry.dispatchResult(request.requestCode, result, null)
                    assertThat(withTimeout(3000) { verification.await() }).isEqualTo(result == Activity.RESULT_OK)
                    assertThat(activity.verifyingLogin()).isFalse()
                }
            }
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test
    fun sharedRuntimeBindsOpaquePickersToIndividualSessionsAndRevokesStaleOnes() {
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
            val entries = storage.onLoginFetch("example.org").poll(0)!!
            assertThat(entries).hasLength(2)
            val picker = entries.single { storage.owns(first, it) }
            val second = entries.single { storage.owns(other, it) }
            assertThat(storage.owns(other, picker)).isFalse()
            assertThat(storage.owns(first, second)).isFalse()
            assertThat(picker.username).isNotEqualTo(second.username)
            assertThat(picker.origin).isEqualTo(origin)
            assertThat(picker.formActionOrigin).isEqualTo(origin)
            assertThat(picker.username).isNotEmpty()
            assertThat(picker.password).isEmpty()
            val forged = org.mozilla.geckoview.Autocomplete.LoginEntry.Builder()
                .origin(origin).formActionOrigin("https://other.example.org")
                .username(picker.username).password("").build()
            assertThat(storage.owns(first, forged)).isFalse()
            storage.navigate(first, null)
            assertThat(storage.owns(first, picker)).isFalse()
            assertThat(storage.owns(other, second)).isTrue()
            storage.navigate(first, origin)
            assertThat(storage.owns(first, picker)).isFalse()
            storage.navigate(first, "http://login.example.org")
            assertThat(storage.onLoginFetch("example.org").poll(0)).hasLength(1)
            storage.navigate(other, "https://elsewhere.test")
            assertThat(storage.owns(other, second)).isFalse()
            assertThat(storage.onLoginFetch("example.org").poll(0)).isEmpty()
        } finally {
            storage.navigate(first, null)
            storage.navigate(other, null)
            org.mozilla.gecko.util.ThreadUtils.sGeckoHandler = null
        }
    }
}
