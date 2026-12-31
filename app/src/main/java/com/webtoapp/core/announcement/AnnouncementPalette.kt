package com.webtoapp.core.announcement

import com.webtoapp.data.model.AnnouncementTemplateType
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

internal data class AnnouncementPalette(
    val paper: String,
    val ink: String,
    val accent: String,
    val buttonInk: String,
    val centered: Boolean = false,
    val serif: Boolean = false,
    val size: Int = 23,
    val heavy: Boolean = false,
    val rule: Boolean = false,
    val outlined: Boolean = false
)

private fun Color.hex() = (toArgb() and 0xffffff).toString(16).padStart(6, '0')

internal fun AnnouncementTemplateType.palette(colors: ColorScheme): AnnouncementPalette {
    val normal = AnnouncementPalette(colors.surfaceContainerLowest.hex(), colors.onSurface.hex(),
        colors.primary.hex(), colors.onPrimary.hex())
    return when (this) {
        AnnouncementTemplateType.XIAOHONGSHU -> normal.copy(rule = true)
        AnnouncementTemplateType.DARK -> normal.copy(paper = colors.primary.hex(), ink = colors.onPrimary.hex(),
            accent = colors.onPrimary.hex(), buttonInk = colors.primary.hex(), outlined = true)
        AnnouncementTemplateType.NATURE -> normal.copy(paper = colors.surface.hex(), serif = true, rule = true, outlined = true)
        AnnouncementTemplateType.GRADIENT -> normal.copy(centered = true, size = 22)
        AnnouncementTemplateType.NEON -> normal.copy(paper = colors.primaryContainer.hex(), ink = colors.onPrimaryContainer.hex(),
            centered = true, heavy = true)
        AnnouncementTemplateType.GLASSMORPHISM -> normal.copy(paper = colors.surfaceContainerHigh.hex(), size = 21, outlined = true)
        AnnouncementTemplateType.CUTE -> normal.copy(paper = colors.surfaceContainerLow.hex(), centered = true, serif = true, outlined = true)
        AnnouncementTemplateType.ELEGANT -> normal.copy(serif = true, size = 25)
        AnnouncementTemplateType.FESTIVE -> normal.copy(size = 27, heavy = true, rule = true)
        AnnouncementTemplateType.MINIMAL -> normal.copy(size = 20, outlined = true)
    }
}
