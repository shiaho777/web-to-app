package com.webtoapp.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.webtoapp.core.apkbuilder.ApkBuilder
import com.webtoapp.core.host.AdvancedAppTypes
import com.webtoapp.core.host.files.*
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.playstore.PlayPolicyChecker
import com.webtoapp.core.playstore.aab.AabExportCoordinator
import com.webtoapp.core.playstore.aab.axml.ProtoManifestRewriter
import com.webtoapp.data.model.WebApp
import com.webtoapp.ui.components.WtaAppIcon
import com.webtoapp.ui.design.*
import com.webtoapp.ui.screens.files.rememberDocumentSaver
import com.webtoapp.ui.screens.files.sendFiles
import com.webtoapp.ui.screens.files.userMessage
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.ifDescriptionsShown
import com.webtoapp.ui.viewmodel.MainViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel

internal data class PlayReview(
    val app: WebApp,
    val report: PlayPolicyChecker.Report,
    val usable: Boolean,
    val packageName: String,
    val version: String,
    val versionCode: Int
) {
    val canExport get() = usable && report.blockerCount == 0
}

@Composable
fun PlayStoreScreen(
    onBack: () -> Unit,
    onCreate: () -> Unit,
    onEdit: (Long) -> Unit,
    onConfigure: (Long) -> Unit,
    onBackup: () -> Unit,
    onAbout: () -> Unit,
    initialAppId: Long? = null,
    autoStartExport: Boolean = false,
    viewModel: MainViewModel = koinViewModel()
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val apps by viewModel.webApps.collectAsStateWithLifecycle()
    val coordinator = remember(appContext) { AabExportCoordinator(appContext) }
    val session = androidx.lifecycle.viewmodel.compose.viewModel<AabExportSession>()
    val state = session.state
    var selectedId by rememberSaveable(initialAppId) { mutableStateOf(initialAppId) }
    var autoStart by rememberSaveable(initialAppId) { mutableStateOf(autoStartExport) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    var history by remember { mutableStateOf<List<DocumentSource>?>(null) }
    var historyError by remember { mutableStateOf<String?>(null) }
    var inspecting by rememberSaveable { mutableStateOf<DocumentSource?>(null) }
    var showAll by rememberSaveable { mutableStateOf(false) }
    val saveAs = rememberDocumentSaver { revision++ }
    val library = remember(appContext) {
        ManagedFileLibrary(appContext.filesDir, appContext.getExternalFilesDir(null))
    }

    fun notify(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    fun share(file: DocumentSource) {
        try {
            file.checkCurrent(library)
            context.sendFiles(library, listOf(file.file), true)
        } catch (error: Exception) {
            notify(error.userMessage())
            revision++
        }
    }

    fun openConsole() {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/console/")))
        } catch (error: ActivityNotFoundException) {
            notify(Strings.playLinkFailed)
        } catch (error: SecurityException) {
            notify(Strings.playLinkFailed)
        }
    }

    LifecycleResumeEffect(Unit) {
        revision++
        onPauseOrDispose {}
    }

    val completed = (state as? ExportState.Success)?.source
    LaunchedEffect(revision, completed) {
        try {
            val files = withContext(Dispatchers.IO) {
                library.list(LibraryArea.AAB).sortedByDescending { it.modified }.map { DocumentSource(it) }
            }
            history = files
            historyError = null
            if (completed != null && completed !in files) session.select(null)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            historyError = error.userMessage()
        }
    }

    val active = session.project?.takeIf { it.id == selectedId && (autoStart || session.busy) }
        ?: apps.firstOrNull { it.id == selectedId }
    LaunchedEffect(apps, selectedId, session.busy) {
        if (active == null && !session.busy && apps.isNotEmpty()) {
            if (selectedId != null) notify(Strings.appNotFound)
            selectedId = apps.first().id
            session.select(null)
            autoStart = false
        }
    }
    val review by produceState<PlayReview?>(null, active, revision) {
        val app = active
        if (app == null) {
            value = null
            return@produceState
        }
        value = withContext(Dispatchers.IO) {
            val options = ApkBuilder.withInstallAwareVersion(appContext, app).apkExportConfig
            PlayReview(
                app, PlayPolicyChecker.check(app), AdvancedAppTypes.isUsable(appContext, app.appType),
                ApkBuilder.resolvePackageName(app),
                options?.customVersionName?.takeIf { it.isNotBlank() } ?: "1.0.0",
                options?.customVersionCode ?: 1
            )
        }
    }
    val current = review?.takeIf { it.app == active }

    fun export() {
        val checked = current ?: return
        if (session.busy || !checked.canExport) return
        picking = false
        session.start(checked.app, coordinator)
    }

    LaunchedEffect(autoStart, current) {
        if (autoStart && current != null && current.app.id == initialAppId) {
            autoStart = false
            if (state is ExportState.Idle) export()
        }
    }

    WtaScreen(
        title = Strings.menuGooglePlay,
        subtitle = Strings.playStoreSubtitle.ifDescriptionsShown(),
        onBack = onBack,
        actions = {
            WtaIconButton(::openConsole, Icons.AutoMirrored.Outlined.OpenInNew, Strings.playConsole)
        }
    ) {
        val motion = MaterialTheme.motionScheme
        val fade = motion.fastEffectsSpec<Float>()
        val placement = motion.defaultSpatialSpec<androidx.compose.ui.unit.IntOffset>()
        val previous = remember(history, completed) { history.orEmpty().filterNot { it.file == completed?.file } }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = WtaSpacing.ScreenHorizontal, vertical = WtaSpacing.Medium),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.CardGap)
        ) {
            item("project") {
                when {
                    active == null && apps.isEmpty() -> NewPlayProject(onCreate)
                    current == null -> WtaLoadingState()
                    else -> PlayProjectCard(
                        review = current,
                        sourceId = initialAppId?.takeIf { it == current.app.id },
                        count = apps.size,
                        state = state,
                        cancelling = session.cancelling,
                        pick = { picking = true },
                        edit = { session.select(null); onEdit(current.app.id) },
                        configure = { session.select(null); onConfigure(current.app.id) },
                        about = onAbout,
                        export = ::export,
                        cancel = session::cancel,
                        save = saveAs,
                        inspect = { inspecting = it },
                        share = ::share
                    )
                }
            }
            item("guide") {
                PlayGuide(active == null && apps.isEmpty(), onBackup, ::openConsole)
            }
            if (historyError != null) {
                item("historyError") {
                    WtaSettingCard {
                        WtaSettingRow(title = historyError.orEmpty(), icon = Icons.Outlined.ErrorOutline) {
                            WtaIconButton({ revision++ }, Icons.Outlined.Refresh, Strings.retry)
                        }
                    }
                }
            } else if (previous.isNotEmpty()) {
                item("history") {
                    WtaSettingCard {
                        WtaSettingRow(Strings.playStoreRecentAabs, icon = Icons.Outlined.History) {
                            WtaBadge(previous.size.toString())
                        }
                        previous.take(3).forEach { file ->
                            WtaSectionDivider()
                            PlayFileRow(file, saveAs, ::share) { inspecting = file }
                        }
                        if (previous.size > 3) {
                            WtaSectionDivider()
                            WtaChoiceRow(Strings.fileLibraryAll, previous.size.toString(),
                                isExpanded = showAll, onClick = { showAll = !showAll })
                        }
                    }
                }
                if (showAll) {
                    items(previous.drop(3), key = { it.file.path }) { file ->
                        WtaCard(Modifier.fillMaxWidth().animateItem(fade, placement, fade), contentPadding = PaddingValues(0.dp)) {
                            PlayFileRow(file, saveAs, ::share) { inspecting = file }
                        }
                    }
                }
            } else if (completed == null && history != null && active != null) {
                item("emptyHistory") {
                    WtaSettingCard {
                        WtaSettingRow(Strings.playNoHistory, icon = Icons.Outlined.History)
                    }
                }
            }
        }
    }
    inspecting?.let { PlayBundleDetails(it) { inspecting = null } }
    if (picking && !session.busy) PlayProjectPicker(apps, selectedId, { picking = false }) { app ->
        picking = false
        if (app.id != selectedId) {
            autoStart = false
            session.select(null)
            selectedId = app.id
        }
    }
}

