package com.webtoapp.ui.design

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.webtoapp.ui.theme.LocalAnimationSettings
import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.coroutines.launch
import ui.feice.mochi.anim.MochiSpringState
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import ui.feice.mochi.effect.content.MochiBlurTransitions
import ui.feice.mochi.effect.content.MochiCounterText
import ui.feice.mochi.effect.content.MochiMorphIcon
import ui.feice.mochi.effect.content.MochiRoomAxis
import ui.feice.mochi.effect.content.MochiRoomVisibility
import ui.feice.mochi.effect.content.mochiAnimateHeight
import ui.feice.mochi.effect.content.mochiBlurReveal

private class PageTarget(var key: Any?, var order: Int) {
    var motion: PageMotion? = null
}

internal class PageMotion(direction: Int) {
    val x = MochiSpringState(direction.toFloat())
    val y = MochiSpringState(if (direction == 0) 1f else 0f)
    var settled = false
        private set

    suspend fun enter(direction: Int, spec: SpringSpec<Float>) {
        val rate = sqrt(spec.stiffness)
        suspend fun MochiSpringState.release(from: Float) {
            if (value == 0f && velocity == 0f && from == 0f) return
            val impulse = (from - value).coerceIn(-1f, 1f) * rate
            animateTo(0f, spec, velocity + impulse)
        }
        withMotionFrames {
            launch { x.release(direction.toFloat()) }
            y.release(if (direction == 0) 1f else 0f)
        }
        settled = true
    }
}

@Composable
internal fun Modifier.wtaPageChange(target: Any?, order: Int = 0): Modifier {
    val spec = mochiSpecs().page
    if (spec !is SpringSpec) return this
    val previous = remember { PageTarget(target, order) }
    val direction = remember(target) { order.compareTo(previous.order) }
    val motion = remember(target) {
        if (previous.key == target) null
        else previous.motion?.takeUnless { it.settled } ?: PageMotion(direction)
    }
    SideEffect {
        previous.key = target
        previous.order = order
        previous.motion = motion
    }
    if (motion == null) return this
    LaunchedEffect(motion, target, spec) {
        if (!motion.settled) motion.enter(direction, spec)
    }
    val sign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    return graphicsLayer {
        val x = motion.x.value
        val y = motion.y.value
        val remaining = (abs(x) + abs(y)).coerceAtMost(1f)
        alpha = 1f - .85f * remaining
        translationX = x * sign * minOf(size.width * .12f, 48.dp.toPx())
        translationY = y * 12.dp.toPx()
        scaleX = 1f - abs(x) * .015f - abs(y) * .035f
        scaleY = scaleX
    }
}

internal fun Modifier.motionLayer(active: Boolean): Modifier =
    if (active) zIndex(1f) else clearAndSetSemantics {}.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }

@Composable
internal fun <T> WtaSwap(
    targetState: T,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.TopStart,
    content: @Composable (T) -> Unit
) {
    val motion = MaterialTheme.motionScheme
    val scale = LocalAnimationSettings.current.speed
    val transition = remember(motion, scale) {
        val base = MochiBlurTransitions.Subtle
        base.copy(
            blur = if (Build.VERSION.SDK_INT >= 31) base.blur else 0.dp,
            enter = if (scale == 1f) base.enter else motion.defaultSpatialSpec(),
            exit = if (scale == 1f) base.exit else motion.fastEffectsSpec()
        )
    }
    MochiBlurCrossfade(targetState, modifier.clipToBounds(), transition, contentAlignment = alignment) { value ->
        Column(Modifier.motionLayer(value == targetState)) { content(value) }
    }
}

@Composable
internal fun WtaReveal(
    visible: Boolean,
    modifier: Modifier = Modifier,
    spacing: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    MochiRoomVisibility(visible, modifier, MochiRoomAxis.Vertical, mochiSpecs().settle) {
        Column(Modifier.motionLayer(visible), verticalArrangement = Arrangement.spacedBy(spacing), content = content)
    }
}

@Composable
internal fun WtaInline(visible: Boolean, content: @Composable RowScope.() -> Unit) {
    MochiRoomVisibility(visible, animationSpec = mochiSpecs().control) {
        Row(Modifier.motionLayer(visible), verticalAlignment = Alignment.CenterVertically, content = content)
    }
}

