package com.webtoapp.data.model

fun ApkRuntimePermissions.enableFrom(required: ApkRuntimePermissions): ApkRuntimePermissions {
    if (required == ApkRuntimePermissions()) return this
    return copy(
        camera = camera || required.camera,
        microphone = microphone || required.microphone,
        location = location || required.location,
        notifications = notifications || required.notifications,
        readExternalStorage = readExternalStorage || required.readExternalStorage,
        writeExternalStorage = writeExternalStorage || required.writeExternalStorage,
        readMediaImages = readMediaImages || required.readMediaImages,
        readMediaVideo = readMediaVideo || required.readMediaVideo,
        readMediaAudio = readMediaAudio || required.readMediaAudio,
        bluetooth = bluetooth || required.bluetooth,
        nfc = nfc || required.nfc,
        wifiState = wifiState || required.wifiState,
        nearbyWifiDevices = nearbyWifiDevices || required.nearbyWifiDevices,
        bodySensors = bodySensors || required.bodySensors,
        activityRecognition = activityRecognition || required.activityRecognition,
        readPhoneState = readPhoneState || required.readPhoneState,
        callPhone = callPhone || required.callPhone,
        readContacts = readContacts || required.readContacts,
        writeContacts = writeContacts || required.writeContacts,
        readCalendar = readCalendar || required.readCalendar,
        writeCalendar = writeCalendar || required.writeCalendar,
        readSms = readSms || required.readSms,
        sendSms = sendSms || required.sendSms,
        receiveSms = receiveSms || required.receiveSms,
        readCallLog = readCallLog || required.readCallLog,
        writeCallLog = writeCallLog || required.writeCallLog,
        processOutgoingCalls = processOutgoingCalls || required.processOutgoingCalls,
        foregroundService = foregroundService || required.foregroundService,
        wakeLock = wakeLock || required.wakeLock,
        requestIgnoreBatteryOptimizations = requestIgnoreBatteryOptimizations || required.requestIgnoreBatteryOptimizations,
        bootCompleted = bootCompleted || required.bootCompleted,
        vibration = vibration || required.vibration,
        installPackages = installPackages || required.installPackages,
        requestDeletePackages = requestDeletePackages || required.requestDeletePackages,
        systemAlertWindow = systemAlertWindow || required.systemAlertWindow,
        backgroundLocation = backgroundLocation || required.backgroundLocation,
        queryAllPackages = queryAllPackages || required.queryAllPackages
    )
}

fun featureRequiredRuntimePermissions(
    apkExportConfig: ApkExportConfig? = null,
    webViewConfig: WebViewConfig = WebViewConfig(),
    autoStartConfig: AutoStartConfig? = null,
    bgmEnabled: Boolean = false,
    notificationDiscovery: Boolean = true
): ApkRuntimePermissions {
    var required = ApkRuntimePermissions()
    val webView = webViewConfig
    val export = (apkExportConfig ?: if (webView.legacyNotifications) ApkExportConfig() else null)
        ?.withSmartNotifications(webView)

    if (export?.backgroundRunEnabled == true) {
        required = required.copy(
            foregroundService = true,
            wakeLock = true,
            notifications = true,
            requestIgnoreBatteryOptimizations = true
        )
    }
    if (export?.notificationEnabled == true) {
        required = required.copy(notifications = true, vibration = required.vibration || export.notificationConfig.vibration)
        if (export.needsNotificationJob(webView, notificationDiscovery)) {
            required = required.copy(bootCompleted = true)
        }
        if (export.needsNotificationService(webView, notificationDiscovery)) {
            required = required.copy(foregroundService = true, wakeLock = true)
        }
    }
    if (autoStartConfig?.bootStartEnabled == true) {
        required = required.copy(bootCompleted = true, wakeLock = true)
    }
    if (autoStartConfig?.scheduledStartEnabled == true) {
        required = required.copy(wakeLock = true)
    }
    if (webView.floatingWindowConfig.enabled) {
        required = required.copy(
            systemAlertWindow = true,
            foregroundService = true
        )
    }
    if (webView.locationPolicy != GeolocationPolicy.DENY_ALL) {
        required = required.copy(location = true)
    }
    if (bgmEnabled) {
        required = required.copy(notifications = true)
    }
    if (webView.playbackMode != PlaybackMode.PAGE) {
        required = required.copy(
            foregroundService = true,
            wakeLock = true
        )
    }
    if (webView.downloadEnabled && webView.openDownloadedApks) {
        required = required.copy(installPackages = true, notifications = true)
    }
    if (webView.needsLegacyDownloadPermission) {
        required = required.copy(writeExternalStorage = true)
    }
    if (webView.awakeMode != ScreenAwakeMode.OFF) {
        required = required.copy(wakeLock = true)
    }

    return required
}

fun WebApp.featureRequiredRuntimePermissions(): ApkRuntimePermissions =
    featureRequiredRuntimePermissions(
        apkExportConfig = apkExportConfig,
        webViewConfig = webViewConfig,
        autoStartConfig = autoStartConfig,
        bgmEnabled = bgmEnabled,
        notificationDiscovery = supportsNotificationDiscovery(appType, url)
    )

fun WebApp.withRuntimePermissionsSyncedFromFeatures(): WebApp = unifyNotifications().syncFeaturePermissions()

