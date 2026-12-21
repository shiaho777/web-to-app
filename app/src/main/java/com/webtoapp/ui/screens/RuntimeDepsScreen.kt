package com.webtoapp.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.webtoapp.core.download.DependencyDownloadEngine
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.network.DownloadMirrorPreference
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions
import kotlinx.coroutines.launch

private val RuntimeKind.icon: ImageVector get() = when (this) {
    RuntimeKind.PHP -> Icons.Outlined.Code
    RuntimeKind.WORDPRESS -> Icons.Outlined.Language
    RuntimeKind.SQLITE -> Icons.Outlined.Storage
    RuntimeKind.NODE -> Icons.Outlined.Javascript
    RuntimeKind.PYTHON -> Icons.Outlined.Terminal
    RuntimeKind.GO -> Icons.Outlined.Build
}

private val RuntimeKind.description: String get() = when (this) {
    RuntimeKind.PHP -> Strings.runtimePhpHint
    RuntimeKind.WORDPRESS -> Strings.runtimeKitHint
    RuntimeKind.SQLITE -> Strings.runtimeSqliteHint
    RuntimeKind.NODE -> Strings.runtimeNodeHint
    RuntimeKind.PYTHON -> Strings.runtimePythonHint
    RuntimeKind.GO -> Strings.runtimeGoHint
}

private fun runtimeSize(bytes: Long) = DependencyDownloadEngine.formatSize(bytes).replace(' ', '\u00a0')

private val RuntimeItem.status: String get() = when {
    ready -> Strings.depStatusReady
    !supported -> Strings.runtimeUnavailable
    partial > 0 -> "${Strings.runtimePartial} · ${runtimeSize(partial)}"
    else -> Strings.depStatusNotInstalled
}

