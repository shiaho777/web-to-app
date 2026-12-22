package com.webtoapp.ui.widget

import android.app.DatePickerDialog
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.DateFormatSymbols
import java.util.Calendar

@Composable
internal fun rememberWidgetFacts(device: Boolean): WidgetFacts {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val facts by produceState(WidgetFacts(java.util.GregorianCalendar()), lifecycle, device) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = withContext(Dispatchers.IO) { WidgetFacts.read(context, device) }
                delay(60000L)
            }
        }
    }
    return facts
}

@Composable
internal fun TemplateGallery(choose: (TemplateType) -> Unit) {
    val facts = rememberWidgetFacts(true)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        TemplateTile(TemplateType.CALENDAR, facts, Modifier.fillMaxWidth(), choose)
        listOf(TemplateType.COUNTDOWN, TemplateType.DEVICE, TemplateType.HABIT, TemplateType.NOTE)
            .chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { TemplateTile(it, facts, Modifier.weight(1f), choose) }
                }
            }
        TemplateTile(TemplateType.YEAR, facts, Modifier.fillMaxWidth(), choose)
    }
}

@Composable
private fun TemplateTile(type: TemplateType, facts: WidgetFacts, modifier: Modifier, choose: (TemplateType) -> Unit) {
    val card = remember(type, facts.today.dateKey(), Strings.lang) { type.card(facts.today) }
    Column(modifier.clip(MaterialTheme.shapes.large).clickable { choose(type) }) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(2f)) {
            drawContext.canvas.nativeCanvas.paintCard(card, size.width, size.height, facts) { null }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(type.title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
internal fun TemplateControls(model: WidgetEditorModel, card: DesktopCard, layer: WidgetLayer) {
    val options = requireNotNull(layer.template)
    val type = options.type
    val context = LocalContext.current
    fun change(value: TemplateOptions, field: String? = null) {
        val updated = card.change(layer.copy(template = value))
        if (field == null) model.change(updated) else model.edit(updated, "${layer.id}:$field")
    }

    WtaSettingCard(contentPadding = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (type == TemplateType.COUNTDOWN || type == TemplateType.NOTE || type == TemplateType.HABIT) {
                WtaTextField(options.title, { change(options.copy(title = it.take(60)), "title") },
                    Modifier.fillMaxWidth(), label = Strings.widgetTitle, singleLine = true)
            }
            if (type == TemplateType.NOTE) {
                WtaTextField(options.body, { change(options.copy(body = it.take(180)), "body") },
                    Modifier.fillMaxWidth(), label = Strings.widgetBody, minLines = 2, maxLines = 4)
            }
            if (type == TemplateType.COUNTDOWN) {
                val target = localDay(options.date)
                WtaButton({
                    DatePickerDialog(context, { _, year, month, day ->
                        change(options.copy(date = year * 10000 + (month + 1) * 100 + day))
                    }, target.get(Calendar.YEAR), target.get(Calendar.MONTH), target.get(Calendar.DAY_OF_MONTH)).show()
                }, "${Strings.widgetTargetDate}  ·  ${target.dayLabel("yyyy.MM.dd")}",
                    Modifier.fillMaxWidth(), variant = WtaButtonVariant.Tonal, leadingIcon = Icons.Outlined.CalendarMonth)
            }
            if (type == TemplateType.HABIT) WidgetHint(Strings.widgetHabitHint)
            if (type == TemplateType.HABIT || type == TemplateType.CALENDAR) {
                val weekdays = DateFormatSymbols.getInstance(Strings.lang.locale).weekdays
                Text(Strings.widgetWeekStart, style = MaterialTheme.typography.labelLarge)
                WtaSegmentedRow(listOf(weekdays[Calendar.MONDAY], weekdays[Calendar.SUNDAY]),
                    if (options.sundayFirst) 1 else 0, { change(options.copy(sundayFirst = it == 1)) },
                    Modifier.fillMaxWidth())
            }
            Text(Strings.selectColor, style = MaterialTheme.typography.labelLarge)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                templateAccents.indices.forEach { index ->
                    val active = options.color == index
                    val color = Color(options.copy(color = index).accent)
                    val label = "${Strings.selectColor} ${index + 1}"
                    Surface(onClick = { change(options.copy(color = index)) }, shape = CircleShape,
                        color = color, modifier = Modifier.size(40.dp).semantics { contentDescription = label },
                        border = if (active) BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface) else null) {
                        if (active) Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Check, Strings.colorSelected,
                                tint = if (androidx.core.graphics.ColorUtils.calculateLuminance(options.accent) > .4) Color.Black else Color.White)
                        }
                    }
                }
            }
        }
    }
}
