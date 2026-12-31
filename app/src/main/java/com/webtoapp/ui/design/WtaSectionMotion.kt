package com.webtoapp.ui.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.constrainHeight
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import ui.feice.mochi.anim.MochiSpringState

internal class DisclosureClicks(initial: Boolean) {
    private var applied = initial
    private var pending: Boolean? = null
    private var pressedAt = 0L

    fun sync(expanded: Boolean) {
        applied = expanded
        if (pending == expanded) pending = null
    }

    fun toggle(now: Long): Boolean {
        val current = if (now - pressedAt in 0L..100L) pending ?: applied else applied
        pressedAt = now
        pending = !current
        return !current
    }
}

@Composable
internal fun rememberDisclosureToggle(expanded: Boolean, onChange: (Boolean) -> Unit): () -> Unit {
    val clicks = remember { DisclosureClicks(expanded) }
    SideEffect { clicks.sync(expanded) }
    return { onChange(clicks.toggle(android.os.SystemClock.uptimeMillis())) }
}

internal class SectionMotion(expanded: Boolean) {
    val spring = MochiSpringState(if (expanded) 1f else 0f)
    var mounted by mutableStateOf(expanded)
}

@Composable
internal fun rememberSectionMotion(expanded: Boolean): SectionMotion {
    val motion = remember { SectionMotion(expanded) }
    val settle = mochiSpecs().settle
    if (expanded || motion.mounted) {
        LaunchedEffect(expanded, settle) {
            motion.mounted = true
            val target = if (expanded) 1f else 0f
            if (motion.spring.value != target || motion.spring.velocity != 0f) {
                withMotionFrames { motion.spring.animateTo(target, settle) }
            }
            if (!expanded) {
                delay(1000)
                motion.mounted = false
            }
        }
    }
    return motion
}

@Composable
internal fun SectionBody(
    motion: SectionMotion,
    expanded: Boolean,
    content: @Composable ColumnScope.() -> Unit
) {
    if (!expanded && !motion.mounted) return
    val spring = motion.spring
    val moving by remember(spring) { derivedStateOf { spring.value < .999f } }
    Column(
        modifier = Modifier.fillMaxWidth()
            .motionLayer(expanded)
            .then(if (moving) Modifier.clipToBounds() else Modifier)
            .layout { measurable, constraints ->
                val body = measurable.measure(constraints.copy(minHeight = 0))
                val height = constraints.constrainHeight((body.height * spring.value).roundToInt())
                layout(body.width, height) {
                    if (height > 0) {
                        if (spring.value >= 1f) {
                            body.placeRelative(0, 0)
                        } else {
                            body.placeRelativeWithLayer(0, 0) {
                                val t = ((spring.value - .35f) / .65f).coerceIn(0f, 1f)
                                val entered = t * t * (3f - 2f * t)
                                alpha = entered
                                scaleX = .86f + .14f * entered
                                scaleY = scaleX
                            }
                        }
                    }
                }
            },
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.CardGap),
        content = content
    )
}
