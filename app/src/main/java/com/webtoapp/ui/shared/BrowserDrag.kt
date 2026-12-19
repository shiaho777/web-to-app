package com.webtoapp.ui.shared

import kotlin.math.abs

internal enum class BrowserDrag { PENDING, HORIZONTAL, DOWN, UP }

internal fun browserDrag(dx: Float, dy: Float, touchSlop: Int): BrowserDrag = when {
    maxOf(abs(dx), abs(dy)) < touchSlop -> BrowserDrag.PENDING
    abs(dx) > abs(dy) -> BrowserDrag.HORIZONTAL
    dy > 0f -> BrowserDrag.DOWN
    else -> BrowserDrag.UP
}