@Composable
private fun NewPlayProject(create: () -> Unit) {
    WtaCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WtaIconPlate(Modifier.size(WtaSize.IconPlateLarge)) {
                Icon(Icons.Outlined.Inventory2, null, Modifier.size(WtaSize.IconLarge), tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Spacer(Modifier.width(WtaSpacing.IconTextGap))
            Column(Modifier.weight(1f)) {
                Text(Strings.playBundleTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("AAB · API ${ProtoManifestRewriter.DEFAULT_PLAY_TARGET_SDK}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (LocalShowDescriptions.current) {
            Spacer(Modifier.height(WtaSpacing.Medium))
            Text(Strings.playStartHint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(WtaSpacing.Large))
        WtaButton(create, Strings.playNewProject, Modifier.fillMaxWidth(), leadingIcon = Icons.Outlined.Add)
    }
}

@Composable
private fun PlayGuide(empty: Boolean, backup: () -> Unit, console: () -> Unit) {
    var expanded by rememberSaveable(empty) { mutableStateOf(empty) }
    WtaSettingCard {
        WtaChoiceRow(Strings.playGuide, "", icon = Icons.Outlined.Route, isExpanded = expanded, onClick = { expanded = !expanded })
        AnimatedVisibility(expanded, enter = WtaExpandIn, exit = WtaShrinkOut) {
            Column {
                WtaSectionDivider()
                WtaSettingRow(Strings.playIdentityStep, subtitle = Strings.playIdentityHint.ifDescriptionsShown(),
                    icon = Icons.Outlined.AssignmentTurnedIn, showIconPlate = false, subtitleMaxLines = Int.MAX_VALUE)
                WtaSettingRow(Strings.playKeyStep, subtitle = Strings.playKeyHint.ifDescriptionsShown(),
                    icon = Icons.Outlined.Key, showIconPlate = false, subtitleMaxLines = Int.MAX_VALUE, onClick = backup) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null)
                }
                WtaSettingRow(Strings.playTestStep, subtitle = Strings.playTestHint.ifDescriptionsShown(),
                    icon = Icons.Outlined.Science, showIconPlate = false, subtitleMaxLines = Int.MAX_VALUE, onClick = console) {
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, Strings.playConsole)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayProjectPicker(apps: List<WebApp>, selected: Long?, dismiss: () -> Unit, select: (WebApp) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(apps, query) {
        val term = query.trim()
        if (term.isEmpty()) apps else apps.filter { app ->
            app.name.contains(term, true) || app.url.contains(term, true) || app.appType.name.contains(term, true) ||
                ApkBuilder.resolvePackageName(app).contains(term, true)
        }
    }
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Text(Strings.playStoreChangeApp, Modifier.padding(horizontal = WtaSpacing.RowHorizontal),
            style = MaterialTheme.typography.titleLarge)
        WtaTextField(query, { query = it }, Modifier.fillMaxWidth().padding(WtaSpacing.Large),
            placeholder = Strings.search, leadingIcon = Icons.Outlined.Search, singleLine = true,
            trailingIcon = if (query.isEmpty()) null else {
                { WtaIconButton({ query = "" }, Icons.Outlined.Clear, Strings.clear) }
            })
        LazyColumn(Modifier.fillMaxWidth().fillMaxHeight(.65f).imePadding()) {
            if (filtered.isEmpty()) item { WtaSettingRow(Strings.playStoreNoMatch, icon = Icons.Outlined.SearchOff) }
            items(filtered, key = { it.id }) { app ->
                WtaSettingRow(title = app.name, subtitle = ApkBuilder.resolvePackageName(app),
                    iconContent = { WtaAppIcon(app, size = WtaSize.IconPlate) },
                    showIconPlate = false, onClick = { select(app) }) {
                    if (app.id == selected) Icon(Icons.Outlined.CheckCircle, Strings.selected, tint = WtaColors.semantic.success)
                }
            }
        }
    }
}
