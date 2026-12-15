package com.webtoapp.ui.screens

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ManageSearch
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.port.PortManager
import com.webtoapp.core.port.PortManager.PortRange
import com.webtoapp.core.port.ProcessPortScanner.RunningService
import com.webtoapp.core.port.ProcessPortScanner.ServiceType
import com.webtoapp.core.port.WtaAppPortDiscovery.RemoteAllocation
import com.webtoapp.core.port.WtaAppPortDiscovery.WtaAppPortReport
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.ifDescriptionsShown
import com.webtoapp.util.openUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val PORT_REFRESH_SECONDS = 5

@Composable
fun PortManagerScreen(onBack: () -> Unit) {
    val model = viewModel<PortManagerViewModel>()
    val pager = rememberPagerState { 2 }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val focus = LocalFocusManager.current
    val snackbar = remember { SnackbarHostState() }
    var auto by rememberSaveable { mutableStateOf(false) }
    var request by remember { mutableStateOf<PortStopRequest?>(null) }
    val remote = pager.settledPage == 1
    val loading = if (remote) model.other.loading else model.local.loading

    LaunchedEffect(lifecycle, model, pager) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            snapshotFlow { Triple(pager.settledPage, model.refreshKey, auto) }.collectLatest { (tab, _, polling) ->
                do {
                    model.load(tab == 1)
                    if (polling) delay(PORT_REFRESH_SECONDS * 1000L)
                } while (polling)
            }
        }
    }
    LaunchedEffect(remote) { focus.clearFocus() }
    LaunchedEffect(model.message) {
        val message = model.message ?: return@LaunchedEffect
        snackbar.showSnackbar(message)
        model.message = null
    }

    WtaScreen(
        title = Strings.portManagerTitle,
        onBack = onBack,
        snackbarHostState = snackbar,
        actions = {
            if (loading || model.stopping) {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    WtaLoadingIndicator(size = 22.dp)
                }
            } else {
                WtaIconButton(model::refresh, Icons.Outlined.Refresh, Strings.refresh)
            }
        }
    ) {
        Column(Modifier.fillMaxSize().imePadding()) {
            WtaCard(
                Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.ScreenHorizontal, vertical = WtaSpacing.Small),
                contentPadding = PaddingValues(WtaSpacing.Tiny)
            ) {
                WtaTabRow(
                    tabs = listOf(
                        WtaTab(Strings.portManagerTabThisApp, model.local.items.size),
                        WtaTab(Strings.portToolsOtherApps, model.other.items.size)
                    ),
                    pagerState = pager
                )
            }
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxWidth().weight(1f),
                flingBehavior = PagerDefaults.flingBehavior(
                    pager, snapAnimationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()
                )
            ) { tab ->
                PortsPage(model, tab == 1, auto, { auto = it }, { request = it })
            }
        }
    }
    request?.let { target ->
        StopPortsDialog(target, onDismiss = { request = null }) {
            request = null
            model.stop(target)
        }
    }
}

@Composable
private fun portTime(millis: Long): String {
    val context = LocalContext.current
    val locale = Locale.getDefault()
    val use24Hour = DateFormat.is24HourFormat(context)
    val format = remember(locale, use24Hour) {
        SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, if (use24Hour) "Hms" else "hms"), locale)
    }
    return format.format(Date(millis))
}

private enum class PortFilter { ALL, RESPONDING, SILENT, WITH_PORTS }

private fun RunningService.matches(query: String, type: ServiceType?, filter: PortFilter): Boolean {
    if (type != null && type != this.type) return false
    if (filter == PortFilter.RESPONDING && !isResponding || filter == PortFilter.SILENT && isResponding) return false
    return query.isEmpty() || listOfNotNull(url, owner, this.type.label, processName, pid.takeIf { it > 0 }?.toString(), allocation.owner)
        .any { it.contains(query, ignoreCase = true) }
}

private val RemoteAllocation.displayOwner: String
    get() {
        val runtime = PortRange.entries.firstOrNull { it.name == range } ?: return owner
        val prefix = runtime.name.replace("_", "").lowercase() + ":"
        return listOf(runtime.label, owner.removePrefix(prefix)).filter { it.isNotBlank() }.joinToString(" · ")
    }

private fun WtaAppPortReport.matches(query: String, filter: PortFilter): Boolean {
    if (filter == PortFilter.WITH_PORTS && allocations.isEmpty() || filter == PortFilter.SILENT && responded) return false
    return query.isEmpty() || listOfNotNull(app.packageName, app.displayName, app.projectName, app.projectId)
        .any { it.contains(query, ignoreCase = true) } || allocations.any {
        it.port.toString().contains(query) || it.displayOwner.contains(query, true) || it.owner.contains(query, true) || it.range.contains(query, true)
    }
}

