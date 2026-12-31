package com.webtoapp.ui.navigation

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateInt
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavBackStackEntry
import androidx.savedstate.compose.LocalSavedStateRegistryOwner
import com.webtoapp.ui.animation.ProjectPage
import com.webtoapp.ui.animation.backgroundPageOffset
import com.webtoapp.ui.design.mochiSpecs

internal class HomeLayer {
    private var owner by mutableStateOf<NavBackStackEntry?>(null)
    private var transition by mutableStateOf<AnimatedVisibilityScope?>(null)
    private var offset by mutableStateOf<State<Int>?>(null)

    @Composable
    fun Destination(entry: NavBackStackEntry, page: AnimatedVisibilityScope) {
        val behind = backgroundPageOffset(LocalWindowInfo.current.containerSize.width, LocalLayoutDirection.current)
        val spec = mochiSpecs().page
        val translation = page.transition.animateInt(
            transitionSpec = {
                if (spec is SpringSpec) spring(spec.dampingRatio, spec.stiffness, 1) else snap()
            },
            label = "homeParallax"
        ) { if (it == EnterExitState.Visible) 0 else behind }
        DisposableEffect(entry, page, translation) {
            owner = entry
            transition = page
            offset = translation
            onDispose {
                if (transition === page) {
                    transition = null
                    offset = null
                }
            }
        }
        Spacer(Modifier.fillMaxSize())
    }

    @Composable
    fun Content(shared: SharedTransitionScope, content: @Composable () -> Unit) {
        val entry = owner ?: return
        val page = transition
        CompositionLocalProvider(
            LocalLifecycleOwner provides entry,
            LocalViewModelStoreOwner provides entry,
            LocalSavedStateRegistryOwner provides entry
        ) {
            Box(
                Modifier.fillMaxSize().zIndex(-1f)
                    .layout { measurable, constraints ->
                        val body = measurable.measure(constraints)
                        layout(body.width, body.height) {
                            if (offset != null) body.place(0, 0)
                        }
                    }
                    .graphicsLayer { translationX = offset?.value?.toFloat() ?: 0f }
            ) {
                shared.ProjectPage(page, content)
            }
        }
    }
}
