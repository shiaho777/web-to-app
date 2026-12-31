package com.webtoapp.ui.shell

import com.webtoapp.ui.design.WtaTextField
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.webtoapp.core.engine.BrowserSurface
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FindInPageBar(
    surface: BrowserSurface?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    sample: String? = null
) {
    var query by remember { mutableStateOf("") }
    var activeMatchOrdinal by remember { mutableIntStateOf(-1) }
    var numberOfMatches by remember { mutableIntStateOf(0) }
    val inputFocusRequester = remember { FocusRequester() }
    var inputFocused by remember { mutableStateOf(false) }

    fun onFindResult(active: Int, total: Int) {
        activeMatchOrdinal = active
        numberOfMatches = total
    }
    DisposableEffect(surface) {
        onDispose {
            try {
                surface?.clearFindMatches()
            } catch (e: Exception) {
                AppLogger.w("FindInPageBar", "cleanup failed", e)
            }
        }
    }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(surface) {
        if (surface != null) {
            inputFocusRequester.requestFocus()
            withFrameNanos { }
            if (inputFocused) keyboard?.show()
        }
    }
    LaunchedEffect(query, surface, sample) {
        if (sample != null) {
            val total = if (query.isBlank()) 0 else sample.windowed(query.length).count { it.equals(query, ignoreCase = true) }
            onFindResult(if (total > 0) 0 else -1, total)
            return@LaunchedEffect
        }
        val s = surface ?: return@LaunchedEffect
        if (query.isBlank()) {
            s.clearFindMatches()
            activeMatchOrdinal = -1
            numberOfMatches = 0
            return@LaunchedEffect
        }
        kotlinx.coroutines.delay(300)
        try {
            s.findInPage(query, forward = null, onResult = ::onFindResult)
            if (!inputFocused) inputFocusRequester.requestFocus()
        } catch (e: Exception) {
            AppLogger.w("FindInPageBar", "findInPage failed", e)
        }
    }

    fun step(forward: Boolean) {
        if (query.isBlank()) return
        if (sample != null) {
            if (numberOfMatches > 0) {
                activeMatchOrdinal = (activeMatchOrdinal + (if (forward) 1 else -1) + numberOfMatches) % numberOfMatches
            }
        } else {
            try {
                surface?.findInPage(query, forward = forward, onResult = ::onFindResult)
            } catch (e: Exception) {
                AppLogger.w("FindInPageBar", "findNext failed", e)
            }
        }
    }
    val colors = MaterialTheme.colorScheme
    Surface(modifier.fillMaxWidth(), color = colors.surfaceContainer, shape = MaterialTheme.shapes.extraLarge) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            WtaTextField(
                query, { query = it.take(200) },
                modifier = Modifier.weight(1f).focusRequester(inputFocusRequester).onFocusChanged { inputFocused = it.isFocused },
                label = null,
                placeholder = { Text(Strings.nativeBridgeCapsFindInPage, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall) },
                trailingIcon = {
                    if (query.isEmpty()) Icon(Icons.Outlined.Search, null, tint = colors.primary)
                    else AnimatedContent(numberOfMatches to activeMatchOrdinal, label = "findCount") { (count, index) ->
                        Text(if (count > 0) "${(index + 1).coerceIn(1, count)}/$count" else "0/0",
                            Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.labelMedium,
                            color = if (count > 0) colors.primary else colors.onSurfaceVariant)
                    }
                },
                singleLine = true, textStyle = MaterialTheme.typography.bodyMedium,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { step(true) }),
                shape = CircleShape
            )
            IconButton(onClick = { step(false) }, enabled = numberOfMatches > 0, shapes = IconButtonDefaults.shapes()) {
                Icon(Icons.Filled.KeyboardArrowUp, Strings.codeEditorFindPrev)
            }
            IconButton(onClick = { step(true) }, enabled = numberOfMatches > 0, shapes = IconButtonDefaults.shapes()) {
                Icon(Icons.Filled.KeyboardArrowDown, Strings.codeEditorFindNext)
            }
            FilledTonalIconButton(onClick = {
                query = ""
                keyboard?.hide()
                onClose()
            }, shapes = IconButtonDefaults.shapes()) {
                Icon(Icons.Filled.Close, Strings.close)
            }
        }
    }
}
