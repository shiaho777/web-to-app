package com.webtoapp.ui.shell

import android.view.KeyEvent
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import com.webtoapp.WebToAppApplication
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.shell.ShellConfig
import com.webtoapp.data.model.WebViewConfig

object ShellActivityInit {

    fun opensAsFloatingWindow(config: ShellConfig): Boolean =
        config.webViewConfig.floatingWindowConfig.enabled

    fun appliesFullscreenLaunch(config: ShellConfig): Boolean =
        config.webViewConfig.hideToolbar && !opensAsFloatingWindow(config)

    fun initLogger(activity: AppCompatActivity) {
        try {
            val tempConfig = WebToAppApplication.shellMode.getConfig()
            com.webtoapp.core.shell.ShellLogger.init(
                context = activity,
                appName = tempConfig?.appName ?: "ShellApp",
                appVersion = tempConfig?.versionName ?: "1.0.0",
                fileLoggingEnabled = tempConfig?.loggingEnabled ?: false
            )
            com.webtoapp.core.shell.ShellLogger.i("ShellActivity", "onCreate 开始")

            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                activity.window.decorView.importantForAutofill =
                    android.view.View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            }
        } catch (e: Exception) {
            AppLogger.e("ShellActivity", "日志系统初始化失败", e)
        }
    }

    fun initAutoStart(activity: AppCompatActivity, config: ShellConfig) {
        config.autoStartConfig?.let { autoStartConfig ->
            try {
                val autoStartManager = com.webtoapp.core.autostart.AutoStartManager(activity)

                autoStartManager.setBootStart(
                    appId = 0L,
                    enabled = autoStartConfig.bootStartEnabled,
                    delayMs = autoStartConfig.bootDelay
                )

                if (autoStartConfig.scheduledStartEnabled) {
                    autoStartManager.setScheduledStart(
                        appId = 0L,
                        enabled = true,
                        time = autoStartConfig.scheduledTime,
                        days = autoStartConfig.scheduledDays,
                        repeat = autoStartConfig.scheduledRepeat
                    )
                } else {
                    autoStartManager.setScheduledStart(appId = 0L, enabled = false)
                }

                com.webtoapp.core.shell.ShellLogger.i(
                    "ShellActivity",
                    "自启动配置已注册: 开机=${autoStartConfig.bootStartEnabled}, delay=${autoStartConfig.bootDelay}ms, " +
                        "定时=${autoStartConfig.scheduledStartEnabled}"
                )
            } catch (e: Exception) {
                com.webtoapp.core.shell.ShellLogger.e("ShellActivity", "自启动配置注册失败", e)
            }
        }
    }

    fun initIsolation(activity: AppCompatActivity, config: ShellConfig) {
        if (config.isolationEnabled && config.isolationConfig != null) {
            try {
                val isolationConfig = config.isolationConfig.toIsolationConfig()
                val isolationManager = com.webtoapp.core.privacy.IsolationManager.getInstance(activity)
                isolationManager.initialize(isolationConfig)
                AppLogger.d("ShellActivity", "独立环境已初始化: enabled=${isolationConfig.enabled}")
                com.webtoapp.core.shell.ShellLogger.i("ShellActivity", "独立环境已初始化")
            } catch (e: Exception) {
                AppLogger.e("ShellActivity", "独立环境初始化失败", e)
                com.webtoapp.core.shell.ShellLogger.e("ShellActivity", "独立环境初始化失败", e)
            }
        }
    }

    fun initBackgroundService(activity: AppCompatActivity, config: ShellConfig) {
        if (config.backgroundRunEnabled) {
            try {
                val bgConfig = config.backgroundRunConfig
                com.webtoapp.core.background.BackgroundRunService.start(
                    context = activity,
                    appName = config.appName,
                    notificationTitle = bgConfig?.notificationTitle?.ifEmpty { null },
                    notificationContent = bgConfig?.notificationContent?.ifEmpty { null },
                    keepCpuAwake = bgConfig?.keepCpuAwake ?: true
                )
                com.webtoapp.core.background.BackgroundRunService.maybeRequestBatteryExemption(activity)
                AppLogger.d("ShellActivity", "后台运行服务已启动")
                com.webtoapp.core.shell.ShellLogger.i("ShellActivity", "后台运行服务已启动")
            } catch (e: Exception) {
                com.webtoapp.core.shell.ShellLogger.e("ShellActivity", "后台运行服务启动失败", e)
            }
        } else {
            try {
                com.webtoapp.core.background.BackgroundRunService.stop(activity)
            } catch (e: Exception) {
                com.webtoapp.core.shell.ShellLogger.e("ShellActivity", "后台运行服务停止失败", e)
            }
        }
    }

    fun initNotificationService(activity: AppCompatActivity, config: ShellConfig) {
        val nc = config.notificationConfig?.takeIf { config.notificationEnabled }
        try {
            if (nc == null || nc.type != "polling") {
                com.webtoapp.core.notification.NotificationPollingService.stop(activity)
            }
            if (nc == null || nc.type != "websocket") {
                com.webtoapp.core.notification.NotificationWebSocketService.stop(activity)
            }
        } catch (e: Exception) {
            com.webtoapp.core.shell.ShellLogger.e("ShellActivity", "通知服务停止失败", e)
        }
        if (nc != null) {
            try {
                when {
                    nc.type == "polling" && nc.pollUrl.isNotBlank() -> {
                        com.webtoapp.core.notification.NotificationPollingService.start(
                            context = activity,
                            appName = config.appName,
                            pollUrl = nc.pollUrl,
                            pollIntervalMinutes = nc.pollIntervalMinutes,
                            pollMethod = nc.pollMethod,
                            pollHeaders = nc.pollHeaders,
                            clickUrl = nc.clickUrl
                        )
                        com.webtoapp.core.shell.ShellLogger.i("ShellActivity", "轮询通知服务已启动: url=${nc.pollUrl}")
                    }
                    nc.type == "websocket" && nc.wsUrl.isNotBlank() -> {
                        com.webtoapp.core.notification.NotificationWebSocketService.start(
                            context = activity,
                            appName = config.appName,
                            wsUrl = nc.wsUrl,
                            wsHeaders = nc.wsHeaders,
                            registerUrl = nc.registerUrl,
                            registerHeaders = nc.registerHeaders,
                            authToken = nc.authToken,
                            clickUrl = nc.clickUrl
                        )
                        com.webtoapp.core.shell.ShellLogger.i("ShellActivity", "WebSocket 通知服务已启动: url=${nc.wsUrl}")
                    }
                    nc.type == "fcm" -> {
                        val started = com.webtoapp.core.notification.NotificationFcmManager.start(
                            context = activity,
                            config = com.webtoapp.core.notification.NotificationFcmManager.FcmConfig(
                                projectId = nc.fcmProjectId,
                                applicationId = nc.fcmApplicationId,
                                apiKey = nc.fcmApiKey,
                                senderId = nc.fcmSenderId,
                                registerUrl = nc.registerUrl,
                                registerHeaders = nc.registerHeaders,
                                authToken = nc.authToken,
                                clickUrl = nc.clickUrl,
                                appName = config.appName,
                                googleServicesJson = nc.fcmGoogleServicesJson
                            )
                        )
                        if (started) {
                            com.webtoapp.core.shell.ShellLogger.i("ShellActivity", "FCM 通知通道已启动: project=${nc.fcmProjectId}")
                        } else {
                            com.webtoapp.core.shell.ShellLogger.w(
                                "ShellActivity",
                                "FCM 配置不完整（projectId/applicationId/apiKey/senderId），推送未启动"
                            )
                        }
                    }
                }

            } catch (e: Exception) {
                com.webtoapp.core.shell.ShellLogger.e("ShellActivity", "通知服务启动失败", e)
            }
        }
    }

    fun setTaskDescription(activity: AppCompatActivity, appName: String) {
        try {
            @Suppress("DEPRECATION")
            activity.setTaskDescription(android.app.ActivityManager.TaskDescription(appName))
        } catch (e: Exception) {
            com.webtoapp.core.shell.ShellLogger.w("ShellActivity", "setTaskDescription 失败", e)
        }
    }

    fun createBackPressedCallback(
        activity: AppCompatActivity,
        getCustomView: () -> android.view.View?,
        getWebView: () -> WebView?,
        getBrowserSurface: () -> com.webtoapp.core.engine.BrowserSurface?,
        hideCustomView: () -> Unit,
        getShellConfig: () -> ShellConfig?
    ): OnBackPressedCallback {
        return object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    getCustomView() != null -> hideCustomView()
                    else -> {

                        val wv = getWebView()
                        val backBehavior = getShellConfig()?.webViewConfig?.backButtonBehavior
                            ?: WebViewConfig.BACK_GO_BACK
                        if (backBehavior == WebViewConfig.BACK_EXIT) {
                            activity.finish()
                            return
                        }
                        val confirmExit = backBehavior != WebViewConfig.BACK_GO_BACK_EXIT
                        if (backBehavior == WebViewConfig.BACK_JS) {
                            val surface = getBrowserSurface()
                            com.webtoapp.core.webview.PageKeyEvents.dispatchBack(wv, surface) { prevented ->
                                if (prevented) return@dispatchBack
                                val useJsHistoryBack = getShellConfig()?.webViewConfig?.enableBackStatePreservation ?: false
                                if (wv != null) {
                                    ShellWebViewNavigation.goBackOrFinish(
                                        activity,
                                        wv,
                                        useJsHistoryBack = useJsHistoryBack,
                                        confirmExit = confirmExit,
                                    )
                                } else {
                                    ShellWebViewNavigation.goBackOrFinish(
                                        activity,
                                        surface,
                                        confirmExit = confirmExit,
                                    )
                                }
                            }
                            return
                        }
                        if (wv != null) {
                            wv.evaluateJavascript("""
                                (function() {
                                    var evt = new KeyboardEvent('keydown', {
                                        key: 'Escape', code: 'Escape',
                                        keyCode: 27, which: 27,
                                        bubbles: true, cancelable: true
                                    });
                                    return !document.dispatchEvent(evt);
                                })();
                            """.trimIndent()) { result ->
                                if (result == "true") {

                                    return@evaluateJavascript
                                }

                                val useJsHistoryBack = getShellConfig()?.webViewConfig?.enableBackStatePreservation ?: false
                                ShellWebViewNavigation.goBackOrFinish(
                                    activity,
                                    wv,
                                    useJsHistoryBack = useJsHistoryBack,
                                    confirmExit = confirmExit,
                                )
                            }
                        } else {
                            ShellWebViewNavigation.goBackOrFinish(
                                activity,
                                getBrowserSurface(),
                                confirmExit = confirmExit,
                            )
                        }
                    }
                }
            }
        }
    }
}
