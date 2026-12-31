package com.webtoapp.ui.widget

import androidx.compose.ui.graphics.toArgb
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.text.format.DateFormat
import com.webtoapp.core.i18n.Strings
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.min

internal val templateAccents = listOf("#455ED1", "#9C4328", "#096758", "#80459F", "#29354A")

internal val TemplateOptions.accent: Int get() = if (color !in 1..templateAccents.lastIndex) when (type) {
    TemplateType.CALENDAR -> 0xFF455ED1.toInt()
    TemplateType.COUNTDOWN -> 0xFFE66B35.toInt()
    TemplateType.DEVICE -> 0xFF101F25.toInt()
    TemplateType.HABIT -> 0xFF227664.toInt()
    TemplateType.YEAR -> 0xFF482783.toInt()
    TemplateType.NOTE -> 0xFFEAB938.toInt()
} else Color.parseColor(templateAccents[color])

internal class TemplatePainter(
    private val canvas: Canvas,
    private val options: TemplateOptions,
    private val facts: WidgetFacts,
    private val standalone: Boolean
) {
    private val today = facts.today
    private val ink = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val locale = Strings.lang.locale
    private val plain = Typeface.create("sans-serif", Typeface.NORMAL)
    private val bold = Typeface.create("sans-serif", Typeface.BOLD)
    private val strong = Typeface.create("sans-serif-black", Typeface.NORMAL)
    private val palette = facts.palette?.takeIf { options.color == -1 }
    private val accent = palette?.primary?.toArgb() ?: options.accent
    private val onAccent = palette?.onPrimary?.toArgb() ?: Color.WHITE
    private val paper = palette?.surfaceContainer?.toArgb() ?: Color.WHITE
    private val weekStart = if (options.sundayFirst) Calendar.SUNDAY else Calendar.MONDAY

    private fun tint(color: Int, fraction: Float, base: Int = paper): Int =
        androidx.core.graphics.ColorUtils.blendARGB(base, color, fraction)

    private fun paint(color: Int): Paint {
        ink.reset()
        ink.isAntiAlias = true
        ink.color = color
        return ink
    }

    private fun label(
        text: String, x: Float, y: Float, size: Float, color: Int, width: Float,
        face: Typeface = bold, align: Paint.Align = Paint.Align.LEFT
    ) {
        paint(color)
        ink.typeface = face
        ink.textAlign = align
        ink.textSize = size
        val measured = ink.measureText(text)
        if (measured > width) ink.textSize = maxOf(size * .62f, size * width / measured)
        val value = TextUtils.ellipsize(text, ink, width, TextUtils.TruncateAt.END).toString()
        canvas.drawText(value, x, y - (ink.ascent() + ink.descent()) / 2, ink)
    }

    private fun disc(x: Float, y: Float, r: Float, color: Int) = canvas.drawCircle(x, y, r, paint(color))

    private fun line(x: Float, y: Float, endX: Float, endY: Float, color: Int, width: Float) {
        paint(color)
        ink.strokeCap = Paint.Cap.ROUND
        ink.strokeWidth = width
        canvas.drawLine(x, y, endX, endY, ink)
    }

    private val weekdays by lazy {
        listOf(Strings.daySun, Strings.dayMon, Strings.dayTue, Strings.dayWed, Strings.dayThu, Strings.dayFri, Strings.daySat)
    }

    private fun weekDay(index: Int): String = weekdays[(weekStart - 1 + index) % 7]

    fun draw() {
        when (options.type) {
            TemplateType.CALENDAR -> month()
            TemplateType.COUNTDOWN -> countdown()
            TemplateType.DEVICE -> device()
            TemplateType.HABIT -> habit()
            TemplateType.YEAR -> year()
            TemplateType.NOTE -> note()
        }
    }

    private fun month() {
        val dark = palette?.onSurface?.toArgb() ?: tint(accent, .52f, Color.BLACK)
        canvas.drawColor(tint(accent, .055f))
        canvas.drawRoundRect(-35f, 0f, 302f, 400f, 46f, 46f, paint(accent))
        val month = today.dayLabel(DateFormat.getBestDateTimePattern(locale, "yMMMM"))
        label(month, 151f, 70f, 32f, onAccent, 244f, bold, Paint.Align.CENTER)
        label(today.dayLabel("d"), 151f, 198f, 160f, onAccent, 264f, strong, Paint.Align.CENTER)
        label(today.dayLabel("EEEE"), 151f, 328f, 38f, onAccent, 244f, plain, Paint.Align.CENTER)
        val first = (today.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) }
        val offset = (first.get(Calendar.DAY_OF_WEEK) - weekStart + 7) % 7
        val days = first.getActualMaximum(Calendar.DAY_OF_MONTH)
        val rows = (days + offset + 6) / 7
        val rowHeight = 310f / rows
        repeat(7) { i ->
            label(weekDay(i), 355f + i * 65f, 48f, 23f, accent, 57f, bold, Paint.Align.CENTER)
        }
        repeat(days) { index ->
            val slot = index + offset
            val x = 355f + (slot % 7) * 65f
            val y = 68f + rowHeight * (slot / 7 + .5f)
            val current = index + 1 == today.get(Calendar.DAY_OF_MONTH)
            if (current) disc(x, y, min(27f, rowHeight * .49f), accent)
            label(String.format(locale, "%d", index + 1), x, y, 30f, if (current) onAccent else dark, 54f,
                if (current) strong else plain, Paint.Align.CENTER)
        }
    }

    private fun countdown() {
        val color = accent
        val dark = palette?.onSurface?.toArgb() ?: tint(color, .48f, Color.BLACK)
        canvas.drawColor(tint(color, .18f))
        disc(624f, 155f, 114f, palette?.primaryContainer?.toArgb() ?: 0x42FFFFFF)
        disc(624f, 155f, 88f, palette?.surfaceContainerLowest?.toArgb() ?: 0xFFFFF6D5.toInt())
        val hills = listOf(
            floatArrayOf(0f, 338f, 262f, 310f, 412f, 253f, 481f, 212f, 532f, 230f, 647f, 142f, 800f, 251f),
            floatArrayOf(0f, 371f, 264f, 350f, 456f, 285f, 518f, 240f, 600f, 274f, 744f, 163f, 800f, 181f),
            floatArrayOf(0f, 398f, 204f, 372f, 334f, 345f, 478f, 361f, 621f, 295f, 702f, 271f, 800f, 218f)
        )
        hills.forEachIndexed { index, points ->
            val outline = Path().apply {
                moveTo(0f, 400f)
                for (i in points.indices step 2) lineTo(points[i], points[i + 1])
                lineTo(800f, 400f)
                close()
            }
            canvas.drawPath(outline, paint(when (index) {
                0 -> tint(color, .46f)
                1 -> tint(color, .78f)
                else -> tint(color, .74f, dark)
            }))
        }
        for ((x, y) in listOf(453f to 111f, 495f to 81f)) {
            line(x - 11, y - 6, x, y, dark, 4f)
            line(x, y, x + 12, y - 8, dark, 4f)
        }
        label(options.title.ifBlank { Strings.widgetCountdown }, 48f, 64f, 41f, dark, 385f)
        val days = dayDistance(today.dateKey(), options.date)
        val value = when {
            days == 0 -> Strings.today
            days < 0 -> "+${abs(days)}"
            else -> days.toString()
        }
        label(value, 44f, 182f, 140f, dark, 290f, strong)
        if (days != 0) {
            val unitX = 60f + ink.measureText(value).coerceAtMost(290f)
            label(Strings.days, unitX, 212f, 36f, dark, 446f - unitX)
        }
        label(localDay(options.date).dayLabel(DateFormat.getBestDateTimePattern(locale, "yMMMd")), 50f, 292f, 32f, dark, 316f)
    }

    private fun device() {
        val base = palette?.surfaceContainer?.toArgb() ?: if (options.color == 0) accent else tint(accent, .38f, Color.BLACK)
        val power = palette?.primary?.toArgb() ?: 0xFF9BF0BC.toInt()
        val space = palette?.secondary?.toArgb() ?: if (options.color == 0) 0xFF8CD6FA.toInt() else tint(accent, .46f)
        val text = palette?.onSurface?.toArgb() ?: Color.WHITE
        canvas.drawColor(if (palette == null) tint(Color.BLACK, .18f, base) else base)
        val free = if (facts.totalBytes > 0) facts.freeBytes.toFloat() / facts.totalBytes else 0f
        fun ring(radius: Float, value: Float, color: Int) {
            val bounds = RectF(211 - radius, 200 - radius, 211 + radius, 200 + radius)
            paint(tint(color, .15f, base))
            ink.style = Paint.Style.STROKE
            ink.strokeWidth = 26f
            ink.strokeCap = Paint.Cap.ROUND
            canvas.drawArc(bounds, 0f, 360f, false, ink)
            ink.color = color
            if (value > 0) canvas.drawArc(bounds, -90f, 360f * value.coerceAtMost(1f), false, ink)
        }
        ring(143f, (facts.battery ?: 0) / 100f, power)
        ring(102f, free, space)
        canvas.drawPath(Path().apply {
            moveTo(222f, 146f)
            lineTo(174f, 210f)
            lineTo(205f, 210f)
            lineTo(197f, 254f)
            lineTo(249f, 187f)
            lineTo(216f, 187f)
            close()
        }, paint(power))
        disc(425f, 74f, 9f, power)
        label(Strings.widgetBattery, 451f, 74f, 31f, power, 315f)
        label(facts.battery?.let { "$it%" } ?: "—", 412f, 144f, 76f, text, 328f, strong)
        disc(425f, 252f, 9f, space)
        label(Strings.widgetFree, 451f, 252f, 31f, space, 315f)
        label(String.format(locale, "%.1f GB", facts.freeBytes / 1e9), 414f, 318f, 58f, text, 334f)
    }

    private fun habit() {
        val color = accent
        val dark = palette?.onSurface?.toArgb() ?: tint(color, .52f, Color.BLACK)
        val current = today.dateKey() in options.checks
        canvas.drawColor(tint(color, .105f))
        label(options.title.ifBlank { Strings.widgetHabit }, 44f, 67f, 48f, dark, 460f)
        val start = (today.clone() as Calendar).apply {
            add(Calendar.DAY_OF_MONTH, -((get(Calendar.DAY_OF_WEEK) - weekStart + 7) % 7))
        }
        var count = 0
        repeat(7) { i ->
            val x = 85f + 105f * i
            val checked = start.dateKey() in options.checks
            if (checked) count++
            label(weekDay(i), x, 148f, 28f, color, 90f, plain, Paint.Align.CENTER)
            if (start.dateKey() == today.dateKey()) disc(x, 220f, 44f, color)
            disc(x, 220f, 38f, if (checked) color else paper)
            if (checked) {
                line(x - 15, 220f, x - 3, 232f, onAccent, 7f)
                line(x - 3, 232f, x + 17, 209f, onAccent, 7f)
            } else {
                label(start.dayLabel("d"), x, 220f, 33f, dark, 65f, bold, Paint.Align.CENTER)
            }
            start.add(Calendar.DAY_OF_MONTH, 1)
        }
        label("$count / 7", 754f, 67f, 38f, color, 175f, bold, Paint.Align.RIGHT)
        canvas.drawRoundRect(42f, 293f, 758f, 365f, 36f, 36f, paint(color))
        val status = when {
            !standalone -> today.dayLabel(DateFormat.getBestDateTimePattern(locale, "MMMMdEEEE"))
            current -> Strings.widgetChecked
            else -> Strings.widgetCheckIn
        }
        label(status, 400f, 329f, 33f, onAccent, 656f, bold, Paint.Align.CENTER)
    }

    private fun year() {
        val color = accent
        val active = palette?.primary?.toArgb() ?: 0xFFE0FA8C.toInt()
        val text = palette?.onSurface?.toArgb() ?: Color.WHITE
        canvas.drawColor(palette?.surfaceContainer?.toArgb() ?: tint(color, .34f, Color.BLACK))
        val day = today.get(Calendar.DAY_OF_YEAR)
        val total = today.getActualMaximum(Calendar.DAY_OF_YEAR)
        val fraction = (day - 1 + today.get(Calendar.HOUR_OF_DAY) / 24f) / total
        label(today.dayLabel("yyyy"), 44f, 79f, 46f, text, 230f)
        label(String.format(locale, "%.1f%%", fraction * 100), 40f, 182f, 80f, active, 274f, strong)
        label(Strings.widgetYear, 44f, 273f, 34f, text, 255f)
        label("$day / $total", 44f, 329f, 33f, palette?.onSurfaceVariant?.toArgb() ?: 0xDFFFFFFF.toInt(), 255f, plain)
        repeat(total) { i ->
            val x = 346f + i % 21 * 20.5f
            val y = 42f + i / 21 * 18.5f
            disc(x, y, if (i == day - 1) 9f else 6.5f, when {
                i < day - 1 -> active
                i == day - 1 -> text
                else -> palette?.onSurface?.copy(alpha = .16f)?.toArgb() ?: 0x43FFFFFF
            })
        }
    }

    private fun note() {
        val color = accent
        val dark = palette?.onSurface?.toArgb() ?: tint(color, .25f, Color.BLACK)
        canvas.drawColor(tint(color, if (palette == null) .38f else .08f))
        canvas.drawRoundRect(340f, -18f, 460f, 24f, 12f, 12f, paint(tint(color, .8f)))
        label(options.title.ifBlank { Strings.widgetNote }, 50f, 82f, 44f, dark, 560f)
        repeat(3) { disc(682f + 26 * it, 82f, 7f, tint(color, .56f, dark)) }
        paint(dark)
        ink.typeface = plain
        ink.textSize = 41f
        val block = StaticLayout.Builder.obtain(options.body, 0, options.body.length, ink, 700)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(7f, 1f).setIncludePad(false)
            .setMaxLines(4).setEllipsize(TextUtils.TruncateAt.END).build()
        canvas.save()
        canvas.translate(50f, 153f)
        block.draw(canvas)
        canvas.restore()
    }
}
