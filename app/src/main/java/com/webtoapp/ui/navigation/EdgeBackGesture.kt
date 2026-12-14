package com.webtoapp.ui.navigation

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavController
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.webtoapp.ui.design.performHaptic
import com.webtoapp.ui.theme.LocalAnimationSettings

@Composable
internal fun Modifier.edgeBackGesture(navController: NavController): Modifier {
    val dispatcher = checkNotNull(LocalNavigationEventDispatcherOwner.current).navigationEventDispatcher
    val gestures = WindowInsets.systemGestures
    val keyboard = WindowInsets.ime
    val direction = LocalLayoutDirection.current
    val fromRight = direction == LayoutDirection.Rtl
    val view = LocalView.current
    val settings = rememberUpdatedState(LocalAnimationSettings.current)
    return pointerInput(navController, dispatcher, direction) {
        val edge = if (fromRight) NavigationEvent.EDGE_RIGHT else NavigationEvent.EDGE_LEFT
        val sign = if (fromRight) -1f else 1f
        val tracker = VelocityTracker()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val width = size.width.toFloat()
            val entry = navController.currentBackStackEntry ?: return@awaitEachGesture
            val canStart = canStartEdgeBack(
                distanceToEdge = if (fromRight) width - down.position.x else down.position.x,
                edgeWidth = 24.dp.toPx(),
                resumed = entry.lifecycle.currentState == Lifecycle.State.RESUMED,
                systemGestures = gestures.getLeft(this, direction) > 0 || gestures.getRight(this, direction) > 0,
                keyboardVisible = keyboard.getBottom(this) > 0
            )
            if (!canStart || navController.previousBackStackEntry == null) return@awaitEachGesture

            val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                if (over * sign > 0f) change.consume()
            } ?: return@awaitEachGesture
            if (entry != navController.currentBackStackEntry ||
                entry.lifecycle.currentState != Lifecycle.State.RESUMED
            ) return@awaitEachGesture

            val input = DirectNavigationEventInput()
            var distance = 0f
            var ended = false
            val animate = settings.value.enabled
            fun update(change: PointerInputChange) {
                val point = change.position
                distance = ((point.x - down.position.x) * sign).coerceIn(0f, width)
                tracker.addPosition(change.uptimeMillis, point)
                if (animate) {
                    input.backProgressed(NavigationEvent(edge, distance / width, point.x, point.y, change.uptimeMillis))
                }
            }

            tracker.resetTracking()
            tracker.addPosition(down.uptimeMillis, down.position)
            dispatcher.addInput(input)
            try {
                if (animate) input.backStarted(NavigationEvent(edge, 0f, down.position.x, down.position.y, down.uptimeMillis))
                update(drag)
                val completed = horizontalDrag(drag.id) { change ->
                    change.consume()
                    update(change)
                }
                val velocity = tracker.calculateVelocity().x * sign
                if (completed && entry == navController.currentBackStackEntry &&
                    shouldCommitEdgeBack(distance, width, velocity, 480.dp.toPx())
                ) {
                    ended = true
                    if (settings.value.hapticsEnabled) performHaptic(view)
                    input.backCompleted()
                }
            } finally {
                if (animate && !ended) input.backCancelled()
                dispatcher.removeInput(input)
            }
        }
    }
}

internal fun canStartEdgeBack(
    distanceToEdge: Float,
    edgeWidth: Float,
    resumed: Boolean,
    systemGestures: Boolean,
    keyboardVisible: Boolean
): Boolean = resumed && !systemGestures && !keyboardVisible && distanceToEdge in 0f..edgeWidth

internal fun shouldCommitEdgeBack(distance: Float, width: Float, velocity: Float, fling: Float): Boolean =
    distance > 0f && velocity > -fling && (distance >= width * 0.35f || velocity >= fling)
