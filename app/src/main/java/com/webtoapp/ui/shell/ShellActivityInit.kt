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
        try {
            com.webtoapp.core.notification.SmartNotifications.start(activity, config)
        } catch (error: Exception) {
            com.webtoapp.core.shell.ShellLogger.e("ShellActivity", "Smart notifications unavailable", error)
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
                if (getCustomView() != null) {
                    hideCustomView()
                    return
                }
                val config = getShellConfig()
                val webView = getWebView()
                val surface = getBrowserSurface()
                val behavior = config?.webViewConfig?.backButtonBehavior ?: WebViewConfig.BACK_GO_BACK

                fun navigate() {
                    val confirmExit = behavior != WebViewConfig.BACK_GO_BACK_EXIT
                    if (webView != null) {
                        ShellWebViewNavigation.goBackOrFinish(
                            activity,
                            webView,
                            useJsHistoryBack = config?.webViewConfig?.enableBackStatePreservation == true,
                            confirmExit = confirmExit
                        )
                    } else {
                        ShellWebViewNavigation.goBackOrFinish(activity, surface, confirmExit = confirmExit)
                    }
                }

                withTvCursorBack(config?.androidTvMode == true, webView) {
                    when {
                        behavior == WebViewConfig.BACK_EXIT -> activity.finish()
                        behavior == WebViewConfig.BACK_JS -> {
                            com.webtoapp.core.webview.PageKeyEvents.dispatchBack(webView, surface) { prevented ->
                                if (!prevented) navigate()
                            }
                        }
                        webView != null -> {
                            webView.evaluateJavascript("""
                                (function() {
                                    var evt = new KeyboardEvent('keydown', {
                                        key: 'Escape', code: 'Escape',
                                        keyCode: 27, which: 27,
                                        bubbles: true, cancelable: true
                                    });
                                    return !document.dispatchEvent(evt);
                                })();
                            """.trimIndent()) { result ->
                                if (result != "true") navigate()
                            }
                        }
                        else -> navigate()
                    }
                }
            }
        }
    }
}
