package com.webtoapp.data.model

import com.google.gson.Gson
import com.google.gson.JsonParseException

data class VirtualControllerConfig(
    val enabled: Boolean = false,
    val selected: Int = 0,
    val layouts: List<ControllerLayout> = emptyList(),
    val opacity: Int = 82,
    val haptics: Boolean = true
) {
    fun active() = layouts.getOrNull(selected) ?: ControllerPresets.layout(selected)

    fun usesGamepad() = active().controls.any { control ->
        control.binding in listOf("LEFT", "RIGHT") || control.binding.split('+').any { it.startsWith("PAD") }
    }

    fun replace(layout: ControllerLayout): VirtualControllerConfig {
        val all = layouts.ifEmpty { ControllerPresets.indices.map { ControllerPresets.layout(it) } }
        return copy(layouts = all.mapIndexed { i, old -> if (i == selected) layout else old })
    }

    fun duplicate(name: String): VirtualControllerConfig {
        val all = replace(active()).layouts
        return if (all.size >= 24) this else copy(layouts = all + active().copy(name = name.take(40)), selected = all.size)
    }
}

data class ControllerLayout(
    val name: String = "",
    val controls: List<VirtualControl> = emptyList()
)

data class VirtualControl(
    val kind: String = "key",
    val label: String = "",
    val binding: String = "SPACE",
    val x: Float = .5f,
    val y: Float = .5f,
    val wideX: Float = .5f,
    val wideY: Float = .5f,
    val size: Int = 54,
    val opacity: Int = 100,
    val color: Int = 0,
    val square: Boolean = false,
    val behavior: Int = 0
) {
    fun moved(wide: Boolean, horizontal: Float, vertical: Float): VirtualControl {
        val a = horizontal.coerceIn(0f, 1f)
        val b = vertical.coerceIn(0f, 1f)
        return if (wide) copy(wideX = a, wideY = b) else copy(x = a, y = b)
    }

    fun valid() = kind in listOf("key", "stick", "pad", "mouse") && label.length <= 16 &&
        binding.length <= 80 && when (kind) {
            "stick", "pad" -> binding in listOf("WASD", "DPAD", "PAD", "LEFT", "RIGHT")
            "mouse" -> binding == "MOUSE"
            else -> binding.split('+').let { keys ->
                keys.size in 1..5 && keys.all { it in ControllerPresets.keys } && keys.distinct().size == keys.size
            }
        } && listOf(x, y, wideX, wideY).all { it in 0f..1f } &&
        size in 32..220 && opacity in 15..100 && color in 0..5 && behavior in 0..2
}

object ControllerPresets {
    val indices = 0..6
    val keyboard = listOf(
        "ESCAPE " + (1..12).joinToString(" ") { "F$it" },
        "GRAVE 1 2 3 4 5 6 7 8 9 0 MINUS EQUALS DEL",
        "TAB Q W E R T Y U I O P LEFT_BRACKET RIGHT_BRACKET BACKSLASH",
        "CAPS_LOCK A S D F G H J K L SEMICOLON APOSTROPHE ENTER",
        "SHIFT_LEFT Z X C V B N M COMMA PERIOD SLASH DPAD_UP SHIFT_RIGHT",
        "CTRL_LEFT ALT_LEFT SPACE ALT_RIGHT CTRL_RIGHT DPAD_LEFT DPAD_DOWN DPAD_RIGHT",
        "INSERT FORWARD_DEL MOVE_HOME MOVE_END PAGE_UP PAGE_DOWN"
    ).map { it.split(' ') }
    val buttons = listOf("A", "B", "X", "Y", "L1", "R1", "L2", "R2", "Select", "Start", "L3", "R3", "↑", "↓", "←", "→", "◎")
    val keys = (keyboard.flatten() + buttons.indices.map { "PAD$it" } + listOf("M1", "M2", "WU", "WD")).toSet()
    val symbols = mapOf("DPAD_UP" to "↑", "DPAD_DOWN" to "↓", "DPAD_LEFT" to "←", "DPAD_RIGHT" to "→",
        "SHIFT_LEFT" to "⇧", "SHIFT_RIGHT" to "⇧", "ENTER" to "↵", "DEL" to "⌫", "SPACE" to "␣",
        "GRAVE" to "`", "MINUS" to "-", "EQUALS" to "=", "LEFT_BRACKET" to "[", "RIGHT_BRACKET" to "]",
        "BACKSLASH" to "\\", "APOSTROPHE" to "'", "SEMICOLON" to ";", "SLASH" to "/", "COMMA" to ",", "PERIOD" to ".",
        "FORWARD_DEL" to "Del", "MOVE_HOME" to "Home", "MOVE_END" to "End", "CAPS_LOCK" to "Caps",
        "ESCAPE" to "Esc", "PAGE_UP" to "PgUp", "PAGE_DOWN" to "PgDn", "WU" to "↕↑", "WD" to "↕↓")
    fun caption(key: String) = symbols[key] ?: key.removePrefix("PAD").toIntOrNull()?.takeIf { key.startsWith("PAD") }
        ?.let { buttons.getOrNull(it) } ?: key.substringBefore('_')