@Composable
private fun PortsPage(
    model: PortManagerViewModel,
    remote: Boolean,
    auto: Boolean,
    setAuto: (Boolean) -> Unit,
    onStop: (PortStopRequest) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(PortFilter.ALL) }
    var type by rememberSaveable { mutableStateOf<ServiceType?>(null) }
    val snapshot = if (remote) model.other else model.local
    val services = if (remote) emptyList() else model.local.items
    val apps = if (remote) model.other.items else emptyList()
    val term = query.trim()
    val visible = services.filter { it.matches(term, type, filter) }
    val reports = apps.filter { it.matches(term, filter) }
    val filtered = query.isNotEmpty() || type != null || filter != PortFilter.ALL
    val canStop = !model.stopping && !snapshot.failed
    val focus = LocalFocusManager.current
    fun reset() {
        query = ""
        filter = PortFilter.ALL
        type = null
        focus.clearFocus()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = WtaSpacing.ScreenHorizontal, end = WtaSpacing.ScreenHorizontal,
            top = WtaSpacing.Tiny, bottom = WtaSpacing.ExtraLarge
        ),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)
    ) {
        item("overview") {
            PortOverview(remote, snapshot, services, apps, auto, setAuto, model::refresh)
        }
        if (snapshot.items.isNotEmpty() || filtered) {
            item("filters") {
                Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                    WtaTextField(
                        value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
                        placeholder = if (remote) Strings.portToolsSearchApps else Strings.portManagerSearchHint,
                        leadingIcon = Icons.Outlined.Search, singleLine = true,
                        trailingIcon = if (query.isEmpty()) null else {
                            { WtaIconButton({ query = "" }, Icons.Outlined.Clear, Strings.clear) }
                        }
                    )
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WtaChip(filter == PortFilter.ALL && type == null, { filter = PortFilter.ALL; type = null }, Strings.all)
                        val active = if (remote) PortFilter.WITH_PORTS else PortFilter.RESPONDING
                        WtaChip(
                            filter == active, { filter = if (filter == active) PortFilter.ALL else active },
                            if (remote) Strings.portToolsWithPorts else Strings.portManagerResponding
                        )
                        WtaChip(
                            filter == PortFilter.SILENT,
                            { filter = if (filter == PortFilter.SILENT) PortFilter.ALL else PortFilter.SILENT },
                            Strings.portManagerNotResponding
                        )
                        (services.map { it.type } + listOfNotNull(type)).distinct().forEach { option ->
                            WtaChip(type == option, { type = if (type == option) null else option }, option.label)
                        }
                    }
                }
            }
            if (visible.isEmpty() && reports.isEmpty()) {
                item("empty") {
                    WtaSettingCard {
                        WtaSettingRow(Strings.codeEditorNoMatches, icon = Icons.Outlined.SearchOff) {
                            WtaButton(::reset, Strings.btnReset, variant = WtaButtonVariant.Tonal, size = WtaButtonSize.Small)
                        }
                    }
                }
            }
            if (visible.size > 1) {
                item("batch") {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(Strings.portManagerWtaAppPortsCount.format(visible.size), Modifier.weight(1f),
                            style = MaterialTheme.typography.titleSmall)
                        WtaButton(
                            { onStop(PortStopRequest.Local(visible)) },
                            Strings.portToolsStopResults,
                            variant = WtaButtonVariant.Text, size = WtaButtonSize.Small, enabled = canStop,
                            leadingIcon = Icons.Outlined.Stop
                        )
                    }
                }
            }
            items(visible, key = { "service-${it.port}-${it.allocatedAt}" }) { service ->
                ServiceCard(service, canStop, { onStop(PortStopRequest.Local(listOf(service))) }, Modifier.animateItem())
            }
            items(reports, key = { "app-${it.app.packageName}" }) { report ->
                AppPortsCard(report, canStop, onStop, Modifier.animateItem())
            }
        }
        if (!remote) {
            item("check") { PortTool(model) }
            item("ranges") { PortRanges(services, model) }
        }
    }
}