@Composable
fun RuntimeDepsScreen(onBack: () -> Unit) {
    val session = viewModel<RuntimeInstallSession>()
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val engine by DependencyDownloadEngine.state.collectAsStateWithLifecycle()
    val transfer = engine.runtimeProgress()
    val idle = transfer == null && session.active == null
    val enabled = idle && !session.busy && session.readError == null
    val info = session.inventory
    val pager = rememberPagerState { 2 }
    var mirror by remember { mutableStateOf(DownloadMirrorPreference.get(context)) }
    var report by rememberSaveable { mutableStateOf(false) }
    var pending by rememberSaveable { mutableStateOf<RuntimeOperation?>(null) }
    var suite by rememberSaveable { mutableStateOf(false) }
    var targets by rememberSaveable { mutableStateOf(arrayListOf<RuntimeKind>()) }
    var expanded by rememberSaveable { mutableStateOf<RuntimeKind?>(null) }
    fun request(action: RuntimeOperation, kinds: List<RuntimeKind>) {
        targets = ArrayList(kinds)
        pending = action
    }
    LaunchedEffect(lifecycle, session, transfer != null) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            mirror = DownloadMirrorPreference.get(context)
            if (transfer == null || session.inventory == null) session.refresh(context)
        }
    }
    LaunchedEffect(session.message) {
        val message = session.message ?: return@LaunchedEffect
        if (session.failures.isEmpty()) snackbar.showSnackbar(message)
        session.acknowledge(message)
    }
    WtaScreen(
        title = Strings.runtimeDepsTitle, onBack = onBack, snackbarHostState = snackbar,
        actions = {
            WtaIconButton({ report = true }, Icons.AutoMirrored.Outlined.FactCheck, Strings.aboutDiagnostics, enabled = info != null)
            WtaIconButton({ session.refresh(context) }, Icons.Outlined.Refresh, Strings.refresh, enabled = idle && !session.busy)
        }
    ) {
        Column(Modifier.fillMaxSize()) {
            WtaSettingCard(
                Modifier.padding(horizontal = WtaSpacing.ScreenHorizontal, vertical = WtaSpacing.Small),
                contentPadding = PaddingValues(4.dp)
            ) {
                WtaTabRow(listOf(WtaTab(Strings.runtimeComponents), WtaTab(Strings.runtimeStorage)), pager)
            }
            AnimatedVisibility(!idle, enter = CardExpandTransition, exit = CardCollapseTransition) {
                RuntimeTransfer(session, transfer)
            }
            HorizontalPager(
                state = pager, modifier = Modifier.fillMaxWidth().weight(1f),
                flingBehavior = PagerDefaults.flingBehavior(pager, snapAnimationSpec = MaterialTheme.motionScheme.defaultSpatialSpec())
            ) { page ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = WtaSpacing.ScreenHorizontal, vertical = WtaSpacing.Small),
                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)
                ) {
                    if (session.readError != null || session.failures.isNotEmpty()) {
                        item("error") {
                            RuntimeErrors(session, idle && !session.refreshing) {
                                val failed = session.failures.keys.toList()
                                when {
                                    session.readError != null -> session.refresh(context)
                                    session.operation == RuntimeOperation.INSTALL -> session.run(context, failed, session.operation)
                                    else -> request(session.operation, failed)
                                }
                            }
                        }
                    }
                    if (info == null && session.readError == null) {
                        item { WtaLoadingState(fillMaxSize = false) }
                    }
                    if (info != null && page == 0) {
                        if (idle) item("overview") {
                            RuntimeSummary(info, enabled) { wordpress ->
                                suite = wordpress
                                request(RuntimeOperation.INSTALL, if (wordpress) info.wordpress else info.missing)
                            }
                        }
                        item("components") {
                            WtaSettingCard(Modifier.animateItem()) {
                                info.items.forEachIndexed { index, item ->
                                    if (index > 0) WtaSectionDivider()
                                    RuntimeComponent(
                                        item, expanded == item.kind, enabled, session, engine,
                                        { expanded = if (expanded == item.kind) null else item.kind }
                                    ) { action ->
                                        if (action == RuntimeOperation.INSTALL) session.run(context, listOf(item.kind), action)
                                        else request(action, listOf(item.kind))
                                    }
                                }
                            }
                        }
                        item("source") {
                            RuntimeMirrorSettings(mirror, enabled, {
                                DownloadMirrorPreference.set(context, it)
                                mirror = it
                            }, Modifier.animateItem(), Strings.runtimeMirrorHint)
                        }
                    } else if (info != null) {
                        item("storage") { RuntimeStorage(info, enabled, ::request) }
                        item("projects") { RuntimeProjects(info) }
                    }
                    item { Spacer(Modifier.height(WtaSpacing.Small)) }
                }
            }
        }
    }
    if (info != null && report) {
        val text = buildString {
            appendLine("${Strings.runtimeDepsTitle} · ${info.abi}")
            appendLine("${Strings.buildEnvFree}  ${runtimeSize(info.freeSpace)}")
            appendLine("${Strings.depMirrorSource}  ${mirror.mirrorLabel}")
            info.items.forEach {
                appendLine("\n${it.kind.title} · ${it.status}")
                appendLine("${Strings.runtimeTargetVersion} ${it.kind.version} · ${runtimeSize(it.bytes)}")
                session.failures[it.kind]?.let { error -> appendLine(error) }
            }
        }.trimEnd()
        WtaAlertDialog(
            onDismissRequest = { report = false }, title = Strings.aboutDiagnostics,
            icon = Icons.AutoMirrored.Outlined.FactCheck,
            content = {
                SelectionContainer(Modifier.verticalScroll(rememberScrollState())) {
                    Text(text, style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                WtaButton({
                    context.copyToClipboard(Strings.runtimeDepsTitle, text)
                    report = false
                    scope.launch { snackbar.showSnackbar(Strings.copiedToClipboard) }
                }, Strings.runtimeCopy, leadingIcon = Icons.Outlined.ContentCopy)
            },
            dismissButton = { WtaButton({ report = false }, Strings.close, variant = WtaButtonVariant.Text) }
        )
    }
    if (info != null) pending?.let { action ->
        RuntimeConfirm(info, action, targets, suite && action == RuntimeOperation.INSTALL, enabled, { pending = null }) {
            pending = null
            session.run(context, it, action)
        }
    }
}

@Composable
private fun RuntimeTransfer(session: RuntimeInstallSession, transfer: RuntimeProgress?) {
    val kind = session.active
    val queue = session.queue
    if (transfer == null && kind == null) return
    WtaCard(Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.ScreenHorizontal, vertical = WtaSpacing.Small)) {
        val phase = when (session.operation) {
            RuntimeOperation.INSTALL, RuntimeOperation.REINSTALL -> Strings.preparing
            RuntimeOperation.REMOVE -> Strings.remove
            RuntimeOperation.DISCARD -> Strings.clean
        }
        val title = when {
            session.cancelling -> Strings.buildEnvStopping
            transfer != null -> transfer.label
            else -> "$phase · ${kind?.title}"
        }
        val label = if (queue.size > 1) "${queue.indexOf(kind) + 1} / ${queue.size} · $title" else title
        RuntimeTaskProgress(transfer?.copy(label = label) ?: RuntimeProgress(label))
        if (transfer?.transferStart != null && !session.cancelling) {
            Row(Modifier.fillMaxWidth().padding(top = WtaSpacing.Small), horizontalArrangement = Arrangement.End) {
                WtaButton(session::cancel, Strings.depDlCancel, variant = WtaButtonVariant.Text, size = WtaButtonSize.Small)
                WtaButton(
                    { if (transfer.paused) DependencyDownloadEngine.resume() else DependencyDownloadEngine.pause() },
                    if (transfer.paused) Strings.depDlResume else Strings.depDlPause,
                    variant = WtaButtonVariant.Tonal, size = WtaButtonSize.Small,
                    leadingIcon = if (transfer.paused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause
                )
            }
        }
    }
}

@Composable
private fun RuntimeErrors(session: RuntimeInstallSession, enabled: Boolean, retry: () -> Unit) {
    WtaCard(Modifier.fillMaxWidth()) {
        val text = session.readError ?: session.failures.entries.joinToString("\n") { "${it.key.title} · ${it.value}" }
        SelectionContainer {
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            if (session.readError == null) {
                WtaButton(session::dismissFailures, Strings.close, variant = WtaButtonVariant.Text, enabled = enabled)
            }
            WtaButton(retry, Strings.retry, variant = WtaButtonVariant.Tonal, enabled = enabled)
        }
    }
}


@Composable
private fun RuntimeSummary(info: RuntimeInventory, enabled: Boolean, select: (Boolean) -> Unit) {
    WtaCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                Strings.depReadyOfTotal(info.ready, info.items.size),
                Modifier.weight(1f), style = MaterialTheme.typography.titleMedium
            )
            Text(runtimeSize(info.totalBytes), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(WtaSpacing.Small))
        TaskProgressBar(info.ready.toFloat() / info.items.size)
        if (info.missing.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = WtaSpacing.Medium), horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                WtaButton(
                    { select(false) }, Strings.runtimeSelect, Modifier.weight(1f),
                    enabled = enabled, leadingIcon = Icons.Outlined.Download
                )
                if (info.wordpress.isNotEmpty() && info.items.all { it.kind.component == null || it.supported }) {
                    WtaButton(
                        { select(true) }, Strings.runtimeSuite, Modifier.weight(1f),
                        variant = WtaButtonVariant.Tonal, enabled = enabled
                    )
                }
            }
        }
    }
}

