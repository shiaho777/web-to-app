package com.webtoapp.ui.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
internal fun wtaControlIndication(leadingMark: Boolean = true): IndicationNodeFactory {
    val input = LocalInputModeManager.current
    val motion = MaterialTheme.motionScheme
    val colors = MaterialTheme.colorScheme
    return remember(input, motion, colors.onSurface, colors.primary, leadingMark) {
        ControlIndication(input, colors.onSurface, colors.primary, leadingMark,
            motion.fastEffectsSpec(), motion.defaultEffectsSpec())
    }
}

private data class ControlIndication(
    val input: InputModeManager,
    val ink: Color,
    val focus: Color,
    val leading: Boolean,
    val pressSpec: FiniteAnimationSpec<Float>,
    val releaseSpec: FiniteAnimationSpec<Float>
) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource) = FeedbackNode(interactionSource, this)
}

private class FeedbackNode(
    private val interactions: InteractionSource,
    private val style: ControlIndication
) : Modifier.Node(), DrawModifierNode {
    private var focused = false
    private val opacity = Animatable(0f)

    override fun onAttach() {
        coroutineScope.launch {
            val active = mutableListOf<Interaction>()
            var animation: Job? = null
            var target = 0f
            opacity.snapTo(0f)
            focused = false
            interactions.interactions.collect { event ->
                when (event) {
                    is PressInteraction.Press, is HoverInteraction.Enter, is FocusInteraction.Focus -> active.add(event)
                    is PressInteraction.Release -> active.remove(event.press)
                    is PressInteraction.Cancel -> active.remove(event.press)
                    is HoverInteraction.Exit -> active.remove(event.enter)
                    is FocusInteraction.Unfocus -> active.remove(event.focus)
                }
                val focus = active.any { it is FocusInteraction.Focus }
                if (focus != focused) {
                    focused = focus
                    invalidateDraw()
                }
                val next = when {
                    active.any { it is PressInteraction.Press } -> .10f
                    active.any { it is HoverInteraction.Enter } -> .045f
                    else -> 0f
                }
                if (next != target) {
                    val spec = if (next > target) style.pressSpec else style.releaseSpec
                    target = next
                    animation?.cancel()
                    animation = launch { opacity.animateTo(next, spec) }
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (opacity.value > 0f) drawRect(style.ink, alpha = opacity.value.coerceIn(0f, 1f))
        if (!focused || style.input.inputMode != InputMode.Keyboard) return
        val inset = 4.dp.toPx()
        val length = 7.dp.toPx()
        val marker = if (style.leading) {
            Offset(if (layoutDirection == LayoutDirection.Ltr) inset else size.width - inset, center.y)
        } else Offset(center.x, size.height - inset)
        val delta = if (style.leading) Offset(0f, length) else Offset(length, 0f)
        drawLine(style.focus, marker - delta, marker + delta, 2.dp.toPx(), StrokeCap.Round)
    }
}