    private val presets by lazy { indices.map(::create) }

    fun layout(index: Int) = presets.getOrElse(index) { presets.last() }

    private fun create(index: Int): ControllerLayout {
        val controls = mutableListOf<VirtualControl>()
        fun add(key: String, x: Float, y: Float, type: String = "key", size: Int = 52, color: Int = 0) {
            controls += VirtualControl(type, "", key, x, y, x, if (y > .5f) 1f - (1f - y) * 1.55f else y, size, color = color)
        }
        fun face(keys: List<String>) {
            val points = listOf(.79f to .94f, .96f to .84f, .62f to .84f, .79f to .74f)
            keys.forEachIndexed { i, key -> add(key, points[i].first, points[i].second, color = i + 1) }
        }
        when (index) {
            0 -> {
                add("PAD", .06f, .88f, "pad", 138)
                face(listOf("PAD0", "PAD1", "PAD2", "PAD3"))
                listOf("PAD4", "PAD5", "PAD6", "PAD7").forEachIndexed { i, key ->
                    add(key, listOf(.04f, .96f, .22f, .78f)[i], .13f)
                }
                add("PAD8", .4f, .65f)
                add("PAD9", .6f, .65f)
            }
            1 -> {
                add("WASD", .06f, .88f, "stick", 140)
                add("MOUSE", .95f, .68f, "mouse", 154)
                add("SHIFT_LEFT", .5f, .94f)
                add("SPACE", .68f, .94f)
                add("M1", .86f, .94f)
                add("M2", .95f, .51f)
            }
            2 -> {
                add("DPAD", .07f, .88f, "pad", 136)
                face(listOf("Z", "X", "C", "ESCAPE"))
            }
            3 -> {
                add("DPAD_LEFT", .04f, .9f)
                add("DPAD_RIGHT", .25f, .9f)
                add("SPACE", .92f, .84f, color = 1)
                add("X", .72f, .91f, color = 2)
            }
            4 -> {
                listOf("DPAD_LEFT", "DPAD_RIGHT", "DPAD_DOWN", "DPAD_UP").forEachIndexed { i, key ->
                    add(key, listOf(.03f, .27f, .73f, .97f)[i], .87f, size = 68, color = i)
                }
            }
            5 -> {
                add("LEFT", .03f, .92f, "stick", 130)
                add("RIGHT", .97f, .92f, "stick", 130)
                listOf(4, 5, 6, 7, 8, 9).forEachIndexed { i, key ->
                    add("PAD$key", listOf(.02f, .98f, .2f, .8f, .41f, .59f)[i], .12f)
                }
                listOf(0, 1, 2, 3).forEach { add("PAD$it", .96f - it * .18f, .58f, color = it + 1) }
            }
        }
        return ControllerLayout(controls = controls)
    }

    fun decode(text: String): VirtualControllerConfig? {
        if (text.length !in 2..524288 || !text.contains("\"layouts\"")) return null
        return try {
            Gson().fromJson(text, VirtualControllerConfig::class.java)?.takeIf { config ->
                config.opacity in 15..100 && (config.layouts.isEmpty() || config.layouts.size in 7..24) &&
                    config.selected in (if (config.layouts.isEmpty()) indices else config.layouts.indices) &&
                    config.layouts.all { it.name.length <= 40 && it.controls.size <= 48 && it.controls.all(VirtualControl::valid) }
            }
        } catch (_: JsonParseException) {
            null
        } catch (_: NullPointerException) {
            null
        }
    }
}
