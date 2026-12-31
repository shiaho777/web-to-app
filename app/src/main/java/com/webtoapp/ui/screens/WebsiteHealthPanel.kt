package com.webtoapp.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.stats.AppHealthRecord
import com.webtoapp.core.stats.HealthSite
import com.webtoapp.core.stats.HealthStatus
import com.webtoapp.core.stats.projectHealth
import com.webtoapp.data.model.AppType
import com.webtoapp.core.stats.StatsFormat
import com.webtoapp.data.dao.WebAppSummary
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions
import java.util.concurrent.TimeUnit

private val HealthStatus.label get() = when (this) {
    HealthStatus.ONLINE -> Strings.healthOnline
    HealthStatus.SLOW -> Strings.healthSlow
    HealthStatus.PARTIAL -> Strings.healthPartial
    HealthStatus.OFFLINE -> Strings.healthOffline
    HealthStatus.UNKNOWN -> Strings.healthUnknown
}

private fun HealthStatus.tint(colors: WtaSemanticPalette) = when (this) {
    HealthStatus.ONLINE -> colors.success
    HealthStatus.SLOW, HealthStatus.PARTIAL -> colors.warning
    HealthStatus.OFFLINE -> colors.error
    HealthStatus.UNKNOWN -> colors.neutral
}

private val statusOrder = listOf(HealthStatus.OFFLINE, HealthStatus.SLOW, HealthStatus.UNKNOWN, HealthStatus.ONLINE)

