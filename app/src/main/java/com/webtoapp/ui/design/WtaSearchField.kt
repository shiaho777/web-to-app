package com.webtoapp.ui.design

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings

@Composable
internal fun WtaSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = Strings.search,
    enabled: Boolean = true,
    onSearch: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    autoFocus: Boolean = false
) {
    val focus = LocalFocusManager.current
    val request = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    var requested by rememberSaveable(autoFocus) { mutableStateOf(false) }
    LaunchedEffect(autoFocus, enabled) {
        if (autoFocus && enabled && !requested) {
            requested = true
            request.requestFocus()
        }
    }
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val fill by animateColorAsState(
        if (focused) colors.surfaceContainerHighest else lerp(colors.surfaceContainerLow, colors.onSurface, .06f),
        motion.fastEffectsSpec(), label = "searchFocus"
    )
    val ink by animateColorAsState(
        when {
            !enabled -> colors.onSurface.copy(alpha = WtaAlpha.Disabled)
            focused -> colors.primary
            else -> colors.onSurfaceVariant
        }, motion.fastEffectsSpec(), label = "searchIcon"
    )
    fun clearOrClose() {
        if (value.isNotEmpty()) {
            onValueChange("")
            request.requestFocus()
        } else {
            focus.clearFocus()
            onClose?.invoke()
        }
    }
    BasicTextField(
        value = value, onValueChange = onValueChange, enabled = enabled,
        modifier = modifier.fillMaxWidth().focusRequester(request).onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent {
                if (it.key == Key.Escape && it.type == KeyEventType.KeyDown) {
                    clearOrClose()
                    true
                } else false
            }
            .semantics { contentDescription = placeholder }
            .clip(CircleShape).background(fill),
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = if (enabled) colors.onSurface else ink),
        cursorBrush = SolidColor(colors.primary), singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { if (onSearch == null) focus.clearFocus() else onSearch() }),
        decorationBox = { input ->
            Row(Modifier.heightIn(min = WtaSize.TouchTarget).padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Search, null, Modifier.size(21.dp), tint = ink)
                Box(Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 9.dp), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge,
                        color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    input()
                }
                AnimatedVisibility(visible = value.isNotEmpty() || onClose != null,
                    enter = WtaPopIn, exit = WtaPopOut) {
                    IconButton(onClick = ::clearOrClose, enabled = enabled && (value.isNotEmpty() || onClose != null)) {
                        Icon(Icons.Outlined.Close, if (value.isEmpty()) Strings.close else Strings.clear,
                            Modifier.size(20.dp), tint = ink)
                    }
                }
            }
        }
    )
}
