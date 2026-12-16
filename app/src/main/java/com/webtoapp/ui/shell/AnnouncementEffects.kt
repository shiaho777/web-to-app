package com.webtoapp.ui.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.webtoapp.core.announcement.AnnouncementManager
import com.webtoapp.data.model.Announcement
import kotlinx.coroutines.delay

@Composable
internal fun AnnouncementEffects(
    manager: AnnouncementManager,
    appId: Long,
    notice: Announcement,
    visible: MutableState<Boolean>
) {
    if (!notice.enabled || (notice.title.isBlank() && notice.content.isBlank())) return

    if (notice.triggerOnNoNetwork) {
        DisposableEffect(manager) {
            manager.startNetworkMonitoring()
            onDispose { manager.stopNetworkMonitoring() }
        }
        val online by manager.isNetworkAvailable.collectAsStateWithLifecycle()
        LaunchedEffect(manager, appId, notice, online) {
            if (!online && manager.shouldShowAnnouncementForTrigger(appId, notice, isNoNetwork = true)) {
                visible.value = true
            }
        }
    }

    val interval = notice.triggerIntervalMinutes
    if (interval <= 0) return
    LaunchedEffect(manager, appId, notice) {
        if (notice.triggerIntervalIncludeLaunch) manager.resetIntervalTrigger(appId)
        while (true) {
            val remaining = manager.getMillisUntilNextIntervalAnnouncement(appId, notice)
            delay(remaining.coerceIn(1_000L, interval * 60_000L))
            if (manager.shouldTriggerIntervalAnnouncement(appId, notice) &&
                manager.shouldShowAnnouncementForTrigger(appId, notice, isInterval = true) &&
                !visible.value
            ) {
                visible.value = true
                manager.markIntervalTrigger(appId)
            }
        }
    }
}
