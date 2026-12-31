@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.webtoapp.ui.gallery

import com.webtoapp.ui.design.progressMotionEnabled
import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import com.webtoapp.ui.shared.ZoomableState
import com.webtoapp.ui.shared.zoomable
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun Modifier.galleryZoom(state: ZoomableState): Modifier {
    if (!progressMotionEnabled()) return pointerInput(state) {
        detectTapGestures(onDoubleTap = state::toggleZoom)
    }.zoomable(state)
    val spec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    return pointerInput(state, spec) {
        coroutineScope {
            var motion: Job? = null
            launch {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    motion?.cancel()
                }
            }
            detectTapGestures(onDoubleTap = { tap ->
                motion?.cancel()
                val target = if (state.scale > state.zoomToggleThreshold) state.minScale else state.doubleTapScale
                motion = launch {
                    animate(state.scale, target, animationSpec = spec) { scale, _ ->
                        state.applyZoom(scale.coerceIn(state.minScale, state.maxScale) / state.scale, tap)
                    }
                }
            })
        }
    }.zoomable(state)
}