@Composable
private fun RuntimeComponent(
    item: RuntimeItem,
    expanded: Boolean,
    enabled: Boolean,
    session: RuntimeInstallSession,
    engine: DependencyDownloadEngine.State,
    toggle: () -> Unit,
    request: (RuntimeOperation) -> Unit
) {
    val kind = item.kind
    val colors = MaterialTheme.colorScheme
    val queued = kind in session.queue
    val status = when {
        session.active == kind -> when {
            session.cancelling -> Strings.buildEnvStopping
            session.operation == RuntimeOperation.DISCARD -> Strings.clean
            session.operation == RuntimeOperation.REMOVE -> Strings.remove
            engine is DependencyDownloadEngine.State.Paused -> Strings.depDlPaused
            engine is DependencyDownloadEngine.State.Downloading -> Strings.depStatusDownloading
            else -> Strings.envInstalling
        }
        queued && session.queue.indexOf(kind) > session.queue.indexOf(session.active) -> Strings.notifDownloadQueued
        kind in session.failures -> Strings.failed
        item.installable && item.partial > 0 -> runtimeSize(item.partial)
        else -> item.status
    }
    WtaSettingRow(
        title = kind.title, subtitle = "${kind.version} · $status",
        icon = kind.icon, active = item.ready || expanded, onClick = toggle
    ) {
        if (item.installable && !queued) {
            WtaButton(
                { request(RuntimeOperation.INSTALL) }, if (item.partial > 0) Strings.runtimeResume else Strings.depInstall,
                variant = WtaButtonVariant.Tonal, size = WtaButtonSize.Small, enabled = enabled
            )
        } else if (item.ready) {
            Icon(Icons.Outlined.CheckCircle, null, tint = colors.primary)
        }
        Icon(
            Icons.Outlined.ExpandMore, if (expanded) Strings.collapse else Strings.expand,
            Modifier.disclosureRotation(expanded), tint = colors.onSurfaceVariant
        )
    }
    AnimatedVisibility(expanded, enter = CardExpandTransition, exit = CardCollapseTransition) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal).padding(bottom = WtaSpacing.Medium),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
        ) {
            if (LocalShowDescriptions.current) {
                Text(kind.description, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
            Text(
                "${Strings.depTotalStorage}  ${runtimeSize(item.bytes)}",
                style = MaterialTheme.typography.labelLarge, color = colors.primary
            )
            if (item.bytes > 0 && item.bytes == item.partial) {
                WtaButton(
                    { request(RuntimeOperation.DISCARD) }, Strings.clean,
                    variant = WtaButtonVariant.Outlined, size = WtaButtonSize.Small, enabled = enabled
                )
            } else if (item.bytes > 0) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                    if (item.ready) {
                        WtaButton(
                            { request(RuntimeOperation.REINSTALL) }, Strings.depReinstall,
                            variant = WtaButtonVariant.Tonal, size = WtaButtonSize.Small,
                            enabled = enabled, leadingIcon = Icons.Outlined.Refresh
                        )
                    }
                    WtaButton(
                        { request(RuntimeOperation.REMOVE) }, Strings.remove,
                        variant = WtaButtonVariant.Outlined, size = WtaButtonSize.Small,
                        enabled = enabled, leadingIcon = Icons.Outlined.DeleteOutline
                    )
                }
            }
        }
    }
}

