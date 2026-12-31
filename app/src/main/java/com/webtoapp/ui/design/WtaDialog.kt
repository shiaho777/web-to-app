package com.webtoapp.ui.design

import com.webtoapp.R
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.SideEffect
import android.view.WindowManager
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import com.webtoapp.ui.theme.LocalIsDarkTheme
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties

internal val LocalDialogBackdrop = staticCompositionLocalOf<(@Composable () -> Unit)?> { null }

@Composable
private fun DialogMotion(composeEntrance: Boolean) {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return
    val animation = when {
        !progressMotionEnabled() -> 0
        composeEntrance && LocalTonalControls.current -> R.style.WtaDialogExit
        else -> R.style.WtaDialogMotion
    }
    SideEffect {
        if (window.attributes.windowAnimations != animation) window.setWindowAnimations(animation)
    }
}

@Composable
internal fun WtaWindowDialog(
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    composeEntrance: Boolean = false,
    content: @Composable () -> Unit
) {
    Dialog(onDismissRequest, properties) {
        DialogMotion(composeEntrance)
        content()
    }
}

@Composable
private fun AlertBackdrop() {
    DialogMotion(composeEntrance = true)
    LocalDialogBackdrop.current?.invoke()
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return
    val dim = if (LocalIsDarkTheme.current) .56f else .38f
    DisposableEffect(window, dim) {
        val flag = WindowManager.LayoutParams.FLAG_DIM_BEHIND
        val initial = window.attributes.dimAmount
        val dimmed = window.attributes.flags and flag != 0
        if (!dimmed) window.addFlags(flag)
        window.setDimAmount(dim)
        onDispose {
            window.setDimAmount(initial)
            if (!dimmed) window.clearFlags(flag)
        }
    }
}

@Composable
fun WtaAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    title: String? = null,
    text: String? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
    properties: DialogProperties = DialogProperties(),
) {
    val resolvedIconTint = iconTint ?: MaterialTheme.colorScheme.primary

    val inline = LocalTonalControls.current && icon != null && title != null
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            AlertBackdrop()
            confirmButton()
        },
        modifier = modifier.widthIn(max = 400.dp).wtaEntrance(),
        dismissButton = dismissButton,
        icon = if (inline) null else icon?.let { iconVector ->
            {
                Box(
                    modifier = Modifier
                        .size(WtaSize.IconPlateLarge)
                        .clip(MaterialTheme.shapes.medium)
                        .background(resolvedIconTint.copy(alpha = WtaAlpha.MutedContainer)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = iconVector,
                        contentDescription = null,
                        tint = resolvedIconTint,
                        modifier = Modifier.size(WtaSize.IconLarge)
                    )
                }
            }
        },
        title = title?.let { titleText ->
            {
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
                    if (inline && icon != null) {
                        Box(
                            Modifier.size(42.dp).clip(MaterialTheme.shapes.medium)
                                .background(resolvedIconTint.copy(alpha = WtaAlpha.MutedContainer)),
                            contentAlignment = Alignment.Center
                        ) { Icon(icon, null, Modifier.size(24.dp), tint = resolvedIconTint) }
                    }
                    Text(titleText, style = MaterialTheme.typography.titleMediumEmphasized,
                        color = MaterialTheme.colorScheme.onSurface)
                }
            }
        },
        text = when {
            content != null -> {
                {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap),
                        content = content
                    )
                }
            }
            text != null -> {
                {
                    Text(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        text = text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            else -> null
        },
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = with(MaterialTheme.colorScheme) {
            if (LocalIsDarkTheme.current) lerp(surfaceContainer, onSurface, .025f)
            else surfaceContainer
        },
        tonalElevation = WtaElevation.Level0,
        iconContentColor = resolvedIconTint,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        properties = properties,
    )
}