@Composable
private fun PortOverview(
    remote: Boolean,
    snapshot: PortSnapshot<*>,
    services: List<RunningService>,
    apps: List<WtaAppPortReport>,
    auto: Boolean,
    setAuto: (Boolean) -> Unit,
    refresh: () -> Unit
) {
    WtaSettingCard {
        when {
            snapshot.failed -> WtaSettingRow(Strings.portManagerScanFailed, icon = Icons.Outlined.ErrorOutline, tone = WtaRowTone.Danger) {
                WtaButton(refresh, Strings.retry, variant = WtaButtonVariant.Tonal, enabled = !snapshot.loading)
            }
            snapshot.updated == null -> WtaSettingRow(Strings.loading, icon = Icons.Outlined.Sync)
            snapshot.items.isEmpty() -> WtaSettingRow(
                title = if (remote) Strings.portManagerNoWtaApps else Strings.portToolsIdle,
                subtitle = (if (remote) Strings.portManagerNoWtaAppsHint else Strings.portToolsIdleHint).ifDescriptionsShown(),
                icon = if (remote) Icons.Outlined.Apps else Icons.Outlined.Dns
            )
            else -> Row(Modifier.fillMaxWidth().padding(vertical = WtaSpacing.Medium)) {
                if (remote) {
                    PortMetric(apps.size, Strings.portToolsApps)
                    PortMetric(apps.count { it.responded }, Strings.portManagerResponding)
                    PortMetric(apps.sumOf { it.allocations.size }, Strings.portManagerPort)
                } else {
                    PortMetric(services.size, Strings.portToolsRegistered)
                    PortMetric(services.count { it.isResponding }, "HTTP · " + Strings.portManagerResponding)
                    PortMetric(services.count { !it.isResponding }, Strings.portManagerNotResponding)
                }
            }
        }
        WtaSectionDivider()
        val time = snapshot.updated?.let { portTime(it) }
        WtaToggleRow(
            "${Strings.portManagerAutoRefresh} · $PORT_REFRESH_SECONDS ${Strings.seconds}", auto, setAuto,
            subtitle = time?.let { Strings.modifierUpdatedAt + "  " + it }, icon = Icons.Outlined.Sync
        )
    }
}

