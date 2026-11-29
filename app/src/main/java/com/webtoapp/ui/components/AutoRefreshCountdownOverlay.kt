package com.webtoapp.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.webview.AutoRefreshController
import com.webtoapp.ui.design.WtaFadeIn
import com.webtoapp.ui.design.WtaFadeOut
import com.webtoapp.ui.theme.AppColors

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
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = remainingSeconds > 0,
        enter = WtaFadeIn + scaleIn(initialScale = 0.85f),
        exit = WtaFadeOut + scaleOut(targetScale = 0.85f),
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = AppColors.NeutralAccent.copy(alpha = 0.7f),
            shadowElevation = 2.dp,
            modifier = Modifier.clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = Strings.autoRefreshIntervalValue(remainingSeconds),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
            }
        }
    }
}
