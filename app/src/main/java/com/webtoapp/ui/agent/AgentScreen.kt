package com.webtoapp.ui.agent

import com.webtoapp.ui.design.wtaPageChange
import com.webtoapp.ui.screens.ToolSecondary
import com.webtoapp.ui.screens.ToolIconButton
import android.app.Application
import android.content.ClipData
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.webtoapp.core.agent.session.AgentMessage
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.agent.components.AgentContextSheet
import com.webtoapp.ui.agent.components.AgentDrawer
import com.webtoapp.ui.agent.components.AgentPanel
import com.webtoapp.ui.agent.components.AgentReveal
import com.webtoapp.ui.agent.components.AgentToolsSheet
import com.webtoapp.ui.agent.components.AgentWelcome
import com.webtoapp.ui.agent.components.AppChangesReviewCard
import com.webtoapp.ui.agent.components.ChangesReviewCard
import com.webtoapp.ui.agent.components.ChoiceBottomSheet
import com.webtoapp.ui.agent.components.Composer
import com.webtoapp.ui.agent.components.MarkdownText
import com.webtoapp.ui.agent.components.MessageActions
import com.webtoapp.ui.agent.components.MessageBubble
import com.webtoapp.ui.agent.components.PermissionDialog
import com.webtoapp.ui.agent.components.PreviewSheet
import com.webtoapp.ui.agent.components.StreamingBubble
import com.webtoapp.ui.agent.components.TodoChecklist
import com.webtoapp.ui.agent.components.formatMessageForCopy
import com.webtoapp.ui.design.WtaAlertDialog
import com.webtoapp.ui.design.WtaButton
import com.webtoapp.ui.design.WtaButtonSize
import com.webtoapp.ui.design.WtaButtonVariant
import com.webtoapp.ui.design.WtaCard
import com.webtoapp.ui.design.WtaCardTone
import com.webtoapp.ui.design.WtaDropdownMenu
import com.webtoapp.ui.design.WtaDropdownMenuItem
import com.webtoapp.ui.design.WtaRadius
import com.webtoapp.ui.design.WtaScreen
import com.webtoapp.ui.design.WtaSize
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.theme.LocalAnimationSettings
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

