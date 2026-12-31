package com.webtoapp.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.webtoapp.core.appearance.DeviceDisguiseConfig
import com.webtoapp.core.appearance.DevicePresets
import com.webtoapp.core.appearance.DeviceType
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.ifDescriptionsShown

private fun DeviceDisguiseConfig.presetSummary(defaultName: String) = WtaPreset(
    title = deviceModelName.ifBlank { deviceModel.ifBlank { defaultName } },
    detail = buildList {
        add(deviceOS.displayName)
        if (screenWidth > 0 && screenHeight > 0) add("$screenWidth × $screenHeight")
        if (pixelDensity > 0) add("DPR $pixelDensity")
    }.joinToString("  ·  "),
    keywords = deviceBrand.displayName + " " + deviceModel
)

@Composable
fun DeviceDisguiseCard(
    config: DeviceDisguiseConfig,
    onConfigChange: (DeviceDisguiseConfig) -> Unit
) {
    val enabled = config.enabled
    var custom by rememberWtaSettingExpansion(Strings.deviceCustomDevice)
    WtaSettingCard {
        WtaToggleRow(
            icon = Icons.Outlined.DevicesOther, title = Strings.deviceDisguiseTitle,
            checked = enabled, onCheckedChange = { onConfigChange(config.copy(enabled = it)) }
        )
        AnimatedVisibility(
            visible = wtaSettingChildrenVisible(Strings.deviceDisguiseTitle, enabled),
            enter = CardExpandTransition, exit = CardCollapseTransition
        ) {
            Column {
                val types = listOf(
                    Triple(DeviceType.PHONE, Strings.deviceTypePhone, Icons.Outlined.PhoneAndroid),
                    Triple(DeviceType.TABLET, Strings.deviceTypeTablet, Icons.Outlined.TabletMac),
                    Triple(DeviceType.DESKTOP, Strings.deviceTypeDesktop, Icons.Outlined.DesktopWindows),
                    Triple(DeviceType.LAPTOP, Strings.deviceTypeLaptop, Icons.Outlined.Laptop),
                    Triple(DeviceType.WATCH, Strings.deviceTypeWatch, Icons.Outlined.Watch)
                )
                val typeIndex = types.indexOfFirst { it.first == config.deviceType }
                Column(
                    Modifier.padding(horizontal = WtaSpacing.RowHorizontal),
                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
                ) {
                    fun choose(index: Int) {
                        val type = types[index].first
                        if (type == config.deviceType) return
                        val preset = DevicePresets.getPresetsForType(type).firstOrNull() ?: return
                        custom = false
                        onConfigChange(preset.toConfig())
                    }
                    val labels = types.map { it.second }
                    Box(Modifier.fillMaxWidth().wtaSettingAnchor(Strings.deviceQuickSelect)) {
                        if (typeIndex >= 0) {
                            WtaCategoryTabs(labels, typeIndex, embedded = true, enabled = enabled, onSelect = { choose(it) })
                        } else {
                            WtaAdaptiveChoices(labels, typeIndex, enabled, onSelect = { choose(it) })
                        }
                    }
                    val presets = DevicePresets.getPresetsForType(config.deviceType)
                    val items = remember(config.deviceType) {
                        presets.map { it.toConfig().presetSummary(it.name).copy(title = it.name) }
                    }
                    val index = presets.indexOfFirst {
                        !config.isCustomDevice && it.model == config.deviceModel && it.brand == config.deviceBrand
                    }
                    WtaPresetField(
                        title = Strings.devicePopularPresets,
                        value = items.getOrNull(index) ?: config.presetSummary(Strings.defaultLabel),
                        icon = types.getOrNull(typeIndex)?.third ?: Icons.Outlined.Devices,
                        options = items, selected = index, enabled = enabled, searchable = true
                    ) {
                        custom = false
                        val next = presets[it].toConfig()
                        onConfigChange(next.copy(isDesktopViewport = config.isDesktopViewport || next.isDesktopViewport))
                    }
                }
                WtaReveal(config.deviceType !in listOf(DeviceType.DESKTOP, DeviceType.LAPTOP) || wtaSettingRequested(Strings.deviceDesktopViewport)) {
                    WtaToggleRow(
                        title = Strings.deviceDesktopViewport,
                        subtitle = Strings.deviceDesktopViewportHint.ifDescriptionsShown(),
                        checked = config.isDesktopViewport,
                        enabled = enabled && config.deviceType !in listOf(DeviceType.DESKTOP, DeviceType.LAPTOP),
                        onCheckedChange = { onConfigChange(config.copy(isDesktopViewport = it)) }
                    )
                }
                WtaChoiceRow(
                    title = Strings.deviceCustomDevice,
                    value = if (config.isCustomDevice) config.deviceModelName else "",
                    enabled = enabled, isExpanded = custom, onClick = { custom = !custom }
                )
                AnimatedVisibility(visible = custom, enter = CardExpandTransition, exit = CardCollapseTransition) {
                    DeviceEditor(config) {
                        custom = false
                        onConfigChange(it)
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceEditor(config: DeviceDisguiseConfig, apply: (DeviceDisguiseConfig) -> Unit) {
    var name by rememberSaveable(config.deviceModelName) { mutableStateOf(config.deviceModelName) }
    var model by rememberSaveable(config.deviceModel) { mutableStateOf(config.deviceModel) }
    var width by rememberSaveable(config.screenWidth) { mutableStateOf(config.screenWidth.takeIf { it > 0 }?.toString().orEmpty()) }
    var height by rememberSaveable(config.screenHeight) { mutableStateOf(config.screenHeight.takeIf { it > 0 }?.toString().orEmpty()) }
    var density by rememberSaveable(config.pixelDensity) { mutableStateOf(config.pixelDensity.takeIf { it > 0 }?.toString().orEmpty()) }
    val dpr = density.replace(',', '.').toFloatOrNull()
    val invalidDpr = density.isNotBlank() && (dpr == null || !dpr.isFinite() || dpr <= 0f)
    fun invalid(value: String) = value.isNotEmpty() && (value.toIntOrNull() ?: 0) <= 0
    Column(
        Modifier.padding(horizontal = WtaSpacing.RowHorizontal).padding(bottom = WtaSpacing.ContentGap),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
    ) {
        WtaTextField(name, { name = it }, label = Strings.deviceCustomName, placeholder = "Galaxy S26 Ultra",
            singleLine = true, enabled = config.enabled, modifier = Modifier.fillMaxWidth().wtaSettingAnchor(Strings.deviceCustomName))
        WtaTextField(model, { model = it }, label = Strings.deviceCustomModelId, placeholder = "SM-S938B",
            singleLine = true, enabled = config.enabled, modifier = Modifier.fillMaxWidth().wtaSettingAnchor(Strings.deviceCustomModelId))
        Row(horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
            WtaTextField(width, { width = it.filter(Char::isDigit) }, label = Strings.deviceCustomWidth, placeholder = "1920",
                singleLine = true, enabled = config.enabled, isError = invalid(width), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f).wtaSettingAnchor(Strings.deviceCustomWidth))
            WtaTextField(height, { height = it.filter(Char::isDigit) }, label = Strings.deviceCustomHeight, placeholder = "1080",
                singleLine = true, enabled = config.enabled, isError = invalid(height), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f).wtaSettingAnchor(Strings.deviceCustomHeight))
        }
        WtaTextField(density, { density = it }, label = Strings.deviceCustomDensity, placeholder = "2.0",
            singleLine = true, enabled = config.enabled, isError = invalidDpr,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth().wtaSettingAnchor(Strings.deviceCustomDensity))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
        ) {
            val metrics = listOfNotNull(
                if (width.isNotBlank() && height.isNotBlank() && !invalid(width) && !invalid(height)) "$width × $height" else null,
                if (dpr != null && !invalidDpr) "DPR $dpr" else null
            )
            Text(metrics.joinToString("  ·  "), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(
                onClick = {
                    apply(config.copy(
                        deviceModelName = name.trim(), deviceModel = model.trim().ifBlank { "CUSTOM-" + System.currentTimeMillis() },
                        screenWidth = width.toIntOrNull() ?: 0, screenHeight = height.toIntOrNull() ?: 0,
                        pixelDensity = dpr ?: 0f, isCustomDevice = true
                    ))
                },
                enabled = config.enabled && name.isNotBlank() && !invalidDpr && !invalid(width) && !invalid(height),
                modifier = Modifier.wtaSettingAnchor(Strings.deviceCustomApply)
            ) { Text(Strings.deviceCustomApply) }
        }
    }
}
