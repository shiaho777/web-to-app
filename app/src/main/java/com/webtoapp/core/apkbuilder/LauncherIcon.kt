package com.webtoapp.core.apkbuilder

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.appearance.AppearanceStore
import com.webtoapp.ui.appearance.appearanceColors
import kotlinx.coroutines.flow.first

internal data class LauncherMonogram(val initial: String, val background: Int, val foreground: Int) {
    val fingerprint: String get() = "v1:$background:$foreground:$initial"

    fun render(size: Int, foregroundOnly: Boolean = false): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        if (!foregroundOnly) bitmap.eraseColor(background)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = foreground
            textSize = size * 0.45f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val width = paint.measureText(initial)
        if (width > size * 0.58f) paint.textSize *= size * 0.58f / width
        val center = size / 2f
        Canvas(bitmap).drawText(initial, center, center - (paint.descent() + paint.ascent()) / 2f, paint)
        return bitmap
    }

    companion object {
        fun from(name: String, scheme: ColorScheme, backgroundOverride: Int?): LauncherMonogram {
            val label = name.trim().ifEmpty { "A" }
            val initial = String(Character.toChars(label.codePointAt(0))).uppercase()
            val background = backgroundOverride ?: scheme.onPrimary.toArgb()
            val foreground = when (backgroundOverride) {
                null, Color.TRANSPARENT -> scheme.primary.toArgb()
                else -> if (ColorUtils.calculateLuminance(background) > 0.179) Color.BLACK else Color.WHITE
            }
            return LauncherMonogram(initial, background, foreground)
        }
    }
}

internal class LauncherIcon private constructor(
    private val custom: Bitmap?,
    val monogram: LauncherMonogram?,
    val background: Int?,
    val preserveShape: Boolean
) : AutoCloseable {
    private val image = lazy { custom ?: requireNotNull(monogram).render(512) }
    val bitmap: Bitmap get() = image.value

    fun adaptiveForeground(template: ApkTemplate, size: Int): ByteArray {
        if (monogram == null) return template.createAdaptiveForegroundIcon(bitmap, size)
        val layer = monogram.render(size, foregroundOnly = true)
        return try {
            template.scaleBitmapToPng(layer, size)
        } finally {
            layer.recycle()
        }
    }

    override fun close() {
        if (image.isInitialized()) image.value.recycle() else custom?.recycle()
    }

    companion object {
        suspend fun resolve(
            context: Context,
            template: ApkTemplate,
            name: String,
            path: String?,
            backgroundColor: String?,
            preserveShape: Boolean
        ): LauncherIcon {
            val background = ApkTemplate.parseIconBackgroundColor(backgroundColor)
            val custom = path?.takeIf { it.isNotBlank() }?.let(template::loadBitmap)
            if (custom != null) return LauncherIcon(custom, null, background, preserveShape)
            check(!preserveShape || path.isNullOrBlank()) { Strings.originalAppIconUnavailable }
            val settings = AppearanceStore(context).settings.first()
            val colors = context.appearanceColors(settings.key, settings.tint)
            val systemDark = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
                Configuration.UI_MODE_NIGHT_YES
            val scheme = if (settings.darkMode.isDark(systemDark)) colors.dark else colors.light
            val monogram = LauncherMonogram.from(name, scheme, background)
            return LauncherIcon(null, monogram, monogram.background, false)
        }
    }
}
