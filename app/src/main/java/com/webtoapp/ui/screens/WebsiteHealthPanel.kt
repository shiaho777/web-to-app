package com.webtoapp.ui.screens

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
import com.webtoapp.core.stats.HealthStatus
import com.webtoapp.core.stats.StatsFormat
import com.webtoapp.data.dao.WebAppSummary
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions
import java.util.concurrent.TimeUnit

private val HealthStatus.label get() = when (this) {
    HealthStatus.ONLINE -> Strings.healthOnline
    HealthStatus.SLOW -> Strings.healthSlow
    HealthStatus.OFFLINE -> Strings.healthOffline
    HealthStatus.UNKNOWN -> Strings.healthUnknown
}

private fun HealthStatus.tint(colors: WtaSemanticPalette) = when (this) {
    HealthStatus.ONLINE -> colors.success
    HealthStatus.SLOW -> colors.warning
    HealthStatus.OFFLINE -> colors.error
    HealthStatus.UNKNOWN -> colors.neutral
}

private val statusOrder = listOf(HealthStatus.OFFLINE, HealthStatus.SLOW, HealthStatus.UNKNOWN, HealthStatus.ONLINE)

@Composable
internal fun WebsiteHealthPanel(
    apps: List<WebAppSummary>, records: List<AppHealthRecord>, now: Long, query: String,
    progress: CheckProgress?, model: StatsModel
) {
    var filter by rememberSaveable { mutableStateOf<HealthStatus?>(null) }
    var detail by rememberSaveable { mutableStateOf<Long?>(null) }
    val current = remember(apps, records) {
        val urls = apps.associate { it.id to it.url }
        records.filter { urls[it.appId] == it.url }.associateBy { it.appId }
    }
    val filtered = remember(current, apps, filter, query) {
        apps.filter { app ->
            app.matchesStats(query) && (filter == null || (current[app.id]?.status ?: HealthStatus.UNKNOWN) == filter)
        }.sortedWith(compareBy<WebAppSummary> { statusOrder.indexOf(current[it.id]?.status ?: HealthStatus.UNKNOWN) }
            .thenBy { it.name.lowercase() })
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
        item("status") {
            WtaCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(Strings.usageRequests, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold)
                    WtaButton({ model.check(apps) }, if (progress == null) Strings.usageCheckAll else Strings.usageChecking,
                        enabled = apps.isNotEmpty() && progress == null, variant = WtaButtonVariant.Tonal,
                        leadingIcon = Icons.Outlined.Refresh)
                }
                Spacer(Modifier.height(WtaSpacing.Medium))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)) {
                    val colors = WtaColors.semantic
                    for (status in listOf(HealthStatus.ONLINE, HealthStatus.SLOW, HealthStatus.OFFLINE, HealthStatus.UNKNOWN)) {
                        val active = filter == status
                        val count = apps.count { (current[it.id]?.status ?: HealthStatus.UNKNOWN) == status }
                        Surface(selected = active, onClick = { filter = if (active) null else status },
                            modifier = Modifier.weight(1f), shape = MaterialTheme.shapes.medium,
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow) {
                            Column(Modifier.padding(vertical = WtaSpacing.Medium), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(count.toString(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold,
                                    color = status.tint(colors))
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
            StatsEmpty(if (apps.isEmpty()) Strings.usageNoSites else Strings.statsNoMatch)
        }
        items(filtered, key = { it.id }) { app ->
            val latest = current[app.id]
            val status = latest?.status ?: HealthStatus.UNKNOWN
            val busy = progress?.pending?.contains(app.id) == true
            WtaCard(Modifier.fillMaxWidth().animateItem(fade, placement, fade), contentPadding = PaddingValues(0.dp)) {
                WtaSettingRow(
                    title = app.name,
                    subtitle = app.url,
                    subtitleMaxLines = 1,
                    iconContent = { StatsIcon(app) }, showIconPlate = false,
                    onClick = { detail = app.id }
                ) {
                    Text(status.label, style = MaterialTheme.typography.labelLarge, color = status.tint(WtaColors.semantic))
                    if (busy) {
                        Box(Modifier.size(WtaSize.TouchTarget), contentAlignment = Alignment.Center) {
                            WtaLoadingIndicator(size = WtaSize.IconSmall)
                        }
                    } else WtaIconButton({ model.check(listOf(app)) }, Icons.Outlined.Refresh, Strings.healthCheckNow,
                        enabled = progress == null)
                }
                if (latest != null) {
                    WtaSectionDivider()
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
    }
    apps.firstOrNull { it.id == detail }?.let { app ->
        HealthHistory(app, model, now, progress, dismiss = { detail = null })
    }
}

private fun healthSample(sample: AppHealthRecord, format: StatsFormatter): String = buildList {
    if (sample.httpStatusCode > 0) add("HTTP ${sample.httpStatusCode}")
    if (sample.responseTimeMs >= 0) add(format.latency(sample.responseTimeMs))
    if (isEmpty()) add(when (sample.errorMessage) {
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
    app: WebAppSummary, model: StatsModel, now: Long, progress: CheckProgress?, dismiss: () -> Unit
) {
    val start = now - TimeUnit.DAYS.toMillis(7)
    val records by remember(app.id, start) { model.history(app.id, start) }.collectAsStateWithLifecycle(initialValue = null)
    val history = remember(records, app.url) { records.orEmpty().filter { it.url == app.url }.asReversed() }
    val format = rememberStatsFormatter()
    val recent = history.takeWhile { it.checkedAt > now - TimeUnit.HOURS.toMillis(24) }
    val ok = recent.count { it.status == HealthStatus.ONLINE || it.status == HealthStatus.SLOW }
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(
            Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = WtaSpacing.Large)
        ) {
            item {
                Column(Modifier.fillMaxWidth().padding(bottom = WtaSpacing.Medium),
                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
                    WtaSettingRow(app.name, subtitle = app.url, iconContent = { StatsIcon(app) }, showIconPlate = false,
                        contentPadding = PaddingValues(0.dp))
                    if (history.isNotEmpty()) {
                        val success = if (recent.isEmpty()) "—" else "${format.share(ok.toLong(), recent.size.toLong())} · $ok / ${recent.size}"
                        StatsValue(Strings.usageSuccess24, success)
                        StatsValue(Strings.healthLastChecked, format.timestamp(history.first().checkedAt))
                    }
                    WtaButton({ model.check(listOf(app)) },
                        if (progress?.pending?.contains(app.id) == true) Strings.usageChecking else Strings.healthCheckNow,
                        Modifier.fillMaxWidth(), enabled = progress == null, leadingIcon = Icons.Outlined.Refresh)
                    Text("${Strings.usageHistory} · ${Strings.usageWeek}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            if (records == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            else if (history.isEmpty()) item { StatsEmpty(Strings.healthUnknown) }
            else {
                items(history, key = { it.id }) { sample ->
                    HorizontalDivider()
                    WtaSettingRow(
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
