package com.webtoapp.ui.components

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import com.webtoapp.ui.design.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.window.DialogProperties
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.animation.CardCollapseTransition
import java.util.Calendar
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.webtoapp.core.autostart.AutoStartManager
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.AutoStartConfig

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AutoStartCard(
    config: AutoStartConfig?,
    onConfigChange: (AutoStartConfig?) -> Unit
) {
    val context = LocalContext.current

    var bootStartEnabled by remember(config) { mutableStateOf(config?.bootStartEnabled ?: false) }
    var scheduledStartEnabled by remember(config) { mutableStateOf(config?.scheduledStartEnabled ?: false) }
    var scheduledTime by remember(config) { mutableStateOf(config?.scheduledTime ?: "08:00") }
    var scheduledDays by remember(config) { mutableStateOf(config?.scheduledDays ?: listOf(1,2,3,4,5,6,7)) }
    var scheduledRepeat by remember(config) { mutableStateOf(config?.scheduledRepeat ?: true) }
    var bootDelay by remember(config) { mutableStateOf(config?.bootDelay ?: AutoStartManager.DEFAULT_BOOT_DELAY_MS) }

    var showTimePicker by rememberSaveable { mutableStateOf(false) }

    val dayNames = listOf(
        Strings.dayMon, Strings.dayTue, Strings.dayWed, Strings.dayThu,
        Strings.dayFri, Strings.daySat, Strings.daySun
    )

    var canScheduleExact by remember { mutableStateOf(true) }
    var ignoringBatteryOpt by remember { mutableStateOf(true) }

    val manager = remember(context) { AutoStartManager(context) }
    var resumedAt by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val trigger = remember(scheduledStartEnabled, scheduledTime, scheduledDays, resumedAt) {
        if (scheduledStartEnabled && scheduledDays.isNotEmpty()) {
            manager.calculateNextTriggerTime(scheduledTime, scheduledDays)
        } else null
    }
    val oemAutoStartIntent = remember(manager) { manager.getOemAutoStartIntent() }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, manager) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                resumedAt = System.currentTimeMillis()
                canScheduleExact = manager.canScheduleExactAlarms()
                ignoringBatteryOpt = manager.isIgnoringBatteryOptimizations()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun openSettings(vararg intents: Intent) {
        for (intent in intents) {
            try {
                context.startActivity(intent)
                return
            } catch (error: android.content.ActivityNotFoundException) {
                continue
            } catch (error: SecurityException) {
                continue
            }
        }
        android.widget.Toast.makeText(context, Strings.hostPermissionSettingsUnavailable, android.widget.Toast.LENGTH_SHORT).show()
    }

    var previous by remember { mutableStateOf<AutoStartConfig?>(null) }

    fun updateConfig() {
        if (!bootStartEnabled && !scheduledStartEnabled) {
            if (config != null) previous = config
            onConfigChange(null)
        } else {
            onConfigChange(AutoStartConfig(
                bootStartEnabled = bootStartEnabled,
                scheduledStartEnabled = scheduledStartEnabled,
                scheduledTime = scheduledTime,
                scheduledDays = scheduledDays,
                scheduledRepeat = scheduledRepeat,
                bootDelay = bootDelay
            ))
        }
    }

    val isEnabled = bootStartEnabled || scheduledStartEnabled

    WtaSettingCard {
        WtaToggleRow(
            icon = Icons.Outlined.RocketLaunch,
            title = Strings.autoStartSettings,
            checked = isEnabled,
            onCheckedChange = { checked ->
                if (checked) {
                    if (previous != null) {
                        onConfigChange(previous)
                        return@WtaToggleRow
                    }
                    bootStartEnabled = true
                } else {
                    bootStartEnabled = false
                    scheduledStartEnabled = false
                }
                updateConfig()
            }
        )

        AnimatedVisibility(
            visible = wtaSettingChildrenVisible(Strings.autoStartSettings, isEnabled),
            enter = CardExpandTransition, exit = CardCollapseTransition
        ) {
            Column(
                Modifier.padding(horizontal = WtaSpacing.RowHorizontal).padding(bottom = WtaSpacing.Small),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
            ) {
                WtaOptionGrid(listOf(
                    WtaOption(Strings.bootAutoStart, bootStartEnabled, Icons.Outlined.PowerSettingsNew, enabled = isEnabled) {
                        bootStartEnabled = it
                        updateConfig()
                    },
                    WtaOption(Strings.scheduledAutoStart, scheduledStartEnabled, Icons.Outlined.Schedule, enabled = isEnabled) {
                        scheduledStartEnabled = it
                        updateConfig()
                    }
                ), 2)
                AnimatedVisibility(
                    visible = wtaSettingChildrenVisible(Strings.bootAutoStart, bootStartEnabled),
                    enter = CardExpandTransition, exit = CardCollapseTransition
                ) {
                    val minSeconds = AutoStartManager.MIN_BOOT_DELAY_MS / 1000f
                    val maxSeconds = AutoStartManager.MAX_BOOT_DELAY_MS / 1000f
                    Row(
                        modifier = Modifier.fillMaxWidth().wtaSettingAnchor(Strings.bootDelay),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                    ) {
                        Text(Strings.bootDelay, Modifier.widthIn(max = 110.dp), style = MaterialTheme.typography.labelLarge)
                        Slider(
                            value = (bootDelay / 1000f).coerceIn(minSeconds, maxSeconds),
                            onValueChange = { bootDelay = it.roundToInt() * 1000L },
                            onValueChangeFinished = { updateConfig() },
                            enabled = bootStartEnabled, modifier = Modifier.weight(1f),
                            valueRange = minSeconds..maxSeconds
                        )
                        Text((bootDelay / 1000).toString() + " " + Strings.seconds, style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary)
                    }
                }
                AnimatedVisibility(
                    visible = wtaSettingChildrenVisible(Strings.scheduledAutoStart, scheduledStartEnabled),
                    enter = CardExpandTransition, exit = CardCollapseTransition
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val colors = MaterialTheme.colorScheme
                        Surface(
                            onClick = { showTimePicker = true }, enabled = scheduledStartEnabled,
                            shape = RoundedCornerShape(WtaRadius.Control), color = colors.surfaceContainerLow,
                            modifier = Modifier.wtaSettingAnchor(Strings.launchTime).fillMaxWidth()
                        ) {
                            Row(
                                Modifier.padding(WtaSpacing.ContentGap), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                            ) {
                                Surface(shape = MaterialTheme.shapes.medium, color = colors.primaryContainer) {
                                    Icon(Icons.Outlined.Alarm, null, Modifier.padding(10.dp).size(23.dp), tint = colors.onPrimaryContainer)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(Strings.launchTime, style = MaterialTheme.typography.titleSmall)
                                    if (trigger != null) {
                                        val today = Calendar.getInstance()
                                        val tomorrow = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
                                        fun matchesDay(day: Calendar) = day[Calendar.YEAR] == trigger[Calendar.YEAR] &&
                                            day[Calendar.DAY_OF_YEAR] == trigger[Calendar.DAY_OF_YEAR]
                                        val date = when {
                                            matchesDay(today) -> Strings.today
                                            matchesDay(tomorrow) -> Strings.tomorrow
                                            else -> android.text.format.DateFormat.getDateFormat(context).format(trigger.time)
                                        }
                                        Text(Strings.nextLaunchTime + " · " + date, style = MaterialTheme.typography.bodySmall,
                                            color = colors.onSurfaceVariant)
                                    }
                                }
                                Text(scheduledTime, style = MaterialTheme.typography.headlineMedium, color = colors.primary)
                                Icon(Icons.Outlined.Edit, null, Modifier.size(16.dp), tint = colors.onSurfaceVariant)
                            }
                        }
                        val sets = listOf((1..7).toList(), (1..5).toList(), listOf(6, 7))
                        val labels = listOf(Strings.editorAllDays, Strings.editorWorkdays, Strings.editorWeekend)
                        WtaLabeledChoices(
                            title = Strings.launchDate, labels = labels,
                            selected = sets.indexOfFirst { it.toSet() == scheduledDays.toSet() },
                            enabled = scheduledStartEnabled
                        ) {
                            scheduledDays = sets[it]
                            updateConfig()
                        }
                        WeekdaySelection(dayNames, scheduledDays, scheduledStartEnabled) { day ->
                            scheduledDays = if (day in scheduledDays) scheduledDays - day else (scheduledDays + day).sorted()
                            updateConfig()
                        }
                        if (scheduledDays.isEmpty()) {
                            Text(Strings.editorPickDay, color = colors.error, style = MaterialTheme.typography.bodySmall)
                        }
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).wtaSettingAnchor(Strings.scheduledRepeat)
                                .toggleable(scheduledRepeat, scheduledStartEnabled, Role.Switch, onValueChange = hapticChange {
                                    scheduledRepeat = it
                                    updateConfig()
                                }),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(Strings.scheduledRepeat, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = scheduledRepeat, onCheckedChange = null, enabled = scheduledStartEnabled)
                        }
                    }
                }

                if (isEnabled) FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End)
                ) {
                    val packageUri = Uri.parse("package:${context.packageName}")
                    if (oemAutoStartIntent != null) {
                        TextButton(onClick = {
                            openSettings(oemAutoStartIntent, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri))
                        }) { Text(Strings.autoStartSettings) }
                    }
                    if (scheduledStartEnabled && !canScheduleExact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        TextButton(onClick = {
                            openSettings(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri))
                        }) { Text(Strings.exactAlarmSettings) }
                    }
                    if (!ignoringBatteryOpt) {
                        TextButton(onClick = {
                            openSettings(
                                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri),
                                Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
                            )
                        }) { Text(Strings.batteryOptimizationSettings) }
                    }
                }
            }
        }
    }

    if (showTimePicker) {
        TimePickerDialog(
            initialTime = scheduledTime,
            onDismiss = { showTimePicker = false },
            onConfirm = { time ->
                scheduledTime = time
                updateConfig()
                showTimePicker = false
            }
        )
    }
}

