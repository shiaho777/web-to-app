package com.webtoapp.core.webview

import android.app.Activity
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Looper
import com.google.common.truth.Truth.assertThat
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowNotificationManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@LooperMode(LooperMode.Mode.PAUSED)
class MediaSessionLifecycleTest {
    private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val app = shadowOf(activity.application)
    private val main = shadowOf(Looper.getMainLooper())
    private val core = MediaSessionCore(activity) { _, _ -> }

    @After
    fun tearDown() {
        core.release()
    }

    @Test
    fun lateMetadataAndStateCannotReopenReleasedSession() {
        core.updateMetadata("before", "", "", "https://example.test/before")
        core.release()
        core.updateMetadata("after", "", "", "https://example.test/after")
        core.updatePlaybackState(PlaybackState.STATE_PLAYING)
        core.updatePosition(100.0, 10.0, 1.0)
        core.setActionSupported("seekforward", true)
        main.idle()
        assertThat(core.playbackStatePublishCount).isEqualTo(0)
        assertThat(app.nextStartedService).isNull()
    }

    @Test
    fun metadataAndPauseNeverLaunchForegroundServices() {
        core.updatePlaybackState(PlaybackState.STATE_PAUSED)
        main.idle()
        assertThat(app.nextStartedService).isNull()
        core.updatePlaybackState(PlaybackState.STATE_PLAYING)
        main.idle()
        val playing = app.nextStartedService
        assertThat(playing.action).isEqualTo("com.webtoapp.media.PLAYING")
        assertThat(playing.hasExtra("session")).isTrue()
        repeat(30) { core.updateMetadata("track $it", "", "", "") }
        core.updatePlaybackState(PlaybackState.STATE_PAUSED)
        core.updatePlaybackState(PlaybackState.STATE_NONE)
        main.idle()
        core.release()
        assertThat(app.nextStartedService).isNull()
        assertThat(app.nextStoppedService).isNull()
    }

    @Test
    fun lateServiceStartPromotesBeforeHandlingAnAlreadyClosedSession() {
        core.updatePlaybackState(PlaybackState.STATE_PLAYING)
        main.idle()
        val intent = app.nextStartedService
        core.release()
        val service = Robolectric.buildService(WebMediaPlaybackService::class.java).create()
        service.withIntent(intent).startCommand(0, 7)
        val state = shadowOf(service.get())
        assertThat(state.lastForegroundNotificationId).isEqualTo(WebMediaPlaybackService.NOTIFICATION_ID)
        assertThat(state.stopSelfResultId).isEqualTo(7)
        service.destroy()
    }

    @Test
    fun supersededControllerCannotStopTheCurrentPlayback() {
        val service = Robolectric.buildService(WebMediaPlaybackService::class.java).create()
        service.withIntent(Intent("com.webtoapp.media.PLAYING")).startCommand(0, 8)
        val first = MediaSession(activity, "first")
        val second = MediaSession(activity, "second")
        val one = MediaController(activity, first.sessionToken)
        val two = MediaController(activity, second.sessionToken)
        val playing = PlaybackState.Builder().setState(PlaybackState.STATE_PLAYING, 0, 1f).build()
        shadowOf(one).setPlaybackState(playing)
        shadowOf(two).setPlaybackState(playing)
        service.get().observe(one)
        val stale = shadowOf(one).callbacks.single()
        service.get().observe(two)
        stale.onSessionDestroyed()
        assertThat(shadowOf(service.get()).isForegroundStopped).isFalse()
        shadowOf(two).executeOnPlaybackStateChanged(
            PlaybackState.Builder().setState(PlaybackState.STATE_PAUSED, 10, 0f).build()
        )
        main.idle()
        assertThat(shadowOf(service.get()).stopSelfResultId).isEqualTo(8)
        assertThat(shadowOf(service.get()).notificationShouldRemoved).isFalse()
        first.release()
        second.release()
        service.destroy()
    }

    @Implements(NotificationManager::class)
    class NotificationProbe : ShadowNotificationManager() {
        companion object {
            val updates = LinkedBlockingQueue<Pair<String, Boolean>>()
        }

        @Implementation
        override fun notify(id: Int, notification: Notification) {
            if (id == WebMediaPlaybackService.NOTIFICATION_ID) {
                updates.add(notification.extras.getString(Notification.EXTRA_TITLE).orEmpty() to
                    (Looper.myLooper() == Looper.getMainLooper()))
            }
        }

        @Implementation
        override fun cancel(id: Int) {
            if (id == WebMediaPlaybackService.NOTIFICATION_ID) {
                updates.add("cancel" to (Looper.myLooper() == Looper.getMainLooper()))
            }
        }
    }

    @Test
    @Config(shadows = [NotificationProbe::class])
    fun notificationBurstsCoalesceAndCancellationRunsOffMain() {
        val updates = NotificationProbe.updates
        updates.clear()
        core.updatePlaybackState(PlaybackState.STATE_PLAYING)
        repeat(40) { core.updateMetadata("title $it", "", "", "") }
        main.idleFor(300, TimeUnit.MILLISECONDS)
        assertThat(core.playbackStatePublishCount).isEqualTo(1)
        assertThat(updates.poll(5, TimeUnit.SECONDS)).isEqualTo("title 39" to false)
        core.updateMetadata("superseded", "", "", "")
        main.idle()
        core.release()
        main.idleFor(300, TimeUnit.MILLISECONDS)
        assertThat(updates.poll(5, TimeUnit.SECONDS)).isEqualTo("cancel" to false)
        assertThat(updates).isEmpty()
    }
}
