package com.webtoapp.ui.shared

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity

fun parseBandColor(hex: String?): Color? = PageEdgeChrome.parse(hex)?.let { Color(it) }

@Composable
fun Modifier.pageEdgeBands(appearance: StatusBarAppearance, bottomPaddingPx: Float): Modifier {
    val inset = WindowInsets.navigationBars.exclude(WindowInsets.ime).getBottom(LocalDensity.current)
    val bottomHeightPx = maxOf(bottomPaddingPx, inset.toFloat())
    val top = Color(appearance.topMarginColor)
    val bottom = Color(appearance.navigation.visibleColor)
    return this.drawBehind {
        drawRect(top)
        if (bottom != top && bottomHeightPx > 0f) {
            val height = bottomHeightPx.coerceAtMost(size.height)
            drawRect(
                color = bottom,
                topLeft = Offset(0f, size.height - height),
                size = Size(size.width, height)
            )
        }
    }
}