@Composable
private fun WeekdaySelection(names: List<String>, selected: List<Int>, enabled: Boolean, change: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val scale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val count = if (maxWidth >= 282.dp * scale && names.all { it.length <= 3 }) 7 else if (scale > 1.5f) 2 else 4
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            names.indices.toList().chunked(count).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { index ->
                        val active = index + 1 in selected
                        Surface(
                            checked = active,
                            onCheckedChange = hapticChange { change(index + 1) },
                            shape = CircleShape,
                            enabled = enabled,
                            color = if (active) colors.primaryContainer else androidx.compose.ui.graphics.Color.Transparent,
                            contentColor = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(Modifier.heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
                                Text(names[index], style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                    repeat(count - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePickerDialog(
    initialTime: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val parts = initialTime.split(":")
    val initialHour = parts.getOrNull(0)?.toIntOrNull() ?: 8
    val initialMinute = parts.getOrNull(1)?.toIntOrNull() ?: 0

    val timePickerState = rememberTimePickerState(
        initialHour = initialHour.coerceIn(0, 23),
        initialMinute = initialMinute.coerceIn(0, 59),
        is24Hour = true
    )

    val area = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
    val narrow = with(LocalDensity.current) { area.width < 336.dp.roundToPx() }
    val compact = with(LocalDensity.current) { area.height < 580.dp.roundToPx() }
    var keyboard by rememberSaveable { mutableStateOf(compact) }
    val useInput = narrow || keyboard
    val colors = MaterialTheme.colorScheme
    WtaWindowDialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false), composeEntrance = true) {
        Surface(
            modifier = Modifier.imePadding().padding(12.dp).widthIn(max = 380.dp).fillMaxWidth().wtaEntrance(),
            shape = MaterialTheme.shapes.extraLarge,
            color = WtaDefaults.floatingContainer
        ) {
            Column(
                Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(Strings.selectLaunchTime, Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                    style = MaterialTheme.typography.titleLarge)
                val pickerColors = TimePickerDefaults.colors(
                    clockDialColor = colors.surfaceContainerLow,
                    selectorColor = colors.primary,
                    timeSelectorSelectedContainerColor = colors.primaryContainer,
                    timeSelectorSelectedContentColor = colors.onPrimaryContainer,
                    timeSelectorUnselectedContainerColor = colors.surfaceContainerLow,
                    timeSelectorUnselectedContentColor = colors.onSurface
                )
                val context = LocalContext.current
                val configuration = LocalConfiguration.current
                val pickerLocale = Strings.lang.locale
                val localized = remember(context, configuration, pickerLocale) {
                    context.createConfigurationContext(android.content.res.Configuration(configuration).apply {
                        setLocale(pickerLocale)
                    })
                }
                Column(
                    Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CompositionLocalProvider(
                        LocalContext provides localized,
                        LocalConfiguration provides localized.resources.configuration,
                        LocalResources provides localized.resources
                    ) {
                        if (useInput) {
                            TimeInput(state = timePickerState, colors = pickerColors)
                        } else {
                            TimePicker(state = timePickerState, colors = pickerColors, layoutType = TimePickerLayoutType.Vertical)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (!narrow) {
                        IconToggleButton(checked = keyboard, onCheckedChange = { keyboard = it }) {
                            WtaChangingIcon(if (keyboard) Icons.Outlined.Schedule else Icons.Outlined.Keyboard,
                                if (keyboard) Strings.selectLaunchTime else Strings.controllerKeyboard)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text(Strings.btnCancel) }
                    Spacer(Modifier.width(6.dp))
                    Button(onClick = {
                        val hour = timePickerState.hour.toString().padStart(2, '0')
                        val minute = timePickerState.minute.toString().padStart(2, '0')
                        onConfirm("$hour:$minute")
                    }) { Text(Strings.btnOk) }
                }
            }
        }
    }
}
