package com.webtoapp.core.apkbuilder

import com.google.common.truth.Truth.assertThat
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.NativeBridgeCapabilities
import com.webtoapp.data.model.NotificationExportConfig
import com.webtoapp.data.model.NotificationType
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.WebViewConfig
import org.junit.Test

class WebNotificationCapabilityExportTest {

    private fun exported(app: WebApp) = app.toApkConfig("com.example.chat")

    @Test
    fun `web notification export turns the bridge capability on`() {
        val config = exported(
            WebApp(
                name = "Chat",
                url = "https://chat.example.com",
                webViewConfig = WebViewConfig(
                    nativeBridgeCapabilities = NativeBridgeCapabilities(notification = false)
                ),
                apkExportConfig = ApkExportConfig(
                    notificationEnabled = true,
                    notificationConfig = NotificationExportConfig(type = NotificationType.WEB_API)
                )
            )
        )

        assertThat(config.enableNotificationPolyfill).isTrue()
        assertThat(config.webViewBehavior.nativeBridgeNotification).isTrue()
    }

    @Test
    fun `editor polyfill turns the bridge capability on`() {
        val config = exported(
            WebApp(
                name = "Chat",
                url = "https://chat.example.com",
                webViewConfig = WebViewConfig(
                    enableNotificationPolyfill = true,
                    nativeBridgeCapabilities = NativeBridgeCapabilities(notification = false)
                )
            )
        )

        assertThat(config.enableNotificationPolyfill).isTrue()
        assertThat(config.webViewBehavior.nativeBridgeNotification).isTrue()
    }

    @Test
    fun `polling and web notifications coexist under the shared switch`() {
        val config = exported(
            WebApp(
                name = "Chat",
                url = "https://chat.example.com",
                webViewConfig = WebViewConfig(
                    nativeBridgeCapabilities = NativeBridgeCapabilities(notification = false)
                ),
                apkExportConfig = ApkExportConfig(
                    notificationEnabled = true,
                    notificationConfig = NotificationExportConfig(type = NotificationType.POLLING, pollUrl = "https://chat.example.com/events")
                )
            )
        )

        assertThat(config.notificationServer?.pollUrl).isEqualTo("https://chat.example.com/events")
        assertThat(config.enableNotificationPolyfill).isTrue()
        assertThat(config.webViewBehavior.nativeBridgeNotification).isTrue()
    }

    @Test
    fun `disabled notification switch leaves the bridge capability off`() {
        val config = exported(
            WebApp(
                name = "Chat",
                url = "https://chat.example.com",
                webViewConfig = WebViewConfig(
                    nativeBridgeCapabilities = NativeBridgeCapabilities(notification = false)
                ),
                apkExportConfig = ApkExportConfig(
                    notificationEnabled = false,
                    notificationConfig = NotificationExportConfig(type = NotificationType.WEB_API)
                )
            )
        )

        assertThat(config.enableNotificationPolyfill).isFalse()
        assertThat(config.webViewBehavior.nativeBridgeNotification).isFalse()
    }
}
