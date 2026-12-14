package com.webtoapp.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.webtoapp.ui.design.WtaAlpha
import com.webtoapp.ui.design.WtaButton
import com.webtoapp.ui.design.WtaButtonVariant
import com.webtoapp.ui.design.WtaCard
import com.webtoapp.ui.design.WtaIconPlate
import com.webtoapp.ui.design.WtaRadius
import com.webtoapp.ui.design.WtaSize
import com.webtoapp.ui.design.WtaSpacing

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun HomeActionSheet(
    title: String,
    onDismiss: () -> Unit,
    header: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.(columns: Int, runAction: (() -> Unit) -> Unit) -> Unit
) {
    HostModalSheet(onDismiss) { closeWith ->
        val runAction: (() -> Unit) -> Unit = { action ->
            closeWith {
                onDismiss()
                action()
            }
        }
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = WtaSpacing.ScreenHorizontal)
        ) {
            val columns = if (maxWidth >= 320.dp * LocalDensity.current.fontScale) 2 else 1
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = WtaSpacing.ExtraLarge),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.CardGap)
            ) {
                if (header != null) {
                    header()
                } else {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        modifier = Modifier.padding(bottom = WtaSpacing.Tiny).semantics { heading() }
                    )
                }
                content(columns, runAction)
            }
        }
    }
}

internal data class HomeTool(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
    val destructive: Boolean = false
)

@Composable
internal fun HomeToolGroup(
    tools: List<HomeTool>,
    columns: Int,
    runAction: (() -> Unit) -> Unit,
    title: String? = null
) {
    val colors = MaterialTheme.colorScheme
    if (title != null) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = colors.primary,
            modifier = Modifier
                .padding(start = WtaSpacing.Tiny, top = WtaSpacing.Small)
                .semantics { heading() }
        )
    }
    WtaCard(contentPadding = PaddingValues(0.dp)) {
        tools.chunked(columns).forEachIndexed { index, row ->
            if (index > 0) {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = WtaSpacing.Medium),
                    color = colors.outlineVariant.copy(alpha = WtaAlpha.Divider)
                )
            }
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                row.forEach { tool ->
                    val accent = if (tool.destructive) colors.onErrorContainer else colors.onPrimaryContainer
                    WtaButton(
                        onClick = { runAction(tool.onClick) },
                        variant = WtaButtonVariant.Text,
                        shape = RoundedCornerShape(WtaRadius.Control),
                        contentPadding = PaddingValues(horizontal = WtaSpacing.Medium, vertical = WtaSpacing.Small),
                        modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = WtaSize.RowMinHeight)
                    ) {
                        WtaIconPlate(
                            containerColor = if (tool.destructive) colors.errorContainer else colors.primaryContainer,
                            modifier = Modifier.size(WtaSize.AvatarSmall)
                        ) {
                            Icon(
                                imageVector = tool.icon,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(WtaSpacing.ContentGap))
                        Text(
                            modifier = Modifier.weight(1f),
                            text = tool.label,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (tool.destructive) colors.error else colors.onSurface
                        )
                    }
                }
            }
        }
    }
}
