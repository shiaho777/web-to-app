package com.webtoapp.ui.screens

import com.webtoapp.ui.animation.projectCardBounds
import com.webtoapp.data.model.WebApp
import android.net.Uri
import com.webtoapp.ui.design.WtaButton
import com.webtoapp.ui.design.WtaChoiceRow
import com.webtoapp.core.host.html.HtmlUpdate
import com.webtoapp.ui.design.WtaButtonVariant
import com.webtoapp.ui.design.WtaSettingCard
import com.webtoapp.ui.design.WtaSwitch
import android.provider.DocumentsContract
import com.webtoapp.core.logging.AppLogger
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.window.DialogProperties
import com.webtoapp.ui.design.WtaExpandIn
import com.webtoapp.ui.design.WtaShrinkOut
import com.webtoapp.ui.viewmodel.HtmlEditorDraft
import com.webtoapp.ui.viewmodel.HtmlFileAction
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.linux.HtmlProjectOptimizer
import com.webtoapp.core.linux.NativeNodeEngine
import com.webtoapp.data.model.HtmlConfig
import com.webtoapp.data.model.HtmlFile
import com.webtoapp.data.model.HtmlFileType
import com.webtoapp.data.model.HtmlLoadMode
import com.webtoapp.core.host.icons.IconSource
import com.webtoapp.ui.components.*
import com.webtoapp.ui.design.WtaAlertDialog
import com.webtoapp.ui.design.WtaLoadingIndicator
import com.webtoapp.ui.screens.create.WtaCreateFlowScaffold
import com.webtoapp.ui.screens.create.WtaCreateFlowSection
import com.webtoapp.util.HtmlProjectProcessor
import com.webtoapp.util.ZipProjectImporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.data.model.PortConflictMode
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.ifDescriptionsShown
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.design.WtaSegmentedRow

