package com.webtoapp.ui.webview

import android.content.ComponentName
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.data.model.NetworkTrustConfig
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PreviewTrustTest {

    @Test
    fun `only an opted-in project can use the user store`() {
        val both = NetworkTrustConfig(trustUserCa = true)
        for (debug in listOf(false, true)) {
            val strict = if (debug) PreviewTrust.SYSTEM_ONLY else PreviewTrust.HOST
            assertThat(PreviewTrust.systemWebViewPolicy(null, false, debug)).isEqualTo(strict)
            assertThat(PreviewTrust.systemWebViewPolicy(NetworkTrustConfig(), false, debug)).isEqualTo(strict)
            assertThat(PreviewTrust.systemWebViewPolicy(both, true, debug)).isEqualTo(strict)
            assertThat(PreviewTrust.systemWebViewPolicy(both, false, debug)).isEqualTo(PreviewTrust.USER_AND_SYSTEM)
            assertThat(PreviewTrust.systemWebViewPolicy(both.copy(trustSystemCa = false), false, debug))
                .isEqualTo(PreviewTrust.USER_ONLY)
        }
    }

    @Test
    fun `a reused activity only restores the history of its current project`() {
        val history = android.os.Bundle().apply { putString("url", "https://private.example/") }
        val state = android.os.Bundle().apply {
            putBundle(com.webtoapp.core.webview.WebViewRestoreGuard.ACTIVITY_STATE_KEY, history)
            putString(WebViewActivity.STATE_PREVIEW_OWNER, "app:1")
        }
        assertThat(WebViewActivity.browserStateForTarget(state, "app:1")).isSameInstanceAs(history)
        assertThat(WebViewActivity.browserStateForTarget(state, "app:2")).isNull()
        state.remove(WebViewActivity.STATE_PREVIEW_OWNER)
        assertThat(WebViewActivity.browserStateForTarget(state, "app:2")).isNull()
    }

    @Test
    fun `each policy has a private process for both shared and document previews`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val processes = PreviewTrust.entries.map { policy ->
            val expected = if (policy == PreviewTrust.HOST) context.packageName else "${context.packageName}:${policy.processSuffix}"
            for (document in listOf(false, true)) {
                val component = ComponentName(context, policy.activity(document))
                val info = context.packageManager.getActivityInfo(component, 0)
                assertThat(info.processName).isEqualTo(expected)
                assertThat(info.exported).isFalse()
            }
            expected
        }
        assertThat(processes).containsNoDuplicates()
    }
}
