package com.webtoapp.ui.screens

import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.stats.AppHealthMonitor
import com.webtoapp.data.dao.WebAppSummary
import com.webtoapp.ui.components.AppIconImage
import com.webtoapp.ui.design.*
import com.webtoapp.ui.icons.WtaAppTypeIcon
import com.webtoapp.ui.theme.LocalShowDescriptions
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import org.koin.compose.currentKoinScope
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date

@Composable
fun StatsScreen(apps: List<WebAppSummary>, onBack: () -> Unit) {
    val scope = currentKoinScope()
    val model: StatsModel = viewModel { StatsModel(scope.get(), scope.get()) }
    val stats by model.stats.collectAsStateWithLifecycle(initialValue = null)
    val records by model.latest.collectAsStateWithLifecycle(initialValue = null)
    val checking by model.checking.collectAsStateWithLifecycle()
    val clearing by model.clearing.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val minuteClock = remember {
        flow {
            while (true) {
                val now = System.currentTimeMillis()
                emit(now)
                delay(60_000L - now % 60_000L)
            }
        }
    }
    val now by minuteClock.collectAsStateWithLifecycle(initialValue = remember { System.currentTimeMillis() })
    val pager = rememberPagerState { 2 }
    val usage = pager.settledPage == 0
    var usageQuery by rememberSaveable { mutableStateOf("") }
    var healthQuery by rememberSaveable { mutableStateOf("") }
    var search by rememberSaveable { mutableStateOf(false) }
    var info by rememberSaveable { mutableStateOf(false) }
    var reset by rememberSaveable { mutableStateOf<Long?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val focus = LocalFocusManager.current
    val monitored = remember(apps) { apps.filter { AppHealthMonitor.canMonitor(it.appType, it.url) } }
    LaunchedEffect(usage) {
        search = false
        focus.clearFocus()
    }
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            model.message.compareAndSet(it, null)
        }
    }
    WtaScreen(title = Strings.statsTitle, onBack = onBack, snackbarHostState = snackbar, actions = {
        if (if (usage) !stats.isNullOrEmpty() else monitored.isNotEmpty()) {
            WtaIconButton({
                search = !search
                if (!search) {
                    if (usage) usageQuery = "" else healthQuery = ""
                    focus.clearFocus()
                }
            }, if (search) Icons.Outlined.Close else Icons.Outlined.Search, if (search) Strings.close else Strings.search)
        }
        if (usage) {
            WtaIconButton({ info = true }, Icons.Outlined.Info, Strings.usageScopeTitle)
            if (!stats.isNullOrEmpty()) WtaIconButton({ reset = 0L }, Icons.Outlined.DeleteSweep, Strings.statsClearAll,
                enabled = !clearing && !pager.isScrollInProgress)
        }
    }) {
        Column(Modifier.fillMaxSize()) {
            WtaTabRow(
                tabs = listOf(WtaTab(Strings.usageOverview), WtaTab(Strings.healthTitle, count = monitored.size)),
                pagerState = pager,
                modifier = Modifier.padding(horizontal = WtaSpacing.ScreenHorizontal, vertical = WtaSpacing.Small)
            )
            val query = if (usage) usageQuery else healthQuery
            AnimatedVisibility(search || query.isNotEmpty(), enter = WtaExpandIn, exit = WtaShrinkOut) {
                val requester = remember { FocusRequester() }
                LaunchedEffect(search) { if (search) requester.requestFocus() }
                WtaTextField(
                    value = query,
                    onValueChange = { if (usage) usageQuery = it else healthQuery = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.ScreenHorizontal)
                        .padding(bottom = WtaSpacing.Small).focusRequester(requester),
                    leadingIcon = Icons.Outlined.Search,
                    placeholder = Strings.statsSearchHint,
                    singleLine = true,
                    trailingIcon = if (query.isBlank()) null else {
                        { WtaIconButton({ if (usage) usageQuery = "" else healthQuery = "" }, Icons.Outlined.Clear, Strings.clear) }
                    }
                )
            }
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxWidth().weight(1f),
                flingBehavior = PagerDefaults.flingBehavior(pager, snapAnimationSpec = MaterialTheme.motionScheme.defaultSpatialSpec())
            ) { page ->
                if (page == 0) {
                    val snapshot = stats
                    if (snapshot == null) WtaLoadingState()
                    else UsageStatsPanel(apps, snapshot, now, usageQuery, clear = { reset = it })
                } else {
                    val snapshot = records
                    if (snapshot == null) WtaLoadingState()
                    else WebsiteHealthPanel(monitored, snapshot, now, healthQuery, checking, model)
                }
            }
        }
    }
    if (info) WtaAlertDialog(
        onDismissRequest = { info = false }, icon = Icons.Outlined.Info,
        title = Strings.usageScopeTitle, text = Strings.usageScope,
        confirmButton = { TextButton({ info = false }) { Text(Strings.close) } }
    )
    reset?.let { id ->
        val target = apps.firstOrNull { it.id == id }
        val everything = id == 0L
        WtaAlertDialog(
            onDismissRequest = { reset = null },
            icon = Icons.Outlined.DeleteSweep,
            iconTint = MaterialTheme.colorScheme.error,
            title = if (everything) Strings.statsClearAll else target?.name ?: Strings.appNotFound,
            text = if (everything) Strings.statsClearConfirm else Strings.usageClearHint,
            confirmButton = {
                TextButton({
                    reset = null
                    model.clear(id.takeUnless { everything })
                    if (everything) {
                        usageQuery = ""
                        search = false
                    }
                }, enabled = !clearing && (everything || target != null)) {
                    Text(Strings.clear, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton({ reset = null }) { Text(Strings.cancel) } }
        )
    }
}

@Composable
internal fun StatsIcon(app: WebAppSummary) {
    val path = app.iconPath
    if (!path.isNullOrBlank()) AppIconImage(path, app.name, Modifier.size(WtaSize.IconPlate))
    else WtaIconPlate(Modifier.size(WtaSize.IconPlate)) {
        WtaAppTypeIcon(app.appType, Modifier.size(WtaSize.Icon), MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

@Composable
internal fun StatsValue(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(WtaSpacing.Small))
        Text(value, Modifier.widthIn(max = 190.dp), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.End)
    }
}

@Composable
internal fun StatsEmpty(title: String, hint: String? = null) {
    Column(Modifier.fillMaxWidth().padding(WtaSpacing.ExtraLarge),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
        Text(title, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
        if (hint != null && LocalShowDescriptions.current) Text(hint, style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

internal class StatsFormatter(private val locale: java.util.Locale) {
    private val units = MeasureFormat.getInstance(locale, MeasureFormat.FormatWidth.NARROW)
    private val dateTime = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale)
    private val percent = NumberFormat.getPercentInstance(locale).apply { maximumFractionDigits = 1 }

    fun share(part: Long, total: Long): String = if (total > 0) percent.format(part.toDouble() / total) else "—"

    fun timestamp(time: Long): String = if (time <= 0) Strings.statsNeverUsed else dateTime.format(Date(time))

    fun duration(ms: Long): String {
        val seconds = ms.coerceAtLeast(0L) / 1000
        return when {
            seconds >= 3600 -> units.formatMeasures(Measure(seconds / 3600, MeasureUnit.HOUR), Measure(seconds / 60 % 60, MeasureUnit.MINUTE))
            seconds >= 60 -> units.formatMeasures(Measure(seconds / 60, MeasureUnit.MINUTE), Measure(seconds % 60, MeasureUnit.SECOND))
            ms in 1..999 -> units.format(Measure(ms, MeasureUnit.MILLISECOND))
            else -> units.format(Measure(seconds, MeasureUnit.SECOND))
        }
    }

    fun latency(ms: Long): String = if (ms < 0) "—" else units.format(Measure(ms, MeasureUnit.MILLISECOND))
}

@Composable
internal fun rememberStatsFormatter() = remember(Strings.lang) { StatsFormatter(Strings.lang.locale) }