@Composable
internal fun WtaChangingIcon(
    icon: ImageVector,
    description: String?,
    size: Dp = 24.dp,
    tint: Color = LocalContentColor.current,
    modifier: Modifier = Modifier
) {
    if (icon.autoMirror && LocalLayoutDirection.current == LayoutDirection.Rtl || !progressMotionEnabled()) {
        Icon(icon, description, modifier.then(Modifier.size(size)), tint)
    } else {
        val semantics = if (description == null) modifier else modifier.semantics { contentDescription = description }
        MochiMorphIcon(
            icon, semantics, tint, size, MaterialTheme.motionScheme.fastSpatialSpec(),
            blur = if (Build.VERSION.SDK_INT >= 31) 2.dp else 0.dp
        )
    }
}

private val readingNumber = Regex("""[+-]?[0-9]+(?:[.][0-9]+)?""")

internal fun readingDirection(before: String, after: String): Int {
    val a = readingNumber.findAll(before).iterator()
    val b = readingNumber.findAll(after).iterator()
    while (a.hasNext() && b.hasNext()) {
        val old = a.next().value.toDoubleOrNull() ?: return 0
        val new = b.next().value.toDoubleOrNull() ?: return 0
        if (old != new) return new.compareTo(old)
    }
    return 0
}

@Composable
internal fun WtaReading(
    value: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = LocalContentColor.current
) {
    val previous = remember { arrayOf(value) }
    val direction = remember(value) { readingDirection(previous[0], value) }
    SideEffect { previous[0] = value }
    val label = modifier.clearAndSetSemantics { text = AnnotatedString(value) }
    if (progressMotionEnabled() && value.length <= 24 && value.none { it.isSurrogate() } &&
        LocalLayoutDirection.current != LayoutDirection.Rtl && value.any { it in '0'..'9' }) {
        val motion = MaterialTheme.motionScheme
        val transition = remember(motion) {
            MochiBlurTransitions.Counter.copy(
                blur = if (Build.VERSION.SDK_INT >= 31) 3.dp else 0.dp,
                enter = motion.defaultSpatialSpec(), exit = motion.fastEffectsSpec()
            )
        }
        MochiCounterText(value, direction, label, color, style, transition)
    } else {
        WtaSwap(value, label, Alignment.CenterStart) {
            Text(it, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun Modifier.wtaAnimateHeight(): Modifier {
    val scale = LocalAnimationSettings.current.speed
    return if (scale == 1f) mochiAnimateHeight()
    else mochiAnimateHeight(enabled = scale > 0f, animationSpec = mochiSpecs().settle.forPixels())
}

@Composable
internal fun <T> WtaPanel(
    targetState: T,
    order: Int = 0,
    modifier: Modifier = Modifier,
    animateSize: Boolean = true,
    contentKey: (T) -> Any? = { it },
    content: @Composable (T) -> Unit
) {
    val active = contentKey(targetState)
    val sized = if (animateSize) modifier.wtaAnimateHeight() else modifier.clipToBounds()
    Column(sized.wtaPageChange(active, order)) {
        key(active) { content(targetState) }
    }
}

@Composable
internal fun rememberImageReveal(model: Any?): Pair<Modifier, (Boolean) -> Unit> {
    val enabled = progressMotionEnabled()
    val progress = remember(model) { Animatable(0f) }
    var loaded by remember(model) { mutableStateOf(false) }
    val motion = MaterialTheme.motionScheme
    LaunchedEffect(model, loaded, enabled) {
        when {
            !loaded -> progress.snapTo(0f)
            !enabled -> progress.snapTo(1f)
            else -> progress.animateTo(1f, motion.defaultSpatialSpec())
        }
    }
    val layer = if (!enabled || !loaded) Modifier else Modifier.graphicsLayer {
        val phase = progress.value.coerceIn(0f, 1f)
        mochiBlurReveal(phase, if (Build.VERSION.SDK_INT >= 31) 4.dp else 0.dp)
        scaleX = 1f + (1f - phase) * .035f
        scaleY = scaleX
    }
    return layer to { cached: Boolean -> loaded = !cached }
}
