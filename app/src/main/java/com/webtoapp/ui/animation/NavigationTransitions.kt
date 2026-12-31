package com.webtoapp.ui.animation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import com.webtoapp.ui.design.mochiSpecs
import kotlin.math.roundToInt

internal fun backgroundPageOffset(width: Int, direction: LayoutDirection): Int =
    ((if (direction == LayoutDirection.Ltr) -.3f else .3f) * width).roundToInt()

internal data class PageTransitions(
    val enter: EnterTransition,
    val exit: ExitTransition,
    val popEnter: EnterTransition,
    val popExit: ExitTransition
)

@Composable
internal fun rememberPageTransitions(): PageTransitions {
    val page = mochiSpecs().page
    val direction = LocalLayoutDirection.current
    return remember(page, direction) {
        if (page !is SpringSpec) {
            return@remember PageTransitions(
                EnterTransition.None, ExitTransition.None, EnterTransition.None, ExitTransition.None
            )
        }
        val sign = if (direction == LayoutDirection.Ltr) 1 else -1
        val front = { width: Int -> sign * width }
        val behind = { width: Int -> backgroundPageOffset(width, direction) }
        val push = spring(page.dampingRatio, page.stiffness, IntOffset(1, 1))
        PageTransitions(
            enter = slideInHorizontally(push, front),
            exit = slideOutHorizontally(push, behind),
            popEnter = slideInHorizontally(push, behind),
            popExit = slideOutHorizontally(push, front)
        )
    }
}
