package com.webtoapp.ui.animation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.webtoapp.ui.theme.LocalAnimationSettings
import kotlinx.coroutines.launch

@Composable
internal fun Modifier.reorderLift(
    raised: Boolean,
    foreground: Boolean,
    offset: () -> Float
): Modifier {
    val lift by animateFloatAsState(
        targetValue = if (raised && LocalAnimationSettings.current.enabled) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "reorderLift"
    )
    val shape = MaterialTheme.shapes.large
    return zIndex(if (foreground) 1f else 0f).graphicsLayer {
        translationY = offset()
        scaleX = 1f + 0.02f * lift
        scaleY = scaleX
        this.shape = shape
        shadowElevation = 8.dp.toPx() * lift.coerceAtLeast(0f)
    }
}

@Composable
internal fun rememberReorderMotion(spacing: Dp): ReorderMotion {
    val gap = with(LocalDensity.current) { spacing.roundToPx() }
    return remember(gap) { ReorderMotion(gap) }
}

internal class ReorderMotion(private val gap: Int) {
    private val heights = mutableMapOf<Any, Int>()
    private var active by mutableStateOf<Any?>(null)
    private var from = -1
    private var target by mutableIntStateOf(-1)
    private var distance by mutableFloatStateOf(0f)
    private var destination = 0f
    private var stride = 0
    private var released by mutableStateOf<Pair<Any, Animatable<Float, AnimationVector1D>>?>(null)

    val dragging get() = active != null

    fun held(id: Any) = active == id

    private fun cancel() {
        active = null
        target = -1
    }

    private fun shift(index: Int): Float = when {
        active == null -> 0f
        index > from && index <= target -> -stride.toFloat()
        index < from && index >= target -> stride.toFloat()
        else -> 0f
    }

    @Composable
    fun row(id: Any, index: Int): Modifier {
        DisposableEffect(id, this) {
            onDispose { heights.remove(id) }
        }
        val neighbor by key(index) {
            animateFloatAsState(shift(index), MaterialTheme.motionScheme.fastSpatialSpec(), label = "reorderNeighbor")
        }
        val held = active == id
        val settling = released?.takeIf { it.first == id }?.second
        return Modifier.onSizeChanged { heights[id] = it.height }
            .reorderLift(held, held || settling != null) {
                if (held) distance else settling?.value ?: neighbor
            }
    }

    @Composable
    fun handle(id: Any, keys: List<Any>, onMove: (Int, Int) -> Unit): Modifier {
        DisposableEffect(this, id, keys) {
            onDispose { if (active == id) cancel() }
        }
        val move by rememberUpdatedState(onMove)
        val haptic = LocalHapticFeedback.current
        val feedback by rememberUpdatedState(LocalAnimationSettings.current.hapticsEnabled)
        val spring = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
        val scope = rememberCoroutineScope()
        return Modifier.pointerInput(this, id, keys, spring, haptic) {
            val tracker = VelocityTracker()
            fun release(commit: Boolean) {
                if (active != id) return
                val end = if (commit) target else from
                val offset = Animatable(distance - if (commit) destination else 0f)
                val velocity = if (commit) tracker.calculateVelocity().y else 0f
                released = id to offset
                cancel()
                if (from != end) move(from, end)
                scope.launch {
                    offset.animateTo(0f, spring, initialVelocity = velocity)
                    if (released?.second === offset) released = null
                }
            }
            detectDragGesturesAfterLongPress(
                onDragStart = {
                    val height = heights[id] ?: return@detectDragGesturesAfterLongPress
                    if (dragging) return@detectDragGesturesAfterLongPress
                    from = keys.indexOf(id)
                    if (from < 0) return@detectDragGesturesAfterLongPress
                    stride = height + gap
                    target = from
                    distance = released?.takeIf { it.first == id }?.second?.value ?: 0f
                    destination = 0f
                    released = null
                    active = id
                    tracker.resetTracking()
                    if (feedback) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                },
                onDragEnd = { release(true) },
                onDragCancel = { release(false) }
            ) { change, amount ->
                if (active != id) return@detectDragGesturesAfterLongPress
                change.consume()
                distance += amount.y
                tracker.addPosition(change.uptimeMillis, Offset(0f, distance))
                val previous = target
                val direction = if (distance > destination) 1 else -1
                while (true) {
                    val next = target + direction
                    val neighbor = if (direction > 0) {
                        if (target < from) target else next
                    } else {
                        if (target > from) target else next
                    }
                    val height = keys.getOrNull(neighbor)?.let(heights::get) ?: break
                    val step = height + gap
                    if ((distance - destination) * direction <= step / 2f) break
                    destination += direction * step
                    target = next
                }
                if (target == 0) distance = distance.coerceAtLeast(destination - stride / 2f)
                if (target == keys.lastIndex) distance = distance.coerceAtMost(destination + stride / 2f)
                if (feedback && previous != target) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }
        }
    }
}
