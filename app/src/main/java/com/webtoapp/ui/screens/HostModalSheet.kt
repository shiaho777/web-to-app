package com.webtoapp.ui.screens

import com.webtoapp.ui.design.WtaSheet
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import com.webtoapp.ui.animation.DialogBackdrop
import com.webtoapp.ui.design.WtaDefaults

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HostModalSheet(
    onDismiss: () -> Unit,
    containerColor: Color = WtaDefaults.floatingContainer,
    shape: Shape = BottomSheetDefaults.ExpandedShape,
    dismissEnabled: Boolean = true,
    content: @Composable ColumnScope.(closeWith: (() -> Unit) -> Unit) -> Unit
) {
    WtaSheet(
        onDismiss = onDismiss,
        containerColor = containerColor,
        shape = shape,
        dismissEnabled = dismissEnabled,
        backdrop = { visibility -> DialogBackdrop(visibility) },
        content = content
    )
}
