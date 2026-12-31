package com.webtoapp.ui.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import kotlin.math.roundToInt

internal fun Region.bounds(w: Float, h: Float) = RectF(x * w, y * h, right * w, bottom * h)

internal fun Canvas.paintCard(
    card: DesktopCard, w: Float, h: Float, facts: WidgetFacts?, bitmap: (WidgetLayer) -> Bitmap?
) {
    val radius = minOf(w, h) * card.radius
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    save()
    clipPath(Path().apply { addRoundRect(0f, 0f, w, h, radius, radius, Path.Direction.CW) })
    paint.color = Color.parseColor(card.background)
    paint.alpha = (255 * card.alpha).roundToInt()
    drawRect(0f, 0f, w, h, paint)
    for (layer in card.layers) {
        val box = layer.frame.bounds(w, h)
        val template = layer.template
        if (template != null) {
            if (facts == null) continue
            val sx = box.width() / 800f
            val sy = box.height() / 400f
            val scale = if (layer.fill) maxOf(sx, sy) else minOf(sx, sy)
            val restore = save()
            clipRect(box)
            translate(box.centerX() - 400f * scale, box.centerY() - 200f * scale)
            scale(scale, scale)
            clipRect(0f, 0f, 800f, 400f)
            if (layer.opacity < 1f) saveLayerAlpha(0f, 0f, 800f, 400f, (255 * layer.opacity).roundToInt())
            TemplatePainter(this, template, facts, card.layers.size == 1).draw()
            restoreToCount(restore)
            continue
        }
        val image = bitmap(layer) ?: continue
        val crop = Rect()
        layer.crop.bounds(image.width.toFloat(), image.height.toFloat()).roundOut(crop)
        crop.intersect(0, 0, image.width, image.height)
        if (crop.isEmpty) continue
        val sx = box.width() / crop.width()
        val sy = box.height() / crop.height()
        val scale = if (layer.fill) maxOf(sx, sy) else minOf(sx, sy)
        save()
        clipRect(box)
        box.inset((box.width() - crop.width() * scale) / 2, (box.height() - crop.height() * scale) / 2)
        paint.alpha = (layer.opacity * 255).roundToInt()
        drawBitmap(image, crop, box, paint)
        restore()
    }
    restore()
}

internal suspend fun WidgetStore.render(card: DesktopCard, limit: Int): Bitmap {
    val w = (limit * minOf(card.ratio, 1f)).roundToInt()
    val h = (w / card.ratio).roundToInt()
    val output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    Canvas(output).paintCard(card, w.toFloat(), h.toFloat(), factsFor(card)) { read(card.id, it.id, limit * 2) }
    return output
}