private fun WebApp.syncFeaturePermissions(): WebApp {
    val required = featureRequiredRuntimePermissions()
    val currentExport = apkExportConfig ?: ApkExportConfig()
    val manual = currentExport.runtimePermissions.manualBeyond(currentExport.autoEnabledPermissions)
    val merged = manual.enableFrom(required)
    val permissionsChanged = merged != currentExport.runtimePermissions ||
        required != currentExport.autoEnabledPermissions || apkExportConfig == null
    if (!permissionsChanged) return this
    return copy(apkExportConfig = currentExport.copy(runtimePermissions = merged, autoEnabledPermissions = required))
}

fun ApkExportConfig.withRuntimePermissionsSyncedFromFeatures(
    webViewConfig: WebViewConfig = WebViewConfig(),
    autoStartConfig: AutoStartConfig? = null,
    bgmEnabled: Boolean = false,
    notificationDiscovery: Boolean = true
): ApkExportConfig {
    val required = featureRequiredRuntimePermissions(
        apkExportConfig = this,
        webViewConfig = webViewConfig,
        autoStartConfig = autoStartConfig,
        bgmEnabled = bgmEnabled,
        notificationDiscovery = notificationDiscovery
    )
    val manual = runtimePermissions.manualBeyond(autoEnabledPermissions)
    val merged = manual.enableFrom(required)
    return if (merged == runtimePermissions && required == autoEnabledPermissions) this
    else copy(runtimePermissions = merged, autoEnabledPermissions = required)
}

enum class PermissionFeatureReason {
    BACKGROUND_RUN,
    NOTIFICATION,
    NATIVE_BRIDGE_NOTIFICATION,
    NOTIFICATION_POLYFILL,
    GEOLOCATION,
    FLOATING_WINDOW,
    BGM,
    MEDIA_SESSION,
    BOOT_START,
    SCREEN_AWAKE,
    CUSTOM_DOWNLOAD,
    APK_DOWNLOAD
}

fun featurePermissionReasons(
    apkExportConfig: ApkExportConfig? = null,
    webViewConfig: WebViewConfig = WebViewConfig(),
    autoStartConfig: AutoStartConfig? = null,
    bgmEnabled: Boolean = false,
    notificationDiscovery: Boolean = true
): Map<String, List<PermissionFeatureReason>> {
    val map = linkedMapOf<String, MutableList<PermissionFeatureReason>>()

    fun add(key: String, reason: PermissionFeatureReason) {
        map.getOrPut(key) { mutableListOf() }.let { list ->
            if (reason !in list) list += reason
        }
    }

    val webView = webViewConfig
    val export = (apkExportConfig ?: if (webView.legacyNotifications) ApkExportConfig() else null)
        ?.withSmartNotifications(webView)

    if (export?.backgroundRunEnabled == true) {
        add("notifications", PermissionFeatureReason.BACKGROUND_RUN)
        add("foregroundService", PermissionFeatureReason.BACKGROUND_RUN)
        add("wakeLock", PermissionFeatureReason.BACKGROUND_RUN)
        add("requestIgnoreBatteryOptimizations", PermissionFeatureReason.BACKGROUND_RUN)
    }
    if (export?.notificationEnabled == true) {
        add("notifications", PermissionFeatureReason.NOTIFICATION)
        if (export.notificationConfig.vibration) add("vibration", PermissionFeatureReason.NOTIFICATION)
        if (export.needsNotificationJob(webView, notificationDiscovery)) {
            add("bootCompleted", PermissionFeatureReason.NOTIFICATION)
        }
        if (export.needsNotificationService(webView, notificationDiscovery)) {
            add("foregroundService", PermissionFeatureReason.NOTIFICATION)
            add("wakeLock", PermissionFeatureReason.NOTIFICATION)
        }
    }
    if (autoStartConfig?.bootStartEnabled == true) {
        add("bootCompleted", PermissionFeatureReason.BOOT_START)
        add("wakeLock", PermissionFeatureReason.BOOT_START)
    }
    if (autoStartConfig?.scheduledStartEnabled == true) {
        add("wakeLock", PermissionFeatureReason.BOOT_START)
    }
    if (webView.floatingWindowConfig.enabled) {
        add("systemAlertWindow", PermissionFeatureReason.FLOATING_WINDOW)
        add("foregroundService", PermissionFeatureReason.FLOATING_WINDOW)
    }
    if (webView.locationPolicy != GeolocationPolicy.DENY_ALL) {
        add("location", PermissionFeatureReason.GEOLOCATION)
    }
    if (bgmEnabled) {
        add("notifications", PermissionFeatureReason.BGM)
    }
    if (webView.playbackMode != PlaybackMode.PAGE) {
        add("foregroundService", PermissionFeatureReason.MEDIA_SESSION)
        add("wakeLock", PermissionFeatureReason.MEDIA_SESSION)
    }
    if (webView.downloadEnabled && webView.openDownloadedApks) {
        add("installPackages", PermissionFeatureReason.APK_DOWNLOAD)
        add("notifications", PermissionFeatureReason.APK_DOWNLOAD)
    }
    if (webView.needsLegacyDownloadPermission) {
        add("writeExternalStorage", PermissionFeatureReason.CUSTOM_DOWNLOAD)
    }
    if (webView.awakeMode != ScreenAwakeMode.OFF) {
        add("wakeLock", PermissionFeatureReason.SCREEN_AWAKE)
    }

    return map.mapValues { (_, v) -> v.toList() }
}

fun WebApp.featurePermissionReasons(): Map<String, List<PermissionFeatureReason>> =
    featurePermissionReasons(
        apkExportConfig = apkExportConfig,
        webViewConfig = webViewConfig,
        autoStartConfig = autoStartConfig,
        bgmEnabled = bgmEnabled,
        notificationDiscovery = supportsNotificationDiscovery(appType, url)
    )

