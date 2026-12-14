package com.webtoapp.ui.design

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment

val WtaFadeIn: EnterTransition get() = fadeIn(
    animationSpec = WtaMotion.enterTween(WtaMotion.DurationMedium)
)

val WtaFadeOut: ExitTransition get() = fadeOut(
    animationSpec = WtaMotion.exitTween(WtaMotion.DurationQuick)
)

val WtaExpandIn: EnterTransition
    @Composable get() {
        val scheme = MaterialTheme.motionScheme
        return expandVertically(scheme.defaultSpatialSpec(), Alignment.Top) + fadeIn(scheme.fastEffectsSpec())
    }

val WtaShrinkOut: ExitTransition
    @Composable get() {
        val scheme = MaterialTheme.motionScheme
        return shrinkVertically(scheme.fastSpatialSpec(), Alignment.Top) + fadeOut(scheme.fastEffectsSpec())
    }

val WtaPopIn: EnterTransition get() = scaleIn(
    initialScale = 0.92f,
    animationSpec = WtaMotion.pressSpring()
) + WtaFadeIn

val WtaPopOut: ExitTransition get() = scaleOut(
    targetScale = 0.95f,
    animationSpec = WtaMotion.snapSpring()
) + WtaFadeOut
