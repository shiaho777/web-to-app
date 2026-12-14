package com.webtoapp.ui.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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

    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            LocalDialogBackdrop.current?.invoke()
            confirmButton()
        },
        modifier = modifier.widthIn(max = 400.dp),
        dismissButton = dismissButton,
        icon = icon?.let { iconVector ->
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
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = MaterialTheme.colorScheme.onSurface
                )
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
                        text = text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            else -> null
        },
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = WtaDefaults.floatingContainer,
        tonalElevation = WtaElevation.Level0,
        iconContentColor = resolvedIconTint,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        properties = properties,
    )
}
