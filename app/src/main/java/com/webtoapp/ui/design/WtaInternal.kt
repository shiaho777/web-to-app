package com.webtoapp.ui.design

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import com.webtoapp.ui.theme.LocalAnimationSettings

@Composable
fun rememberHapticClick(onClick: () -> Unit): () -> Unit {
    val view = LocalView.current
    val animSettings = LocalAnimationSettings.current
    return {
        if (animSettings.hapticsEnabled) {
            performHaptic(view)
        }
        onClick()
    }
}

internal fun performHaptic(view: View) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
    } else {
        @Suppress("DEPRECATION")
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }
}

@Composable
internal fun Modifier.wtaPressScale(
    interactionSource: InteractionSource,
    pressedScale: Float
): Modifier {
    if (!LocalAnimationSettings.current.enabled) return this
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = if (pressed) MaterialTheme.motionScheme.fastSpatialSpec()
        else MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "controlPress"
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
