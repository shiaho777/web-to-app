package com.webtoapp.ui.components

import com.webtoapp.ui.screens.ToolGlyph
import com.webtoapp.ui.screens.toolAccentSurface
import com.webtoapp.ui.design.WtaSpacing
import androidx.compose.ui.text.input.ImeAction
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.WtaLoadingIndicator
import com.webtoapp.ui.design.WtaSettingCard
import java.io.File

@Composable
private fun runtimeAccentColor(): Color = MaterialTheme.colorScheme.primary

@Composable
fun RuntimeSectionHeader(
    icon: ImageVector,
    title: String,
    @Suppress("UNUSED_PARAMETER")
    brandColor: Color = MaterialTheme.colorScheme.primary,
    trailing: @Composable (RowScope.() -> Unit)? = null
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        ToolGlyph(icon)
        Spacer(Modifier.width(WtaSpacing.Medium))
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMediumEmphasized)
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RuntimeHeroSection(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    @Suppress("UNUSED_PARAMETER")
    brandColor: Color,
    tags: List<Pair<String, Color>> = emptyList(),
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
        ToolGlyph(icon)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)) {
            Text(title, style = MaterialTheme.typography.titleMediumEmphasized)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            if (tags.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    tags.forEach { (label, _) ->
                        Surface(shape = MaterialTheme.shapes.large, color = colors.toolAccentSurface) {
                            Text(label, Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelMedium, color = colors.primary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RuntimeSuccessCard(
    title: String,
    subtitle: String? = null,
    @Suppress("UNUSED_PARAMETER")
    brandColor: Color = MaterialTheme.colorScheme.primary
) {
    val accent = runtimeAccentColor()
    Card(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.toolAccentSurface)
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.CheckCircle, null, tint = accent)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = accent,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                subtitle?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun RuntimeBrandedLoadingCard(
    creationPhase: String,
    @Suppress("UNUSED_PARAMETER")
    brandColor: Color
) {
    val accent = runtimeAccentColor()
    Card(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.toolAccentSurface)
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            WtaLoadingIndicator(size = 24.dp, color = accent)
            Spacer(modifier = Modifier.width(16.dp))
            Text(creationPhase, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun RuntimeBrandedErrorCard(
    error: String,
    onDismiss: () -> Unit,
    scope: String = "Runtime",
    throwable: Throwable? = null
) {
    Card(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.toolAccentSurface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Warning, null, tint = MaterialTheme.colorScheme.onSurface)
                Spacer(modifier = Modifier.width(12.dp))
                Text(error, modifier = Modifier.weight(weight = 1f, fill = true), color = MaterialTheme.colorScheme.onSurface)
                TextButton(onClick = onDismiss) { Text(Strings.btnCancel) }
            }
            val report = remember(scope, error, throwable) {
                buildErrorReport(scope, error, throwable)
            }
            WtaErrorDetailsSection(report = report, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun RuntimeIconPickerCard(
    iconDiscovery: AppIconDiscovery? = null,
    appName: String,
    onNameChange: (String) -> Unit,
    iconBackgroundColor: String? = null,
    appIcon: Uri?,
    onIconSelected: (Uri) -> Unit,
    iconModifier: Modifier = Modifier,
    preserveIconShape: Boolean = false,
    onPreserveIconShapeChange: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier,
    extraField: (@Composable () -> Unit)? = null
) {
    WtaSettingCard(modifier, contentPadding = PaddingValues(vertical = WtaSpacing.Medium)) {
        IconPickerWithLibrary(
            appName = appName,
            identityField = {
                AppNameTextField(appName, onNameChange, imeAction = if (extraField == null) ImeAction.Done else ImeAction.Next)
            },
            iconBackgroundColor = iconBackgroundColor,
            iconUri = appIcon,
            iconDiscovery = iconDiscovery,
            iconModifier = iconModifier,
            preserveIconShape = preserveIconShape,
            onPreserveIconShapeChange = onPreserveIconShapeChange,
            onSelectFromLibrary = { onIconSelected(Uri.fromFile(File(it))) }
        )
        if (extraField != null) {
            Box(Modifier.padding(horizontal = WtaSpacing.RowHorizontal).padding(top = WtaSpacing.Small)) {
                extraField()
            }
        }
    }
}

@Composable
fun RuntimeLoadingCard(creationPhase: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.toolAccentSurface)
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            WtaLoadingIndicator(size = 24.dp, color = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(12.dp))
            Text(creationPhase, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun RuntimeErrorCard(
    error: String,
    onDismiss: () -> Unit,
    scope: String = "Runtime",
    throwable: Throwable? = null
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.toolAccentSurface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Error, null, tint = MaterialTheme.colorScheme.onSurface)
                Spacer(modifier = Modifier.width(12.dp))
                Text(error, modifier = Modifier.weight(weight = 1f, fill = true), color = MaterialTheme.colorScheme.onSurface)
                TextButton(onClick = onDismiss) { Text(Strings.btnCancel) }
            }
            val report = remember(scope, error, throwable) {
                buildErrorReport(scope, error, throwable)
            }
            WtaErrorDetailsSection(report = report, modifier = Modifier.fillMaxWidth())
        }
    }
}
