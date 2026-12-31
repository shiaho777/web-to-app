package com.webtoapp.ui.animation

import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.togetherWith
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SharedTransitionScope.ResizeMode
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.layout.layout
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.webtoapp.data.model.WebApp
import com.webtoapp.ui.design.progressMotionEnabled
import com.webtoapp.ui.theme.ThemeManager.HomeViewMode

private data class ProjectCardKey(val projectId: Long, val iconPath: String?)
private data class ProjectIconKey(val projectId: Long, val iconPath: String)

private class ProjectTransition(
    val shared: SharedTransitionScope,
    val page: AnimatedVisibilityScope,
    val bounds: BoundsTransform
)

private val LocalProjectTransition = compositionLocalOf<ProjectTransition?> { null }

internal val LocalProjectEditorScroll = staticCompositionLocalOf<ScrollState?> { null }

@Composable
private fun activeProjectTransition(): ProjectTransition? {
    val transition = LocalProjectTransition.current ?: return null
    val scroll = LocalProjectEditorScroll.current ?: return transition
    val atTop = remember(scroll) { derivedStateOf { scroll.value == 0 } }
    return transition.takeIf { atTop.value }
}

@Composable
internal fun SharedTransitionScope.ProjectPage(
    page: AnimatedVisibilityScope?,
    content: @Composable () -> Unit
) {
    val enabled = progressMotionEnabled()
    val motion = MaterialTheme.motionScheme
    val transition = remember(this, page, motion, enabled) {
        if (enabled && page != null) ProjectTransition(this, page, BoundsTransform { _, _ -> motion.defaultSpatialSpec() })
        else null
    }
    CompositionLocalProvider(LocalProjectTransition provides transition, content = content)
}

@Composable
internal fun Modifier.projectViewport(): Modifier {
    val page = LocalProjectTransition.current?.page?.transition ?: return this
    val ready = remember(page) { mutableStateOf(page.currentState != EnterExitState.PreEnter || page.isSeeking) }
    LaunchedEffect(page) {
        if (!ready.value) withFrameNanos { ready.value = true }
    }
    return layout { measurable, constraints ->
        if (ready.value || !constraints.hasFixedHeight) {
            val body = measurable.measure(constraints)
            layout(body.width, body.height) { body.place(0, 0) }
        } else {
            val height = (constraints.maxHeight / 4).coerceAtLeast(1)
            val body = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
            layout(body.width, constraints.maxHeight) { body.place(0, 0) }
        }
    }
}

@Composable
internal fun Modifier.projectCardBounds(app: WebApp?): Modifier =
    projectCardBounds(app?.id, app?.iconPath)

@Composable
internal fun Modifier.projectCardBounds(projectId: Long?, iconPath: String?): Modifier {
    val transition = activeProjectTransition() ?: return this
    if (projectId == null || projectId <= 0L) return this
    val scheme = MaterialTheme.motionScheme
    val shape = MaterialTheme.shapes.large
    return with(transition.shared) {
        sharedBounds(
            sharedContentState = rememberSharedContentState(ProjectCardKey(projectId, iconPath)),
            animatedVisibilityScope = transition.page,
            boundsTransform = transition.bounds,
            resizeMode = ResizeMode.scaleToBounds(ContentScale.None, Alignment.TopStart),
            clipInOverlayDuringTransition = remember(shape) { OverlayClip(shape) },
            enter = fadeIn(scheme.defaultEffectsSpec()),
            exit = fadeOut(scheme.fastEffectsSpec())
        )
    }
}

@Composable
internal fun Modifier.projectIconBounds(projectId: Long?, iconPath: String?): Modifier {
    val transition = activeProjectTransition() ?: return this
    if (projectId == null || projectId <= 0L || iconPath.isNullOrBlank()) return this
    val scheme = MaterialTheme.motionScheme
    return with(transition.shared) {
        sharedBounds(
            sharedContentState = rememberSharedContentState(ProjectIconKey(projectId, iconPath)),
            animatedVisibilityScope = transition.page,
            boundsTransform = transition.bounds,
            zIndexInOverlay = 1f,
            enter = fadeIn(scheme.defaultEffectsSpec()),
            exit = fadeOut(scheme.defaultEffectsSpec())
        )
    }
}

private data class LayoutIconKey(val projectId: Long, val iconPath: String?)

private class ProjectViewport : SharedTransitionScope.OverlayClip {
    private val clip = Path()

    fun update(bounds: Rect) {
        clip.reset()
        clip.addRect(bounds)
    }

    override fun getClipPath(
        sharedContentState: SharedTransitionScope.SharedContentState,
        bounds: Rect,
        layoutDirection: LayoutDirection,
        density: Density
    ): Path = clip
}

private class LayoutTransition(
    val project: ProjectTransition,
    val layout: AnimatedVisibilityScope,
    val viewport: ProjectViewport
)

private val LocalLayoutTransition = compositionLocalOf<LayoutTransition?> { null }

@Composable
internal fun Modifier.projectLayoutIcon(projectId: Long, iconPath: String?): Modifier {
    val layout = LocalLayoutTransition.current ?: return this
    return with(layout.project.shared) {
        sharedElement(
            sharedContentState = rememberSharedContentState(LayoutIconKey(projectId, iconPath)),
            animatedVisibilityScope = layout.layout,
            boundsTransform = layout.project.bounds,
            clipInOverlayDuringTransition = layout.viewport,
            zIndexInOverlay = 1f
        )
    }
}

@Composable
internal fun ProjectLayoutTransition(
    mode: HomeViewMode,
    content: @Composable (HomeViewMode) -> Unit
) {
    val project = LocalProjectTransition.current
    val viewport = remember { ProjectViewport() }
    val motion = MaterialTheme.motionScheme
    AnimatedContent(
        targetState = mode,
        modifier = Modifier.onGloballyPositioned { viewport.update(it.boundsInRoot()) },
        transitionSpec = {
            val zoom = if (targetState == HomeViewMode.GRID) .96f else 1.04f
            val enter = scaleIn(motion.defaultSpatialSpec(), initialScale = zoom) + fadeIn(motion.fastEffectsSpec())
            val exit = scaleOut(motion.fastSpatialSpec(), targetScale = 2f - zoom) + fadeOut(motion.fastEffectsSpec())
            (enter togetherWith exit).using(null)
        },
        label = "projectLayout"
    ) { layout ->
        val icons = remember(project, this) {
            project?.let { LayoutTransition(it, this, viewport) }
        }
        CompositionLocalProvider(
            LocalProjectTransition provides project.takeIf { mode == layout },
            LocalLayoutTransition provides icons
        ) {
            Box(
                if (mode == layout) Modifier else Modifier.clearAndSetSemantics {}
            ) {
                content(layout)
            }
        }
    }
}
