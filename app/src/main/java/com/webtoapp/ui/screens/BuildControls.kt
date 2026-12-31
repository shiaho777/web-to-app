package com.webtoapp.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.*

@Composable
internal fun BuildPage(
    title: String,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    onBack: () -> Unit,
    bottomBar: @Composable () -> Unit,
    content: @Composable (Dp) -> Unit
) {
    ProjectScreen(title, subtitle, actions = actions, onBack = onBack) { insets ->
        val density = LocalDensity.current
        var height by remember { mutableIntStateOf(0) }
        Box(Modifier.fillMaxSize().consumeWindowInsets(insets).imePadding()) {
            content(with(density) { height.toDp() })
            Box(Modifier.align(Alignment.BottomCenter).onSizeChanged { height = it.height }) {
                bottomBar()
            }
        }
    }
}

@Composable
internal fun BuildActions(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 2.dp
    ) {
        Column(
            Modifier.animateContentSize(MaterialTheme.motionScheme.fastSpatialSpec()).padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small), content = content
        )
    }
}

@Composable
internal fun BuildGroup(
    title: String,
    icon: ImageVector,
    value: String? = null,
    enabled: Boolean = true,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val motion = rememberSectionMotion(expanded)
    WtaSettingRow(
        title = title, icon = icon, subtitle = subtitle, enabled = enabled,
        onClick = { expanded = !expanded }
    ) {
        value?.takeIf { it.isNotBlank() }?.let {
            Text(it, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Outlined.ExpandMore, if (expanded) Strings.collapse else Strings.expand, Modifier.size(20.dp).graphicsLayer { rotationZ = motion.spring.value * 180f })
    }
    SectionBody(motion, expanded) {
        Column(Modifier.fillMaxWidth().padding(bottom = WtaSpacing.Small), content = content)
    }
}

@Composable
internal fun BuildSecretField(
    value: String,
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    onValueChange: (String) -> Unit
) {
    var reveal by remember { mutableStateOf(false) }
    WtaTextField(
        value = value, label = label, enabled = enabled, singleLine = true, modifier = modifier,
        supportingText = supportingText, onValueChange = onValueChange,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        visualTransformation = if (reveal && enabled) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconToggleButton(checked = reveal && enabled, enabled = enabled && value.isNotEmpty(), onCheckedChange = { reveal = it }) {
                WtaChangingIcon(if (reveal && enabled) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, Strings.httpAuthShowPassword)
            }
        }
    )
}
