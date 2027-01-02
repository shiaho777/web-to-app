package com.webtoapp.ui.components

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.webtoapp.core.apkbuilder.ApkTemplate
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.design.LocalWtaSettingReveal
import com.webtoapp.ui.design.WtaAlertDialog
import com.webtoapp.ui.design.WtaChangingIcon
import com.webtoapp.ui.design.WtaChoiceRow
import com.webtoapp.ui.design.WtaSectionDivider
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.design.rememberWtaSettingExpansion
import com.webtoapp.ui.design.WtaChip
import com.webtoapp.ui.design.WtaRadius
import com.webtoapp.ui.design.wtaPressScale
import com.webtoapp.ui.design.wtaSettingAnchor
import com.webtoapp.ui.theme.ifDescriptionsShown
import java.io.File

private enum class IconPickerPage { LIBRARY, OPTIONS }

private fun iconSource(uri: Uri?, path: String?): Any? =
    uri?.takeIf { it.toString().isNotBlank() } ?: path?.takeIf { it.isNotBlank() }?.let(::File)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IconPickerWithLibrary(
    appName: String,
    iconUri: Uri? = null,
    iconPath: String? = null,
    iconDiscovery: AppIconDiscovery? = null,
    iconBackgroundColor: String? = null,
    onIconBackgroundColorChange: ((String?) -> Unit)? = null,
    preserveIconShape: Boolean = false,
    onPreserveIconShapeChange: ((Boolean) -> Unit)? = null,
    iconModifier: Modifier = Modifier,
    identityField: (@Composable () -> Unit)? = null,
    addressField: (@Composable () -> Unit)? = null,
    onSelectFromLibrary: (String) -> Unit
) {
    var showBackgroundPicker by rememberSaveable { mutableStateOf(false) }
    var page by rememberSaveable { mutableStateOf<IconPickerPage?>(null) }
    val iconModel = iconSource(iconUri, iconPath)
    val hasIcon = iconModel != null
    val openLibrary = { page = IconPickerPage.LIBRARY }
    val iconAction = if (hasIcon) Strings.changeAppIcon else Strings.selectIcon
    val hasOptions = iconDiscovery != null || onIconBackgroundColorChange != null
    val offerDefaults = identityField != null && !hasIcon && hasOptions
    val reveal = LocalWtaSettingReveal.current
    LaunchedEffect(reveal) {
        if (reveal?.revealsChildren(Strings.labelIcon) == true) {
            when {
                reveal.contains(Strings.iconLibrary) || (!hasIcon && reveal.contains(Strings.appIconStyle)) -> openLibrary()
                offerDefaults -> page = IconPickerPage.OPTIONS
            }
        }
    }
    val showAdaptivePreview = hasIcon && onIconBackgroundColorChange != null && !preserveIconShape
    val transparentPlate = iconBackgroundColor.equals("#00000000", ignoreCase = true)
    val plateColor = remember(iconBackgroundColor) {
        iconBackgroundColor?.let { parseColor(it) } ?: Color.White
    }
    val plateFill = if (transparentPlate) {
        transparencyPlate()
    } else {
        Modifier.background(plateColor)
    }

    val inset = if (identityField == null) Modifier else Modifier.padding(horizontal = WtaSpacing.RowHorizontal)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = inset.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {

            IconLibraryButton(
                appName = appName,
                iconBackgroundColor = iconBackgroundColor,
                modifier = if (identityField == null) iconModifier.size(72.dp)
                    else iconModifier.size(56.dp).wtaSettingAnchor(Strings.labelIcon),
                iconModel = iconModel,
                action = iconAction,
                onClick = openLibrary,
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
            }
        }
        addressField?.invoke()

        val chooseIcon: @Composable () -> Unit = {
            TextButton(onClick = openLibrary) {
                Icon(Icons.Outlined.AddPhotoAlternate, null, Modifier.size(18.dp))
                Spacer(Modifier.width(WtaSpacing.Tiny))
                Text(iconAction)
            }
        }
        val appearance: @Composable () -> Unit = {
            if (hasIcon && onPreserveIconShapeChange != null) {
                if (iconDiscovery != null) Spacer(Modifier.height(WtaSpacing.Medium))
                AppIconStyleSelector(
                    preserveIconShape, onPreserveIconShapeChange,
                    trailingAction = if (iconDiscovery == null) chooseIcon else null
                )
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
                    val hint = if (hasIcon) Strings.iconBackgroundDesc else Strings.defaultIconBackgroundDesc
                    hint.ifDescriptionsShown()?.let { desc ->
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
                                )
                            }
                        )
                    }
                }
            }
        }
        if (identityField == null) {
            if (iconDiscovery != null) AppIconControls(iconDiscovery, chooseIcon)
            appearance()
        } else if (hasOptions || onPreserveIconShapeChange != null) {
            if (onIconBackgroundColorChange != null) Spacer(Modifier.height(WtaSpacing.Small))
            AnimatedVisibility(hasIcon, enter = CardExpandTransition, exit = CardCollapseTransition) {
                var expanded by rememberWtaSettingExpansion(Strings.labelIcon)
                Column {
                    WtaSectionDivider()
                    WtaChoiceRow(
                        title = Strings.labelIcon,
                        value = when {
                            preserveIconShape -> Strings.preserveAppIcon
                            iconBackgroundColor != null -> iconBackgroundColor.uppercase()
                            else -> Strings.adaptiveAppIcon
                        },
                        icon = Icons.Outlined.Palette,
                        isExpanded = expanded,
                        onClick = { expanded = !expanded }
                    )
                    AnimatedVisibility(expanded, enter = CardExpandTransition, exit = CardCollapseTransition) {
                        Column(Modifier.fillMaxWidth()) {
                            if (iconDiscovery != null) {
                                AppIconControls(iconDiscovery, chooseIcon)
                                WtaSectionDivider()
                            }
                            Column(inset.padding(bottom = WtaSpacing.Small)) { appearance() }
                        }
                    }
                }
            }
            if (page == IconPickerPage.OPTIONS) {
                WtaAlertDialog(
                    title = Strings.labelIcon,
                    icon = Icons.Outlined.Palette,
                    onDismissRequest = { page = null },
                    confirmButton = {
                        TextButton(onClick = { page = null }) { Text(Strings.done) }
                    },
                    content = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            if (iconDiscovery != null) AppIconControls(iconDiscovery, chooseIcon)
                            appearance()
                        }
                    }
                )
            }
        }
    }

    if (page == IconPickerPage.LIBRARY) {
        IconLibraryDialog(
            onDismiss = { page = null },
            onOptions = if (offerDefaults) ({ page = IconPickerPage.OPTIONS }) else null,
            onSelectIcon = { path ->
                iconDiscovery?.manual?.invoke()
                onSelectFromLibrary(path)
                page = null
            }
        )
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
private fun IconLibraryButton(
    appName: String,
    iconBackgroundColor: String?,
    modifier: Modifier,
    iconModel: Any?,
    action: String,
    onClick: () -> Unit,
    showAdaptivePreview: Boolean,
    plateFill: Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val colors = MaterialTheme.colorScheme
    val preview = when {
        iconModel == null -> Modifier.clip(MaterialTheme.shapes.medium).background(colors.surfaceVariant)
        showAdaptivePreview -> Modifier.clip(MaterialTheme.shapes.medium).then(plateFill)
        else -> Modifier
    }
    Box(
        modifier = modifier
            .wtaPressScale(interaction, 0.96f)
            .clickable(interactionSource = interaction, indication = ripple(), role = Role.Button, onClickLabel = action, onClick = onClick)
    ) {
        Box(Modifier.matchParentSize().then(preview)) {
            if (iconModel != null) {
                AppIconImage(
                    model = iconModel,
                    contentDescription = Strings.labelIcon,
                    modifier = Modifier.fillMaxSize().padding(if (showAdaptivePreview) 12.dp else 0.dp),
                    crossfade = true
                )
            } else {
                GeneratedAppIcon(appName, iconBackgroundColor, Strings.labelIcon)
            }
        }
        Box(
            Modifier.align(Alignment.BottomEnd)
                .offset(x = 2.dp, y = 2.dp)
                .size(22.dp)
                .background(colors.primary, CircleShape)
                .border(2.dp, colors.surfaceContainer, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            WtaChangingIcon(
                icon = if (iconModel == null) Icons.Outlined.Add else Icons.Outlined.Edit,
                description = null,
                size = 14.dp,
                tint = colors.onPrimary
            )
        }
    }
}
