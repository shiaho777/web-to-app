package com.webtoapp.ui.shared

import com.webtoapp.ui.design.wtaEntrance
import com.webtoapp.ui.design.WtaDefaults
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.webview.ControllerInput
import com.webtoapp.core.webview.ControllerKeys
import com.webtoapp.data.model.ControllerPresets
import com.webtoapp.data.model.VirtualControl
import com.webtoapp.data.model.VirtualControllerConfig
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@Composable
internal fun ControllerBoard(
    config: VirtualControllerConfig,
    input: ControllerInput?,
    onMove: (Int, VirtualControl) -> Unit = { _, _ -> },
    onSelect: (Int) -> Unit = {}
) {
    val layout = remember(config) { config.active() }
    val move by rememberUpdatedState(onMove)
    val select by rememberUpdatedState(onSelect)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth > maxHeight
            val scale = minOf(1f, maxWidth.value / 370f, maxHeight.value / 360f)
            layout.controls.forEachIndexed { i, item ->
                val size = (item.size * scale).dp
                val dx = with(LocalDensity.current) { (maxWidth - size).toPx().coerceAtLeast(1f) }
                val dy = with(LocalDensity.current) { (maxHeight - size).toPx().coerceAtLeast(1f) }
                val x = if (wide) item.wideX else item.x
                val y = if (wide) item.wideY else item.y
                val position = Modifier.absoluteOffset { IntOffset((x * dx).roundToInt(), (y * dy).roundToInt()) }.size(size)
                val latest by rememberUpdatedState(item)
                val editor = if (input != null) Modifier else Modifier.pointerInput(i, wide, dx, dy) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        val start = latest
                        val left = if (wide) start.wideX else start.x
                        val top = if (wide) start.wideY else start.y
                        var distance = Offset.Zero
                        var moved = false
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            if (!change.pressed) {
                                if (!moved) select(i)
                                break
                            }
                            distance += change.position - change.previousPosition
                            if (distance.getDistance() > viewConfiguration.touchSlop) moved = true
                            if (moved) move(i, start.moved(wide, left + distance.x / dx, top + distance.y / dy))
                        }
                    }
                }
                ControllerButton(item, input, config.haptics, position.then(editor).alpha(
                    if (input == null) .94f else config.opacity * item.opacity / 10000f))
            }
        }
    }
}

