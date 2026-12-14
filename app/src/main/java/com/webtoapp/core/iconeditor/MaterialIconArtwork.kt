package com.webtoapp.core.iconeditor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

internal enum class IconArtworkShape {
    CIRCLE, ROUNDED_SQUARE, SQUIRCLE
}

internal data class MaterialIconArtwork(
    val codepoint: Int,
    val foreground: Int = Color.WHITE,
    val background: Int = 0xFF146C63.toInt(),
    val shape: IconArtworkShape = IconArtworkShape.ROUNDED_SQUARE,
    val scale: Float = 0.56f,
    val cornerRadius: Float = 0.23f
)

internal const val MAX_ICON_SYMBOL_SCALE = 0.66f
internal const val MIN_ICON_SYMBOL_SCALE = 0.2f
internal const val ICON_ARTWORK_SIZE = 512

internal class MaterialSymbolOutline(typeface: Typeface, codepoint: Int) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val bounds = RectF()

    init {
        val text = String(Character.toChars(codepoint))
        val textPaint = Paint().apply {
            this.typeface = typeface
            textSize = 100f
        }
        textPaint.getTextPath(text, 0, text.length, 0f, 0f, path)
        @Suppress("DEPRECATION")
        path.computeBounds(bounds, true)
    }

    fun draw(canvas: Canvas, width: Float, height: Float, scale: Float, color: Int) {
        val glyphSize = maxOf(bounds.width(), bounds.height())
        if (glyphSize <= 0f) return
        val factor = minOf(width, height) * scale / glyphSize
        paint.color = color
        canvas.save()
        canvas.translate(width / 2f, height / 2f)
        canvas.scale(factor, factor)
        canvas.translate(-bounds.centerX(), -bounds.centerY())
        canvas.drawPath(path, paint)
        canvas.restore()
    }
}

internal class IconBackgroundPainter {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var squircle: Path? = null
    private var squircleSize = 0f

    fun draw(canvas: Canvas, side: Float, shape: IconArtworkShape, cornerRadius: Float, color: Int) {
        paint.color = color
        when (shape) {
            IconArtworkShape.CIRCLE -> canvas.drawCircle(side / 2f, side / 2f, side / 2f, paint)
            IconArtworkShape.ROUNDED_SQUARE -> {
                val radius = side * cornerRadius.coerceIn(0f, 0.5f)
                canvas.drawRoundRect(0f, 0f, side, side, radius, radius, paint)
            }
            IconArtworkShape.SQUIRCLE -> {
                if (squircleSize != side || squircle == null) {
                    squircle = squirclePath(side)
                    squircleSize = side
                }
                canvas.drawPath(checkNotNull(squircle), paint)
            }
        }
    }
}

internal fun MaterialIconArtwork.render(typeface: Typeface, size: Int = ICON_ARTWORK_SIZE): Bitmap {
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val side = size.toFloat()
    IconBackgroundPainter().draw(canvas, side, shape, cornerRadius, background)
    MaterialSymbolOutline(typeface, codepoint).draw(
        canvas, side, side, scale.coerceIn(MIN_ICON_SYMBOL_SCALE, MAX_ICON_SYMBOL_SCALE), foreground
    )
    return bitmap
}

private fun squirclePath(side: Float): Path {
    val center = side / 2f
    return Path().apply {
        for (index in 0 until 128) {
            val angle = 2.0 * Math.PI * index / 128
            val horizontal = cos(angle)
            val vertical = sin(angle)
            val x = center * (1f + (horizontal.sign * sqrt(abs(horizontal))).toFloat())
            val y = center * (1f + (vertical.sign * sqrt(abs(vertical))).toFloat())
            if (index == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
}
