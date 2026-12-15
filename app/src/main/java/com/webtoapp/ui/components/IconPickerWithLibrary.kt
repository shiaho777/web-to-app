package com.webtoapp.ui.components

import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webtoapp.core.apkbuilder.ApkTemplate
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.design.WtaChoiceRow
import com.webtoapp.ui.design.WtaSectionDivider
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.design.rememberWtaSettingExpansion
import com.webtoapp.ui.design.WtaChip
import com.webtoapp.ui.design.WtaLoadingIndicator
import com.webtoapp.ui.design.WtaRadius
import com.webtoapp.ui.design.wtaPressScale
import com.webtoapp.ui.design.wtaSettingAnchor
import com.webtoapp.ui.theme.ifDescriptionsShown
import com.webtoapp.util.FaviconFetcher
import java.io.File
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IconPickerWithLibrary(
    iconUri: Uri? = null,
    iconPath: String? = null,
    websiteUrl: String? = null,
    iconBackgroundColor: String? = null,
    onIconBackgroundColorChange: ((String?) -> Unit)? = null,
    preserveIconShape: Boolean = false,
    onPreserveIconShapeChange: ((Boolean) -> Unit)? = null,
    iconModifier: Modifier = Modifier,
    identityField: (@Composable () -> Unit)? = null,
    onSelectFromLibrary: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showBackgroundPicker by rememberSaveable { mutableStateOf(false) }
    var isFetchingFavicon by remember { mutableStateOf(false) }

    val hasIcon = iconUri != null || iconPath != null
    val showAdaptivePreview = hasIcon && onIconBackgroundColorChange != null && !preserveIconShape
    val transparentPlate = iconBackgroundColor.equals("#00000000", ignoreCase = true)
    val plateColor = remember(iconBackgroundColor) {
        iconBackgroundColor?.let { parseColor(it) } ?: Color.White
    }
    val plateFill = if (transparentPlate) {
        Modifier.background(
            brush = androidx.compose.ui.graphics.Brush.linearGradient(
                colors = listOf(Color.White, Color.LightGray)
            )
        )
    } else {
        Modifier.background(plateColor)
    }

    val canFetchFavicon = !websiteUrl.isNullOrBlank() &&
        (websiteUrl.contains(".") || websiteUrl.startsWith("http"))

    val inset = if (identityField == null) Modifier else Modifier.padding(horizontal = WtaSpacing.RowHorizontal)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = inset.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {

            IconLibraryButton(
                modifier = if (identityField == null) iconModifier.size(72.dp)
                    else iconModifier.size(56.dp).wtaSettingAnchor(Strings.labelIcon),
                iconUri = iconUri,
                iconPath = iconPath,
                onIconSelected = onSelectFromLibrary,
                showAdaptivePreview = showAdaptivePreview,
                plateFill = plateFill
            )

            Spacer(modifier = Modifier.width(12.dp))

            if (identityField != null) {
                Box(Modifier.weight(1f)) { identityField() }
            } else Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = Strings.labelIcon,
                    modifier = Modifier.wtaSettingAnchor(Strings.labelIcon),
                    style = MaterialTheme.typography.bodyLarge
                )
                if (canFetchFavicon) {
                    Spacer(modifier = Modifier.height(8.dp))
                    FilledTonalButton(
                        onClick = {
                            if (!isFetchingFavicon && !websiteUrl.isNullOrBlank()) {
                                isFetchingFavicon = true
                                scope.launch {
                                    val iconPath = FaviconFetcher.fetchFavicon(context, websiteUrl)
                                    isFetchingFavicon = false
                                    if (iconPath != null) {
                                        onSelectFromLibrary(iconPath)
                                        Toast.makeText(context, Strings.faviconFetchSuccess, Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(context, Strings.faviconFetchFailed, Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        },
                        enabled = !isFetchingFavicon,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        if (isFetchingFavicon) {
                            WtaLoadingIndicator(size = 14.dp)
                        } else {
                            Icon(
                                Icons.Outlined.Language,
                                null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(Strings.fetchWebsiteIcon, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        val appearance: @Composable () -> Unit = {
            if (hasIcon && onPreserveIconShapeChange != null) {
                Spacer(modifier = Modifier.height(12.dp))
                AppIconStyleSelector(preserveIconShape, onPreserveIconShapeChange)
            }

            if (onIconBackgroundColorChange != null && !preserveIconShape) {
                Spacer(modifier = Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = Strings.iconBackground,
                        modifier = Modifier.wtaSettingAnchor(Strings.iconBackground),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Strings.iconBackgroundDesc.ifDescriptionsShown()?.let { desc ->
                        Text(
                            text = desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WtaChip(
                            selected = iconBackgroundColor == null,
                            onClick = { onIconBackgroundColorChange(null) },
                            label = Strings.tagAuto,
                            showSelectedCheck = false
                        )
                        WtaChip(
                            selected = iconBackgroundColor != null,
                            onClick = { showBackgroundPicker = true },
                            label = iconBackgroundColor?.uppercase() ?: Strings.backgroundColor,
                            showSelectedCheck = false,
                            leadingContent = {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(RoundedCornerShape(WtaRadius.SmallBadge))
                                        .then(plateFill)
                                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(WtaRadius.SmallBadge))
                                )
                            }
                        )
                    }
                }
            }
        }
        if (identityField == null) {
            appearance()
        } else {
            var expanded by rememberWtaSettingExpansion(Strings.labelIcon)
            Spacer(Modifier.height(WtaSpacing.RowVertical))
            WtaSectionDivider()
            WtaChoiceRow(
                title = if (hasIcon) Strings.appIconStyle else Strings.iconBackground,
                value = when {
                    preserveIconShape -> Strings.preserveAppIcon
                    iconBackgroundColor != null -> iconBackgroundColor.uppercase()
                    hasIcon -> Strings.adaptiveAppIcon
                    else -> Strings.tagAuto
                },
                icon = Icons.Outlined.Palette,
                isExpanded = expanded,
                onClick = { expanded = !expanded }
            )
            AnimatedVisibility(expanded, enter = CardExpandTransition, exit = CardCollapseTransition) {
                Column(inset.padding(bottom = WtaSpacing.Small)) { appearance() }
            }
        }
    }

    if (showBackgroundPicker && onIconBackgroundColorChange != null && !preserveIconShape) {
        ColorPickerDialog(
            currentColor = iconBackgroundColor ?: "#FFFFFF",
            onColorSelected = { picked ->
                onIconBackgroundColorChange(ApkTemplate.normalizeIconBackgroundColor(picked))
                showBackgroundPicker = false
            },
            onDismiss = { showBackgroundPicker = false }
        )
    }
}

@Composable
internal fun IconLibraryButton(
    onIconSelected: (String) -> Unit,
    modifier: Modifier = Modifier.size(72.dp),
    iconUri: Uri? = null,
    iconPath: String? = null,
    showAdaptivePreview: Boolean = false,
    plateFill: Modifier = Modifier
) {
    var showLibraryDialog by rememberSaveable { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val iconModel = iconUri ?: iconPath?.let(::File)
    val hasIcon = iconModel != null
    val shape = MaterialTheme.shapes.medium

    Surface(
        modifier = modifier
            .wtaPressScale(interaction, 0.96f)
            .then(
                if (hasIcon && !showAdaptivePreview) Modifier else Modifier
                    .clip(shape)
                    .then(if (showAdaptivePreview) plateFill else Modifier)
                    .border(
                        width = 2.dp,
                        color = if (hasIcon) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline,
                        shape = shape
                    )
            )
            .clickable(interactionSource = interaction, indication = ripple(), role = Role.Button, onClickLabel = Strings.iconLibrary) {
                showLibraryDialog = true
            },
        color = if (hasIcon) Color.Transparent else MaterialTheme.colorScheme.surfaceVariant
    ) {
        if (iconModel != null) {
            AppIconImage(
                model = iconModel,
                contentDescription = Strings.labelIcon,
                modifier = Modifier.fillMaxSize().padding(if (showAdaptivePreview) 12.dp else 0.dp),
                crossfade = true
            )
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                Icon(
                    Icons.Outlined.AddPhotoAlternate,
                    contentDescription = Strings.labelIcon,
                    modifier = Modifier.size(32.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showLibraryDialog) {
        IconLibraryDialog(
            onDismiss = { showLibraryDialog = false },
            onSelectIcon = { path ->
                onIconSelected(path)
                showLibraryDialog = false
            }
        )
    }
}
