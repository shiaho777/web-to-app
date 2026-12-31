package com.webtoapp.ui.widget

import androidx.compose.animation.AnimatedVisibility
import com.webtoapp.ui.screens.ToolSecondary
import androidx.compose.material.icons.outlined.Palette
import java.util.GregorianCalendar
import java.util.TimeZone
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.Canvas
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
    return facts.copy(palette = MaterialTheme.colorScheme)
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
    WtaSettingCard(onClick = { choose(type) }, modifier = modifier, contentPadding = PaddingValues(0.dp)) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(2f)) {
            drawContext.canvas.nativeCanvas.paintCard(card, size.width, size.height, facts) { null }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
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
                var picking by rememberSaveable(layer.id) { mutableStateOf(false) }
                val datePattern = android.text.format.DateFormat.getBestDateTimePattern(Strings.lang.locale, "yMMMd")
                val target = localDay(options.date).dayLabel(datePattern)
                ToolSecondary({ picking = true }, "${Strings.widgetTargetDate}  ·  $target",
                    Modifier.fillMaxWidth(), leadingIcon = Icons.Outlined.CalendarMonth)
                if (picking) WidgetDatePicker(options.date, { picking = false }) {
                    change(options.copy(date = it))
                    picking = false
                }
            }
            if (type == TemplateType.HABIT) WidgetHint(Strings.widgetHabitHint)
            if (type == TemplateType.HABIT || type == TemplateType.CALENDAR) {
                val weekdays = DateFormatSymbols.getInstance(Strings.lang.locale).weekdays
                Text(Strings.widgetWeekStart, style = MaterialTheme.typography.labelLarge)
                WtaTabRow(listOf(WtaTab(weekdays[Calendar.MONDAY]), WtaTab(weekdays[Calendar.SUNDAY])),
                    if (options.sundayFirst) 1 else 0, { change(options.copy(sundayFirst = it == 1)) },
                    Modifier.fillMaxWidth())
            }
            var choosingColor by rememberSaveable(layer.id) { mutableStateOf(false) }
            WtaChoiceRow(
                title = Strings.selectColor,
                value = if (options.color == -1) Strings.mediaUseTheme else "${Strings.selectColor} ${options.color + 1}",
                icon = Icons.Outlined.Palette,
                isExpanded = choosingColor,
                onClick = { choosingColor = !choosingColor }
            )
            AnimatedVisibility(choosingColor, enter = WtaExpandIn, exit = WtaShrinkOut) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    WtaChip(options.color == -1, { change(options.copy(color = -1)) }, Strings.mediaUseTheme)
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        templateAccents.indices.forEach { index ->
                            val active = options.color == index
                            val color = Color(options.copy(color = index).accent)
                            val label = "${Strings.selectColor} ${index + 1}"
                            Surface(onClick = { change(options.copy(color = index)) }, shape = CircleShape,
                                color = color, modifier = Modifier.size(48.dp).semantics { contentDescription = label; selected = active }) {
                                if (active) Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Outlined.Check, Strings.colorSelected,
                                        tint = com.webtoapp.ui.shared.controllerInk(color))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WidgetDatePicker(date: Int, dismiss: () -> Unit, confirm: (Int) -> Unit) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val locale = Strings.lang.locale
    val localized = remember(context, configuration, locale) {
        context.createConfigurationContext(Configuration(configuration).apply { setLocale(locale) })
    }
    val utc = remember { TimeZone.getTimeZone("UTC") }
    fun timestamp(day: Int): Long = localDay(day, utc).apply { set(Calendar.HOUR_OF_DAY, 0) }.timeInMillis
    CompositionLocalProvider(
        LocalContext provides localized,
        LocalResources provides localized.resources,
        LocalConfiguration provides localized.resources.configuration
    ) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = timestamp(date),
            initialDisplayMode = if (configuration.screenHeightDp < 540) DisplayMode.Input else DisplayMode.Picker
        )
        DatePickerDialog(
            onDismissRequest = dismiss,
            confirmButton = {
                Button(enabled = state.selectedDateMillis != null, onClick = {
                    state.selectedDateMillis?.let { millis ->
                        confirm(GregorianCalendar(utc).apply { timeInMillis = millis }.dateKey())
                    }
                }) { Text(Strings.confirm) }
            },
            dismissButton = { TextButton(onClick = dismiss) { Text(Strings.cancel) } }
        ) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Strings.today, Strings.tomorrow).forEachIndexed { offset, title ->
                        TextButton(onClick = {
                            val day = GregorianCalendar().apply { add(Calendar.DAY_OF_MONTH, offset) }
                            val time = timestamp(day.dateKey())
                            state.selectedDateMillis = time
                            state.displayedMonthMillis = time
                            state.displayMode = DisplayMode.Picker
                        }) { Text(title) }
                    }
                }
                DatePicker(state, title = null)
            }
        }
    }
}