@Composable
fun AgentScreen(
    onBack: () -> Unit,
    onOpenAiSettings: () -> Unit,
    onAddModel: () -> Unit,
    onOpenApp: (Long) -> Unit = {}
) {
    val context = LocalContext.current
    val app = context.applicationContext as Application
    val vm: AgentViewModel = viewModel(factory = AgentViewModel.factory(app))
    val state by vm.ui.collectAsStateWithLifecycle()
    val live by vm.livePreview.collectAsStateWithLifecycle()
    val livePage = live?.takeIf { it.sessionId == state.currentSession?.id }
    var watching by remember(livePage) { mutableStateOf(false) }
    val clipboard = LocalClipboard.current

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val conversationPositions = rememberSaveableStateHolder()
    val focusManager = LocalFocusManager.current
    val openModel: () -> Unit = {
        focusManager.clearFocus()
        if (state.modelMissing) onAddModel() else vm.openModelPicker()
    }

    var drawerMounted by remember { mutableStateOf(false) }
    var actionsOpen by remember { mutableStateOf(false) }
    var toolsOpen by rememberSaveable { mutableStateOf(false) }
    val planReview = state.pendingPlanReview
    var planReviewOpen by rememberSaveable(state.currentSession?.id, planReview) {
        mutableStateOf(planReview != null)
    }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris -> vm.attachUris(uris) }
    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris -> vm.attachUris(uris) }
    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri -> uri?.let { vm.attachFolder(it) } }
    val skillPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(vm::importSkill) }

    val leaveScreen: () -> Unit = {
        scope.launch {
            if (state.previewOpen) {
                vm.closePreview()
                return@launch
            }
            if (state.drawerOpen ||
                drawerState.currentValue != DrawerValue.Closed
            ) {
                vm.closeDrawer()
                return@launch
            }
            when {
                state.slashOpen -> vm.dismissSlash()
                state.mentionPickerOpen -> vm.dismissMention()
                state.editingMessageId != null && state.canSend -> vm.cancelEditing()
                else -> onBack()
            }
        }
        Unit
    }
    BackHandler(
        enabled = state.previewOpen || state.drawerOpen || drawerState.currentValue != DrawerValue.Closed ||
            state.slashOpen || state.mentionPickerOpen || (state.editingMessageId != null && state.canSend),
        onBack = leaveScreen
    )

    LaunchedEffect(state.pendingPlanReview) {
        if (state.pendingPlanReview != null) focusManager.clearFocus()
    }
    LaunchedEffect(state.error, state.contextPickerOpen) {
        if (!state.contextPickerOpen) {
            state.error?.let {
                snackbar.showSnackbar(it)
                vm.dismissBanner()
            }
        }
    }
    LaunchedEffect(state.info) { state.info?.let { snackbar.showSnackbar(it); vm.dismissBanner() } }
    LaunchedEffect(state.drawerOpen) {
        if (state.drawerOpen) {
            focusManager.clearFocus()
            drawerMounted = true
            drawerState.open()
        } else {
            if (drawerState.currentValue != DrawerValue.Closed || drawerState.targetValue != DrawerValue.Closed) {
                drawerState.close()
            }
            drawerMounted = false
        }
    }
    LaunchedEffect(drawerState.currentValue) {
        if (drawerState.currentValue == DrawerValue.Closed && state.drawerOpen) vm.closeDrawer()
    }

    val fileManager = remember { com.webtoapp.core.agent.files.ProjectFileManager(context) }
    val previewable = remember(state.projectFiles, state.previewFilePath) {
        state.previewFilePath != null || state.projectFiles.any {
            it.relativePath.endsWith(".html") ||
                it.relativePath.endsWith(".png") ||
                it.relativePath.endsWith(".jpg")
        }
    }

    val saveable = remember(state.projectFiles) { state.projectFiles.isNotEmpty() }

    var targetSession by rememberSaveable { mutableStateOf<String?>(null) }
    var targetMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteFrom by rememberSaveable(state.currentSession?.id) { mutableStateOf<String?>(null) }
    deleteFrom?.let { id ->
        val messages = state.currentSession?.messages.orEmpty()
        val index = messages.indexOfFirst { it.id == id }
        if (index >= 0) {
            WtaAlertDialog(
                onDismissRequest = { deleteFrom = null },
                title = Strings.agentMessageActionDelete,
                text = Strings.agentDeleteTail.format(messages.size - index),
                confirmButton = {
                    WtaButton(
                        onClick = {
                            deleteFrom = null
                            vm.deleteFromMessage(id)
                        },
                        text = Strings.agentSessionDelete,
                        enabled = state.canSend
                    )
                },
                dismissButton = {
                    WtaButton({ deleteFrom = null }, Strings.cancel, variant = WtaButtonVariant.Text)
                }
            )
        }
    }

    val messageActions = remember(vm, state.currentSession?.id) {
        MessageActions(
            onCopy = { msg, includeDetails ->
                val text = formatMessageForCopy(msg, includeDetails)
                scope.launch {
                    clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(null, text)))
                    snackbar.showSnackbar(Strings.agentMessageCopied)
                }
            },
            onEdit = vm::startEditing,
            onRegenerate = { msg -> vm.regenerate(msg.id) },
            resolveAttachment = vm::attachmentPreviewFile,
            onDeleteFromHere = { msg -> deleteFrom = msg.id }
        )
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = drawerState.isOpen && state.drawerOpen,
        drawerContent = {

            ModalDrawerSheet(
                drawerState = drawerState,
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(max = 340.dp)
                    .fillMaxWidth(0.88f),
                drawerContainerColor = MaterialTheme.colorScheme.surface
            ) {
                if (drawerMounted) {
                    AgentDrawer(
                        state = state,
                        onClose = vm::closeDrawer,
                        onTabChange = vm::setDrawerTab,
                        onSearchChange = vm::setDrawerSearch,
                        onPickSession = { id, messageId ->
                            targetSession = id
                            targetMessage = messageId
                            vm.closeDrawer()
                            vm.selectSession(id)
                        },
                        onNewSession = {
                            vm.closeDrawer()
                            vm.tryNewSession()
                        },
                        onDeleteSession = { id ->
                            conversationPositions.removeState(id)
                            vm.deleteSession(id)
                        },
                        onPinSession = vm::pinSession,
                        onRenameSession = vm::renameSession,
                        onExportSession = { id ->
                            vm.closeDrawer()
                            vm.exportSession(id)
                        },
                        onPickFile = { path ->
                            vm.closeDrawer()
                            vm.selectFile(path)
                            vm.openPreview()
                        },
                        onCopyFilePath = { path ->
                            scope.launch {
                                clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(null, path)))
                                snackbar.showSnackbar(Strings.agentPathCopied)
                            }
                        },
                        onOpenWith = { path ->
                            vm.closeDrawer()
                            vm.openWithSystemChooser(path)
                        },
                        onDeleteFile = vm::deleteSessionFile
                    )
                }
            }
        }
    ) {
        WtaScreen(
            title = state.currentSession?.title?.takeIf { it.isNotBlank() } ?: Strings.agentTitle,
            snackbarHostState = snackbar,
            onBack = leaveScreen,
            actions = {
                if (livePage != null) {
                    ToolIconButton(
                        onClick = {
                            focusManager.clearFocus()
                            watching = true
                        },
                        icon = Icons.Outlined.PlayArrow,
                        contentDescription = Strings.agentPreviewOpen
                    )
                }
                ToolIconButton(
                    onClick = vm::openDrawer,
                    icon = Icons.Outlined.History,
                    contentDescription = Strings.agentOpenDrawer
                )
                ToolIconButton(
                    onClick = vm::tryNewSession,
                    icon = Icons.Outlined.Add,
                    contentDescription = Strings.agentNewSession,
                    tonal = true
                )
                val approvalMode = if (state.autoApprove) Strings.agentAutoModeLabel else Strings.agentManualModeLabel
                Box {
                    ToolIconButton(
                        onClick = { actionsOpen = true },
                        icon = if (state.autoApprove) Icons.Outlined.Bolt else Icons.Outlined.MoreHoriz,
                        contentDescription = "${Strings.moreOptions} · $approvalMode"
                    )
                    WtaDropdownMenu(expanded = actionsOpen, onDismissRequest = { actionsOpen = false }) {
                        if (previewable) {
                            WtaDropdownMenuItem(
                                text = Strings.agentPreviewOpen,
                                leadingIcon = Icons.Outlined.PlayArrow,
                                onClick = {
                                    actionsOpen = false
                                    focusManager.clearFocus()
                                    vm.openPreview()
                                }
                            )
                        }
                        WtaDropdownMenuItem(
                            text = Strings.agentToolsTitle,
                            leadingIcon = Icons.Outlined.Build,
                            onClick = {
                                actionsOpen = false
                                focusManager.clearFocus()
                                toolsOpen = true
                            }
                        )
                        WtaDropdownMenuItem(
                            text = if (state.autoApprove) Strings.agentManualModeLabel else Strings.agentAutoModeLabel,
                            leadingIcon = if (state.autoApprove) Icons.Outlined.Shield else Icons.Outlined.Bolt,
                            onClick = {
                                actionsOpen = false
                                vm.setAutoApprove(!state.autoApprove)
                            }
                        )
                        WtaDropdownMenuItem(
                            text = Strings.agentSlashChipLabel,
                            leadingIcon = Icons.Outlined.Terminal,
                            onClick = {
                                actionsOpen = false
                                vm.openSlashCommands()
                            }
                        )
                        if (saveable) {
                            WtaDropdownMenuItem(
                                text = Strings.agentSaveAsApp,
                                leadingIcon = Icons.Outlined.Apps,
                                onClick = {
                                    actionsOpen = false
                                    vm.openSaveAsAppDialog()
                                }
                            )
                        }
                        WtaDropdownMenuItem(
                            text = Strings.aiSettings,
                            leadingIcon = Icons.Outlined.Settings,
                            onClick = {
                                actionsOpen = false
                                onOpenAiSettings()
                            }
                        )
                    }
                }
            }
        ) { _ ->
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.ime.exclude(WindowInsets.navigationBars))
            ) {
                AgentReveal(visible = state.planActive || planReview != null) {
                    PlanBanner(
                        planFilePath = planReview?.planPath ?: state.planFilePath,
                        awaitingReview = planReview != null,
                        onReview = when {
                            planReview != null -> ({ planReviewOpen = true })
                            state.canChangePlanMode -> vm::submitPlanForReview
                            else -> null
                        }
                    )
                }
                val sessionMotion = Modifier.weight(1f).wtaPageChange(state.currentSession?.id)
                conversationPositions.SaveableStateProvider(state.currentSession?.id.orEmpty()) {
                    if (state.todos.isNotEmpty()) {
                        Box(Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.ScreenHorizontal, vertical = WtaSpacing.Small)) {
                            TodoChecklist(state.todos)
                        }
                    }
                    Conversation(
                        state = state,
                        actions = messageActions,
                        onPickSession = vm::selectSession,
                        onOpenSessions = { vm.openDrawer(AgentUiState.DrawerTab.Sessions) },
                        onFillComposer = vm::insertStarter,
                        onOpenModel = openModel,
                        onOpenContext = vm::openContextPicker,
                        onOpenTools = { toolsOpen = true },
                        targetMessage = targetMessage.takeIf { targetSession == state.currentSession?.id },
                        onTargetReached = { targetMessage = null },
                        modifier = sessionMotion,
                        fileReview = { pauseFollow ->
                            ChangesReviewCard(
                                changes = state.pendingChanges,
                                expanded = state.changesReviewExpanded,
                                onToggle = {
                                    pauseFollow()
                                    vm.toggleChangesReview()
                                },
                                onUndoOne = vm::undoChange,
                                onUndoAll = vm::undoAllChanges,
                                onClear = vm::clearChangesReview
                            )
                        },
                        appReview = { pauseFollow ->
                            AppChangesReviewCard(
                                changes = state.pendingAppChanges,
                                expanded = state.appChangesExpanded,
                                onToggle = {
                                    pauseFollow()
                                    vm.toggleAppChangesReview()
                                },
                                onClear = vm::clearAppChanges,
                                onOpenApp = onOpenApp
                            )
                        }
                    )
                }

                AgentReveal(visible = state.editingMessageId != null) {
                    EditingHint(onCancel = vm::cancelEditing)
                }
                Composer(
                    state = state,
                    onTextChange = vm::updateComposer,
                    onSend = vm::send,
                    onCancel = vm::cancelTurn,
                    onRunSlashCommand = { vm.runSlashCommand(it, openModel) },
                    onDismissSlash = vm::dismissSlash,
                    onPickMention = vm::pickFileMention,
                    onDismissMention = vm::dismissMention,
                    onTogglePlanMode = vm::togglePlanMode,

                    onAttachImage = { imagePicker.launch("image/*") },
                    onAttachFile = { filePicker.launch("*/*") },
                    onAttachFolder = { folderPicker.launch(null) },
                    onRemoveAttachment = vm::removePendingAttachment,
                    resolveAttachmentPreview = vm::attachmentPreviewFile,

                    onOpenContextPicker = {
                        focusManager.clearFocus()
                        vm.openContextPicker()
                    },
                    onOpenAiSettings = {
                        focusManager.clearFocus()
                        onOpenAiSettings()
                    },
                    onOpenModelPicker = openModel
                )
            }
        }
    }

    if (planReview != null && planReviewOpen && !state.drawerOpen && !state.previewOpen &&
        !state.contextPickerOpen && !state.modelPickerOpen && !state.saveAsAppDialogOpen && !toolsOpen &&
        state.pendingPermission == null && state.pendingChoice == null
    ) {
        PlanReviewSheet(
            review = planReview,
            onDismiss = { planReviewOpen = false },
            onApprove = vm::approvePlan,
            onRequestRevisions = vm::rejectPlan
        )
    }
    if (state.contextPickerOpen) {
        AgentContextSheet(
            state = state,
            onDismissError = vm::dismissBanner,
            onToggleApp = vm::toggleContextApp,
            onToggleModule = vm::toggleContextModule,
            onToggleSkill = vm::toggleContextSkill,
            onImportSkill = { skillPicker.launch(arrayOf("*/*")) },
            onRemoveSkill = vm::removeSkill,
            onCompact = vm::compactNow,
            onDismiss = vm::closeContextPicker
        )
    }
    if (toolsOpen) {
        AgentToolsSheet(
            sessionId = state.currentSession?.id,
            imageModelId = state.currentSession?.config?.imageModelId,
            loadTools = vm::toolCatalog,
            onMcpEnabledChange = vm::setLocalMcpEnabled,
            onDismiss = { toolsOpen = false }
        )
    }

    if (watching && livePage != null) {
        com.webtoapp.ui.agent.components.LivePreviewSheet(livePage) { watching = false }
    }

    PreviewSheet(
        visible = state.previewOpen,
        state = state,
        fileManager = fileManager,
        onDismiss = vm::closePreview,
        onSelectFile = { path -> vm.setPreviewFile(path) }
    )

    state.pendingPermission?.let { req ->

        if (!state.autoApprove || req.toolName == "preview") {
            PermissionDialog(req, onResponse = { vm.answerPermission(req.toolCallId, it) })
        }
    }
    state.pendingChoice?.let { req ->
        ChoiceBottomSheet(req, onResponse = { vm.answerChoice(req.id, it) })
    }
    if (state.saveAsAppDialogOpen) {
        com.webtoapp.ui.agent.components.SaveAsAppDialog(
            artifacts = state.detectedArtifacts,
            selectedArtifactId = state.selectedArtifactId,
            inFlight = state.saveAsAppInFlight,
            onSelectArtifact = vm::selectArtifact,
            onConfirm = vm::saveSelectedArtifact,
            onDismiss = vm::closeSaveAsAppDialog
        )
    }
    if (state.modelPickerOpen) {
        com.webtoapp.ui.agent.components.ModelPickerDialog(
            groups = state.modelProviderGroups,
            initialSelectedProviderKeyId = state.selectedProviderKeyId,
            onSelect = vm::selectModel,
            onAddModel = {
                vm.dismissModelPicker()
                onAddModel()
            },
            onDismiss = vm::dismissModelPicker
        )
    }
}