@Composable
private fun RowScope.PortMetric(value: Int, label: String) {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value.toString(), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
private fun PortTool(model: PortManagerViewModel) {
    val focus = LocalFocusManager.current
    val valid = model.input.runtimePort() != null
    val invalid = !valid && model.input.isNotEmpty()
    fun check() {
        focus.clearFocus()
        model.check()
    }

    WtaCard(Modifier.fillMaxWidth()) {
        Text(Strings.portToolsCheck, style = MaterialTheme.typography.titleMedium)
        Strings.portToolsHint.ifDescriptionsShown()?.let {
            Text(it, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(
            Modifier.fillMaxWidth().padding(top = WtaSpacing.Medium),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)
        ) {
            WtaTextField(
                model.input, model::edit, Modifier.weight(1f), placeholder = "1024 – 65535",
                leadingIcon = Icons.Outlined.Tag, isError = invalid, singleLine = true,
                enabled = !model.checking, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (valid) check() }),
                trailingIcon = if (model.input.isEmpty()) null else {
                    { WtaIconButton({ model.edit("") }, Icons.Outlined.Clear, Strings.clear) }
                }
            )
            WtaButton(::check, Strings.healthCheckNow, modifier = Modifier.widthIn(max = 146.dp),
                enabled = valid && !model.checking, variant = WtaButtonVariant.Tonal)
        }
        AnimatedVisibility(invalid, enter = CardExpandTransition, exit = CardCollapseTransition) {
            Text(Strings.portRangeHint, Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        val checked = model.result
        AnimatedVisibility(checked != null, enter = CardExpandTransition, exit = CardCollapseTransition) {
            checked?.let {
                val message = when {
                    it.port < 0 -> Strings.portToolsRangeFull
                    it.available -> Strings.portToolsAvailable
                    it.owner != null -> Strings.portToolsRegistered + " · " + it.owner
                    else -> Strings.portToolsBusy
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (it.available) Icons.Outlined.CheckCircle else Icons.Outlined.Info,
                        null, Modifier.size(20.dp),
                        tint = if (it.available) WtaColors.semantic.success else MaterialTheme.colorScheme.primary
                    )
                    Text(message, Modifier.weight(1f).padding(horizontal = WtaSpacing.Small),
                        style = MaterialTheme.typography.bodyMedium)
                    Text(portTime(it.checkedAt), style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (it.port > 0) CopyPort(it.port)
                }
            }
        }
    }
}

private val PortRange.label: String
    get() = when (this) {
        PortRange.LOCAL_HTTP -> Strings.portManagerTypeLocalHttp
        PortRange.PHP -> Strings.portManagerTypePhp
        PortRange.NODEJS -> Strings.portManagerTypeNodeJs
        PortRange.PYTHON -> Strings.portManagerTypePython
        PortRange.GO -> Strings.portManagerTypeGo
        PortRange.GENERAL -> Strings.portToolsGeneral
    }

private val PortRange.icon
    get() = when (this) {
        PortRange.LOCAL_HTTP -> Icons.Outlined.Language
        PortRange.PHP -> Icons.Outlined.Terminal
        PortRange.NODEJS -> Icons.Outlined.Javascript
        PortRange.PYTHON -> Icons.Outlined.Code
        PortRange.GO -> Icons.Outlined.Bolt
        PortRange.GENERAL -> Icons.Outlined.Widgets
    }

@Composable
private fun PortRanges(services: List<RunningService>, model: PortManagerViewModel) {
    var open by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val expanded = open ?: services.isEmpty()
    val focus = LocalFocusManager.current
    WtaSettingCard {
        WtaSettingRow(
            Strings.portManagerPortRanges,
            titleStyle = MaterialTheme.typography.titleMedium,
            subtitle = if (expanded) Strings.portToolsRangeHint.ifDescriptionsShown() else null,
            onClick = { open = !expanded }
        ) {
            Icon(Icons.Outlined.ExpandMore, if (expanded) Strings.collapse else Strings.expand,
                Modifier.disclosureRotation(expanded))
        }
        AnimatedVisibility(expanded, enter = CardExpandTransition, exit = CardCollapseTransition) {
            Column {
                PortRange.entries.forEach { range ->
                    val count = services.count { it.port in range.start..range.end }
                    val result = model.result?.takeIf { it.range == range }
                    WtaSectionDivider()
                    WtaSettingRow(
                        range.label, subtitle = "${range.start} – ${range.end}", icon = range.icon,
                        onClick = {
                            focus.clearFocus()
                            model.check(range)
                        },
                        enabled = !model.checking
                    ) {
                        if (result != null && result.port > 0) {
                            WtaBadge(result.port.toString(), icon = Icons.Outlined.Check)
                            CopyPort(result.port)
                        } else {
                            if (count > 0) WtaBadge("$count / ${range.size}", compact = true)
                            Icon(Icons.AutoMirrored.Outlined.ManageSearch, Strings.portToolsFind, Modifier.padding(start = 10.dp),
                                tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    if (result != null && !result.available) {
                        Text(Strings.portToolsRangeFull, Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

private fun Context.copyPortValue(label: String, value: String, feedback: String) {
    copyToClipboard(label, value)
    if (Build.VERSION.SDK_INT < 33) Toast.makeText(this, feedback, Toast.LENGTH_SHORT).show()
}

@Composable
private fun CopyPort(port: Int) {
    val context = LocalContext.current
    WtaIconButton({
        context.copyPortValue(Strings.portManagerPort, port.toString(), Strings.portManagerPortCopied)
    }, Icons.Outlined.ContentCopy, Strings.portManagerCopyPort)
}

@Composable
private fun ServiceCard(service: RunningService, canStop: Boolean, stop: () -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    WtaSettingCard(modifier) {
        WtaSettingRow(
            title = service.owner.ifBlank { service.type.label },
            subtitle = "${service.type.label}  ·  ${service.port}",
            icon = service.allocation.range.icon,
            onClick = { expanded = !expanded }
        ) {
            WtaBadge(
                service.httpStatus?.let { "HTTP $it" } ?: Strings.portManagerNotResponding,
                compact = true,
                contentColor = if (service.isResponding) WtaColors.semantic.success else WtaColors.semantic.warning
            )
            Icon(Icons.Outlined.ExpandMore, if (expanded) Strings.collapse else Strings.expand,
                Modifier.disclosureRotation(expanded))
        }
        AnimatedVisibility(expanded, enter = CardExpandTransition, exit = CardCollapseTransition) {
            Column(Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal)) {
                WtaSectionDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(service.url, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace)
                    WtaIconButton({
                        context.copyPortValue(Strings.longPressMenuCopyLink, service.url, Strings.copiedToClipboard)
                    }, Icons.Outlined.ContentCopy, Strings.longPressMenuCopyLink)
                }
                if (service.pid > 0) PortDetail(Strings.portManagerProcess, "${service.processName}  PID ${service.pid}")
                if (service.isResponding && service.responseTimeMs >= 0) PortDetail(Strings.portManagerLatency, "${service.responseTimeMs} ms")
                PortUptime(service.allocatedAt)
                Spacer(Modifier.height(8.dp))
            }
        }
        WtaSectionDivider()
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CopyPort(service.port)
            Spacer(Modifier.weight(1f))
            WtaButton({ context.openUrl(service.url) }, Strings.portManagerOpen, variant = WtaButtonVariant.Tonal,
                size = WtaButtonSize.Small, enabled = service.isResponding, leadingIcon = Icons.AutoMirrored.Outlined.OpenInNew)
            WtaButton(stop, Strings.stop, variant = WtaButtonVariant.Text, size = WtaButtonSize.Small,
                enabled = canStop, leadingIcon = Icons.Outlined.Stop)
        }
    }
}

@Composable
private fun PortDetail(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun PortUptime(start: Long) {
    if (start <= 0) return
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val elapsed by produceState(0L, start, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                value = (System.currentTimeMillis() - start).coerceAtLeast(0)
                delay(1000L)
            }
        }
    }
    PortDetail(Strings.portManagerUptime, PortManager.formatDuration(elapsed))
}

@Composable
private fun AppPortsCard(
    report: WtaAppPortReport,
    canStop: Boolean,
    onStop: (PortStopRequest) -> Unit,
    modifier: Modifier
) {
    val app = report.app
    var expanded by rememberSaveable { mutableStateOf(report.allocations.isNotEmpty()) }
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(null, app.packageName, app.versionCode) {
        value = withContext(Dispatchers.IO) {
            try {
                context.packageManager.getApplicationIcon(app.packageName).toBitmap(96, 96).asImageBitmap()
            } catch (_: PackageManager.NameNotFoundException) {
                null
            }
        }
    }
    WtaSettingCard(modifier) {
        WtaSettingRow(
            app.displayName,
            subtitle = when {
                !report.responded -> Strings.portManagerWtaAppOffline
                report.allocations.isEmpty() -> Strings.portManagerWtaAppNoPorts
                else -> Strings.portManagerWtaAppPortsCount.format(report.allocations.size)
            },
            iconContent = {
                icon?.let { Image(it, null, Modifier.size(32.dp)) } ?: Icon(Icons.Outlined.Apps, null)
            },
            showIconPlate = false,
            onClick = { expanded = !expanded }
        ) {
            Icon(Icons.Outlined.ExpandMore, if (expanded) Strings.collapse else Strings.expand,
                Modifier.disclosureRotation(expanded))
        }
        AnimatedVisibility(expanded, enter = CardExpandTransition, exit = CardCollapseTransition) {
            Column(Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal)) {
                Text(listOfNotNull(app.packageName, app.versionName, app.projectName?.takeIf { it != app.displayName })
                    .joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                report.allocations.sortedBy { it.port }.forEach { allocation ->
                    WtaSectionDivider()
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(allocation.port.toString(), style = MaterialTheme.typography.titleMedium,
                            fontFamily = FontFamily.Monospace)
                        CopyPort(allocation.port)
                        Spacer(Modifier.weight(1f))
                        WtaButton({ onStop(PortStopRequest.Remote(report, allocation)) }, Strings.stop,
                            variant = WtaButtonVariant.Text, size = WtaButtonSize.Small, enabled = canStop,
                            leadingIcon = Icons.Outlined.Stop)
                    }
                    Text(allocation.displayOwner, style = MaterialTheme.typography.bodyMedium)
                    if (allocation.pid > 0) PortDetail(Strings.portManagerProcess, "PID ${allocation.pid}")
                    PortUptime(allocation.allocatedAt)
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun StopPortsDialog(request: PortStopRequest, onDismiss: () -> Unit, confirm: () -> Unit) {
    WtaAlertDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Outlined.Stop,
        iconTint = MaterialTheme.colorScheme.error,
        title = if (request is PortStopRequest.Local && request.services.size > 1) {
            Strings.portToolsStopResults
        } else Strings.portManagerKillService,
        content = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(Strings.portToolsConfirm)
                when (request) {
                    is PortStopRequest.Local -> request.services.forEach {
                        Text("${it.port}  ·  ${it.type.label}  ·  ${it.owner}", style = MaterialTheme.typography.bodyMedium)
                    }
                    is PortStopRequest.Remote -> {
                        Text(request.report.app.displayName, style = MaterialTheme.typography.titleMedium)
                        Text(request.report.app.packageName, style = MaterialTheme.typography.bodySmall)
                        Text("${request.port.port}  ·  ${request.port.displayOwner}", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            WtaButton(confirm, Strings.stop, variant = WtaButtonVariant.Destructive)
        },
        dismissButton = {
            WtaButton(onDismiss, Strings.cancel, variant = WtaButtonVariant.Text)
        }
    )
}
