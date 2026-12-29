package com.webtoapp.data.model

data class NotificationAccess(val scheduled: Boolean, val persistent: Boolean)

val WebViewConfig.notificationAccess: NotificationAccess
    get() = NotificationAccess(nativeBridgeCapabilities.notificationScheduled, nativeBridgeCapabilities.notificationPersistent)

fun WebViewConfig.withNotificationAccess(access: NotificationAccess?): WebViewConfig {
    if (access == null || access == notificationAccess) return this
    return copy(nativeBridgeCapabilities = nativeBridgeCapabilities.copy(
        notificationScheduled = access.scheduled,
        notificationPersistent = access.persistent
    ))
}

fun WebViewConfig.notificationBridgeAvailable(notifications: Boolean, scripts: Boolean = javaScriptEnabled): Boolean =
    notifications && enableNativeBridge && scripts

fun WebViewConfig.notificationCapabilities(notifications: Boolean, scripts: Boolean = javaScriptEnabled): NativeBridgeCapabilities {
    val bridge = notificationBridgeAvailable(notifications, scripts)
    return nativeBridgeCapabilities.copy(
        notification = notifications,
        notificationScheduled = bridge && nativeBridgeCapabilities.notificationScheduled,
        notificationPersistent = bridge && nativeBridgeCapabilities.notificationPersistent
    )
}

fun supportsNotificationDiscovery(type: AppType, url: String): Boolean =
    type == AppType.WEB && url.trim().startsWith("https://", ignoreCase = true)

fun ApkExportConfig.needsNotificationJob(web: WebViewConfig, discovery: Boolean): Boolean =
    notificationEnabled && notificationConfig.background &&
        (notificationConfig.hasServer() || discovery && !web.clearBrowsingDataOnLaunch)

fun ApkExportConfig.needsNotificationService(web: WebViewConfig, discovery: Boolean): Boolean =
    needsNotificationJob(web, discovery) || web.notificationCapabilities(notificationEnabled).notificationPersistent
