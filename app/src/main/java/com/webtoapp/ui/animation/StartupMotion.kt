package com.webtoapp.ui.animation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import com.webtoapp.ui.design.LocalDialogBackdrop
import com.webtoapp.ui.design.progressMotionEnabled
import kotlin.math.abs
import kotlin.math.roundToInt

internal enum class StartupPage { Loading, Language, Onboarding, Home }

@Composable
internal fun startupActionColors() = ButtonDefaults.buttonColors(
    disabledContainerColor = MaterialTheme.colorScheme.primary,
    disabledContentColor = MaterialTheme.colorScheme.onPrimary
)

private val LocalBlurSteps = compositionLocalOf<List<RenderEffect>> { emptyList() }

@Composable
private fun rememberBlurSteps(active: Boolean): List<RenderEffect> {
    if (!active || !LocalView.current.isHardwareAccelerated || !hostBlurAvailable()) return emptyList()
    val density = LocalDensity.current
    return remember(density) {
        List(12) { index ->
            val radius = with(density) { ((index + 1) * .5f).dp.toPx() }
            BlurEffect(radius, radius, TileMode.Clamp)
        }
    }
}

private fun List<RenderEffect>.blurAt(amount: Float): RenderEffect? =
    getOrNull((amount.coerceIn(0f, 1f) * size).roundToInt() - 1)

internal class PermissionMotion(
    val visible: MutableTransitionState<Boolean>,
    val opacity: State<Float>,
    val position: State<Float>
)

internal val LocalPermissionMotion = staticCompositionLocalOf<PermissionMotion> { error("Missing startup motion") }

@Composable
private fun rememberPermissionMotion(animated: Boolean): PermissionMotion {
    val visible = remember { MutableTransitionState(false) }
    val transition = rememberTransition(visible, label = "permission")
    val scheme = MaterialTheme.motionScheme
    val opacity = transition.animateFloat(
        transitionSpec = { if (animated) scheme.fastEffectsSpec() else snap() },
        label = "permissionOpacity"
    ) { if (it) 1f else 0f }
    val position = transition.animateFloat(
        transitionSpec = {
            when {
                !animated -> snap()
                targetState -> scheme.defaultSpatialSpec()
                else -> scheme.fastEffectsSpec()
            }
        },
        label = "permissionPosition"
    ) { if (it) 1f else 0f }
    return remember(visible, opacity, position) { PermissionMotion(visible, opacity, position) }
}

@Composable
internal fun StartupTransition(page: StartupPage, content: @Composable (StartupPage) -> Unit) {
    val animated = progressMotionEnabled()
    val scheme = MaterialTheme.motionScheme
    val pages = updateTransition(page, label = "startup")
    val permission = rememberPermissionMotion(animated)
    val modal = !permission.visible.isIdle || permission.visible.targetState
    val moving = pages.currentState != pages.targetState || pages.isRunning
    val blur = rememberBlurSteps(animated && (moving || modal || page == StartupPage.Onboarding))
    CompositionLocalProvider(LocalBlurSteps provides blur, LocalPermissionMotion provides permission) {
        pages.AnimatedContent(
            transitionSpec = {
                if (!animated || (initialState == StartupPage.Loading && targetState != StartupPage.Language)) {
                    (EnterTransition.None togetherWith ExitTransition.None).using(null)
                } else {
                    (fadeIn(scheme.slowEffectsSpec()) togetherWith fadeOut(scheme.defaultEffectsSpec())).using(null)
                }
            }
        ) { scene ->
            val enter = remember { pages.currentState != StartupPage.Loading || scene == StartupPage.Language }
            val phase by transition.animateFloat(
                transitionSpec = {
                    when {
                        !animated -> snap()
                        targetState == EnterExitState.PostExit -> scheme.defaultEffectsSpec()
                        else -> scheme.defaultSpatialSpec()
                    }
                },
                label = "startupDepth"
            ) {
                when (it) {
                    EnterExitState.PreEnter -> if (enter) 1f else 0f
                    EnterExitState.Visible -> 0f
                    EnterExitState.PostExit -> -1f
                }
            }
            val layer = if (animated && (moving || modal)) {
                Modifier.graphicsLayer {
                    val covered = if (scene == StartupPage.Home) permission.opacity.value.coerceIn(0f, 1f) else 0f
                    translationY = phase * 18.dp.toPx()
                    val scale = 1f - abs(phase) * .025f - covered * .018f
                    scaleX = scale
                    scaleY = scale
                    renderEffect = blur.blurAt(maxOf(phase, covered))
                }
            } else Modifier
            Box(Modifier.fillMaxSize().then(layer)) { content(scene) }
        }
    }
}

@Composable
internal fun Modifier.tourPageMotion(pager: PagerState, index: Int): Modifier {
    if (!progressMotionEnabled()) return this
    val blur = LocalBlurSteps.current
    return graphicsLayer {
        val distance = abs(pager.getOffsetDistanceInPages(index)).coerceAtMost(1f)
        alpha = 1f - distance * .62f
        scaleX = 1f - distance * .045f
        scaleY = scaleX
        renderEffect = blur.blurAt((distance - .08f) * .65f)
    }
}

@Composable
internal fun PermissionTransition(content: @Composable (Modifier) -> Unit) {
    val motion = LocalPermissionMotion.current
    if (!progressMotionEnabled()) {
        content(Modifier)
        return
    }
    CompositionLocalProvider(LocalDialogBackdrop provides @Composable { PermissionDim(motion) }) {
        content(
            Modifier.graphicsLayer {
                val offset = 1f - motion.position.value
                translationY = 20.dp.toPx() * offset
                scaleX = 1f - .067f * offset
                scaleY = scaleX
                alpha = motion.opacity.value.coerceIn(0f, 1f)
            }
        )
    }
}

@Composable
private fun PermissionDim(motion: PermissionMotion) {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return
    val dim = remember(window) { window.attributes.dimAmount }
    LaunchedEffect(window, motion) {
        snapshotFlow { (motion.opacity.value.coerceIn(0f, 1f) * 16).roundToInt() }.collect { step ->
            window.setDimAmount(dim * step / 16f)
        }
    }
}
