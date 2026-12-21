package com.webtoapp.core.webview

import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import com.webtoapp.core.engine.BrowserSurface
import kotlin.math.abs
import kotlin.math.hypot

internal object ControllerScanCodes {
    val codes = buildMap<String, Int> {
        fun row(first: Int, names: String) {
            names.split(' ').forEachIndexed { i, name -> put(name, first + i) }
        }
        row(1, "ESCAPE 1 2 3 4 5 6 7 8 9 0 MINUS EQUALS DEL TAB")
        row(16, "Q W E R T Y U I O P LEFT_BRACKET RIGHT_BRACKET ENTER CTRL_LEFT")
        row(30, "A S D F G H J K L SEMICOLON APOSTROPHE GRAVE SHIFT_LEFT BACKSLASH")
        row(44, "Z X C V B N M COMMA PERIOD SLASH SHIFT_RIGHT")
        row(56, "ALT_LEFT SPACE CAPS_LOCK F1 F2 F3 F4 F5 F6 F7 F8 F9 F10")
        row(87, "F11 F12")
        row(97, "CTRL_RIGHT")
        row(100, "ALT_RIGHT")
        row(102, "MOVE_HOME DPAD_UP PAGE_UP DPAD_LEFT DPAD_RIGHT MOVE_END DPAD_DOWN PAGE_DOWN INSERT FORWARD_DEL")
    }
}

internal class ControllerKeys(private val dispatch: (String, Boolean) -> Unit) {
    private val bindings = mutableMapOf<Any, List<String>>()

    fun set(owner: Any, keys: List<String>) {
        val old = bindings[owner].orEmpty()
        if (old == keys) return
        bindings.remove(owner)
        val others = bindings.values.flatten().toSet()
        if (keys.isNotEmpty()) bindings[owner] = keys
        old.asReversed().filter { it !in keys && it !in others }.forEach { dispatch(it, false) }
        keys.filter { it !in old && it !in others }.forEach { dispatch(it, true) }
    }

    fun clear() = bindings.keys.toList().asReversed().forEach { set(it, emptyList()) }

    companion object {
        fun directions(mapping: String, x: Float, y: Float): List<String> {
            if (hypot(x, y) < .24f) return emptyList()
            val keys = when (mapping) {
                "WASD" -> listOf("A", "D", "W", "S")
                "PAD" -> listOf("PAD14", "PAD15", "PAD12", "PAD13")
                else -> listOf("DPAD_LEFT", "DPAD_RIGHT", "DPAD_UP", "DPAD_DOWN")
            }
            return buildList {
                if (abs(x) > abs(y) * .414f) add(keys[if (x < 0) 0 else 1])
                if (abs(y) > abs(x) * .414f) add(keys[if (y < 0) 2 else 3])
            }
        }
    }
}

internal class ControllerInput(
    private val page: BrowserSurface,
    private val fullScreenView: android.view.View?
) {
    private var releasing = false
    private val pressed = mutableMapOf<String, Long>()
    val keys = ControllerKeys(::dispatch)
    private val modifiers = mapOf(
        "SHIFT_LEFT" to KeyEvent.META_SHIFT_LEFT_ON, "SHIFT_RIGHT" to KeyEvent.META_SHIFT_RIGHT_ON,
        "CTRL_LEFT" to KeyEvent.META_CTRL_LEFT_ON, "CTRL_RIGHT" to KeyEvent.META_CTRL_RIGHT_ON,
        "ALT_LEFT" to KeyEvent.META_ALT_LEFT_ON, "ALT_RIGHT" to KeyEvent.META_ALT_RIGHT_ON
    )

    fun install(gamepad: Boolean) {
        page.evaluateJavascript(ControllerScript.install)
        command(if (gamepad) "connect" else "clear")
    }

    fun command(action: String, index: Int = 0, x: Float = 0f, y: Float = 0f) {
        page.evaluateJavascript("window.__wtaController && window.__wtaController('$action',$index,$x,$y)")
    }

    private fun dispatch(key: String, down: Boolean) {
        if (releasing && key !in pressed) return
        val value = if (down) 1f else 0f
        when {
            key.startsWith("PAD") -> command("button", key.drop(3).toInt(), value)
            key == "M1" || key == "M2" -> command("click", if (key == "M1") 0 else 2, value)
            key == "WU" || key == "WD" -> if (down) command("wheel", if (key == "WU") -96 else 96)
            else -> {
                val code = KeyEvent.keyCodeFromString("KEYCODE_$key")
                if (code == KeyEvent.KEYCODE_UNKNOWN) return
                val now = SystemClock.uptimeMillis()
                if (down) {
                    if (fullScreenView != null) {
                        if (!fullScreenView.hasFocus()) fullScreenView.requestFocus(android.view.View.FOCUS_DOWN)
                    } else if (!page.view.hasFocus()) {
                        page.requestFocus()
                    }
                    pressed[key] = now
                }
                val start = pressed[key] ?: return
                val meta = KeyEvent.normalizeMetaState(pressed.keys.fold(0) { mask, k -> mask or (modifiers[k] ?: 0) })
                if (!down) pressed.remove(key)
                val event = KeyEvent(start, now, if (down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP,
                    code, 0, meta, KeyCharacterMap.VIRTUAL_KEYBOARD, ControllerScanCodes.codes.getValue(key), 0, InputDevice.SOURCE_KEYBOARD)
                if (fullScreenView != null) fullScreenView.dispatchKeyEvent(event) else page.dispatchKeyEvent(event)
            }
        }
    }

    fun release() {
        releasing = true
        keys.clear()
        command("clear")
    }
}