@Composable
private fun EditingHint(onCancel: () -> Unit) {
    Row(
        modifier = Modifier.padding(horizontal = WtaSpacing.ScreenHorizontal),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(Strings.agentEditingHeader, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        WtaButton(
            text = Strings.agentEditingCancel,
            onClick = onCancel,
            variant = WtaButtonVariant.Text,
            size = WtaButtonSize.Small
        )
    }
}

@Composable
private fun PlanBanner(planFilePath: String?, awaitingReview: Boolean, onReview: (() -> Unit)?) {
    WtaCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = WtaSpacing.ScreenHorizontal, vertical = WtaSpacing.Small),
        tone = WtaCardTone.Surface,
        contentPadding = PaddingValues(WtaSpacing.Medium)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Outlined.Checklist,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(WtaSize.Icon)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    if (awaitingReview) Strings.agentPlanAwaitingReview else Strings.agentPlanModeBadge,
                    style = MaterialTheme.typography.titleSmall
                )
                planFilePath?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (onReview != null) {
                WtaButton(
                    onClick = onReview,
                    text = Strings.agentPlanReview,
                    variant = if (awaitingReview) WtaButtonVariant.Tonal else WtaButtonVariant.Outlined,
                    size = WtaButtonSize.Small
                )
            }
        }
    }
}