@Composable
private fun ControllerButton(item: VirtualControl, input: ControllerInput?, haptics: Boolean, modifier: Modifier) {
    val owner = remember { Any() }
    val feedback = LocalHapticFeedback.current
    var pressed by remember(item, input) { mutableStateOf(false) }
    var stick by remember { mutableStateOf(Offset.Zero) }
    val axis = item.binding == "LEFT" || item.binding == "RIGHT"
    val axisIndex = if (item.binding == "LEFT") 0 else 2
    val keys = remember(item.binding) { item.binding.split('+') }
    if (input != null) {
        DisposableEffect(item, input) {
            onDispose {
                input.keys.set(owner, emptyList())
                if (axis && pressed) input.command("axis", axisIndex)
            }
        }
        if (item.behavior == 1 && pressed) {
            LaunchedEffect(input, item) {
                try {
                    while (true) {
                        input.keys.set(owner, keys)
                        delay(65)
                        input.keys.set(owner, emptyList())
                        delay(55)
                    }
                } finally {
                    input.keys.set(owner, emptyList())
                }
            }
        }
    }
    val gestures = if (input == null) Modifier else Modifier.pointerInput(input, item, haptics) {
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            if (haptics) feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            val latch = item.kind == "key" && item.behavior == 2
            pressed = !latch || !pressed
            var moved = false
            var position = down.position
            val radius = size.width / 2f
            try {
                if (item.kind == "key" && item.behavior != 1) input.keys.set(owner, if (pressed) keys else emptyList())
                while (true) {
                    if (item.kind == "stick" || item.kind == "pad") {
                        val raw = (position - Offset(radius, radius)) / radius
                        stick = if (raw.getDistance() < .18f) Offset.Zero else raw / maxOf(1f, raw.getDistance())
                        if (axis) input.command("axis", axisIndex, stick.x, stick.y)
                        else input.keys.set(owner, ControllerKeys.directions(item.binding, stick.x, stick.y))
                    }
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    change.consume()
                    if (!change.pressed) {
                        if (item.kind == "mouse" && !moved) {
                            val button = if (change.uptimeMillis - down.uptimeMillis > 450) 2 else 0
                            input.command("click", button, 1f)
                            input.command("click", button)
                        }
                        break
                    }
                    position = change.position
                    if (item.kind == "mouse") {
                        val delta = (position - change.previousPosition) / density
                        if ((position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                        if (moved) input.command("move", 0, delta.x, delta.y)
                    }
                }
            } finally {
                if (!latch) {
                    pressed = false
                    stick = Offset.Zero
                    if (axis) input.command("axis", axisIndex)
                    input.keys.set(owner, emptyList())
                }
            }
        }
    }
    val shape = if (item.square || item.kind == "mouse") RoundedCornerShape(16) else CircleShape
    val tones = controllerColors
    val tint by animateColorAsState(if (pressed) MaterialTheme.colorScheme.primary else tones.getOrElse(item.color) { tones.first() },
        MaterialTheme.motionScheme.fastEffectsSpec(), label = "keyTint")
    val scale by animateFloatAsState(if (pressed) .9f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "keyPress")
    val ink = controllerInk(tint)
    Box(modifier.then(gestures).graphicsLayer { scaleX = scale; scaleY = scale }.background(tint, shape),
        contentAlignment = Alignment.Center) {
        when (item.kind) {
            "mouse" -> Icon(Icons.Outlined.Mouse, Strings.controllerMouse, tint = ink)
            "stick", "pad" -> {
                if (item.kind == "pad") {
                    Box(Modifier.fillMaxWidth(.8f).fillMaxHeight(.28f).background(ink.copy(alpha = .35f), RoundedCornerShape(20)))
                    Box(Modifier.fillMaxHeight(.8f).fillMaxWidth(.28f).background(ink.copy(alpha = .35f), RoundedCornerShape(20)))
                }
                Box(Modifier.fillMaxSize(.4f).absoluteOffset {
                    IntOffset((stick.x * item.size * .28f * density).roundToInt(), (stick.y * item.size * .28f * density).roundToInt())
                }.background(ink.copy(alpha = .85f), CircleShape))
            }
            else -> {
                val title = item.label.ifBlank { keys.joinToString("+") { ControllerPresets.caption(it) } }
                Text(title, color = ink, fontSize = (item.size / (title.length + 1f)).coerceIn(9f, 18f).sp, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun BoxScope.ControllerKeyboard(input: ControllerInput, haptics: Boolean) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Surface(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(6.dp)
                .widthIn(max = 820.dp).fillMaxWidth().wtaEntrance(),
            color = WtaDefaults.floatingContainer, shape = MaterialTheme.shapes.large, shadowElevation = 3.dp
        ) {
            BoxWithConstraints(Modifier.padding(6.dp)) {
                val rowHeight = minOf(44.dp, maxHeight * .105f)
                Column {
                    ControllerPresets.keyboard.forEach { row ->
                        Row(Modifier.fillMaxWidth()) {
                            row.forEach { key ->
                                val modifier = key.startsWith("CTRL") || key.startsWith("ALT") || key.startsWith("SHIFT")
                                ControllerButton(VirtualControl(binding = key, behavior = if (modifier) 2 else 0, size = 42, square = true,
                                    color = if (modifier) 1 else 5),
                                    input, haptics, Modifier.weight(if (key == "SPACE") 3f else 1f).padding(1.dp).height(rowHeight))
                            }
                        }
                    }
                }
            }
        }
    }
}
