package com.webtoapp.ui.animation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import com.webtoapp.ui.design.WtaExpandIn
import com.webtoapp.ui.design.WtaShrinkOut
import com.webtoapp.ui.design.mochiSpecs
import kotlin.math.roundToInt

val CardExpandTransition: EnterTransition
    @Composable get() = WtaExpandIn

val CardCollapseTransition: ExitTransition
    @Composable get() = WtaShrinkOut

@Composable
fun WtaPersistentExpandedContent(
    expanded: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val motion = mochiSpecs()
    val transition = updateTransition(expanded, label = "persistentDrawer")
    val progress by transition.animateFloat(
        transitionSpec = { motion.settle },
        label = "drawerHeight"
    ) { if (it) 1f else 0f }
    val opacity by transition.animateFloat(
        transitionSpec = { if (targetState) motion.fadeIn else motion.fadeOut },
        label = "drawerOpacity"
    ) { if (it) 1f else 0f }
    val fullyOpen by remember(transition) {
        derivedStateOf { progress == 1f && opacity == 1f }
    }
    val reveal = if (fullyOpen) Modifier else Modifier
        .graphicsLayer {
            clip = true
            alpha = opacity
            compositingStrategy = CompositingStrategy.ModulateAlpha
        }
        .layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            val height = (placeable.height * progress).roundToInt().coerceIn(0, placeable.height)
            layout(placeable.width, height) {
                if (height > 0) placeable.place(0, 0)
            }
        }
    Column(modifier.fillMaxWidth().then(reveal), content = content)
}
