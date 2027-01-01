package com.webtoapp.core.autostart

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class BootReceiverStartupTest {
    @Test
    fun bootRestoresSchedulesAndNotificationChannelsOffTheReceiverThread() {
        val caller = Thread.currentThread()
        val expected = setOf("auto_start_prefs", "polling_notification_config", "websocket_notification_config")
        val reads = ConcurrentHashMap<String, Thread>()
        val restored = CountDownLatch(expected.size)
        val context = object : ContextWrapper(ApplicationProvider.getApplicationContext<Application>()) {
            override fun getApplicationContext(): Context = this

            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences {
                val prefs = super.getSharedPreferences(name, mode)
                if (name in expected && reads.putIfAbsent(name, Thread.currentThread()) == null) {
                    restored.countDown()
                }
                return prefs
            }
        }
        BootReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
        assertThat(restored.await(5, TimeUnit.SECONDS)).isTrue()
        assertThat(reads.keys).containsExactlyElementsIn(expected)
        assertThat(reads.values).doesNotContain(caller)
    }
}
