package com.webtoapp.ui.screens

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.webtoapp.ui.design.LocalProjectControls
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.design.WtaTopBar
import com.webtoapp.ui.shared.applySystemBarColors
import com.webtoapp.ui.theme.toolbarSurface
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
    val window = LocalActivity.current?.window
    val hostBackground = colors.background.toArgb()
    LifecycleResumeEffect(window, colors, hostBackground) {
        window?.applySystemBarColors(status = colors.toolbarSurface.toArgb(), navigation = colors.background.toArgb())
        onPauseOrDispose {
            window?.applySystemBarColors(status = hostBackground, navigation = hostBackground)
        }
    }
    val headerColors = remember(colors) { colors.copy(background = colors.toolbarSurface) }
    CompositionLocalProvider(LocalProjectControls provides true) {
        Scaffold(
            modifier = Modifier.imePadding(),
            containerColor = colors.toolbarSurface,
            topBar = {
                MaterialTheme(colorScheme = headerColors) {
                    Column {
                        WtaTopBar(
                            title = title, subtitle = subtitle, onBack = onBack,
                            actions = actions, titleContent = titleContent
                        )
                        if (titleContent == null) sections() else Spacer(Modifier.height(WtaSpacing.Small))
                    }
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
                    .clip(MaterialTheme.shapes.extraLarge.copy(bottomStart = CornerSize(0.dp), bottomEnd = CornerSize(0.dp)))
                    .background(colors.background)
            ) {
                content(if (typing) 0.dp else bottom)
            }
        }
    }
}
