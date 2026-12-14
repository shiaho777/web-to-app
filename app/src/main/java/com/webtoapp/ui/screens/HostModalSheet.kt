package com.webtoapp.ui.screens

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import com.webtoapp.ui.animation.DialogBackdrop
import com.webtoapp.ui.design.WtaDefaults
import com.webtoapp.ui.design.WtaElevation
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HostModalSheet(
    onDismiss: () -> Unit,
    containerColor: Color = WtaDefaults.floatingContainer,
    shape: Shape = BottomSheetDefaults.ExpandedShape,
    dismissEnabled: Boolean = true,
    content: @Composable ColumnScope.(closeWith: (() -> Unit) -> Unit) -> Unit
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    var viewportHeight by remember { mutableIntStateOf(0) }
    var sheetHeight by remember { mutableIntStateOf(0) }

    fun closeWith(action: () -> Unit) {
        if (closing || !dismissEnabled) return
        closing = true
        scope.launch {
            try {
                state.hide()
                if (!state.isVisible) action()
            } finally {
                closing = false
            }
        }
    }

    val canDismiss = dismissEnabled && !closing
    ModalBottomSheet(
        modifier = Modifier.onGloballyPositioned { coordinates ->
            viewportHeight = coordinates.findRootCoordinates().size.height
            sheetHeight = coordinates.size.height
        },
        onDismissRequest = { if (canDismiss) onDismiss() },
        shape = shape,
        sheetState = state,
        containerColor = containerColor,
        tonalElevation = WtaElevation.Level0,
        sheetGesturesEnabled = canDismiss,
        properties = ModalBottomSheetProperties(
            shouldDismissOnBackPress = canDismiss,
            shouldDismissOnClickOutside = canDismiss
        )
    ) {
        DialogBackdrop {
            if (sheetHeight > 0 && state.hasExpandedState) {
                (viewportHeight - state.requireOffset()) / sheetHeight
            } else {
                0f
            }
        }
        content(::closeWith)
    }
}
