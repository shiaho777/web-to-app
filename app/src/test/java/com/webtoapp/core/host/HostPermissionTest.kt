package com.webtoapp.core.host

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class HostPermissionTest {
    @Test
    fun `only notifications are managed on Android 13 and later`() {
        assertThat(HostPermission.manageable(33)).containsExactly(HostPermission.NOTIFICATIONS)
        assertThat(HostPermission.NOTIFICATIONS.runtimePermissions(33)).containsExactly(Manifest.permission.POST_NOTIFICATIONS)
        assertThat(HostPermission.NOTIFICATIONS.runtimePermissions(32)).isEmpty()
    }

    @Test
    fun `legacy Android keeps the applicable shared storage privileges`() {
        assertThat(HostPermission.manageable(32)).containsExactly(HostPermission.NOTIFICATIONS, HostPermission.LEGACY_STORAGE)
        assertThat(HostPermission.LEGACY_STORAGE.runtimePermissions(32)).containsExactly(Manifest.permission.READ_EXTERNAL_STORAGE)
        assertThat(HostPermission.LEGACY_STORAGE.runtimePermissions(28)).containsExactly(
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        )
    }

    @Test
    fun `notifications deep link to this app and older systems use app details`() {
        val direct = HostPermission.NOTIFICATIONS.settingsIntent(packageName, 26)
        assertThat(direct.action).isEqualTo(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        assertThat(direct.getStringExtra(Settings.EXTRA_APP_PACKAGE)).isEqualTo(packageName)

        val legacy = HostPermission.NOTIFICATIONS.settingsIntent(packageName, 25)
        assertThat(legacy.action).isEqualTo(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        assertThat(legacy.dataString).isEqualTo("package:$packageName")
    }

    @Test
    fun `notification settings fall back to the same app details if the activity is unavailable`() {
        val context = object : ContextWrapper(ApplicationProvider.getApplicationContext<Context>()) {
            val started = mutableListOf<Intent>()

            override fun startActivity(intent: Intent) {
                started += intent
                if (intent.action == Settings.ACTION_APP_NOTIFICATION_SETTINGS) throw ActivityNotFoundException()
            }
        }

        assertThat(HostPermission.NOTIFICATIONS.openSettings(context)).isTrue()
        assertThat(context.started.map { it.action }).containsExactly(
            Settings.ACTION_APP_NOTIFICATION_SETTINGS,
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS
        ).inOrder()
        assertThat(context.started.last().dataString).isEqualTo("package:${context.packageName}")
    }

    private companion object {
        const val packageName = "com.webtoapp.fixture"
    }
}