@Composable
private fun PlanReviewSheet(
    review: PlanReview,
    onDismiss: () -> Unit,
    onApprove: () -> Unit,
    onRequestRevisions: () -> Unit
) {
    AgentPanel(
        title = Strings.agentPlanAwaitingReview,
        icon = Icons.Outlined.Checklist,
        onDismiss = onDismiss,
        heightFraction = null
    ) {
        Text(
            text = review.planPath,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(vertical = WtaSpacing.Small)
        ) {
            MarkdownText(text = review.content, color = MaterialTheme.colorScheme.onSurface)
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
        ) {
            ToolSecondary(
                onClick = onRequestRevisions,
                text = Strings.agentPlanRequestRevisions,
                size = WtaButtonSize.Medium,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                contentPadding = PaddingValues(horizontal = WtaSpacing.Medium, vertical = WtaSpacing.Small)
            )
            WtaButton(
                onClick = onApprove,
                text = Strings.agentPlanApprove,
                variant = WtaButtonVariant.Primary,
                size = WtaButtonSize.Medium,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                contentPadding = PaddingValues(horizontal = WtaSpacing.Medium, vertical = WtaSpacing.Small)
            )
        }
    }
}

@Composable
private fun Conversation(
    state: AgentUiState,
    actions: MessageActions,
    onPickSession: (String) -> Unit,
    onOpenSessions: () -> Unit,
    onFillComposer: (String) -> Unit,
    onOpenModel: () -> Unit,
    onOpenContext: () -> Unit,
    onOpenTools: () -> Unit,
    targetMessage: String?,
    onTargetReached: () -> Unit,
    modifier: Modifier = Modifier,
    fileReview: @Composable (pauseFollow: () -> Unit) -> Unit,
    appReview: @Composable (pauseFollow: () -> Unit) -> Unit
) {
    val listState = rememberLazyListState()
    val history = state.currentSession?.messages.orEmpty()
    val draftId = state.streamingDraftMessageId
    val messages = remember(history, draftId) {
        if (draftId == null) history else history.filterNot { it.id == draftId }
    }
    var followBottom by rememberSaveable { mutableStateOf(true) }
    var jumping by remember { mutableStateOf(false) }
    val pauseFollow: () -> Unit = remember {
        {
            jumping = false
            followBottom = false
        }
    }
    val atBottom by remember { derivedStateOf { !listState.canScrollForward } }
    val motion = MaterialTheme.motionScheme
    val fade = motion.fastEffectsSpec<Float>()
    val placement = motion.fastSpatialSpec<IntOffset>()
    val animated = LocalAnimationSettings.current.enabled
    val userScrollMonitor = remember(listState) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f && listState.canScrollBackward) {
                    pauseFollow()
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (consumed.y < 0f && !listState.canScrollForward) {
                    followBottom = true
                }
                return Offset.Zero
            }
        }
    }

    val promptId = messages.lastOrNull()?.takeIf { it.role == AgentMessage.Role.USER }?.id
    var previousPrompt by remember { mutableStateOf(promptId) }
    LaunchedEffect(promptId) {
        if (promptId != null && promptId != previousPrompt && state.isWorking && !followBottom) {
            if (atBottom) followBottom = true else jumping = true
        }
        previousPrompt = promptId
    }

    LaunchedEffect(targetMessage) {
        if (targetMessage == null) return@LaunchedEffect
        val index = messages.indexOfFirst { it.id == targetMessage }
        if (index >= 0) {
            pauseFollow()
            try {
                if (animated) listState.animateScrollToItem(index) else listState.scrollToItem(index)
            } finally {
                onTargetReached()
            }
        } else onTargetReached()
    }

    LaunchedEffect(jumping) {
        if (!jumping) return@LaunchedEffect
        try {
            val target = listState.layoutInfo.latestTarget()
            when {
                target == null -> Unit
                !animated -> listState.scrollToItem(target.index)
                target.distance == null -> listState.animateScrollToItem(target.index)
                else -> listState.animateScrollBy(target.distance.toFloat(), motion.defaultSpatialSpec())
            }
            followBottom = true
        } finally {
            jumping = false
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow {
            if (followBottom && !listState.isScrollInProgress && listState.canScrollForward) {
                listState.layoutInfo.latestTarget()
            } else null
        }.filterNotNull().collect { target ->
            coroutineScope {
                launch {
                    if (followBottom) {
                        if (target.distance == null) listState.scrollToItem(target.index)
                        else listState.scrollBy(target.distance.toFloat())
                    }
                }
            }
        }
    }

    val welcome = messages.isEmpty() && state.todos.isEmpty() && !state.isWorking &&
        state.pendingChanges.isEmpty() && state.pendingAppChanges.isEmpty()
    val surface = modifier.wtaPageChange(welcome)
    if (welcome) {
        AgentWelcome(
            state = state,
            onOpenModel = onOpenModel,
            onOpenContext = onOpenContext,
            onOpenTools = onOpenTools,
            onPickSession = onPickSession,
            onOpenSessions = onOpenSessions,
            onFillComposer = onFillComposer,
            modifier = surface
        )
        return
    }

    Box(modifier = surface.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(userScrollMonitor),
            contentPadding = PaddingValues(
                start = WtaSpacing.ScreenHorizontal,
                end = WtaSpacing.ScreenHorizontal,
                top = WtaSpacing.Medium
            ),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)
        ) {
            items(messages, key = { it.id }) { msg ->
                MessageBubble(
                    message = msg,
                    actions = actions,
                    canEdit = state.canSend,
                    canRegenerate = state.canSend && state.editingMessageId == null && !state.modelMissing,
                    modifier = Modifier.animateItem(fade, placement, fade),
                    onInspectActivity = pauseFollow
                )
            }
            if (state.isWorking) {
                item(key = "streaming") {
                    Box(Modifier.animateItem(fade, placement, null)) {
                        StreamingBubble(
                            text = state.streamingText,
                            thinkingSegments = state.streamingThinkingSegments,
                            pendingTools = state.pendingToolCalls,
                            activity = state.currentActivity,
                            onInspectActivity = pauseFollow
                        )
                    }
                }
            }
            if (state.pendingChanges.isNotEmpty()) {
                item(key = "file-review") {
                    Box(Modifier.animateItem(fade, placement, fade)) { fileReview(pauseFollow) }
                }
            }
            if (state.pendingAppChanges.isNotEmpty()) {
                item(key = "app-review") {
                    Box(Modifier.animateItem(fade, placement, fade)) { appReview(pauseFollow) }
                }
            }
            item(key = "conversation-end") { Spacer(Modifier.height(0.dp)) }
        }

        AnimatedVisibility(
            visible = !atBottom && !followBottom && !jumping,
            enter = fadeIn(fade) + slideInVertically(placement) { it / 2 },
            exit = fadeOut(fade) + slideOutVertically(placement) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = WtaSpacing.Medium)
        ) {
            JumpToLatestPill(
                working = state.isWorking && !followBottom,
                onClick = { jumping = true }
            )
        }
    }
}

