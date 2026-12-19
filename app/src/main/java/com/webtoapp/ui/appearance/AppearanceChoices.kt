package com.webtoapp.ui.appearance

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.WtaSettingCard
import com.webtoapp.ui.design.WtaSegmentedRow
import com.webtoapp.ui.theme.ThemeManager

@Composable
internal fun ThemeChoices(mode: ThemeManager.DarkModeSettings, onSelect: (ThemeManager.DarkModeSettings) -> Unit) {
    val previews = LocalSchemes.current
    val colors = MaterialTheme.colorScheme
    WtaSettingCard(contentPadding = PaddingValues(12.dp)) {
        Row(Modifier.padding(start = 4.dp, top = 4.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(19.dp)) {
                drawCircle(colors.onSurface, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                drawArc(colors.onSurface, 90f, 180f, true)
            }
            Spacer(Modifier.width(10.dp))
            Text(Strings.appearanceTheme, style = MaterialTheme.typography.titleMediumEmphasized)
        }
        HorizontalDivider(color = colors.outlineVariant)
        Spacer(Modifier.height(10.dp))
        WtaSegmentedRow(
            listOf(Strings.followSystem, Strings.appearanceLight, Strings.appearanceDark),
            mode.ordinal, { onSelect(ThemeManager.DarkModeSettings.entries[it]) }, Modifier.fillMaxWidth()
        ) { index, active ->
            val option = ThemeManager.DarkModeSettings.entries[index]
            val shape = MaterialTheme.shapes.small
            Canvas(
                Modifier.fillMaxWidth().height(58.dp).clip(shape).border(
                    if (active) 2.dp else 1.dp,
                    if (active) colors.onPrimaryContainer else colors.outlineVariant, shape
                )
            ) {
                miniature(if (option == ThemeManager.DarkModeSettings.DARK) previews.dark else previews.light)
                if (option == ThemeManager.DarkModeSettings.SYSTEM) {
                    clipRect(left = size.width / 2) { miniature(previews.dark) }
                }
            }
            Spacer(Modifier.height(7.dp))
        }
    }
}

private fun DrawScope.miniature(colors: ColorScheme) {
    val w = size.width
    val h = size.height
    fun block(x: Float, y: Float, width: Float, height: Float, color: Color) {
        drawRoundRect(color, Offset(x * w, y * h), Size(width * w, height * h), CornerRadius(3.dp.toPx()))
    }
    drawRect(colors.background)
    block(.07f, .10f, .34f, .08f, colors.onSurface)
    repeat(2) { index ->
        val y = .26f + .34f * index
        block(.06f, y, .88f, .28f, colors.surface)
        block(.10f, y + .055f, .11f, .17f, colors.primary)
        block(.26f, y + .11f, .38f, .06f, colors.onSurfaceVariant)
    }
    block(.72f, .73f, .21f, .19f, colors.primaryContainer)
    block(.77f, .805f, .11f, .04f, colors.onPrimaryContainer)
}
