package com.webtoapp.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.stats.*
import com.webtoapp.data.dao.WebAppSummary
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions
import java.text.SimpleDateFormat
import java.util.Date
import java.util.TimeZone

@Composable
internal fun UsageStatsPanel(
    apps: List<WebAppSummary>, stats: List<AppUsageStats>, now: Long,
    query: String, clear: (Long) -> Unit
) {
    val zone = TimeZone.getDefault()
    val days = remember(now, zone.id) { usageWeek(now, zone) }
    var period by rememberSaveable { mutableStateOf(UsagePeriod.ALL) }
    var day by rememberSaveable { mutableStateOf<Int?>(null) }
    var sort by rememberSaveable { mutableStateOf(UsageSort.LAUNCHES) }
    var byTime by rememberSaveable { mutableStateOf(false) }
    var detail by rememberSaveable { mutableStateOf<Long?>(null) }
    val chosen = day?.takeIf { key -> days.any { it.key == key } }
    val report = remember(apps, stats, days, period, chosen) { usageReport(apps, stats, days, period, chosen) }
    val sorted = remember(report, query, sort) {
        val order = when (sort) {
            UsageSort.LAUNCHES -> compareByDescending<UsageRow> { it.value.launches }.thenByDescending { it.value.durationMs }
            UsageSort.TIME -> compareByDescending<UsageRow> { it.value.durationMs }.thenByDescending { it.value.launches }
            UsageSort.RECENT -> compareByDescending<UsageRow> { it.value.lastUsedAt }
        }
        report.rows.sortedWith(order.thenBy { it.app.id }).withIndex().filter { it.value.app.matchesStats(query) }
    }
    val format = rememberStatsFormatter()
    val motion = MaterialTheme.motionScheme
    val fade = motion.fastEffectsSpec<Float>()
    val placement = motion.defaultSpatialSpec<androidx.compose.ui.unit.IntOffset>()
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = WtaSpacing.ScreenHorizontal, vertical = WtaSpacing.Small),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.CardGap)
    ) {
        if (query.isBlank()) item("overview") {
            WtaCard(Modifier.fillMaxWidth()) {
                WtaSegmentedRow(
                    listOf(Strings.usageAll, Strings.usageWeek, Strings.today),
                    if (chosen == null) period.ordinal else -1,
                    onSelect = { day = null; period = UsagePeriod.entries[it] }
                )
                Spacer(Modifier.height(WtaSpacing.Large))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
                    SummaryNumber(Strings.usageOpens, report.launches.toString(), Icons.Outlined.TouchApp, Modifier.weight(1f))
                    SummaryNumber(Strings.usageTime, format.duration(report.duration), Icons.Outlined.Timer, Modifier.weight(1f))
                }
                Spacer(Modifier.height(WtaSpacing.Medium))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
                    Text("${Strings.statsActiveApps}  ${report.rows.size}", Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val average = if (report.launches > 0) format.duration(report.duration / report.launches) else "—"
                    Text("${Strings.statsAvgSession}  $average", Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(WtaSpacing.Large))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = WtaAlpha.Divider))
                if (period == UsagePeriod.ALL && chosen == null && stats.isNotEmpty() && stats.all { it.daily.isNullOrEmpty() } && LocalShowDescriptions.current) {
                    Text(Strings.usageScope, Modifier.padding(top = WtaSpacing.Medium), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else UsageTrend(report.trend, days, byTime, chosen ?: days.last().key.takeIf { period == UsagePeriod.TODAY },
                    onSwitch = { byTime = !byTime }, onPick = { key ->
                        if (chosen == key || (chosen == null && period == UsagePeriod.TODAY && key == days.last().key)) {
                            day = null
                            if (period == UsagePeriod.TODAY) period = UsagePeriod.WEEK
                        } else if (key == days.last().key) {
                            day = null
                            period = UsagePeriod.TODAY
                        } else day = key
                    })
            }
        }
        if (sorted.isNotEmpty()) {
            item("rank") {
                WtaSettingCard {
                    WtaSettingRow(Strings.statsRankings, icon = Icons.Outlined.Leaderboard) {
                        WtaBadge(sorted.size.toString())
                    }
                    WtaSegmentedRow(listOf(Strings.statsSortLaunches, Strings.statsSortTime, Strings.statsSortRecent),
                        sort.ordinal, { sort = UsageSort.entries[it] },
                        Modifier.padding(horizontal = WtaSpacing.Medium).padding(bottom = WtaSpacing.Medium))
                }
            }
            itemsIndexed(sorted, key = { _, item -> item.value.app.id }) { _, item ->
                val row = item.value
                val value = row.value
                val main = when (sort) {
                    UsageSort.LAUNCHES -> "${value.launches} ${Strings.statsLaunches}"
                    UsageSort.TIME -> format.duration(value.durationMs)
                    UsageSort.RECENT -> StatsFormat.formatRelative(value.lastUsedAt)
                }
                val secondary = when (sort) {
                    UsageSort.LAUNCHES -> "${format.duration(value.durationMs)} · ${StatsFormat.formatRelative(value.lastUsedAt)}"
                    UsageSort.TIME -> "${value.launches} ${Strings.statsLaunches} · ${StatsFormat.formatRelative(value.lastUsedAt)}"
                    UsageSort.RECENT -> "${value.launches} ${Strings.statsLaunches} · ${format.duration(value.durationMs)}"
                }
                WtaCard(onClick = { detail = row.app.id }, modifier = Modifier.fillMaxWidth().animateItem(fade, placement, fade),
                    contentPadding = PaddingValues(horizontal = WtaSpacing.Medium, vertical = WtaSpacing.RowVertical)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text((item.index + 1).toString(), Modifier.widthIn(min = 22.dp), style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary)
                        StatsIcon(row.app)
                        Spacer(Modifier.width(WtaSpacing.IconTextGap))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                                Text(row.app.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(main, Modifier.widthIn(max = 124.dp), style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.End)
                            }
                            Text(secondary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (sort != UsageSort.RECENT) {
                                val amount = if (sort == UsageSort.TIME) value.durationMs else value.launches.toLong()
                                val total = if (sort == UsageSort.TIME) report.duration else report.launches.toLong()
                                val part by animateFloatAsState(amount.toFloat() / total.coerceAtLeast(1), motion.defaultEffectsSpec(),
                                    label = "usageShare")
                                Spacer(Modifier.height(WtaSpacing.Small))
                                Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                                    Box(Modifier.fillMaxHeight().fillMaxWidth(part.coerceIn(0f, 1f)).clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary))
                                }
                            }
                        }
                    }
                }
            }
        } else {
            item("empty") {
                StatsEmpty(if (query.isBlank()) Strings.statsNoData else Strings.statsNoMatch,
                    if (query.isNotBlank()) null else if (stats.isEmpty()) Strings.usageEmpty else Strings.usageScope)
            }
        }
    }
    report.rows.firstOrNull { it.app.id == detail }?.let { row ->
        val selectedDate = chosen?.let { key -> days.firstOrNull { it.key == key } }
        val range = when {
            selectedDate != null -> java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM, Strings.lang.locale)
                .format(Date(selectedDate.start))
            period == UsagePeriod.ALL -> Strings.usageAll
            period == UsagePeriod.TODAY -> Strings.today
            else -> Strings.usageWeek
        }
        UsageDetails(row, report, range, period == UsagePeriod.ALL && chosen == null, { detail = null }, { detail = null; clear(row.app.id) })
    }
}

