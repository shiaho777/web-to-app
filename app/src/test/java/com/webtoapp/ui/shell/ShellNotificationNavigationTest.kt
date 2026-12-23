package com.webtoapp.ui.shell

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.notification.NotificationClick
import com.webtoapp.core.shell.NotificationShellConfig
import com.webtoapp.core.shell.ShellConfig
import org.json.JSONObject
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ShellNotificationNavigationTest {
    @get:Rule
    val koinRule = com.webtoapp.util.KoinCleanupRule()

    private val config = ShellConfig(
        targetUrl = "https://example.org/app?source=start#section",
        notificationEnabled = true,
        notificationConfig = NotificationShellConfig(type = "fcm", clickUrl = "/fallback"),
        deepLinkEnabled = true,
        deepLinkHosts = listOf("example.org", "allowed.test"),
        deepLinkSchemes = listOf("myapp")
    )

    private fun launcher() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

    @Test
    fun aliasesMatchAcrossFirebaseAndJsonTransports() {
        val url = "https://example.org/items/1"
        for (key in listOf(NotificationClick.EXTRA, "url", "clickUrl", "link", "openUrl", "open_url", "click_url", "deepLink", "deep_link")) {
            val data = mapOf(key to " $url ")
            assertThat(NotificationClick.fromData(data)).isEqualTo(url)
            assertThat(NotificationClick.fromIntent(launcher().putExtra(key, " $url "))).isEqualTo(url)
            assertThat(NotificationClick.fromJson(JSONObject(data))).isEqualTo(url)
            assertThat(NotificationClick.fromJson(JSONObject().put("data", JSONObject(data)))).isEqualTo(url)
        }
        assertThat(NotificationClick.fromData(mapOf("url" to " ", "clickUrl" to "/old", "openUrl" to "/new"))).isEqualTo("/old")
        assertThat(NotificationClick.fromJson(JSONObject().put("url", JSONObject.NULL))).isNull()
    }

    @Test
    fun pendingIntentsRetainTheirOwnTargetsEvenWithTheSameRequestCode() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val first = requireNotNull(NotificationClick.pendingIntent(context, "/one"))
        val second = requireNotNull(NotificationClick.pendingIntent(context, "/two"))
        assertThat(first).isNotEqualTo(second)
        assertThat(first.isImmutable).isTrue()
        assertThat(NotificationClick.fromIntent(shadowOf(first).savedIntent)).isEqualTo("/one")
        assertThat(NotificationClick.fromIntent(shadowOf(second).savedIntent)).isEqualTo("/two")
    }

    @Test
    fun firebaseColdLaunchAndWarmLaunchAreConsumedOnce() {
        val navigation = ShellNotificationNavigation()
        val first = launcher().putExtra("google.message_id", "first").putExtra("openUrl", "/one?q=a%20b#section")
        navigation.restore(null, first, config)
        assertThat(navigation.take(config, config.targetUrl)).isEqualTo("https://example.org/one?q=a%20b#section")
        assertThat(navigation.take(config, config.targetUrl)).isNull()
        val saved = Bundle().also(navigation::save)
        navigation.restore(saved, first, config)
        assertThat(navigation.hasPending).isFalse()
        assertThat(navigation.receive(launcher().putExtra(NotificationClick.EXTRA, "two"), config)).isTrue()
        assertThat(navigation.take(config, config.targetUrl)).isEqualTo("https://example.org/app/two")
        assertThat(navigation.receive(first, config)).isTrue()
        assertThat(navigation.take(config, config.targetUrl)).isEqualTo("https://example.org/one?q=a%20b#section")
    }

    @Test
    fun latestTapSurvivesRecreationWhileTheBrowserIsStarting() {
        val navigation = ShellNotificationNavigation()
        navigation.restore(null, launcher().putExtra("url", "/first"), config)
        navigation.receive(launcher().putExtra("openUrl", "/second"), config)
        val saved = Bundle().also(navigation::save)
        val restored = ShellNotificationNavigation()
        restored.restore(saved, launcher(), config)
        assertThat(restored.take(config, config.targetUrl)).isEqualTo("https://example.org/second")
        assertThat(restored.hasPending).isFalse()
    }

    @Test
    fun normalLauncherHistorySharesAndViewIntentsKeepTheirOwnRouting() {
        val navigation = ShellNotificationNavigation()
        val history = launcher().addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY).putExtra("url", "/old")
        val view = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://example.org/detail"))
        for (intent in listOf(launcher(), history, view.putExtra("url", "/other"), Intent(Intent.ACTION_SEND).putExtra("link", "/other"))) {
            assertThat(navigation.receive(intent, config)).isFalse()
        }
        assertThat(navigation.receive(launcher().putExtra("google.message_id", "empty"), config)).isTrue()
        assertThat(navigation.take(config, config.targetUrl)).isEqualTo("https://example.org/fallback")
    }

    @Test
    fun validatesRelativeAbsoluteAndConfiguredDeepLinks() {
        fun resolve(value: String) = resolveNotificationUrl(value, config, config.targetUrl)
        assertThat(resolve("?id=5")).isEqualTo("https://example.org/app?id=5")
        assertThat(resolve("#tab")).isEqualTo("https://example.org/app?source=start#tab")
        assertThat(resolve("https://sub.allowed.test/detail")).isEqualTo("https://sub.allowed.test/detail")
        assertThat(resolve("myapp://news/5")).isEqualTo("https://example.org/news/5")
        for (input in listOf("javascript:alert(1)", "data:text/html,abc", "file:///etc", "intent://x",
            "//example.org", "https://", "https://allowed.test.evil.test", "https://user@example.org",
            "/\\outside.test", "/line\nbreak", "content://provider/path", "   ")) {
            assertThat(resolve(input)).isNull()
        }
    }
}
