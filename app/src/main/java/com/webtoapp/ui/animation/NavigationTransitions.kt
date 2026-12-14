package com.webtoapp.ui.animation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.webtoapp.ui.theme.LocalAnimationSettings

internal data class PageTransitions(
    val enter: EnterTransition,
    val exit: ExitTransition,
    val popEnter: EnterTransition,
    val popExit: ExitTransition
)

@Composable
internal fun rememberPageTransitions(): PageTransitions {
    val enabled = LocalAnimationSettings.current.enabled
    val scheme = MaterialTheme.motionScheme
    val direction = LocalLayoutDirection.current
    return remember(enabled, scheme, direction) {
        if (!enabled) {
            return@remember PageTransitions(
                EnterTransition.None, ExitTransition.None, EnterTransition.None, ExitTransition.None
            )
        }
        val sign = if (direction == LayoutDirection.Ltr) 1 else -1
        val near = { width: Int -> sign * width * 8 / 100 }
        val far = { width: Int -> -sign * width * 4 / 100 }
        val appear = fadeIn(scheme.defaultEffectsSpec())
        val disappear = fadeOut(scheme.fastEffectsSpec())
        PageTransitions(
            enter = slideInHorizontally(scheme.defaultSpatialSpec(), near) + appear,
            exit = slideOutHorizontally(scheme.defaultSpatialSpec(), far) + disappear,
            popEnter = slideInHorizontally(scheme.defaultSpatialSpec(), far) + appear,
            popExit = slideOutHorizontally(scheme.defaultSpatialSpec(), near) + disappear
        )
    }
}
