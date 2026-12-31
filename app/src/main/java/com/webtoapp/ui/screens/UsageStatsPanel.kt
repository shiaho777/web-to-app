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
                if (period == UsagePeriod.ALL && chosen == null && stats.isNotEmpty() && stats.all { it.daily.isNullOrEmpty() } && LocalShowDescriptions.current) {
                    Text(Strings.usageScope, style = MaterialTheme.typography.bodySmall,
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
                                ToolReading(main, Modifier.widthIn(max = 124.dp), style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary)
                            }
                            Text(secondary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (sort != UsageSort.RECENT) {
                                val amount = if (sort == UsageSort.TIME) value.durationMs else value.launches.toLong()
                                val total = if (sort == UsageSort.TIME) report.duration else report.launches.toLong()
                                val share = amount.toFloat() / total.coerceAtLeast(1)
                                val part = if (progressMotionEnabled()) animateFloatAsState(
                                    share, motion.defaultEffectsSpec(), label = "usageShare"
                                ).value else share
                                Spacer(Modifier.height(WtaSpacing.Small))
                                Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape)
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
    Column(modifier, verticalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)) {
            Icon(icon, null, Modifier.size(WtaSize.IconSmall), tint = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        ToolReading(
            value, style = if (value.length > 8) MaterialTheme.typography.titleLargeEmphasized
                else MaterialTheme.typography.headlineMediumEmphasized
        )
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
    val colors = MaterialTheme.colorScheme
    var preview by remember(days) { mutableStateOf<Int?>(null) }
    val selectedIndex = trend.indexOfFirst { it.date == selected }
    val shown = preview ?: selectedIndex
    val amount = amounts.getOrNull(shown) ?: amounts.sum()
    val value = if (byTime) format.duration(amount) else "$amount ${Strings.statsLaunches}"
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(labels.getOrNull(shown)?.second ?: Strings.usageTrend, style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                color = colors.primary)
        }
        ToolSecondary(onSwitch, metric, leadingIcon = Icons.Outlined.SwapVert, size = WtaButtonSize.Small)
    }
    Spacer(Modifier.height(8.dp))
    StatsChart(
        points = amounts.mapIndexed { index, measure ->
            val label = if (byTime) format.duration(measure) else measure.toString()
            StatsPoint(measure, if (index == amounts.lastIndex) Strings.today else labels[index].first,
                "${labels[index].second}, $metric, $label",
                if (index == amounts.lastIndex) colors.primary else colors.primary.copy(alpha = .58f))
        },
        selection = selectedIndex,
        onPick = { onPick(trend[it].date) },
        onPreview = { preview = it }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UsageDetails(row: UsageRow, report: UsageReport, range: String, lifetime: Boolean, dismiss: () -> Unit, clear: () -> Unit) {
    val format = rememberStatsFormatter()
    val stats = row.value
    HostModalSheet(onDismiss = dismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = WtaSpacing.Large)
            .padding(bottom = WtaSpacing.Large), verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
            WtaSettingRow(title = row.app.name, subtitle = row.app.url, contentPadding = PaddingValues(0.dp),
                iconContent = { StatsIcon(row.app) }, showIconPlate = false)
            Text(range, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            StatsValue(Strings.usageOpens, "${stats.launches} · ${format.share(stats.launches.toLong(), report.launches.toLong())}")
            StatsValue(Strings.usageTime, "${format.duration(stats.durationMs)} · ${format.share(stats.durationMs, report.duration)}")
            StatsValue(Strings.statsAvgSession, if (stats.launches > 0) format.duration(stats.durationMs / stats.launches) else "—")
            StatsValue(Strings.statsSortRecent, format.timestamp(stats.lastUsedAt))
            WtaSectionDivider()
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
