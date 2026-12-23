package com.webtoapp.core.notification

import android.app.NotificationManager
import android.app.Application
import android.Manifest
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.firebase.messaging.RemoteMessage
import com.webtoapp.util.KoinCleanupRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class NotificationFcmServiceTest {
    @get:Rule
    val koinRule = KoinCleanupRule()

    @Test
    fun rawFirebaseDataBecomesAnIndependentClickForEachMessage() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val service = Robolectric.buildService(NotificationFcmService::class.java).create()
        val manager = context.getSystemService(NotificationManager::class.java)
        try {
            for (path in listOf("/detail/1", "/detail/2")) {
                val message = RemoteMessage.Builder("test").addData("title", "Test").addData("openUrl", path).build()
                service.get().onMessageReceived(message)
            }
            val clicks = shadowOf(manager).allNotifications.filter { it.channelId == NotificationFcmService.CHANNEL_ID }
                .map { NotificationClick.fromIntent(shadowOf(it.contentIntent).savedIntent) }
            assertThat(clicks).containsExactly("/detail/1", "/detail/2")
        } finally {
            service.destroy()
        }
    }
}
