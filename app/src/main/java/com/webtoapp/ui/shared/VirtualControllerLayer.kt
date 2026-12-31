package com.webtoapp.ui.shared

import com.webtoapp.ui.design.WtaDropdownMenu
import android.content.Context
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.gson.Gson
import com.webtoapp.core.engine.BrowserSurface
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.webview.ControllerInput
import com.webtoapp.data.model.ControllerPresets
import com.webtoapp.data.model.VirtualControllerConfig
import com.webtoapp.ui.design.WtaIconButton

@Composable
internal fun VirtualControllerLayer(
    config: VirtualControllerConfig,
    surface: BrowserSurface?,
    url: String,
    loading: Boolean,
    full: View?,
    project: String
) {
    if (!config.enabled || surface == null || loading) return
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("virtual_controller", Context.MODE_PRIVATE) }
    val baseline = remember(config) { GsonHolder.encode(config) }
    var active by remember(config, project) {
        val saved = if (prefs.getString("$project-source", null) == baseline) prefs.getString(project, null) else null
        mutableStateOf(saved?.let(ControllerPresets::decode) ?: config)
    }
    val update: (VirtualControllerConfig) -> Unit = {
        active = it
        prefs.edit().putString("$project-source", baseline).putString(project, GsonHolder.encode(it)).apply()
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var resumed by remember(lifecycle) { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(lifecycle) {
        val listener = LifecycleEventObserver { _, _ -> resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
        lifecycle.addObserver(listener)
        onDispose { lifecycle.removeObserver(listener) }
    }
    if (!resumed) return
    if (full == null) {
        key(surface, url) { ControllerRuntime(active, surface, null, update) { update(config) } }
    } else {
        val parent = rememberCompositionContext()
        val content by rememberUpdatedState<@Composable () -> Unit> {
            key(surface, url) { ControllerRuntime(active, surface, full, update) { update(config) } }
        }
        DisposableEffect(full, parent) {
            val root = full.rootView as ViewGroup
            val layer = ComposeView(context).apply {
                setParentCompositionContext(parent)
                setContent { content() }
            }
            root.addView(layer, ViewGroup.LayoutParams(-1, -1))
            onDispose {
                root.removeView(layer)
                layer.disposeComposition()
            }
        }
    }
}

private object GsonHolder {
    private val gson = Gson()
    fun encode(config: VirtualControllerConfig) = gson.toJson(config)
}

@Composable
private fun ControllerRuntime(
    config: VirtualControllerConfig,
    surface: BrowserSurface,
    fullScreenView: View?,
    update: (VirtualControllerConfig) -> Unit,
    reset: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    var hidden by remember { mutableStateOf(false) }
    var keyboard by remember { mutableStateOf(false) }
    val focused = LocalWindowInfo.current.isWindowFocused
    val ime = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        if (editing) {
            ControllerEditor(config, true, { editing = false }) { update(it); editing = false }
            return@Box
        }
        if (settings) ControllerLayouts(config, { settings = false }) {
            update(it)
            settings = false
            keyboard = false
            hidden = false
        }
        if (!ime && focused && !settings && !menu && (!hidden || keyboard)) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                key(config, keyboard, maxWidth, maxHeight) {
                    val input = remember(fullScreenView) { ControllerInput(surface, fullScreenView) }
                    DisposableEffect(input) {
                        input.install(!keyboard && config.usesGamepad())
                        onDispose { input.release() }
                    }
                    if (keyboard) ControllerKeyboard(input, config.haptics)
                    else ControllerBoard(config, input)
                }
            }
        }
        Box(Modifier.align(Alignment.TopEnd).padding(6.dp)) {
            WtaIconButton({ menu = true }, Icons.Outlined.Tune, Strings.virtualController, tonal = true)
            WtaDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text(if (hidden) Strings.controllerShow else Strings.controllerHide) },
                    onClick = { hidden = !hidden; keyboard = false; menu = false })
                DropdownMenuItem(text = { Text(Strings.controllerKeyboard) }, trailingIcon = {
                    if (keyboard) Icon(Icons.Outlined.Check, null)
                }, onClick = { keyboard = !keyboard; menu = false })
                DropdownMenuItem(text = { Text(Strings.controllerLayout) }, onClick = { settings = true; menu = false })
                DropdownMenuItem(text = { Text(Strings.btnEdit) }, onClick = {
                    editing = true
                    hidden = false
                    keyboard = false
                    menu = false
                })
                DropdownMenuItem(text = { Text(Strings.btnReset) }, onClick = {
                    reset()
                    hidden = false
                    keyboard = false
                    menu = false
                })
            }
        }
    }
}
