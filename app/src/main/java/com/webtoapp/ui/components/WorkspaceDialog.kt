package com.webtoapp.ui.components

import com.webtoapp.ui.design.WtaWindowDialog
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.webtoapp.ui.design.LocalDialogBackdrop
import com.webtoapp.ui.design.wtaEntrance
import com.webtoapp.ui.theme.LocalIsDarkTheme

@Composable
internal fun WorkspaceDialog(
    onDismissRequest: () -> Unit,
    dismissEnabled: Boolean = true,
    maxPanelWidth: Dp = 840.dp,
    content: @Composable () -> Unit
) {
    WtaWindowDialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = dismissEnabled,
            dismissOnClickOutside = dismissEnabled
        ),
        composeEntrance = true
    ) {
        LocalDialogBackdrop.current?.invoke()
        val view = LocalView.current
        val dark = LocalIsDarkTheme.current
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.let { window ->
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !dark
                controller.isAppearanceLightNavigationBars = !dark
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val floating = maxWidth >= 700.dp && maxHeight >= 520.dp
            val frame = if (floating) {
                Modifier.safeDrawingPadding().padding(24.dp).sizeIn(maxWidth = maxPanelWidth, maxHeight = 900.dp)
            } else Modifier
            Surface(
                modifier = frame.fillMaxSize().wtaEntrance(),
                shape = if (floating) MaterialTheme.shapes.extraLarge else RectangleShape,
                color = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.onBackground
            ) {
                Box(Modifier.fillMaxSize().safeDrawingPadding()) { content() }
            }
        }
    }
}
