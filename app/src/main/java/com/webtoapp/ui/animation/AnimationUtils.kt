package com.webtoapp.ui.animation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import com.webtoapp.ui.design.WtaExpandIn
import com.webtoapp.ui.design.WtaShrinkOut
import com.webtoapp.ui.design.atSpeed
import com.webtoapp.ui.design.mochiSpecs
import com.webtoapp.ui.design.motionLayer
import com.webtoapp.ui.design.withMotionFrames
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import ui.feice.mochi.anim.MochiSpringState

val CardExpandTransition: EnterTransition
    @Composable get() = WtaExpandIn

val CardCollapseTransition: ExitTransition
    @Composable get() = WtaShrinkOut

@Composable
fun WtaPersistentExpandedContent(
    expanded: Boolean,
    modifier: Modifier = Modifier,
    onExpanded: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    val notifyExpanded by rememberUpdatedState(onExpanded)
    val motion = mochiSpecs()
    val target = if (expanded) 1f else 0f
    val height = remember { MochiSpringState(target) }
    val fade = remember { Animatable(target) }
    LaunchedEffect(expanded, motion) {
        if (height.value == target && height.velocity == 0f && fade.value == target) return@LaunchedEffect
        if (motion.settle !is SpringSpec) {
            height.snapTo(target)
            fade.snapTo(target)
        } else {
            val start = drawerOpacity(expanded, fade.value, height.value)
            if (start != fade.value) fade.snapTo(start)
            val spec = if (expanded) motion.fadeIn.atSpeed(1f - start)
            else motion.fadeOut.atSpeed(start * height.value.coerceIn(0f, 1f))
            withMotionFrames {
                launch { height.animateTo(target, motion.settle) }
                if (start != target) fade.animateTo(target, spec)
            }
        }
        if (expanded) notifyExpanded()
    }
    val fullyOpen by remember(height) {
        derivedStateOf { height.value == 1f && fade.value == 1f }
    }
    val reveal = if (fullyOpen) Modifier else Modifier
        .graphicsLayer {
            clip = true
            alpha = drawerOpacity(expanded, fade.value, height.value)
            compositingStrategy = CompositingStrategy.ModulateAlpha
        }
        .layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            val progress = height.value.coerceIn(0f, 1f)
            val visibleHeight = (placeable.height * progress).roundToInt()
            layout(placeable.width, visibleHeight) {
                if (visibleHeight > 0) placeable.place(0, 0)
            }
        }
    Column(modifier.fillMaxWidth().motionLayer(expanded).then(reveal), content = content)
}

internal fun drawerOpacity(expanded: Boolean, fade: Float, height: Float): Float =
    (if (expanded && fade == 0f) height else fade).coerceIn(0f, 1f)
