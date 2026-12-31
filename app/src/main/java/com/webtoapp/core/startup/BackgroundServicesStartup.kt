package com.webtoapp.core.startup

import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.stats.AppHealthMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

class BackgroundServicesStartup(
    private val provideMonitor: () -> AppHealthMonitor
) {
    private var monitor: AppHealthMonitor? = null
    private var closed = false

    fun initialize(appScope: CoroutineScope) {
        appScope.launch {
            try {
                val service = provideMonitor()
                synchronized(this@BackgroundServicesStartup) {
                    if (closed) {
                        service.destroy()
                        return@launch
                    }
                    monitor = service
                    service.startMonitoring()
                }
                AppLogger.i("WebToAppApplication", "Health monitor started")
            } catch (e: Exception) {
                AppLogger.e("WebToAppApplication", "Background services start failed", e)
            }
        }
    }

    @Synchronized
    fun shutdown() {
        closed = true
        monitor?.destroy()
        monitor = null
    }
}