@Composable
internal fun WebsiteHealthPanel(
    apps: List<WebAppSummary>, sites: List<HealthSite>, now: Long, query: String,
    progress: CheckProgress?, model: StatsModel
) {
    var filter by rememberSaveable { mutableStateOf<HealthStatus?>(null) }
    var detailApp by rememberSaveable { mutableStateOf<Long?>(null) }
    var detailSite by rememberSaveable { mutableStateOf("") }
    val groups = remember(sites) { sites.groupBy { it.key.appId } }
    val filtered = remember(groups, apps, filter, query) {
        val term = query.trim()
        apps.mapNotNull { app ->
            val group = groups[app.id] ?: return@mapNotNull null
            val matches = group.filter { site ->
                (filter == null || site.status == filter) &&
                    (app.name.contains(term, true) || site.target.name.contains(term, true) || site.target.url.contains(term, true))
            }
            if (matches.isEmpty()) null else app to matches
        }.sortedWith(compareBy<Pair<WebAppSummary, List<HealthSite>>> { (_, matches) ->
            matches.minOf { statusOrder.indexOf(it.status) }
        }.thenBy { it.first.name.lowercase() })
    }
    val motion = MaterialTheme.motionScheme
    val fade = motion.fastEffectsSpec<Float>()
    val placement = motion.defaultSpatialSpec<androidx.compose.ui.unit.IntOffset>()
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = WtaSpacing.ScreenHorizontal, vertical = WtaSpacing.Small),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.CardGap)
    ) {
        item("status") {
            WtaCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(Strings.usageRequests, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold)
                    ToolSecondary({ model.check(sites) }, if (progress == null) Strings.usageCheckAll else Strings.usageChecking,
                        enabled = sites.isNotEmpty() && progress == null,
                        leadingIcon = Icons.Outlined.Refresh)
                }
                Spacer(Modifier.height(WtaSpacing.Medium))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)) {
                    val colors = WtaColors.semantic
                    for (status in listOf(HealthStatus.ONLINE, HealthStatus.SLOW, HealthStatus.OFFLINE, HealthStatus.UNKNOWN)) {
                        val active = filter == status
                        val count = sites.count { it.status == status }
                        val palette = MaterialTheme.colorScheme
                        val background by animateColorAsState(
                            if (active) palette.primary else palette.surfaceContainerLow,
                            motion.fastEffectsSpec(), label = "healthFilter"
                        )
                        Surface(selected = active, onClick = { filter = if (active) null else status },
                            modifier = Modifier.weight(1f), shape = MaterialTheme.shapes.large,
                            color = background, contentColor = if (active) palette.onPrimary else palette.onSurfaceVariant) {
                            Column(Modifier.padding(vertical = WtaSpacing.Medium), horizontalAlignment = Alignment.CenterHorizontally) {
                                ToolReading(count.toString(), style = MaterialTheme.typography.titleLargeEmphasized,
                                    color = if (active) palette.onPrimary else status.tint(colors))
                                Text(status.label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
                if (progress != null) {
                    val done = progress.total - progress.pending.size
                    Spacer(Modifier.height(WtaSpacing.Medium))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
                        LinearProgressIndicator({ done.toFloat() / progress.total }, Modifier.weight(1f))
                        Text("$done / ${progress.total}", style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (LocalShowDescriptions.current) {
                    Spacer(Modifier.height(WtaSpacing.Medium))
                    Text(Strings.usageSitesHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (filtered.isEmpty()) item("empty") {
            StatsEmpty(if (sites.isEmpty()) Strings.usageNoSites else Strings.statsNoMatch)
        }
        items(filtered, key = { it.first.id }) { (app, matches) ->
            val group = groups.getValue(app.id)
            val multi = app.appType == AppType.MULTI_WEB
            var expanded by rememberSaveable(filter, query) { mutableStateOf(filter != null || query.isNotBlank()) }
            WtaCard(Modifier.fillMaxWidth().animateItem(fade, placement, fade), contentPadding = PaddingValues(0.dp)) {
                if (multi) {
                    val status = group.projectHealth()
                    val counts = group.groupingBy { it.status }.eachCount()
                    val summary = statusOrder.asReversed().mapNotNull { state ->
                        counts[state]?.let { "${state.label} $it" }
                    }.joinToString(" · ")
                    WtaSettingRow(
                        title = app.name,
                        subtitle = summary,
                        iconContent = { StatsIcon(app) }, showIconPlate = false,
                        onClick = { expanded = !expanded }
                    ) {
                        Icon(Icons.Outlined.ExpandMore,
                            if (expanded) Strings.collapse else Strings.expand, Modifier.disclosureRotation(expanded), tint = status.tint(WtaColors.semantic))
                        CheckButton(group, progress, model)
                    }
                }
                AnimatedVisibility(!multi || expanded, enter = WtaExpandIn, exit = WtaShrinkOut) {
                    Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)) {
                        for (site in matches) {
                            SiteRow(app, site, multi, progress, model) {
                                detailApp = app.id
                                detailSite = site.key.siteId
                            }
                        }
                    }
                }
            }
        }
    }
    val app = apps.firstOrNull { it.id == detailApp }
    val selected = groups[detailApp]?.firstOrNull { it.key.siteId == detailSite }
    if (app != null && selected != null) {
        HealthHistory(app, selected, model, now, progress, dismiss = { detailApp = null })
    }
}

@Composable
private fun CheckButton(sites: List<HealthSite>, progress: CheckProgress?, model: StatsModel) {
    if (progress != null && sites.any { it.key in progress.pending }) {
        Box(Modifier.size(WtaSize.TouchTarget), contentAlignment = Alignment.Center) {
            WtaLoadingIndicator(size = WtaSize.IconSmall)
        }
    } else ToolIconButton({ model.check(sites) }, Icons.Outlined.Refresh, Strings.healthCheckNow, enabled = progress == null)
}

@Composable
private fun SiteRow(
    app: WebAppSummary, site: HealthSite, nested: Boolean, progress: CheckProgress?, model: StatsModel, open: () -> Unit
) {
    val format = rememberStatsFormatter()
    Column(if (nested) Modifier.padding(start = WtaSpacing.Medium) else Modifier) {
        WtaSettingRow(
            title = site.target.name,
            subtitle = site.target.url,
            subtitleMaxLines = 1,
            iconContent = if (nested) null else { { StatsIcon(app) } }, showIconPlate = false,
            onClick = open
        ) {
            Text(site.status.label, style = MaterialTheme.typography.labelLarge, color = site.status.tint(WtaColors.semantic))
            CheckButton(listOf(site), progress, model)
        }
        site.record?.let { latest ->
            if (!nested) WtaSectionDivider()
            Row(Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.Small),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                Text(healthSample(latest, format), Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelMedium)
                Text(StatsFormat.formatRelative(latest.checkedAt), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun healthSample(sample: AppHealthRecord, format: StatsFormatter): String = buildList {
    if (sample.httpStatusCode > 0) add("HTTP ${sample.httpStatusCode}")
    if (sample.responseTimeMs >= 0) add(format.latency(sample.responseTimeMs))
    if (isEmpty() || !sample.errorMessage.isNullOrBlank()) add(when (sample.errorMessage) {
        "timeout" -> Strings.failoverTriggerTimeout
        "dns", "UnknownHostException" -> Strings.healthDns
        "connect", "ConnectException" -> Strings.healthConnection
        "ca_config" -> Strings.healthCaConfig
        "certificate" -> Strings.healthCertificate
        "hostname", "SSLPeerUnverifiedException" -> Strings.healthHostname
        "tls", "SSLHandshakeException", "SSLException" -> Strings.healthTls
        else -> if (sample.status == HealthStatus.OFFLINE) Strings.failoverTriggerNetworkError else sample.status.label
    })
}.joinToString(" · ")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HealthHistory(
    app: WebAppSummary, site: HealthSite, model: StatsModel, now: Long, progress: CheckProgress?, dismiss: () -> Unit
) {
    val start = now - TimeUnit.DAYS.toMillis(7)
    val records by remember(site.key, start) { model.history(site.key, start) }.collectAsStateWithLifecycle(initialValue = null)
    val history = remember(records, site.target.url) { records.orEmpty().filter { it.url == site.target.url }.asReversed() }
    val format = rememberStatsFormatter()
    val recent = history.takeWhile { it.checkedAt > now - TimeUnit.HOURS.toMillis(24) }
    val ok = recent.count { it.status == HealthStatus.ONLINE || it.status == HealthStatus.SLOW }
    var filter by rememberSaveable(site.target.url) { mutableStateOf<HealthStatus?>(null) }
    val available = remember(history) { history.groupingBy { it.status }.eachCount() }
    val active = filter?.takeIf { it in available }
    val visible = remember(history, active) {
        if (active == null) history else history.filter { it.status == active }
    }
    val scroll = rememberLazyListState()
    HostModalSheet(onDismiss = dismiss) {
        LazyColumn(
            Modifier.fillMaxWidth(),
            state = scroll,
            contentPadding = PaddingValues(horizontal = WtaSpacing.Large)
        ) {
            item {
                Column(Modifier.fillMaxWidth().padding(bottom = WtaSpacing.Medium),
                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
                    WtaSettingRow(site.target.name, subtitle = site.target.url, iconContent = { StatsIcon(app) }, showIconPlate = false,
                        contentPadding = PaddingValues(0.dp))
                    if (history.isNotEmpty()) {
                        val success = if (recent.isEmpty()) "—" else "${format.share(ok.toLong(), recent.size.toLong())} · $ok / ${recent.size}"
                        StatsValue(Strings.usageSuccess24, success)
                        StatsValue(Strings.healthLastChecked, format.timestamp(history.first().checkedAt))
                        if (history.size > 1) HealthTrend(history, format)
                    }
                    WtaButton({ model.check(listOf(site)) },
                        if (progress?.pending?.contains(site.key) == true) Strings.usageChecking else Strings.healthCheckNow,
                        Modifier.fillMaxWidth(), enabled = progress == null, leadingIcon = Icons.Outlined.Refresh)
                    Text("${Strings.usageHistory} · ${Strings.usageWeek}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    if (available.size > 1) {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            WtaChip(active == null, { filter = null }, "${Strings.all} · ${history.size}", showSelectedCheck = false)
                            HealthStatus.entries.forEach { status ->
                                val count = available[status] ?: return@forEach
                                WtaChip(active == status, { filter = if (active == status) null else status },
                                    "${status.label} · $count", showSelectedCheck = false)
                            }
                        }
                    }
                }
            }
            if (records == null) item { TaskProgressBar(null) }
            else if (history.isEmpty()) item { StatsEmpty(Strings.healthUnknown) }
            else {
                items(visible, key = { it.id }) { sample ->
                    WtaSettingRow(
                        modifier = Modifier.animateItem(),
                        title = format.timestamp(sample.checkedAt),
                        subtitle = healthSample(sample, format),
                        contentPadding = PaddingValues(vertical = WtaSpacing.Medium)
                    ) {
                        Text(sample.status.label, style = MaterialTheme.typography.labelMedium,
                            color = sample.status.tint(WtaColors.semantic))
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthTrend(history: List<AppHealthRecord>, format: StatsFormatter) {
    val samples = remember(history) { history.take(7).asReversed() }
    var selected by rememberSaveable { mutableStateOf<Long?>(null) }
    var preview by remember(samples) { mutableStateOf<Int?>(null) }
    val index = samples.indexOfFirst { it.id == selected }.takeIf { it >= 0 } ?: samples.lastIndex
    val sample = samples.getOrNull(preview ?: index) ?: samples.last()
    val semantic = WtaColors.semantic
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(Strings.healthResponseTime, style = MaterialTheme.typography.titleSmall)
        Text(format.timestamp(sample.checkedAt), style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("${sample.status.label} · ${healthSample(sample, format)}", color = sample.status.tint(semantic),
            style = MaterialTheme.typography.bodyMedium)
        StatsChart(
            points = samples.map {
                StatsPoint(it.responseTimeMs.coerceAtLeast(0), "",
                    "${format.timestamp(it.checkedAt)}, ${it.status.label}, ${healthSample(it, format)}", it.status.tint(semantic))
            },
            selection = index,
            onPick = { selected = samples[it].id },
            onPreview = { preview = it }
        )
    }
}