private fun HtmlProjectProcessor.ProjectIssue.isActionableAnalysisIssue(): Boolean {
    return severity == HtmlProjectProcessor.IssueSeverity.ERROR ||
        severity == HtmlProjectProcessor.IssueSeverity.WARNING
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun CreateHtmlAppScreen(
    existingApp: WebApp? = null,
    onBack: () -> Unit,
    onCreated: (
        name: String,
        htmlConfig: HtmlConfig?,
        iconUri: Uri?,
        themeType: String
    ) -> Unit,
    onZipCreated: (
        name: String,
        extractedDir: String,
        entryFile: String,
        iconUri: Uri?,
        enableJavaScript: Boolean,
        enableLocalStorage: Boolean,
        loadMode: HtmlLoadMode,
        port: Int,
        portConflictMode: PortConflictMode
    ) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
    onUpdate: ((HtmlConfig, String?, HtmlUpdate) -> Unit)? = null,
    importDir: String? = null,
    importProjectName: String? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isEditMode = existingApp != null

    var selectedTabIndex by remember { mutableIntStateOf(0) }

    val draft: HtmlEditorDraft = viewModel {
        HtmlEditorDraft(context.applicationContext, existingApp, importDir, importProjectName, createSavedStateHandle())
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { draft.flush() }
    if (draft.awaitingRecovery) {
        WtaCreateFlowScaffold(
            title = if (isEditMode) Strings.editApp else Strings.createHtmlAppTitle,
            onBack = onBack
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (draft.action != null) WtaLoadingIndicator()
            }
        }
        if (draft.recoveryFailed || draft.error != null) {
            WtaAlertDialog(
                onDismissRequest = {},
                properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
                title = draft.error ?: Strings.loadFailed,
                text = Strings.htmlDraftRecoveryFailed,
                confirmButton = {
                    TextButton(onClick = draft::restore, enabled = draft.action == null) { Text(Strings.btnRetry) }
                },
                dismissButton = {
                    TextButton(onClick = draft::discardRecovery, enabled = draft.action == null) { Text(Strings.discardChanges) }
                }
            )
        }
        return
    }
    var appName by draft.appName
    var appIconPath by draft.appIconPath
    val manualFiles = draft.files
    val fileBusy = draft.action != null
    val loadingFiles = draft.action == HtmlFileAction.RESTORE

    var showUpdate by remember { mutableStateOf(false) }
    var updateSource by remember { mutableStateOf<HtmlUpdateSource?>(null) }
    var zipAnalysis by remember { mutableStateOf<ZipProjectImporter.ZipProjectAnalysis?>(null) }
    var zipImporting by remember { mutableStateOf(false) }
    var zipError by remember { mutableStateOf<String?>(null) }
    var zipEntryFile by remember { mutableStateOf("") }
    var showEntryFileDialog by remember { mutableStateOf(false) }
    var showFileListDialog by remember { mutableStateOf(false) }

    var folderAnalysis by remember { mutableStateOf<ZipProjectImporter.ZipProjectAnalysis?>(null) }
    var folderImporting by remember { mutableStateOf(false) }
    var folderError by remember { mutableStateOf<String?>(null) }
    var folderEntryFile by remember { mutableStateOf("") }
    var showFolderEntryFileDialog by remember { mutableStateOf(false) }
    var showFolderFileListDialog by remember { mutableStateOf(false) }

    var enableJavaScript by draft.enableJavaScript
    var enableLocalStorage by draft.enableLocalStorage
    var loadMode by draft.loadMode
    var serverPort by draft.serverPort
    var portConflictMode by draft.portConflictMode
    val themeType = existingApp?.themeType ?: "AURORA"

    var enableOptimize by draft.enableOptimize
    var isOptimizing by remember { mutableStateOf(false) }
    var optimizeResult by remember { mutableStateOf<HtmlProjectOptimizer.OptimizeResult?>(null) }
    val esbuildAvailable = remember { NativeNodeEngine.isAvailable(context) }

    var projectAnalysis by remember { mutableStateOf<HtmlProjectProcessor.ProjectAnalysis?>(null) }
    var showAnalysisDialog by remember { mutableStateOf(false) }

    LaunchedEffect(manualFiles) {
        val htmlFile = manualFiles.firstOrNull { it.type == HtmlFileType.HTML || it.name.endsWith(".html", ignoreCase = true) || it.name.endsWith(".htm", ignoreCase = true) }
        if (htmlFile != null) {
            projectAnalysis = withContext(Dispatchers.IO) {
                HtmlProjectProcessor.analyzeProject(
                    htmlFilePath = htmlFile.path,
                    cssFilePath = manualFiles.firstOrNull { it.type == HtmlFileType.CSS }?.path,
                    jsFilePath = manualFiles.firstOrNull { it.type == HtmlFileType.JS }?.path,
                    projectFiles = manualFiles.associate { it.name to it.path }
                )
            }
        } else {
            projectAnalysis = null
        }
    }

    val canCreate = when (selectedTabIndex) {
        0 -> manualFiles.any { it.type == HtmlFileType.HTML || it.name.endsWith(".html", ignoreCase = true) || it.name.endsWith(".htm", ignoreCase = true) }
        1 -> zipAnalysis != null && zipAnalysis!!.htmlFiles.isNotEmpty()
        2 -> folderAnalysis != null && folderAnalysis!!.htmlFiles.isNotEmpty()
        else -> false
    }

    val hasIssues = projectAnalysis?.issues?.any { it.isActionableAnalysisIssue() } == true

    val zipPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let { zipUri ->
            zipImporting = true
            zipError = null
            zipAnalysis = null
            scope.launch {
                try {
                    val analysis = withContext(Dispatchers.IO) {
                        ZipProjectImporter.importZip(context, zipUri)
                    }
                    zipAnalysis = analysis
                    zipEntryFile = existingApp?.htmlConfig?.entryFile?.takeIf { entry ->
                        analysis.htmlFiles.any { it.relativePath == entry }
                    } ?: analysis.entryFile
                    if (appName.isBlank()) {
                        appName = analysis.suggestedAppName
                    }
                    if (analysis.htmlFiles.isEmpty()) {
                        zipError = Strings.zipNoHtmlWarning
                    }
                } catch (e: ZipProjectImporter.ZipImportException) {
                    zipError = e.message
                } catch (e: Exception) {
                    zipError = e.message ?: "Unknown error"
                } finally {
                    zipImporting = false
                }
            }
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri?.let { treeUri ->
            folderImporting = true
            folderError = null
            folderAnalysis = null
            scope.launch {
                try {
                    val analysis = withContext(Dispatchers.IO) {
                        importFolderFromSaf(context, treeUri)
                    }
                    folderAnalysis = analysis
                    folderEntryFile = existingApp?.htmlConfig?.entryFile?.takeIf { entry ->
                        analysis.htmlFiles.any { it.relativePath == entry }
                    } ?: analysis.entryFile
                    if (appName.isBlank()) {
                        appName = analysis.suggestedAppName
                    }
                    if (analysis.htmlFiles.isEmpty()) {
                        folderError = Strings.folderNoHtmlWarning
                    }
                } catch (e: Exception) {
                    folderError = e.message ?: "Unknown error"
                } finally {
                    folderImporting = false
                }
            }
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) draft.importFile(uri)
    }

    val entryFile = existingApp?.htmlConfig?.entryFile?.takeIf { entry ->
        manualFiles.any { it.name == entry }
    } ?: manualFiles.firstOrNull {
        it.type == HtmlFileType.HTML || it.name.endsWith(".html", ignoreCase = true) || it.name.endsWith(".htm", ignoreCase = true)
    }?.name?.takeIf { it.isNotBlank() && it.substringBeforeLast(".").isNotBlank() } ?: "index.html"

    val iconSource = remember(selectedTabIndex, manualFiles, entryFile, zipAnalysis, zipEntryFile, folderAnalysis, folderEntryFile) {
        when (selectedTabIndex) {
            0 -> manualFiles.takeIf { it.isNotEmpty() }?.let { files ->
                IconSource.Project(entry = entryFile, files = files.associate { it.name to it.path })
            }
            1 -> zipAnalysis?.let { IconSource.Project(it.extractDir, zipEntryFile) }
            else -> folderAnalysis?.let { IconSource.Project(it.extractDir, folderEntryFile) }
        }
    }
    val iconDiscovery = rememberAppIconDiscovery(iconSource, appIconPath, !isEditMode) { appIconPath = it }

    val hasUnsavedChanges = draft.modified || zipAnalysis != null || folderAnalysis != null
    var showExitConfirmDialog by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = hasUnsavedChanges) {
        showExitConfirmDialog = true
    }

    if (showExitConfirmDialog) {
        WtaAlertDialog(
            onDismissRequest = { showExitConfirmDialog = false },
            title = Strings.unsavedChangesTitle,
            text = Strings.unsavedChangesMessage,
            confirmButton = {
                TextButton(
                    onClick = {
                        showExitConfirmDialog = false
                        onBack()
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text(Strings.discardChanges)
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitConfirmDialog = false }) {
                    Text(Strings.keepEditing)
                }
            }
        )
    }

    draft.document?.let { document ->
        CodeEditorDialog(
            fileType = document.type,
            initialContent = document.initial,
            draft = document.editor,
            notice = { HtmlDraftNotice(draft) },
            saving = draft.action == HtmlFileAction.WRITE,
            onSave = draft::saveDocument,
            onDismiss = draft::closeDocument
        )
    }

    draft.pendingReplacement?.let { file ->
        WtaAlertDialog(
            onDismissRequest = { draft.confirmReplacement(false) },
            title = Strings.codeEditorReplace,
            text = file.name,
            confirmButton = {
                TextButton(onClick = { draft.confirmReplacement(true) }) { Text(Strings.codeEditorReplace) }
            },
            dismissButton = {
                TextButton(onClick = { draft.confirmReplacement(false) }) { Text(Strings.btnCancel) }
            }
        )
    }

    draft.error?.let { message ->
        WtaAlertDialog(
            onDismissRequest = draft::dismissError,
            title = message,
            confirmButton = {
                TextButton(onClick = draft::dismissError) { Text(Strings.btnOk) }
            }
        )
    }

    WtaCreateFlowScaffold(
        title = if (isEditMode) Strings.editApp else Strings.createHtmlAppTitle,
        onBack = {
            if (hasUnsavedChanges) showExitConfirmDialog = true else onBack()
        },
        actions = {
            TextButton(
                onClick = {
                    val finalIconUri = appIconPath?.let { Uri.fromFile(File(it)) }

                    when (selectedTabIndex) {
                        0 -> {
                            val name = appName.ifBlank { Strings.createHtmlApp }
                            val project = (existingApp?.htmlConfig ?: HtmlConfig()).copy(
                                entryFile = entryFile,
                                files = manualFiles,
                                enableJavaScript = enableJavaScript,
                                enableLocalStorage = enableLocalStorage,
                                loadMode = loadMode,
                                port = serverPort,
                                portConflictMode = portConflictMode
                            )
                            if (enableOptimize) {
                                isOptimizing = true
                                scope.launch {
                                    try {
                                        val (optimized, result) = draft.optimize(project) ?: return@launch
                                        optimizeResult = result
                                        onCreated(name, optimized, finalIconUri, themeType)
                                    } finally {
                                        isOptimizing = false
                                    }
                                }
                            } else {
                                onCreated(name, project, finalIconUri, themeType)
                            }
                        }
                        1, 2 -> {
                            val analysis = (if (selectedTabIndex == 1) zipAnalysis else folderAnalysis)
                                ?: return@TextButton
                            val entry = if (selectedTabIndex == 1) zipEntryFile else folderEntryFile
                            fun submitImport() {
                                if (isEditMode) {
                                    updateSource = HtmlUpdateSource(analysis.extractDir, entry)
                                    showUpdate = true
                                } else {
                                    onZipCreated(
                                        appName.ifBlank { analysis.suggestedAppName },
                                        analysis.extractDir, entry, finalIconUri, enableJavaScript,
                                        enableLocalStorage, loadMode, serverPort, portConflictMode
                                    )
                                }
                            }
                            if (enableOptimize) {
                                isOptimizing = true
                                scope.launch {
                                    try {
                                        optimizeResult = HtmlProjectOptimizer.optimizeDirectory(context, analysis.extractDir)
                                        submitImport()
                                    } finally {
                                        isOptimizing = false
                                    }
                                }
                            } else submitImport()
                        }
                    }
                },
                enabled = canCreate && !isOptimizing && !fileBusy
            ) {
                val status = when {
                    isOptimizing -> Strings.optimizing
                    draft.action == HtmlFileAction.IMPORT -> Strings.importing
                    draft.action == HtmlFileAction.READ -> Strings.loading
                    else -> null
                }
                val motion = MaterialTheme.motionScheme
                AnimatedContent(
                    targetState = status,
                    transitionSpec = {
                        (fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()))
                            .using(SizeTransform { _, _ -> motion.fastSpatialSpec() })
                    },
                    label = "htmlFileAction"
                ) { task ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (task != null) {
                            WtaLoadingIndicator(size = 16.dp)
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(task ?: when {
                            !isEditMode -> Strings.btnCreate
                            selectedTabIndex == 0 -> Strings.btnSave
                            else -> Strings.htmlUpdateProject
                        })
                    }
                }
            }
        }
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {

            if (draft.document == null) HtmlDraftNotice(draft)
            if (existingApp?.htmlConfig != null) {
                WtaSettingCard {
                    WtaChoiceRow(
                        title = Strings.versionHistoryTitle,
                        value = existingApp.apkExportConfig?.customVersionName ?: "1.0.0",
                        icon = Icons.Outlined.History,
                        enabled = !fileBusy && !isOptimizing,
                        onClick = { updateSource = null; showUpdate = true }
                    )
                }
            }
            WtaCreateFlowSection(title = if (isEditMode) Strings.htmlUpdateProject else Strings.importProject) {
                WtaSettingCard(
                    modifier = Modifier.projectCardBounds(existingApp),
                    contentPadding = PaddingValues(16.dp)
                ) {
                    PrimaryScrollableTabRow(
                        selectedTabIndex = selectedTabIndex,
                        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium),
                        edgePadding = 0.dp
                    ) {
                        listOf(
                            Icons.Outlined.TouchApp to Strings.manualSelectMode,
                            Icons.Outlined.FolderZip to Strings.zipImportMode,
                            Icons.Outlined.FolderOpen to Strings.folderImportMode
                        ).forEachIndexed { index, (icon, title) ->
                            Tab(
                                selected = selectedTabIndex == index,
                                onClick = { selectedTabIndex = index },
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(title)
                                    }
                                }
                            )
                        }
                    }
                }

                val motion = MaterialTheme.motionScheme
                AnimatedContent(
                    targetState = selectedTabIndex,
                    transitionSpec = {
                        val direction = if (targetState > initialState) SlideDirection.Start else SlideDirection.End
                        val enter = slideIntoContainer(direction, motion.fastSpatialSpec()) { it / 12 } +
                            fadeIn(motion.fastEffectsSpec())
                        val exit = slideOutOfContainer(direction, motion.fastSpatialSpec()) { it / 12 } +
                            fadeOut(motion.fastEffectsSpec())
                        (enter togetherWith exit).using(SizeTransform { _, _ -> motion.fastSpatialSpec() })
                    },
                    label = "htmlImportMode"
                ) { mode ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(WtaSpacing.CardGap)
                    ) {
                        when {
                            mode == 0 && loadingFiles -> {
                                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                    WtaLoadingIndicator()
                                }
                            }
                            mode == 0 && !draft.initialized -> {
                                TextButton(onClick = draft::restore) { Text(Strings.btnRetry) }
                            }
                            mode == 0 -> {
                                WtaSettingCard(
                                    modifier = Modifier.animateContentSize(MaterialTheme.motionScheme.fastSpatialSpec()),
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Text(
                                            text = Strings.selectFiles,
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        if (LocalShowDescriptions.current) {
                                            Text(
                                                text = Strings.selectFilesHint,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(modifier = Modifier.height(16.dp))
                                        }

                                        manualFiles.forEachIndexed { index, file ->
                                            val (icon, label) = when (file.type) {
                                                HtmlFileType.HTML -> Icons.Outlined.Code to Strings.htmlFile
                                                HtmlFileType.CSS -> Icons.Outlined.Palette to Strings.cssFile
                                                HtmlFileType.JS -> Icons.Outlined.Javascript to Strings.jsFile
                                                HtmlFileType.IMAGE -> Icons.Outlined.Image to Strings.image
                                                HtmlFileType.FONT -> Icons.Outlined.FontDownload to file.name.substringAfterLast('.').uppercase()
                                                HtmlFileType.OTHER -> Icons.AutoMirrored.Outlined.InsertDriveFile to file.name.substringAfterLast(".", Strings.codeEditorTitle)
                                            }
                                            key(file.path) {
                                                HtmlFileSlot(
                                                    label = label,
                                                    icon = icon,
                                                    file = file,
                                                    required = file.type == HtmlFileType.HTML,
                                                    onSelect = { filePickerLauncher.launch("*/*") },
                                                    enabled = !fileBusy && !isOptimizing,
                                                    onClear = { draft.remove(file) },
                                                    onEdit = { draft.open(file.type, file) }
                                                )
                                            }
                                            if (index < manualFiles.lastIndex) {
                                                Spacer(modifier = Modifier.height(12.dp))
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(12.dp))
                                        OutlinedButton(
                                            onClick = { filePickerLauncher.launch("*/*") },
                                            enabled = !fileBusy && !isOptimizing,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(Strings.htmlAddFiles)
                                        }
                                    }
                                }

                                WtaSettingCard(contentPadding = PaddingValues(0.dp)) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.Terminal,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Text(
                                                text = Strings.writeCode,
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        if (LocalShowDescriptions.current) {
                                            Text(
                                                text = Strings.writeCodeHint,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(modifier = Modifier.height(12.dp))
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {

                                            WtaButton(
                                                variant = WtaButtonVariant.Outlined,
                                                enabled = !fileBusy && !isOptimizing,
                                                onClick = { draft.open(HtmlFileType.HTML) },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Outlined.Code, null, Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("HTML", maxLines = 1)
                                            }

                                            WtaButton(
                                                variant = WtaButtonVariant.Outlined,
                                                enabled = !fileBusy && !isOptimizing,
                                                onClick = { draft.open(HtmlFileType.CSS) },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Outlined.Palette, null, Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("CSS", maxLines = 1)
                                            }

                                            WtaButton(
                                                variant = WtaButtonVariant.Outlined,
                                                enabled = !fileBusy && !isOptimizing,
                                                onClick = { draft.open(HtmlFileType.JS) },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Outlined.Javascript, null, Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("JS", maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }
                            mode == 1 -> {
                                ZipImportSection(
                                    zipAnalysis = zipAnalysis,
                                    zipImporting = zipImporting,
                                    zipError = zipError,
                                    zipEntryFile = zipEntryFile,
                                    onSelectZip = { zipPickerLauncher.launch("application/zip") },
                                    onChangeEntry = { showEntryFileDialog = true },
                                    onShowFileList = { showFileListDialog = true },
                                    onReimport = {
                                        zipAnalysis = null
                                        zipError = null
                                        zipPickerLauncher.launch("application/zip")
                                    }
                                )
                            }
                            else -> {
                                FolderImportSection(
                                    folderAnalysis = folderAnalysis,
                                    folderImporting = folderImporting,
                                    folderError = folderError,
                                    folderEntryFile = folderEntryFile,
                                    onSelectFolder = { folderPickerLauncher.launch(null) },
                                    onChangeEntry = { showFolderEntryFileDialog = true },
                                    onShowFileList = { showFolderFileListDialog = true },
                                    onReimport = {
                                        folderAnalysis = null
                                        folderError = null
                                        folderPickerLauncher.launch(null)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            WtaCreateFlowSection(title = Strings.appConfig) {
            if (!isEditMode) {
            WtaSettingCard(contentPadding = PaddingValues(0.dp)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = Strings.labelAppInfo,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    AppNameTextFieldSimple(
                        value = appName,
                        onValueChange = { appName = it }
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    IconPickerWithLibrary(
                        appName = appName,
                        iconBackgroundColor = existingApp?.apkExportConfig?.iconBackgroundColor,
                        iconPath = appIconPath,
                        iconDiscovery = iconDiscovery,
                        onSelectFromLibrary = { appIconPath = it }
                    )
                }
            }
            }

            WtaSettingCard(contentPadding = PaddingValues(0.dp)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = Strings.labelAdvancedConfig,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(weight = 1f, fill = true)) {
                            Text(Strings.enableJavaScript)
                            Text(
                                text = Strings.enableJsHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        WtaSwitch(
                            checked = enableJavaScript,
                            onCheckedChange = { enableJavaScript = it }
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(weight = 1f, fill = true)) {
                            Text(Strings.enableLocalStorage)
                            Text(
                                text = Strings.enableLocalStorageHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        WtaSwitch(
                            checked = enableLocalStorage,
                            onCheckedChange = { enableLocalStorage = it }
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(8.dp))

                    val isLocalServer = loadMode == HtmlLoadMode.LOCAL_HTTP
                    Text(
                        text = Strings.htmlLoadModeTitle,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (LocalShowDescriptions.current) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = Strings.htmlLoadModeHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    val loadModes = listOf(HtmlLoadMode.AUTO, HtmlLoadMode.FILE, HtmlLoadMode.LOCAL_HTTP)
                    WtaSegmentedRow(
                        options = listOf(
                            Strings.htmlLoadModeAuto,
                            Strings.htmlLoadModeFile,
                            Strings.htmlLoadModeServer
                        ),
                        selectedIndex = loadModes.indexOf(loadMode).coerceAtLeast(0),
                        onSelect = { index -> loadMode = loadModes[index] }
                    )

                    androidx.compose.animation.AnimatedVisibility(
                        visible = isLocalServer,
                        enter = CardExpandTransition,
                        exit = CardCollapseTransition
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, top = 8.dp, bottom = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            HorizontalDivider()
                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = Strings.portConfigTitle,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(8.dp))

                            var htmlPortInput by remember {
                                mutableStateOf(if (serverPort > 0) serverPort.toString() else "")
                            }
                            androidx.compose.runtime.LaunchedEffect(serverPort == 0) {
                                if (serverPort > 0 && htmlPortInput.toIntOrNull() != serverPort) {
                                    htmlPortInput = serverPort.toString()
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = Strings.portAutoAssign,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        text = Strings.portAutoAssignHint,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                WtaSwitch(
                                    checked = serverPort == 0,
                                    onCheckedChange = { auto ->
                                        if (auto) {
                                            serverPort = 0
                                        } else {
                                            val restored = htmlPortInput.toIntOrNull()?.takeIf { it in 1024..65535 } ?: 8080
                                            htmlPortInput = restored.toString()
                                            serverPort = restored
                                        }
                                    }
                                )
                            }
                            androidx.compose.animation.AnimatedVisibility(
                                visible = serverPort > 0,
                                enter = CardExpandTransition,
                                exit = CardCollapseTransition
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = Strings.portDefaultLabel,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier.width(100.dp)
                                    ) {
                                        BasicTextField(
                                            value = htmlPortInput,
                                            onValueChange = { text ->
                                                val digits = text.filter { it.isDigit() }.take(5)
                                                htmlPortInput = digits
                                                val num = digits.toIntOrNull()
                                                if (num != null && num in 1024..65535) serverPort = num
                                            },
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                                textAlign = TextAlign.Center
                                            ),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider()
                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = Strings.portConflictTitle,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(4.dp))

                            WtaSegmentedRow(
                                options = listOf(Strings.portConflictAutoKill, Strings.portConflictAlert),
                                selectedIndex = if (portConflictMode == PortConflictMode.AUTO_KILL) 0 else 1,
                                onSelect = { index ->
                                    portConflictMode = if (index == 0) PortConflictMode.AUTO_KILL else PortConflictMode.ALERT
                                }
                            )
                            val conflictHint = if (portConflictMode == PortConflictMode.AUTO_KILL) {
                                Strings.portConflictAutoKillHint
                            } else {
                                Strings.portConflictAlertHint
                            }
                            conflictHint.ifDescriptionsShown()?.let { hint ->
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = hint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(weight = 1f, fill = true)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(Strings.optimizeCode)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (esbuildAvailable) "esbuild" else "built-in",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (esbuildAvailable)
                                        MaterialTheme.colorScheme.primary
                                    else
                                        MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .background(
                                            if (esbuildAvailable)
                                                MaterialTheme.colorScheme.primaryContainer
                                            else
                                                MaterialTheme.colorScheme.surfaceVariant,
                                            MaterialTheme.shapes.extraSmall
                                        )
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = Strings.optimizeCodeHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!esbuildAvailable) {
                                Text(
                                    text = Strings.optimizeJsSkippedNoEsbuild,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        WtaSwitch(
                            checked = enableOptimize,
                            onCheckedChange = { enableOptimize = it }
                        )
                    }

                    if (optimizeResult != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        val result = optimizeResult!!
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(
                                containerColor = if (result.success)
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                else
                                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                            )
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                if (result.success) {
                                    Text(
                                        text = Strings.optimizeComplete,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    if (result.jsFilesOptimized > 0) {
                                        Text(
                                            text = Strings.optimizeResultJs.replace("%d", result.jsFilesOptimized.toString()),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (result.cssFilesOptimized > 0) {
                                        Text(
                                            text = Strings.optimizeResultCss.replace("%d", result.cssFilesOptimized.toString()),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (result.tsFilesCompiled > 0) {
                                        Text(
                                            text = Strings.optimizeResultTs.replace("%d", result.tsFilesCompiled.toString()),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (result.savedBytes > 0) {
                                        Text(
                                            text = Strings.optimizeResultSaved.replace("%s", formatFileSize(result.savedBytes)),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                } else {
                                    Text(
                                        text = Strings.optimizeFailed.replace("%s", result.error ?: ""),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }

            if (hasIssues) {
                TextButton(onClick = { showAnalysisDialog = true }) {
                    Text(Strings.viewAnalysisResult)
                }
            }
        }
    }

    if (showAnalysisDialog && projectAnalysis != null) {
        ProjectAnalysisDialog(
            analysis = projectAnalysis!!,
            onDismiss = { showAnalysisDialog = false }
        )
    }

    if (showUpdate && existingApp?.htmlConfig != null) {
        HtmlUpdateDialog(
            app = existingApp,
            source = updateSource,
            manualChanges = draft.filesModified,
            onClose = { showUpdate = false },
            onApply = { update ->
                val settings = existingApp.htmlConfig.copy(
                    enableJavaScript = enableJavaScript,
                    enableLocalStorage = enableLocalStorage,
                    loadMode = loadMode,
                    port = serverPort,
                    portConflictMode = portConflictMode
                )
                requireNotNull(onUpdate)(settings, updateSource?.directory, update)
                showUpdate = false
            }
        )
    }

    if (showEntryFileDialog && zipAnalysis != null) {
        ZipEntryFileDialog(
            htmlFiles = zipAnalysis!!.htmlFiles.map { it.relativePath },
            currentEntry = zipEntryFile,
            onSelect = { selected ->
                zipEntryFile = selected
                showEntryFileDialog = false
            },
            onDismiss = { showEntryFileDialog = false }
        )
    }

    if (showFileListDialog && zipAnalysis != null) {
        ZipFileListDialog(
            analysis = zipAnalysis!!,
            onDismiss = { showFileListDialog = false }
        )
    }

    if (showFolderEntryFileDialog && folderAnalysis != null) {
        ZipEntryFileDialog(
            htmlFiles = folderAnalysis!!.htmlFiles.map { it.relativePath },
            currentEntry = folderEntryFile,
            onSelect = { selected ->
                folderEntryFile = selected
                showFolderEntryFileDialog = false
            },
            onDismiss = { showFolderEntryFileDialog = false }
        )
    }

    if (showFolderFileListDialog && folderAnalysis != null) {
        ZipFileListDialog(
            analysis = folderAnalysis!!,
            onDismiss = { showFolderFileListDialog = false }
        )
    }
}

@Composable
private fun ProjectAnalysisDialog(
    analysis: HtmlProjectProcessor.ProjectAnalysis,
    onDismiss: () -> Unit
) {
    val actionableIssues = analysis.issues.filter { it.isActionableAnalysisIssue() }

    WtaAlertDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Outlined.Analytics,
        iconTint = MaterialTheme.colorScheme.primary,
        title = Strings.projectAnalysisResult,
        content = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {

                if (actionableIssues.isNotEmpty()) {
                    item {
                        Text(
                            text = Strings.detectedIssues,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    items(actionableIssues) { issue ->
                        IssueCard(issue)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(Strings.gotIt)
            }
        }
    )
}

@Composable
private fun IssueCard(issue: HtmlProjectProcessor.ProjectIssue) {
    val contentColor = MaterialTheme.colorScheme.onSurface
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(
            text = issue.message,
            style = MaterialTheme.typography.bodySmall,
            color = contentColor
        )
        issue.file?.let {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = Strings.fileLabel.format(it),
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.7f)
            )
        }
        issue.suggestion?.let {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = it,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.8f)
            )
        }
    }
}

private fun formatFileSize(size: Long): String {
    return when {
        size < 1024 -> "$size B"
        size < 1024 * 1024 -> "${size / 1024} KB"
        else -> String.format(java.util.Locale.getDefault(), "%.1f MB", size / (1024.0 * 1024.0))
    }
}

@Composable
private fun HtmlDraftNotice(draft: HtmlEditorDraft) {
    val accessibility = LocalAccessibilityManager.current
    val failed = draft.checkpointFailed
    val restored = draft.recovered
    LaunchedEffect(restored, failed, accessibility) {
        if (restored && !failed) {
            delay(accessibility?.calculateRecommendedTimeoutMillis(
                originalTimeoutMillis = 4000L,
                containsText = true,
                containsControls = true
            ) ?: 4000L)
            draft.dismissRecoveryNotice()
        }
    }
    androidx.compose.animation.AnimatedVisibility(
        visible = failed,
        enter = WtaExpandIn,
        exit = WtaShrinkOut
    ) {
        HtmlDraftMessage(Strings.htmlDraftCheckpointFailed, Strings.btnRetry, MaterialTheme.colorScheme.errorContainer, draft::flush)
    }
    androidx.compose.animation.AnimatedVisibility(
        visible = restored && !failed,
        enter = WtaExpandIn,
        exit = WtaShrinkOut
    ) {
        HtmlDraftMessage(Strings.htmlDraftRestored, Strings.close, MaterialTheme.colorScheme.secondaryContainer, draft::dismissRecoveryNotice)
    }
}

@Composable
private fun HtmlDraftMessage(message: String, action: String, color: Color, onClick: () -> Unit) {
    Surface(color = color, shape = MaterialTheme.shapes.medium) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = WtaSpacing.Large, end = WtaSpacing.Small),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f).padding(vertical = WtaSpacing.Small)
            )
            TextButton(onClick = onClick) { Text(action) }
        }
    }
}

@Composable
private fun CodeEditorDialog(
    fileType: HtmlFileType,
    initialContent: String,
    draft: CodeEditorDraft,
    notice: @Composable () -> Unit,
    saving: Boolean,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {

    val language = when (fileType) {
        HtmlFileType.HTML -> "HTML"
        HtmlFileType.CSS -> "CSS"
        HtmlFileType.JS -> "JavaScript"
        else -> Strings.codeEditorTitle
    }
    val placeholder = when (fileType) {
        HtmlFileType.HTML -> Strings.htmlCodePlaceholder
        HtmlFileType.CSS -> Strings.cssCodePlaceholder
        HtmlFileType.JS -> Strings.jsCodePlaceholder
        else -> ""
    }
    com.webtoapp.ui.components.WtaCodeEditorDialog(
        language = language,
        initialContent = initialContent,
        draft = draft,
        saving = saving,
        notice = notice,
        placeholder = placeholder,
        onSave = onSave,
        onDismiss = onDismiss
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ZipImportSection(
    zipAnalysis: ZipProjectImporter.ZipProjectAnalysis?,
    zipImporting: Boolean,
    zipError: String?,
    zipEntryFile: String,
    onSelectZip: () -> Unit,
    onChangeEntry: () -> Unit,
    onShowFileList: () -> Unit,
    onReimport: () -> Unit
) {
    if (zipImporting) {

        WtaSettingCard(contentPadding = PaddingValues(0.dp)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                WtaLoadingIndicator()
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = Strings.zipImporting,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    } else if (zipAnalysis != null) {

        WtaSettingCard(contentPadding = PaddingValues(0.dp)) {
            Column(modifier = Modifier.padding(16.dp)) {

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = Strings.zipProjectAnalysis,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    TextButton(onClick = onReimport) {
                        Icon(
                            Icons.Outlined.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(Strings.zipReimport, style = MaterialTheme.typography.labelMedium)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f))
                        .clickable { onChangeEntry() }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Outlined.Home,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(weight = 1f, fill = true)) {
                        Text(
                            text = Strings.zipEntryFile,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = zipEntryFile,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (zipAnalysis.htmlFiles.size > 1) {
                        Icon(
                            Icons.Outlined.SwapHoriz,
                            contentDescription = Strings.zipChangeEntry,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = Strings.zipResourceStats,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(8.dp))

                val stats = zipAnalysis.stats
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    stats.forEach { stat ->
                        AssistChip(
                            onClick = { onShowFileList() },
                            label = {
                                Text(
                                    "${stat.type.icon} ${stat.type.label}: ${stat.count}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier.height(28.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = Strings.zipTotalFiles.replace("%d", zipAnalysis.totalFileCount.toString()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = Strings.zipTotalSize.replace("%s", zipAnalysis.formattedTotalSize),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    onClick = onShowFileList,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.List,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(Strings.zipFileTreeTitle, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    } else {

        WtaSettingCard(contentPadding = PaddingValues(0.dp)) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = Strings.selectZipFile,
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = Strings.selectZipHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))

                WtaButton(
                    variant = WtaButtonVariant.Outlined,
                    onClick = onSelectZip,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.Outlined.FolderZip,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(Strings.selectZipFile)
                }

                if (zipError != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Outlined.Error,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = zipError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ZipEntryFileDialog(
    htmlFiles: List<String>,
    currentEntry: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    WtaAlertDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Outlined.Home,
        iconTint = MaterialTheme.colorScheme.primary,
        title = Strings.zipSelectEntryTitle,
        content = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(htmlFiles, key = { it }) { file ->
                    val isSelected = file == currentEntry
                    Row(
                        modifier = Modifier
                            .animateItem()
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .background(
                                if (isSelected)
                                    MaterialTheme.colorScheme.primaryContainer
                                else
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                            )
                            .clickable { onSelect(file) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (isSelected) Icons.Filled.CheckCircle
                            else Icons.Outlined.Circle,
                            contentDescription = null,
                            tint = if (isSelected)
                                MaterialTheme.colorScheme.primary
                            else
                                MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = file,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isSelected)
                                MaterialTheme.colorScheme.primary
                            else
                                MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(Strings.gotIt)
            }
        }
    )
}

@Composable
private fun ZipFileListDialog(
    analysis: ZipProjectImporter.ZipProjectAnalysis,
    onDismiss: () -> Unit
) {
    WtaAlertDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Outlined.FolderOpen,
        iconTint = MaterialTheme.colorScheme.primary,
        title = Strings.zipFileTreeTitle + " (${analysis.totalFileCount})",
        content = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {

                analysis.stats.forEach { stat ->
                    item {
                        Text(
                            text = "${stat.type.icon} ${stat.type.label} (${stat.count})",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                        )
                    }

                    val filesOfType = analysis.allFiles.filter { it.resourceType == stat.type }
                    items(filesOfType, key = { it.relativePath }) { file ->
                        Row(
                            modifier = Modifier
                                .animateItem()
                                .fillMaxWidth()
                                .background(
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f),
                                    MaterialTheme.shapes.small
                                )
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = file.relativePath,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(weight = 1f, fill = true),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = file.size.toFileSizeString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(Strings.gotIt)
            }
        }
    )
}

private fun Long.toFileSizeString(): String = when {
    this < 1024 -> "$this B"
    this < 1024 * 1024 -> "${this / 1024} KB"
    else -> String.format(java.util.Locale.getDefault(), "%.1f MB", this / (1024.0 * 1024.0))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FolderImportSection(
    folderAnalysis: ZipProjectImporter.ZipProjectAnalysis?,
    folderImporting: Boolean,
    folderError: String?,
    folderEntryFile: String,
    onSelectFolder: () -> Unit,
    onChangeEntry: () -> Unit,
    onShowFileList: () -> Unit,
    onReimport: () -> Unit
) {
    if (folderImporting) {

        WtaSettingCard(contentPadding = PaddingValues(0.dp)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                WtaLoadingIndicator()
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = Strings.folderImporting,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    } else if (folderAnalysis != null) {

        WtaSettingCard(contentPadding = PaddingValues(0.dp)) {
            Column(modifier = Modifier.padding(16.dp)) {

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = Strings.zipProjectAnalysis,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    TextButton(onClick = onReimport) {
                        Icon(
                            Icons.Outlined.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(Strings.zipReimport, style = MaterialTheme.typography.labelMedium)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f))
                        .clickable { onChangeEntry() }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Outlined.Home,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(weight = 1f, fill = true)) {
                        Text(
                            text = Strings.zipEntryFile,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = folderEntryFile,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (folderAnalysis.htmlFiles.size > 1) {
                        Icon(
                            Icons.Outlined.SwapHoriz,
                            contentDescription = Strings.zipChangeEntry,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = Strings.zipResourceStats,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(8.dp))

                val stats = folderAnalysis.stats
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    stats.forEach { stat ->
                        AssistChip(
                            onClick = { onShowFileList() },
                            label = {
                                Text(
                                    "${stat.type.icon} ${stat.type.label}: ${stat.count}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier.height(28.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = Strings.zipTotalFiles.replace("%d", folderAnalysis.totalFileCount.toString()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = Strings.zipTotalSize.replace("%s", folderAnalysis.formattedTotalSize),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    onClick = onShowFileList,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.List,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(Strings.zipFileTreeTitle, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    } else {

        WtaSettingCard(contentPadding = PaddingValues(0.dp)) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = Strings.folderSelectFolder,
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = Strings.folderSelectHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))

                WtaButton(
                    variant = WtaButtonVariant.Outlined,
                    onClick = onSelectFolder,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.Outlined.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(Strings.folderSelectFolder)
                }

                if (folderError != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Outlined.Error,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = folderError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        }
    }
}

private val FOLDER_SKIP_PATTERNS = com.webtoapp.util.ZipProjectImporter.WEB_CONTENT_EXCLUDED_DIRS

private fun importFolderFromSaf(
    context: android.content.Context,
    treeUri: Uri
): ZipProjectImporter.ZipProjectAnalysis {
    val tempDir = File(context.cacheDir, "folder_import_${System.currentTimeMillis()}").apply {
        if (exists()) deleteRecursively()
        mkdirs()
    }

    try {

        val docId = DocumentsContract.getTreeDocumentId(treeUri)
        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)

        var folderName = "HTML Project"
        context.contentResolver.query(
            docUri,
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                folderName = cursor.getString(0) ?: folderName
            }
        }

        copyDocumentTree(context, treeUri, docId, tempDir)

        val projectRoot = unwrapSingleRootDir(tempDir)

        return analyzeFolder(projectRoot, folderName)

    } catch (e: Exception) {
        tempDir.deleteRecursively()
        AppLogger.e("FolderImport", "文件夹导入失败", e)
        throw RuntimeException(Strings.folderImportFailed.replace("%s", e.message ?: "Unknown"), e)
    }
}

private fun copyDocumentTree(
    context: android.content.Context,
    treeUri: Uri,
    parentDocId: String,
    targetDir: File
) {
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)

    context.contentResolver.query(
        childrenUri,
        arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE
        ),
        null, null, null
    )?.use { cursor ->
        val docIdIndex = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val nameIndex = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val mimeIndex = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
        val sizeIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
        while (cursor.moveToNext()) {
            val childDocId = cursor.getString(docIdIndex) ?: throw java.io.IOException()
            val childName = cursor.getString(nameIndex) ?: throw java.io.IOException()
            if (FOLDER_SKIP_PATTERNS.any { childName.equals(it, ignoreCase = true) }) continue
            val target = File(targetDir, childName)
            if (childName.isBlank() || target.canonicalFile.parentFile != targetDir.canonicalFile ||
                target.exists() || '/' in childName || '\\' in childName) throw java.io.IOException(childName)
            if (cursor.getString(mimeIndex) == DocumentsContract.Document.MIME_TYPE_DIR) {
                if (!target.mkdir()) throw java.io.IOException(childName)
                copyDocumentTree(context, treeUri, childDocId, target)
            } else {
                val fileUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childDocId)
                val size = context.contentResolver.openInputStream(fileUri)?.use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                } ?: throw java.io.IOException(childName)
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                    val expected = cursor.getLong(sizeIndex)
                    if (expected >= 0 && size != expected) throw java.io.IOException(childName)
                }
            }
        }
        if (cursor.extras.getBoolean(DocumentsContract.EXTRA_LOADING) ||
            cursor.extras.containsKey(DocumentsContract.EXTRA_ERROR)) throw java.io.IOException()
    } ?: throw java.io.IOException()
}

private fun unwrapSingleRootDir(dir: File): File {
    val children = dir.listFiles() ?: return dir
    return if (children.size == 1 && children[0].isDirectory) {
        children[0]
    } else {
        dir
    }
}

private val HTML_EXT = setOf("html", "htm", "xhtml")
private val CSS_EXT = setOf("css")
private val JS_EXT = setOf("js", "mjs", "jsx", "ts", "tsx")
private val IMG_EXT = setOf("png", "jpg", "jpeg", "gif", "webp", "svg", "ico", "bmp", "avif")
private val FONT_EXT = setOf("ttf", "otf", "woff", "woff2", "eot")
private val AUDIO_EXT = setOf("mp3", "wav", "ogg", "aac", "flac", "m4a")
private val VIDEO_EXT = setOf("mp4", "webm", "mkv", "avi", "mov")
private val DATA_EXT = setOf("json", "xml", "csv", "txt", "md", "yaml", "yml")

private fun analyzeFolder(
    projectDir: File,
    folderName: String
): ZipProjectImporter.ZipProjectAnalysis {
    val allFiles = mutableListOf<ZipProjectImporter.ProjectFile>()
    val warnings = mutableListOf<String>()

    projectDir.walkTopDown()
        .filter { it.isFile }
        .filter { file -> !FOLDER_SKIP_PATTERNS.any { file.name.equals(it, ignoreCase = true) } }
        .forEach { file ->
            val relativePath = file.relativeTo(projectDir).path
            val resourceType = classifyFileByExt(file.name)
            allFiles.add(
                ZipProjectImporter.ProjectFile(
                    relativePath = relativePath,
                    absolutePath = file.absolutePath,
                    size = file.length(),
                    resourceType = resourceType
                )
            )
        }

    val htmlFiles = allFiles.filter { it.resourceType == ZipProjectImporter.ResourceType.HTML }

    val entryFile = htmlFiles.find { it.relativePath.equals("index.html", ignoreCase = true) }?.relativePath
        ?: htmlFiles.find { it.relativePath.equals("index.htm", ignoreCase = true) }?.relativePath
        ?: htmlFiles.find { it.fileName.equals("index.html", ignoreCase = true) }?.relativePath
        ?: htmlFiles.find { !it.relativePath.contains('/') }?.relativePath
        ?: htmlFiles.firstOrNull()?.relativePath

    if (entryFile == null && htmlFiles.isEmpty()) {
        warnings.add(Strings.folderNoHtmlWarning)
    }

    if (allFiles.any { it.size > 50 * 1024 * 1024 }) {
        warnings.add(Strings.largeFileWarning)
    }

    val stats = ZipProjectImporter.ResourceType.entries
        .map { type ->
            val files = allFiles.filter { it.resourceType == type }
            ZipProjectImporter.ResourceStats(
                type = type,
                count = files.size,
                totalSize = files.sumOf { it.size }
            )
        }
        .filter { it.count > 0 }

    return ZipProjectImporter.ZipProjectAnalysis(
        extractDir = projectDir.absolutePath,
        allFiles = allFiles,
        entryFile = entryFile ?: htmlFiles.firstOrNull()?.relativePath ?: "index.html",
        htmlFiles = htmlFiles,
        stats = stats,
        totalFileCount = allFiles.size,
        totalSize = allFiles.sumOf { it.size },
        warnings = warnings,
        zipFileName = folderName
    )
}

private fun classifyFileByExt(fileName: String): ZipProjectImporter.ResourceType {
    val ext = fileName.substringAfterLast('.', "").lowercase()
    return when (ext) {
        in HTML_EXT -> ZipProjectImporter.ResourceType.HTML
        in CSS_EXT -> ZipProjectImporter.ResourceType.CSS
        in JS_EXT -> ZipProjectImporter.ResourceType.JS
        in IMG_EXT -> ZipProjectImporter.ResourceType.IMAGE
        in FONT_EXT -> ZipProjectImporter.ResourceType.FONT
        in AUDIO_EXT -> ZipProjectImporter.ResourceType.AUDIO
        in VIDEO_EXT -> ZipProjectImporter.ResourceType.VIDEO
        in DATA_EXT -> ZipProjectImporter.ResourceType.DATA
        else -> ZipProjectImporter.ResourceType.OTHER
    }
}
