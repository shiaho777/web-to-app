package com.webtoapp.ui.widget

import androidx.compose.material3.ColorScheme
import android.content.Context
import android.os.BatteryManager
import android.os.StatFs
import androidx.annotation.Keep
import com.webtoapp.core.i18n.Strings
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

@Keep
internal enum class TemplateType {
    CALENDAR, COUNTDOWN, DEVICE, HABIT, NOTE, YEAR;

    val title get() = when (this) {
        CALENDAR -> Strings.widgetMonth
        COUNTDOWN -> Strings.widgetCountdown
        DEVICE -> Strings.widgetDevice
        HABIT -> Strings.widgetHabit
        NOTE -> Strings.widgetNote
        YEAR -> Strings.widgetYear
    }

    fun options(today: Calendar): TemplateOptions = when (this) {
        COUNTDOWN -> TemplateOptions(this, title = Strings.widgetNewYear, date = (today.get(Calendar.YEAR) + 1) * 10000 + 101)
        HABIT -> TemplateOptions(this, title = Strings.widgetRead)
        NOTE -> TemplateOptions(this, title = Strings.today, body = Strings.widgetNoteExample)
        else -> TemplateOptions(this)
    }

    fun card(today: Calendar): DesktopCard = DesktopCard(
        name = title, layers = listOf(options(today).layer()), radius = .11f,
        minutes = if (this == DEVICE) 15 else 30
    )
}

@Keep
internal data class TemplateOptions(
    val type: TemplateType,
    val title: String = "",
    val body: String = "",
    val date: Int = 0,
    val color: Int = -1,
    val sundayFirst: Boolean = false,
    val checks: List<Int> = emptyList()
) {
    fun layer() = WidgetLayer(kind = SourceKind.TEMPLATE, template = this)

    fun checked(day: Int) = copy(checks = if (day in checks) checks - day else (checks + day).takeLast(366))
}

internal fun Calendar.dateKey() = get(Calendar.YEAR) * 10000 + (get(Calendar.MONTH) + 1) * 100 + get(Calendar.DAY_OF_MONTH)

internal fun localDay(key: Int, zone: TimeZone = TimeZone.getDefault()): Calendar =
    GregorianCalendar(zone).apply {
        clear()
        set(key / 10000, key / 100 % 100 - 1, key % 100, 12, 0)
    }

internal fun dayDistance(start: Int, end: Int): Int {
    val utc = TimeZone.getTimeZone("UTC")
    return ((localDay(end, utc).timeInMillis - localDay(start, utc).timeInMillis) / 86400000L).toInt()
}

internal fun Calendar.dayLabel(pattern: String): String = SimpleDateFormat(pattern, Strings.lang.locale).apply {
    timeZone = this@dayLabel.timeZone
}.format(time)

internal data class WidgetFacts(
    val today: Calendar,
    val battery: Int? = null,
    val freeBytes: Long = 0,
    val totalBytes: Long = 0,
    val palette: ColorScheme? = null
) {
    companion object {
        fun read(context: Context, device: Boolean): WidgetFacts {
            val day = GregorianCalendar()
            if (!device) return WidgetFacts(day)
            val storage = StatFs(context.filesDir.absolutePath)
            val battery = context.getSystemService(BatteryManager::class.java)
                ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }
            return WidgetFacts(day, battery, storage.availableBytes, storage.totalBytes)
        }
    }
}

internal fun DesktopCard.checkIn(day: Int): DesktopCard {
    val layer = habit ?: return this
    return change(layer.copy(template = requireNotNull(layer.template).checked(day)))
}

internal fun DesktopCard.retainChecks(latest: DesktopCard?): DesktopCard {
    if (latest == null) return this
    return copy(layers = layers.map { layer ->
        val options = layer.template
        val prior = latest.layers.firstOrNull { it.id == layer.id }?.template
        if (options?.type == TemplateType.HABIT && prior != null) {
            layer.copy(template = options.copy(checks = prior.checks))
        } else layer
    })
}