private data class LatestScrollTarget(val index: Int, val distance: Int? = null)

private fun LazyListLayoutInfo.latestTarget(): LatestScrollTarget? {
    val end = totalItemsCount - 1
    if (end < 1) return null
    val tail = visibleItemsInfo.lastOrNull { it.index == end - 1 } ?: return LatestScrollTarget(end)
    val distance = tail.offset + tail.size + mainAxisItemSpacing - viewportEndOffset
    return if (distance > 0) LatestScrollTarget(end, distance) else null
}

@Composable
private fun JumpToLatestPill(working: Boolean, onClick: () -> Unit) {
    WtaCard(
        onClick = onClick,
        tone = WtaCardTone.Elevated,
        shape = RoundedCornerShape(WtaRadius.Pill),
        contentPadding = PaddingValues(
            horizontal = WtaSpacing.Medium + 2.dp,
            vertical = WtaSpacing.Small + 2.dp
        )
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (working) {
                Box(
                    Modifier.size(6.dp).background(MaterialTheme.colorScheme.primary, CircleShape)
                )
                Spacer(Modifier.width(WtaSpacing.Small))
            }
            Icon(
                imageVector = Icons.Outlined.ArrowDownward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(WtaSize.IconSmall)
            )
            Spacer(Modifier.width(WtaSpacing.Tiny + 2.dp))
            Text(
                text = Strings.agentJumpToLatest,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
