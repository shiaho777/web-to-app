package com.webtoapp.core.stats

import android.os.SystemClock
import com.webtoapp.core.logging.AppLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.TimeZone

internal class ForegroundSession(start: Long) {
    private var resumedAt: Long? = start
    var elapsed: Long = 0
        private set

    fun resume(now: Long) {
        if (resumedAt == null) resumedAt = now
    }

    fun pause(now: Long): Long {
        val start = resumedAt ?: return 0
        resumedAt = null
        val delta = (now - start).coerceAtLeast(0)
        elapsed += delta
        return delta
    }
}

class AppUsageTracker(private val repository: AppStatsRepository) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sessions = mutableMapOf<Long, ForegroundSession>()

    @Synchronized
    fun trackLaunch(appId: Long) {
        sessions[appId] = ForegroundSession(SystemClock.elapsedRealtime())
        save { time, zone -> repository.recordLaunch(appId, time, zone) }
    }

    @Synchronized
    fun trackClose(appId: Long) {
        trackPause(appId)
        sessions.remove(appId)
    }

    @Synchronized
    fun trackPause(appId: Long) {
        val session = sessions[appId] ?: return
        val delta = session.pause(SystemClock.elapsedRealtime())
        val total = session.elapsed
        if (delta > 0) save { time, zone -> repository.recordUsageDuration(appId, delta, time, total, zone) }
    }

    @Synchronized
    fun trackResume(appId: Long) {
        sessions[appId]?.resume(SystemClock.elapsedRealtime())
    }

    private fun save(write: suspend (Long, TimeZone) -> Unit) {
        val time = System.currentTimeMillis()
        val zone = TimeZone.getDefault()
        scope.launch {
            try {
                write(time, zone)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppLogger.e("AppUsageTracker", "Failed to record usage", error)
            }
        }
    }
}