@Composable
private fun RuntimeStorage(
    info: RuntimeInventory,
    enabled: Boolean,
    request: (RuntimeOperation, List<RuntimeKind>) -> Unit
) {
    WtaSettingCard {
        WtaSettingRow(
            Strings.depTotalStorage, icon = Icons.Outlined.Storage,
            subtitle = "${Strings.buildEnvFree} · ${runtimeSize(info.freeSpace)}"
        ) {
            WtaBadge(runtimeSize(info.totalBytes))
        }
        WtaSectionDivider()
        if (info.removable.isEmpty()) {
            WtaSettingRow(Strings.depStorageEmpty)
        } else {
            info.items.filter { it.bytes > 0 }.forEach { item ->
                val installedBytes = item.bytes - item.partial
                if (installedBytes > 0) {
                    WtaSettingRow(item.kind.title, subtitle = runtimeSize(installedBytes), icon = item.kind.icon) {
                        WtaButton(
                            { request(RuntimeOperation.REMOVE, listOf(item.kind)) }, Strings.remove,
                            variant = WtaButtonVariant.Text, enabled = enabled, size = WtaButtonSize.Small
                        )
                    }
                }
                if (item.partial > 0) {
                    WtaSettingRow(
                        item.kind.title, subtitle = "${Strings.runtimePartial} · ${runtimeSize(item.partial)}",
                        icon = Icons.Outlined.Downloading
                    ) {
                        WtaButton(
                            { request(RuntimeOperation.DISCARD, listOf(item.kind)) }, Strings.clean,
                            variant = WtaButtonVariant.Tonal, enabled = enabled, size = WtaButtonSize.Small
                        )
                    }
                }
            }
            if (info.removable.size > 1 && info.totalBytes > info.partialBytes) {
                WtaSectionDivider()
                WtaSettingRow(
                    Strings.runtimeRemoveAll, icon = Icons.Outlined.DeleteSweep, tone = WtaRowTone.Danger,
                    enabled = enabled, onClick = { request(RuntimeOperation.REMOVE, info.removable) }
                )
            }
        }
    }
}

