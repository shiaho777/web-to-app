package com.webtoapp.ui.screens

import com.webtoapp.ui.design.wtaPageChange
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.webtoapp.ui.design.LocalProjectControls
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.design.WtaTopBar
import com.webtoapp.ui.theme.raisedSurface

@Composable
internal fun EditorFrame(
    title: String,
    subtitle: String?,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit,
    titleContent: (@Composable () -> Unit)?,
    sections: @Composable () -> Unit,
    bottomBar: @Composable (Color) -> Unit,
    content: @Composable (Dp) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    CompositionLocalProvider(LocalProjectControls provides true) {
        Scaffold(
            modifier = Modifier.imePadding(),
            containerColor = colors.background,
            topBar = {
                Column(Modifier.animateContentSize(MaterialTheme.motionScheme.fastSpatialSpec()).wtaPageChange(titleContent != null)) {
                    WtaTopBar(
                        title = title, subtitle = subtitle, onBack = onBack,
                        actions = actions, titleContent = titleContent
                    )
                    if (titleContent == null) sections() else Spacer(Modifier.height(WtaSpacing.Small))
                }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    bottomBar(colors.raisedSurface)
                }
            }
        ) { insets ->
            val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
            val bottom = insets.calculateBottomPadding()
            Box(
                Modifier.fillMaxSize()
                    .padding(top = insets.calculateTopPadding(), bottom = if (typing) bottom else 0.dp)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .clipToBounds()
            ) {
                content(if (typing) 0.dp else bottom)
            }
        }
    }
}