@Composable
private fun SummaryNumber(label: String, value: String, icon: ImageVector, modifier: Modifier) {
    val motion = MaterialTheme.motionScheme
    Column(modifier, verticalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)) {
            Icon(icon, null, Modifier.size(WtaSize.IconSmall), tint = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AnimatedContent(value, transitionSpec = { fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) },
            label = "usageValue") {
            Text(it, style = if (it.length > 8) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun UsageTrend(
    trend: List<UsageDay>, days: List<LocalDay>, byTime: Boolean, selected: Int?,
    onSwitch: () -> Unit, onPick: (Int) -> Unit
) {
    val format = rememberStatsFormatter()
    val labels = remember(days, Strings.lang) {
        val date = SimpleDateFormat("EEE", Strings.lang.locale)
        val short = SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(Strings.lang.locale, "Md"), Strings.lang.locale)
        days.map { date.format(Date(it.start)) to short.format(Date(it.start)) }
    }
    val metric = if (byTime) Strings.usageTime else Strings.usageOpens
    val amounts = trend.map { if (byTime) it.durationMs else it.launches.toLong() }
    val max = amounts.max().coerceAtLeast(1L)
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val index = trend.indexOfFirst { it.date == selected }
        val total = if (byTime) format.duration(amounts.sum()) else "${amounts.sum()} ${Strings.statsLaunches}"
        Text(if (index < 0) "${Strings.usageTrend} · $total" else labels[index].second, Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall)
        TextButton(onSwitch, contentPadding = PaddingValues(horizontal = WtaSpacing.Tiny)) {
            Text(metric)
            Spacer(Modifier.width(WtaSpacing.Tiny))
            Icon(Icons.Outlined.SwapVert, null, Modifier.size(WtaSize.IconSmall))
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)) {
        trend.forEachIndexed { index, day ->
            val picked = day.date == selected
            val measure = amounts[index]
            val value = if (byTime) format.duration(measure) else measure.toString()
            val ratio by animateFloatAsState((measure.toFloat() / max).coerceAtLeast(if (measure > 0) .06f else 0f),
                MaterialTheme.motionScheme.defaultSpatialSpec(), label = "dayBar")
            Column(
                Modifier.weight(1f).clip(MaterialTheme.shapes.small)
                    .background(if (picked) colors.primaryContainer else colors.surfaceContainerLow)
                    .border(colors.choiceBorder(picked), MaterialTheme.shapes.small)
                    .clickable { onPick(day.date) }
                    .semantics {
                        this.selected = picked
                        contentDescription = "${labels[index].second}, $metric, $value"
                    }
                    .padding(vertical = WtaSpacing.Tiny),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(Modifier.height(60.dp).width(16.dp), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(colors.outlineVariant))
                    Box(Modifier.fillMaxWidth().fillMaxHeight(ratio.coerceIn(0f, 1f)).clip(CircleShape)
                        .background(if (picked || (selected == null && index == 6)) colors.primary else colors.secondary))
                }
                Spacer(Modifier.height(WtaSpacing.Tiny))
                Text(if (index == 6) Strings.today else labels[index].first, style = MaterialTheme.typography.labelSmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (picked) colors.onPrimaryContainer else colors.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UsageDetails(row: UsageRow, report: UsageReport, range: String, lifetime: Boolean, dismiss: () -> Unit, clear: () -> Unit) {
    val format = rememberStatsFormatter()
    val stats = row.value
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = WtaSpacing.Large)
            .padding(bottom = WtaSpacing.Large), verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
            WtaSettingRow(title = row.app.name, subtitle = row.app.url, contentPadding = PaddingValues(0.dp),
                iconContent = { StatsIcon(row.app) }, showIconPlate = false)
            Text(range, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            StatsValue(Strings.usageOpens, "${stats.launches} · ${format.share(stats.launches.toLong(), report.launches.toLong())}")
            StatsValue(Strings.usageTime, "${format.duration(stats.durationMs)} · ${format.share(stats.durationMs, report.duration)}")
            StatsValue(Strings.statsAvgSession, if (stats.launches > 0) format.duration(stats.durationMs / stats.launches) else "—")
            StatsValue(Strings.statsSortRecent, format.timestamp(stats.lastUsedAt))
            HorizontalDivider()
            StatsValue(Strings.usageLast, format.duration(row.stats.lastSessionDurationMs))
            if (!lifetime) {
                StatsValue(Strings.statsTotalLaunches, row.stats.launchCount.toString())
                StatsValue(Strings.statsTotalUsage, format.duration(row.stats.totalUsageMs))
            }
            TextButton(clear) {
                Icon(Icons.Outlined.DeleteOutline, null, tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(WtaSpacing.Small))
                Text(Strings.usageClearOne, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