@Composable
private fun RuntimeProjects(info: RuntimeInventory) {
    WtaSettingCard {
        WtaSettingRow(Strings.depSectionProjects, icon = Icons.Outlined.FolderOpen) {
            WtaBadge(Strings.depProjectCount(info.projects.sumOf { it.second }))
        }
        WtaSectionDivider()
        info.projects.forEach { (label, count) ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.Small),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text(count.toString(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun RuntimeConfirm(
    info: RuntimeInventory,
    action: RuntimeOperation,
    targets: List<RuntimeKind>,
    suite: Boolean,
    enabled: Boolean,
    dismiss: () -> Unit,
    submit: (List<RuntimeKind>) -> Unit
) {
    val picking = action == RuntimeOperation.INSTALL
    val replacing = action == RuntimeOperation.REINSTALL
    val discard = action == RuntimeOperation.DISCARD
    val destructive = !picking && !replacing
    val options = info.items.filter {
        when {
            suite -> it.kind.component != null
            picking -> true
            else -> it.kind in targets
        }
    }
    val available = if (picking) options.filter { it.installable }.map { it.kind } else targets
    var selection by rememberSaveable { mutableStateOf(ArrayList(targets)) }
    val chosen = available.filter { it in selection }
    val title = when (action) {
        RuntimeOperation.INSTALL -> if (suite) Strings.runtimeSuite else Strings.runtimeSelect
        RuntimeOperation.REINSTALL -> Strings.depReinstall
        RuntimeOperation.REMOVE -> if (targets.size == 1) Strings.remove else Strings.runtimeRemoveAll
        RuntimeOperation.DISCARD -> Strings.runtimePartial
    }
    val hint = when (action) {
        RuntimeOperation.INSTALL -> Strings.runtimeKitHint
        RuntimeOperation.REINSTALL -> Strings.runtimeReinstallHint
        RuntimeOperation.REMOVE -> Strings.runtimeRemoveHint
        RuntimeOperation.DISCARD -> Strings.runtimeDiscardHint
    }
    val button = when (action) {
        RuntimeOperation.INSTALL -> "${Strings.depInstall} (${chosen.size})"
        RuntimeOperation.REINSTALL -> Strings.depReinstall
        RuntimeOperation.REMOVE -> Strings.remove
        RuntimeOperation.DISCARD -> Strings.clean
    }
    WtaAlertDialog(
        onDismissRequest = dismiss, title = title,
        icon = if (destructive) Icons.Outlined.DeleteOutline else Icons.Outlined.Download,
        iconTint = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        content = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (!picking || suite && LocalShowDescriptions.current) {
                    Text(hint, Modifier.padding(bottom = WtaSpacing.Medium), style = MaterialTheme.typography.bodyMedium)
                }
                if (picking && !suite) {
                    val all = chosen.size == available.size
                    WtaButton(
                        { selection = if (all) arrayListOf() else ArrayList(available) },
                        if (all) Strings.deselectAll else Strings.selectAll,
                        modifier = Modifier.align(Alignment.End), variant = WtaButtonVariant.Outlined, size = WtaButtonSize.Small
                    )
                }
                options.forEach { item ->
                    val kind = item.kind
                    val checked = kind in chosen
                    fun toggle() {
                        selection = ArrayList(if (checked) selection - kind else selection + kind)
                    }
                    val detail = when {
                        !picking -> runtimeSize(if (discard) item.partial else item.bytes)
                        !item.installable -> item.status
                        else -> kind.version
                    }
                    WtaSettingRow(
                        kind.title, subtitle = detail,
                        contentPadding = PaddingValues(vertical = 4.dp),
                        onClick = if (picking && item.installable) ::toggle else null
                    ) {
                        if (picking && item.ready) {
                            Icon(Icons.Outlined.CheckCircle, null, Modifier.size(48.dp).padding(12.dp), tint = MaterialTheme.colorScheme.primary)
                        } else if (picking && item.installable) {
                            WtaCheckbox(checked, { toggle() })
                        }
                    }
                }
            }
        },
        confirmButton = {
            WtaButton(
                { submit(chosen) }, button, enabled = enabled && chosen.isNotEmpty(),
                variant = if (destructive) WtaButtonVariant.Destructive else WtaButtonVariant.Primary
            )
        },
        dismissButton = { WtaButton(dismiss, Strings.cancel, variant = WtaButtonVariant.Text) }
    )
}
