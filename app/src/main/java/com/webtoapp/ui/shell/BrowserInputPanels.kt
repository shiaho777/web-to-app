package com.webtoapp.ui.shell

import androidx.compose.material3.MaterialTheme
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.webtoapp.data.model.KeyboardAdjustMode
import com.webtoapp.ui.design.WtaFadeIn
import com.webtoapp.ui.design.WtaFadeOut
import com.webtoapp.ui.shared.needsPanelImePadding

@Composable
internal fun BoxScope.BrowserInputPanels(
    keyboardAdjustMode: KeyboardAdjustMode?,
    contentPadding: PaddingValues,
    showConsole: Boolean,
    showFindBar: Boolean,
    console: @Composable () -> Unit,
    findBar: @Composable () -> Unit
) {
    val consoleVisible = remember { MutableTransitionState(false) }
    val findVisible = remember { MutableTransitionState(false) }
    consoleVisible.targetState = showConsole
    findVisible.targetState = showFindBar
    if (!showConsole && !showFindBar && !consoleVisible.currentState && !findVisible.currentState) return

    val panelModifier = Modifier.align(Alignment.BottomCenter)
    Column(
        modifier = if (needsPanelImePadding(keyboardAdjustMode)) {
            panelModifier
                .consumeWindowInsets(WindowInsets(bottom = contentPadding.calculateBottomPadding()))
                .imePadding()
        } else {
            panelModifier
        }
    ) {
        val enter = slideInVertically(animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(), initialOffsetY = { it }) + WtaFadeIn
        val exit = slideOutVertically(animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(), targetOffsetY = { it }) + WtaFadeOut
        AnimatedVisibility(
            visibleState = consoleVisible,
            modifier = Modifier.weight(1f, fill = false),
            enter = enter,
            exit = exit
        ) {
            console()
        }
        AnimatedVisibility(visibleState = findVisible, enter = enter, exit = exit) {
            findBar()
        }
    }
}
