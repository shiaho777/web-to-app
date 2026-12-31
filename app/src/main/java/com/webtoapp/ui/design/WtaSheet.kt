package com.webtoapp.ui.design

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WtaSheet(
    onDismiss: () -> Unit,
    containerColor: Color = WtaDefaults.floatingContainer,
    shape: Shape = BottomSheetDefaults.ExpandedShape,
    dismissEnabled: Boolean = true,
    backdrop: @Composable (() -> Float) -> Unit = {},
    content: @Composable ColumnScope.(closeWith: (() -> Unit) -> Unit) -> Unit
) {
    val area = LocalWindowInfo.current.containerSize
    val centered = LocalTonalControls.current && with(LocalDensity.current) {
        area.width >= 680.dp.roundToPx() && area.height >= 440.dp.roundToPx()
    }
    val scope = rememberCoroutineScope()
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val animate = progressMotionEnabled()
    val motion = MaterialTheme.motionScheme
    val phase = remember(centered) { Animatable(if (animate && centered) 0f else 1f) }
    var closing by remember { mutableStateOf(false) }
    val canDismiss = dismissEnabled && !closing
    val dismiss by rememberUpdatedState(onDismiss)

    fun closeWith(action: () -> Unit) {
        if (closing || !dismissEnabled) return
        closing = true
        scope.launch {
            try {
                if (centered) {
                    if (animate) phase.animateTo(0f, motion.fastEffectsSpec())
                    action()
                } else {
                    state.hide()
                    if (!state.isVisible) action()
                }
            } finally {
                closing = false
                if (centered && phase.value < 1f) phase.snapTo(1f)
            }
        }
    }

    val currentContent by rememberUpdatedState(content)
    val currentClose by rememberUpdatedState<(() -> Unit) -> Unit>(::closeWith)
    val body = remember {
        val close: (() -> Unit) -> Unit = { action -> currentClose(action) }
        movableContentOf<ColumnScope> { column -> currentContent.invoke(column, close) }
    }
    if (centered) {
        Dialog(
            onDismissRequest = { if (canDismiss) closeWith { dismiss() } },
            properties = DialogProperties(dismissOnBackPress = canDismiss, dismissOnClickOutside = canDismiss,
                usePlatformDefaultWidth = false)
        ) {
            LaunchedEffect(phase) {
                if (animate) phase.animateTo(1f, motion.defaultSpatialSpec()) else phase.snapTo(1f)
            }
            backdrop { phase.value.coerceIn(0f, 1f) }
            Surface(
                modifier = Modifier.imePadding().padding(20.dp).widthIn(max = 624.dp)
                    .heightIn(max = 680.dp).fillMaxWidth().graphicsLayer {
                        alpha = phase.value.coerceIn(0f, 1f)
                        scaleX = .96f + .04f * phase.value
                        scaleY = scaleX
                        translationY = (1f - phase.value) * 14.dp.toPx()
                    },
                color = containerColor, contentColor = MaterialTheme.colorScheme.onSurface,
                shape = MaterialTheme.shapes.extraLarge
            ) {
                Column(Modifier.fillMaxWidth().padding(vertical = 16.dp)) { body(this) }
            }
        }
    } else {
        var viewportHeight by remember { mutableIntStateOf(0) }
        var sheetHeight by remember { mutableIntStateOf(0) }
        ModalBottomSheet(
            modifier = Modifier.onGloballyPositioned { coordinates ->
                viewportHeight = coordinates.findRootCoordinates().size.height
                sheetHeight = coordinates.size.height
            },
            onDismissRequest = { if (canDismiss) dismiss() },
            shape = shape, sheetState = state,
            containerColor = containerColor,
            tonalElevation = WtaElevation.Level0,
            sheetGesturesEnabled = canDismiss,
            properties = ModalBottomSheetProperties(
                shouldDismissOnBackPress = canDismiss,
                shouldDismissOnClickOutside = canDismiss
            )
        ) {
            backdrop {
                if (sheetHeight > 0 && state.hasExpandedState) {
                    ((viewportHeight - state.requireOffset()) / sheetHeight).coerceIn(0f, 1f)
                } else 0f
            }
            body(this)
        }
    }
}
