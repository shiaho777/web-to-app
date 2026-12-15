package com.webtoapp.ui.screens

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.port.PortManager
import com.webtoapp.core.port.PortManager.PortRange
import com.webtoapp.core.port.ProcessPortScanner
import com.webtoapp.core.port.ProcessPortScanner.RunningService
import com.webtoapp.core.port.WtaAppPortDiscovery
import com.webtoapp.core.port.WtaAppPortDiscovery.RemoteAllocation
import com.webtoapp.core.port.WtaAppPortDiscovery.WtaAppPortReport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class PortSnapshot<T>(
    val items: List<T> = emptyList(),
    val updated: Long? = null,
    val loading: Boolean = false,
    val failed: Boolean = false
)

internal sealed interface PortStopRequest {
    data class Local(val services: List<RunningService>) : PortStopRequest
    data class Remote(val report: WtaAppPortReport, val port: RemoteAllocation) : PortStopRequest
}

internal data class PortCheck(
    val port: Int,
    val available: Boolean,
    val owner: String? = null,
    val range: PortRange? = null,
    val checkedAt: Long = System.currentTimeMillis()
)

internal fun String.runtimePort(): Int? =
    takeIf { it.isNotEmpty() && it.all(Char::isDigit) }?.toIntOrNull()?.takeIf { it in 1024..65535 }

internal fun checkLocalPort(port: Int): PortCheck {
    require(port in 1024..65535)
    val allocation = PortManager.getAllocation(port)
    return PortCheck(port, allocation == null && PortManager.isPortAvailable(port), allocation?.owner)
}

internal class PortManagerViewModel(application: Application) : AndroidViewModel(application) {
    private val context = application.applicationContext
    var local by mutableStateOf(PortSnapshot<RunningService>())
        private set
    var other by mutableStateOf(PortSnapshot<WtaAppPortReport>())
        private set
    var refreshKey by mutableIntStateOf(0)
        private set
    var stopping by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
    var input by mutableStateOf("")
        private set
    var checking by mutableStateOf(false)
        private set
    var result by mutableStateOf<PortCheck?>(null)
        private set

    fun refresh() {
        refreshKey++
    }

    suspend fun load(remote: Boolean) {
        if (remote) {
            readSnapshot(other, { other = it }) {
                WtaAppPortDiscovery.queryAllApps(context)
            }
        } else {
            readSnapshot(local, { local = it }) {
                val services = ProcessPortScanner.scanAllPorts(context)
                result?.let { previous ->
                    if (previous.port > 0 && services.firstOrNull { it.port == previous.port }?.allocation?.owner != previous.owner) {
                        result = null
                    }
                }
                services
            }
        }
    }

    private suspend fun <T> readSnapshot(
        previous: PortSnapshot<T>,
        update: (PortSnapshot<T>) -> Unit,
        scan: suspend () -> List<T>
    ) {
        update(previous.copy(loading = true))
        try {
            update(PortSnapshot(items = scan(), updated = System.currentTimeMillis()))
        } catch (e: CancellationException) {
            update(previous)
            throw e
        } catch (e: Exception) {
            AppLogger.e("PortManager", "Unable to refresh ports", e)
            update(previous.copy(failed = true))
        }
    }

    fun edit(value: String) {
        if (checking) return
        input = value
        result = null
    }

    fun check(range: PortRange? = null) {
        val number = input.runtimePort()
        if (checking || (range == null && number == null)) return
        viewModelScope.launch {
            checking = true
            try {
                val checked = withContext(Dispatchers.IO) {
                    if (range == null) checkLocalPort(requireNotNull(number))
                    else {
                        val port = PortManager.findAvailablePort(range)
                        PortCheck(port, port > 0, range = range)
                    }
                }
                input = checked.port.takeIf { it > 0 }?.toString().orEmpty()
                result = checked
            } finally {
                checking = false
            }
        }
    }

    fun stop(request: PortStopRequest) {
        if (stopping) return
        viewModelScope.launch {
            stopping = true
            try {
                message = when (request) {
                    is PortStopRequest.Local -> {
                        val services = request.services
                        val failed = withContext(Dispatchers.IO) {
                            PortManager.releaseSnapshot(services.map { it.allocation })
                        }
                        when {
                            failed.isNotEmpty() -> Strings.portToolsFailures.format(services.size - failed.size, failed.joinToString())
                            services.size == 1 -> Strings.portManagerServiceKilled.format(services.first().port)
                            else -> Strings.portManagerAllKilled.format(services.size)
                        }
                    }
                    is PortStopRequest.Remote -> {
                        val app = request.report.app
                        val target = request.port
                        if (WtaAppPortDiscovery.releaseRemotePort(context, app.packageName, target.port, target)) {
                            Strings.portManagerReleaseRemoteSuccess.format(app.displayName, target.port)
                        } else Strings.portToolsRemoteFailure
                    }
                }
                result = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.e("PortManager", "Unable to stop service", e)
                message = Strings.portManagerKillFailed
            } finally {
                stopping = false
                refresh()
            }
        }
    }
}
