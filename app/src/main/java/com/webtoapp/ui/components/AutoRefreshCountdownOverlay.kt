package com.webtoapp.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.webview.AutoRefreshController
import com.webtoapp.ui.design.WtaFadeIn
import com.webtoapp.ui.design.WtaFadeOut
import androidx.compose.material3.MaterialTheme

@Composable
internal fun rememberAutoRefreshController(
    enabled: Boolean,
    intervalSec: Int,
    sessionKey: Any?,
    onReload: () -> Unit
): AutoRefreshController? {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentReload by rememberUpdatedState(onReload)
    val controller = remember(enabled, intervalSec, sessionKey) {
        if (enabled) {
            AutoRefreshController(intervalSec.coerceAtLeast(1), onReload = { currentReload() })
        } else {
            null
        }
    }
    LaunchedEffect(controller, lifecycle) {
        if (controller != null) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                controller.runInForeground()
            }
        }
    }
    return controller
}

@Composable
fun AutoRefreshCountdownChip(
    remainingSeconds: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    intervalSeconds: Int = remainingSeconds
) {
    AnimatedVisibility(
        visible = remainingSeconds > 0,
        enter = WtaFadeIn + scaleIn(initialScale = 0.85f),
        exit = WtaFadeOut + scaleOut(targetScale = 0.85f),
        modifier = modifier
    ) {
        val tones = MaterialTheme.colorScheme
        val progress by animateFloatAsState(
            (remainingSeconds.toFloat() / intervalSeconds.coerceAtLeast(1)).coerceIn(0f, 1f),
            MaterialTheme.motionScheme.fastEffectsSpec(), label = "countdown"
        )
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = tones.primaryContainer,
            contentColor = tones.onPrimaryContainer,
            shadowElevation = 2.dp,
            onClick = onClick
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(Modifier.size(23.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        progress = { progress }, modifier = Modifier.size(23.dp),
                        strokeWidth = 2.dp, color = tones.primary,
                        trackColor = tones.onPrimaryContainer.copy(alpha = .12f)
                    )
                    Icon(Icons.Outlined.Refresh, Strings.autoRefreshShowCountdownDesc, Modifier.size(14.dp))
                }
                Text(
                    text = Strings.autoRefreshIntervalValue(remainingSeconds),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = tones.onPrimaryContainer
                )
            }
        }
    }
}
