package com.webtoapp.ui.agent.components

import android.content.ClipData
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChecklistRtl
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.JsonParser
import com.webtoapp.core.agent.session.AgentMessage
import com.webtoapp.core.agent.session.RecordedToolCall
import com.webtoapp.core.agent.session.ThinkingSegmentData
import com.webtoapp.core.agent.session.UserAttachment
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.agent.AgentViewModel
import com.webtoapp.ui.agent.ThinkingSegment
import com.webtoapp.ui.design.WtaAlpha
import com.webtoapp.ui.design.WtaButton
import com.webtoapp.ui.design.WtaButtonVariant
import com.webtoapp.ui.design.WtaCard
import com.webtoapp.ui.design.WtaCardTone
import com.webtoapp.ui.design.WtaColors
import com.webtoapp.ui.design.WtaDropdownMenu
import com.webtoapp.ui.design.WtaDropdownMenuItem
import com.webtoapp.ui.design.WtaIconButton
import com.webtoapp.ui.design.WtaInfoChip
import com.webtoapp.ui.design.WtaLoadingIndicator
import com.webtoapp.ui.design.WtaMotion
import com.webtoapp.ui.design.WtaSectionDivider
import com.webtoapp.ui.design.WtaSegmentedRow
import com.webtoapp.ui.design.WtaSize
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.theme.AppColors
import com.webtoapp.ui.theme.LocalAnimationSettings
import java.util.Date
import kotlinx.coroutines.launch

data class MessageActions(
    val onCopy: (AgentMessage, includeDetails: Boolean) -> Unit,
    val onEdit: (AgentMessage) -> Unit,
    val onRegenerate: (AgentMessage) -> Unit,
    val onDeleteFromHere: (AgentMessage) -> Unit
)

internal fun formatMessageForCopy(message: AgentMessage, includeDetails: Boolean): String {
    val segments = message.thinkingSegmentsSafe
    val messageText = if (message.role == AgentMessage.Role.ASSISTANT) {
        assistantDisplayText(
            message.content,
            message.toolCalls.isNotEmpty() || segments.isNotEmpty() || !message.thinking.isNullOrBlank()
        )
    } else message.content
    val cleanContent = AgentViewModel.stripInlineMarkers(messageText).trim()
    if (!includeDetails) return cleanContent
    val hasThinking = segments.any { it.content.isNotBlank() }
    val hasTools = message.toolCalls.isNotEmpty()
    if (!hasThinking && !hasTools) return cleanContent

    val sb = StringBuilder()
    segments.forEachIndexed { i, seg ->
        val c = seg.content.trim()
        if (c.isBlank()) return@forEachIndexed
        if (sb.isNotEmpty()) sb.append("\n\n")
        sb.append(Strings.agentCopyThinkingHeader)
        if (segments.size > 1) sb.append(" (${i + 1})")
        sb.append("\n").append(c)
    }
    message.toolCalls.forEach { tc ->
        if (sb.isNotEmpty()) sb.append("\n\n")
        sb.append(tc.name)
        val args = tc.argumentsJson.trim()
        if (args.isNotEmpty()) sb.append("(").append(args).append(")")
        val result = tc.visibleResult.trim()
        if (result.isNotEmpty()) {
            sb.append("\n→ ").append(result)
        }
    }
    if (cleanContent.isNotEmpty()) {
        if (sb.isNotEmpty()) sb.append("\n\n")
        sb.append(cleanContent)
    }
    return sb.toString()
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubble(
    message: AgentMessage,
    actions: MessageActions,
    canEdit: Boolean,
    canRegenerate: Boolean,
    modifier: Modifier = Modifier,
    onInspectActivity: () -> Unit = {}
) {
    val isUser = message.role == AgentMessage.Role.USER
    val hasOutput = !isUser && remember(message) {
        formatMessageForCopy(message, includeDetails = false).isNotBlank()
    }
    val tone = when {
        message.isError -> WtaCardTone.Critical
        isUser -> WtaCardTone.Highlighted
        else -> WtaCardTone.Surface
    }
    val onContainer = when {
        message.isError -> MaterialTheme.colorScheme.onErrorContainer
        isUser -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    var menuOpen by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth().padding(start = if (isUser) WtaSpacing.ExtraLarge else 0.dp),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        if (!isUser) AgentResponseLabel()
        val segments: List<ThinkingSegmentData> = message.thinkingSegmentsSafe
        val hasStructuredThinking = !isUser && segments.isNotEmpty()
        if (!isUser && !hasStructuredThinking && !message.thinking.isNullOrBlank()) {
            ThinkingBlock(
                content = message.thinking,
                durationMs = message.thinkingDurationMs,
                isLive = false,
                modifier = Modifier.widthIn(max = 640.dp),
                onInspectActivity = onInspectActivity
            )
            Spacer(Modifier.height(WtaSpacing.Tiny))
        }
        MessageSurface(
            tone = tone,
            showAsTimeline = !isUser && (message.toolCalls.isNotEmpty() || hasStructuredThinking),
            modifier = Modifier
                .widthIn(max = if (isUser) 560.dp else 640.dp)
                .then(if (isUser) Modifier else Modifier.fillMaxWidth())
                .combinedClickable(
                    onClick = {},
                    onLongClick = { menuOpen = true }
                )
        ) {
            if (isUser) {
                if (message.userAttachmentsSafe.isNotEmpty()) {
                    UserAttachmentList(message.userAttachmentsSafe)
                    if (message.content.isNotBlank()) Spacer(Modifier.height(WtaSpacing.Small))
                }
                if (message.content.isNotBlank() || message.userAttachmentsSafe.isEmpty()) {
                    SelectionContainer {
                        Text(
                            text = message.content.ifBlank { Strings.agentNoOutput },
                            style = MaterialTheme.typography.bodyMedium,
                            color = onContainer
                        )
                    }
                }
                if (message.mentionedFiles.isNotEmpty()) {
                    Spacer(Modifier.height(WtaSpacing.Small))
                    MentionList(message.mentionedFiles)
                }
            } else {
                val uiThinkingSegments = if (hasStructuredThinking) {
                    segments.map { seg ->
                        ThinkingSegment(
                            id = seg.id,
                            content = seg.content,
                            startedAt = 0L,
                            frozenDurationMs = seg.durationMs
                        )
                    }
                } else emptyList()
                RichAssistantTimeline(
                    text = message.content,
                    toolCalls = message.toolCalls,
                    thinkingSegments = uiThinkingSegments,
                    onSurface = onContainer,
                    hasLegacyThinking = !hasStructuredThinking && !message.thinking.isNullOrBlank(),
                    onInspectActivity = onInspectActivity
                )
            }
        }
        if (message.attachments.isNotEmpty()) {
            Spacer(Modifier.height(WtaSpacing.Tiny))
            AttachmentList(message.attachments)
        }
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = remember(message.timestamp) {
                    MESSAGE_TIME_FORMAT.format(Date(message.timestamp))
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = WtaAlpha.Strong)
            )
            Spacer(Modifier.width(WtaSpacing.Tiny))
            if (isUser) {
                WtaIconButton(
                    onClick = { actions.onEdit(message) },
                    icon = Icons.Outlined.Edit,
                    contentDescription = Strings.agentMessageActionEdit,
                    enabled = canEdit
                )
            } else if (hasOutput) {
                WtaIconButton(
                    onClick = { actions.onCopy(message, false) },
                    icon = Icons.Outlined.ContentCopy,
                    contentDescription = Strings.agentMessageActionCopyOutput
                )
            }
            Box {
                WtaIconButton(
                    onClick = { menuOpen = true },
                    icon = Icons.Outlined.MoreHoriz,
                    contentDescription = Strings.more
                )
                WtaDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    WtaDropdownMenuItem(
                        text = if (isUser) Strings.agentMessageActionCopy else Strings.agentMessageActionCopyAll,
                        leadingIcon = Icons.Outlined.ContentCopy,
                        onClick = { menuOpen = false; actions.onCopy(message, !isUser) }
                    )
                    if (isUser) {
                        WtaDropdownMenuItem(
                            text = Strings.agentMessageActionEdit,
                            leadingIcon = Icons.Outlined.Edit,
                            enabled = canEdit,
                            onClick = { menuOpen = false; actions.onEdit(message) }
                        )
                    } else {
                        if (hasOutput) {
                            WtaDropdownMenuItem(
                                text = Strings.agentMessageActionCopyOutput,
                                leadingIcon = Icons.Outlined.ContentCopy,
                                onClick = { menuOpen = false; actions.onCopy(message, false) }
                            )
                        }
                        WtaDropdownMenuItem(
                            text = Strings.agentMessageActionRegenerate,
                            leadingIcon = Icons.Outlined.Refresh,
                            enabled = canRegenerate,
                            onClick = { menuOpen = false; actions.onRegenerate(message) }
                        )
                    }
                    WtaDropdownMenuItem(
                        text = Strings.agentMessageActionDelete,
                        leadingIcon = Icons.Outlined.Delete,
                        enabled = canEdit,
                        destructive = true,
                        onClick = { menuOpen = false; actions.onDeleteFromHere(message) }
                    )
                }
            }
        }
    }
}

@Composable
private fun rememberCopyText(): (String) -> Unit {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    return remember(clipboard, scope) {
        { text ->
            scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(null, text))) }
            Unit
        }
    }
}

private val MESSAGE_TIME_FORMAT = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())

@Composable
fun ThinkingBlock(
    content: String,
    durationMs: Long?,
    isLive: Boolean,
    initiallyExpanded: Boolean = isLive,
    modifier: Modifier = Modifier,
    onInspectActivity: () -> Unit = {}
) {
    var userExpanded by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val expanded = userExpanded ?: (initiallyExpanded && isLive)
    WtaCard(
        tone = WtaCardTone.Elevated,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    role = Role.Button,
                    onClickLabel = if (expanded) Strings.collapse else Strings.expand,
                    onClick = {
                        onInspectActivity()
                        userExpanded = !expanded
                    }
                )
                .heightIn(min = WtaSize.TouchTarget)
                .padding(horizontal = WtaSpacing.Small + 2.dp, vertical = WtaSpacing.Small - 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Outlined.Lightbulb,
                contentDescription = null,
                tint = if (isLive) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(WtaSize.IconSmall)
            )
            Spacer(Modifier.width(WtaSpacing.Tiny + 2.dp))
            val header = when {
                isLive -> {
                    val secs = (durationMs ?: 0L) / 1000.0
                    if (secs > 0) "${Strings.agentThinkingHeaderLive} · ${"%.1fs".format(secs)}"
                    else Strings.agentThinkingHeaderLive
                }
                durationMs != null && durationMs > 0 ->
                    Strings.agentThinkingDoneSeconds.format(durationMs / 1000.0)
                else -> Strings.agentThinkingHeaderLive
            }
            Text(
                text = header,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            if (isLive) {
                WtaLoadingIndicator(
                    size = 10.dp,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(WtaSpacing.Tiny + 2.dp))
            }
            AgentDisclosureIcon(expanded)
        }
        AgentReveal(visible = expanded) {

            val bodyMod = if (isLive) {
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = WtaSpacing.Small + 2.dp)
                    .padding(bottom = WtaSpacing.Small)
            } else {
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = WtaSpacing.Small + 2.dp)
                    .padding(bottom = WtaSpacing.Small)
            }
            Box(modifier = bodyMod) {
                SelectionContainer {
                    Text(
                        text = content,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun AgentResponseLabel() {
    Row(
        modifier = Modifier.padding(bottom = WtaSpacing.Tiny),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny + 2.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.RocketLaunch,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(WtaSize.IconSmall)
        )
        Text(
            text = Strings.agentTitle,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun StreamingBubble(
    text: String,
    thinkingSegments: List<ThinkingSegment>,
    pendingTools: List<RecordedToolCall>,
    activity: String?,
    onInspectActivity: () -> Unit = {}
) {
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.Start) {
        AgentResponseLabel()
        MessageSurface(
            tone = WtaCardTone.Surface,
            showAsTimeline = pendingTools.isNotEmpty() || thinkingSegments.isNotEmpty(),
            modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth()
        ) {
            if (text.isNotEmpty() || pendingTools.isNotEmpty() || thinkingSegments.isNotEmpty()) {
                RichAssistantTimeline(
                    text = text,
                    toolCalls = pendingTools,
                    thinkingSegments = thinkingSegments,
                    onSurface = MaterialTheme.colorScheme.onSurface,
                    liveTrailing = true,
                    onInspectActivity = onInspectActivity
                )
                val toolSettled = pendingTools.isNotEmpty() &&
                    pendingTools.none { it.effectiveStatus == RecordedToolCall.Status.Running }
                val thinkingLive = thinkingSegments.any { it.frozenDurationMs == null }
                val tail = text.trimEnd()
                val tailIsMarker = tail.isEmpty() || tail.last() == '\u2063'
                AgentReveal(visible = toolSettled && !thinkingLive && tailIsMarker) {
                    Row(
                        modifier = Modifier.padding(top = WtaSpacing.Tiny + 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WtaLoadingIndicator(size = WtaSize.IconSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(WtaSpacing.Small + 2.dp))
                        Text(
                            text = activity ?: Strings.agentPhaseThinking,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (text.isBlank() && pendingTools.isEmpty() && thinkingSegments.isEmpty()) {
                Row(
                    modifier = Modifier.padding(vertical = WtaSpacing.Tiny),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WtaLoadingIndicator(size = WtaSize.IconSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(WtaSpacing.Small + 2.dp))
                    Text(
                        text = activity ?: Strings.agentPhaseThinking,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun MessageSurface(
    tone: WtaCardTone,
    showAsTimeline: Boolean,
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    if (showAsTimeline) {
        Column(modifier = modifier, content = content)
    } else {
        WtaCard(
            tone = tone,
            border = if (tone == WtaCardTone.Highlighted) {
                BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = WtaAlpha.Subtle))
            } else null,
            contentPadding = PaddingValues(
                horizontal = WtaSpacing.Medium + 2.dp,
                vertical = WtaSpacing.Medium - 2.dp
            ),
            modifier = modifier,
            content = content
        )
    }
}

@Composable
private fun RichAssistantTimeline(
    text: String,
    toolCalls: List<RecordedToolCall>,
    onSurface: Color,
    thinkingSegments: List<ThinkingSegment> = emptyList(),
    liveTrailing: Boolean = false,
    hasLegacyThinking: Boolean = false,
    onInspectActivity: () -> Unit
) {
    val parts = remember(text, toolCalls, thinkingSegments, hasLegacyThinking) {
        buildAssistantTimeline(text, toolCalls, thinkingSegments, hasLegacyThinking)
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
    ) {
        if (parts.isEmpty() && !hasLegacyThinking && !liveTrailing) {
            Text(Strings.agentNoOutput, style = MaterialTheme.typography.bodyMedium, color = onSurface)
        }
        parts.forEachIndexed { index, part ->
            when (part) {
                is AssistantTimelinePart.Prose -> RichAssistantText(
                    text = part.text,
                    onSurface = onSurface,
                    streamingCaret = liveTrailing && index == parts.lastIndex
                )
                is AssistantTimelinePart.Thinking -> key("thinking-${part.segment.id}") {
                    val isLive = liveTrailing && part.segment.frozenDurationMs == null
                    ThinkingBlock(
                        content = part.segment.content,
                        durationMs = part.segment.frozenDurationMs,
                        isLive = isLive,
                        initiallyExpanded = isLive,
                        onInspectActivity = onInspectActivity
                    )
                }
                is AssistantTimelinePart.Tools -> key("tools-${part.calls.first().toolCallId}") {
                    ToolActivityGroup(part.calls, liveTrailing, onInspectActivity)
                }
            }
        }
    }
}

@Composable
private fun ToolActivityGroup(
    calls: List<RecordedToolCall>,
    live: Boolean,
    onInspectActivity: () -> Unit
) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    var expandedId by rememberSaveable { mutableStateOf<String?>(null) }
    val canShowMore = calls.size > 3
    val visibleCalls = if (showAll) calls else compactToolActivity(calls, expandedId, live)
    val statuses = calls.groupingBy { it.presentationStatus(live) }.eachCount()
    val colors = MaterialTheme.colorScheme

    WtaCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (canShowMore) Modifier.clickable(
                        role = Role.Button,
                        onClickLabel = if (showAll) Strings.collapse else Strings.expand,
                        onClick = {
                            onInspectActivity()
                            showAll = !showAll
                        }
                    ) else Modifier
                )
                .heightIn(min = if (canShowMore) WtaSize.TouchTarget else 36.dp)
                .padding(horizontal = WtaSpacing.Medium),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
        ) {
            Text(
                text = Strings.agentToolCallCount.format(calls.size),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (statuses.size == 1) {
                val status = statuses.keys.single()
                Text(
                    text = status.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (status == ToolPresentationStatus.Running) colors.primary else colors.onSurfaceVariant
                )
            } else {
                ToolPresentationStatus.entries.filter { it != ToolPresentationStatus.Completed }.forEach { status ->
                    statuses[status]?.let { count ->
                        Row(
                            modifier = Modifier.semantics { contentDescription = "${status.label}: $count" },
                            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = status.icon,
                                contentDescription = null,
                                tint = if (status == ToolPresentationStatus.Running) colors.primary else colors.onSurfaceVariant,
                                modifier = Modifier.size(WtaSize.IconSmall)
                            )
                            Text(count.toString(), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
            if (canShowMore) {
                AgentDisclosureIcon(showAll)
            }
        }
        visibleCalls.forEach { call ->
            key(call.toolCallId) {
                WtaSectionDivider(Modifier.padding(horizontal = WtaSpacing.Medium))
                val expanded = call.toolCallId == expandedId
                ToolActivityRow(call, call.presentationStatus(live), expanded) {
                    onInspectActivity()
                    expandedId = if (expanded) null else call.toolCallId
                }
            }
        }
    }
}

private enum class ToolPresentationStatus {
    Failed, Stopped, Running, Completed;

    val icon: ImageVector
        get() = when (this) {
            Failed -> Icons.Outlined.ErrorOutline
            Stopped -> Icons.Outlined.StopCircle
            Running -> Icons.Outlined.MoreHoriz
            Completed -> Icons.Outlined.CheckCircle
        }

    val label: String
        get() = when (this) {
            Failed -> Strings.failed
            Stopped -> Strings.agentAbortedHint.trim('[', ']')
            Running -> Strings.agentPhaseToolRunning
            Completed -> Strings.completed
        }
}

private fun RecordedToolCall.presentationStatus(live: Boolean): ToolPresentationStatus = when (effectiveStatus) {
    RecordedToolCall.Status.Failed -> ToolPresentationStatus.Failed
    RecordedToolCall.Status.Stopped -> ToolPresentationStatus.Stopped
    RecordedToolCall.Status.Running -> if (live) ToolPresentationStatus.Running else ToolPresentationStatus.Stopped
    RecordedToolCall.Status.Completed -> ToolPresentationStatus.Completed
}

@Composable
private fun ToolActivityRow(
    call: RecordedToolCall,
    status: ToolPresentationStatus,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val title = toolActionLabel(call.name)
    val target = remember(call.argumentsJson) { toolTarget(call.argumentsJson) }
    val running = status == ToolPresentationStatus.Running
    val report = if (running || status == ToolPresentationStatus.Failed) {
        call.visibleResult.lineSequence().lastOrNull { it.isNotBlank() }?.take(160).orEmpty()
    } else ""
    val summary = target.ifBlank { report }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { stateDescription = status.label }
            .clickable(
                role = Role.Button,
                onClickLabel = if (expanded) Strings.collapse else Strings.expand,
                onClick = onToggle
            )
            .heightIn(min = WtaSize.TouchTarget)
            .padding(horizontal = WtaSpacing.Medium, vertical = WtaSpacing.Tiny + 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
    ) {
        Icon(
            imageVector = toolIconFor(call.name),
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(WtaSize.IconSmall + 2.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (summary.isNotBlank()) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (status == ToolPresentationStatus.Failed && report.isNotBlank() && report != summary) {
                Text(
                    text = report,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        val animated = LocalAnimationSettings.current.enabled
        Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
            Crossfade(
                targetState = status,
                animationSpec = WtaMotion.standardTween(WtaMotion.DurationQuick),
                label = "tool state"
            ) { displayed ->
                if (displayed == ToolPresentationStatus.Running && animated) {
                    WtaLoadingIndicator(size = 16.dp, color = colors.primary)
                } else {
                    Icon(
                        imageVector = displayed.icon,
                        contentDescription = null,
                        tint = if (displayed == ToolPresentationStatus.Running) colors.primary else colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        AgentDisclosureIcon(expanded)
    }
    AgentReveal(visible = expanded) {
        ToolActivityDetails(call, status)
    }
}

@Composable
private fun ToolActivityDetails(call: RecordedToolCall, status: ToolPresentationStatus) {
    var fullContent by remember { mutableStateOf<String?>(null) }
    val result = call.visibleResult
    val args = call.argumentsJson.takeIf { it.isNotBlank() && it.trim() != "{}" }
    val running = status == ToolPresentationStatus.Running
    val hasProblem = status == ToolPresentationStatus.Failed || status == ToolPresentationStatus.Stopped
    var showArguments by rememberSaveable(call.toolCallId) { mutableStateOf(false) }
    val hasStructuredOutput = !hasProblem && call.name in setOf("Write", "Edit", "Read", "Delete")
    val canSwitch = args != null && (result.isNotBlank() || running || hasStructuredOutput)

    Column(
        modifier = Modifier.fillMaxWidth().padding(
            start = WtaSpacing.Medium,
            end = WtaSpacing.Medium,
            bottom = WtaSpacing.Medium
        ),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
    ) {
        if (canSwitch) {
            WtaSegmentedRow(
                options = listOf(Strings.agentToolResultLabel, Strings.agentToolArgsLabel),
                selectedIndex = if (showArguments) 1 else 0,
                onSelect = { showArguments = it == 1 }
            )
        }
        if (args != null && (showArguments || !canSwitch)) {
            val content = remember(args) { prettyJsonOrRaw(args) }
            ToolMonoBlock(
                text = content,
                truncated = content.length > 440 || content.count { it == '\n' } > 6,
                onViewFull = { fullContent = content }
            )
        } else if (hasProblem || !SpecialToolBody(call, running)) {
            if (result.isNotBlank()) {
                ToolMonoBlock(
                    text = result,
                    spinner = running,
                    truncated = result.length > 440 || result.count { it == '\n' } > 6,
                    onViewFull = { fullContent = result }
                )
            } else {
                Text(
                    text = status.label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
    fullContent?.let {
        ToolFullResultDialog(title = toolActionLabel(call.name), content = it, onDismiss = { fullContent = null })
    }
}

internal fun toolActionLabel(name: String): String = when (name) {
    "Read", "ReadAppFile" -> Strings.agentToolReadFile
    "Write" -> Strings.agentToolWriteFile
    "Edit" -> Strings.agentToolEditFile
    "Delete" -> Strings.agentToolDeleteFile
    "Glob" -> Strings.agentToolFindFiles
    "Grep" -> Strings.agentToolSearchContent
    "ListFiles" -> Strings.agentToolListFiles
    "AskUserQuestion" -> Strings.agentChoiceTitle
    "EnterPlanMode" -> Strings.agentPlanModeBadge
    "ExitPlanMode" -> Strings.agentToolSubmitPlan
    "TodoWrite", "TodoUpdate" -> Strings.agentTodoListHeader
    "preview" -> Strings.agentPreviewOpen
    else -> name
}

private fun toolIconFor(name: String): androidx.compose.ui.graphics.vector.ImageVector = when (name) {
    "Write" -> Icons.Outlined.Edit
    "Edit" -> Icons.Outlined.Edit
    "Read", "ReadAppFile" -> Icons.Outlined.Description
    "Delete" -> Icons.Outlined.Delete
    "Glob" -> Icons.Outlined.Search
    "Grep" -> Icons.Outlined.Search
    "ListFiles" -> Icons.Outlined.FolderOpen
    "TodoWrite", "TodoUpdate", "EnterPlanMode", "ExitPlanMode" -> Icons.Outlined.ChecklistRtl
    "CreateApp", "UpdateApp", "GetApp", "ListApps" -> Icons.Outlined.Apps
    "CreateModule", "UpdateModule", "GetModule", "ListModules" -> Icons.Outlined.Extension
    else -> Icons.Outlined.Build
}

@Composable
private fun ToolFullResultDialog(title: String, content: String, onDismiss: () -> Unit) {
    val copyText = rememberCopyText()
    AgentPanel(
        title = title,
        icon = Icons.Outlined.Description,
        onDismiss = onDismiss
    ) {
        Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            SelectionContainer {
                Text(
                    text = content,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                )
            }
        }
        WtaButton(
            onClick = { copyText(content) },
            text = Strings.agentMessageActionCopy,
            variant = WtaButtonVariant.Tonal,
            leadingIcon = Icons.Outlined.ContentCopy,
            modifier = Modifier.align(Alignment.End)
        )
    }
}

@Composable
private fun SpecialToolBody(tc: RecordedToolCall, running: Boolean): Boolean {
    val args = parseToolArgs(tc.argumentsJson)

    return when (tc.name) {
        "Write" -> {
            val path = args.stringValue("path")
            val content = args.stringValue("content")
            if (path.isEmpty() && content.isEmpty()) return false
            ToolPathHeader(path = path)
            if (content.isNotEmpty() || running) {
                Spacer(Modifier.height(WtaSpacing.Tiny + 2.dp))
                CodeBlock(
                    code = content,
                    language = languageFor(path),
                    showCaret = running,
                    maxHeightDp = 280
                )
            }
            if (!running && tc.visibleResult.isNotBlank()) {
                Spacer(Modifier.height(WtaSpacing.Tiny + 2.dp))
                Text(
                    text = tc.visibleResult,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            true
        }
        "Edit" -> {
            val path = args.stringValue("path")
            val oldStr = args.stringValue("old_string")
            val newStr = args.stringValue("new_string")
            if (path.isEmpty() && oldStr.isEmpty() && newStr.isEmpty()) return false
            val diffLines = if (oldStr.isNotEmpty() && newStr.isNotEmpty() && !running) {
                com.webtoapp.core.agent.diff.LineDiff.diff(oldStr, newStr)
            } else null
            val stats = diffLines?.let { com.webtoapp.core.agent.diff.LineDiff.stats(it) }
            ToolPathHeader(path = path, stats = stats)

            if (diffLines != null) {
                Spacer(Modifier.height(WtaSpacing.Tiny + 2.dp))
                UnifiedDiffBlock(
                    lines = diffLines,
                    language = languageFor(path),
                    maxHeightDp = 320
                )
            } else {
                if (oldStr.isNotEmpty()) {
                    Spacer(Modifier.height(WtaSpacing.Tiny + 2.dp))
                    ToolBlockLabel("- Removed")
                    Spacer(Modifier.height(2.dp))
                    CodeBlock(code = oldStr, language = languageFor(path), maxHeightDp = 160)
                }
                if (newStr.isNotEmpty() || running) {
                    Spacer(Modifier.height(WtaSpacing.Tiny + 2.dp))
                    ToolBlockLabel("+ Added")
                    Spacer(Modifier.height(2.dp))
                    CodeBlock(
                        code = newStr,
                        language = languageFor(path),
                        showCaret = running,
                        maxHeightDp = 220
                    )
                }
            }
            if (!running && tc.visibleResult.isNotBlank()) {
                Spacer(Modifier.height(WtaSpacing.Tiny + 2.dp))
                Text(
                    text = tc.visibleResult,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            true
        }
        "Read" -> {
            val path = args.stringValue("path")
            if (path.isEmpty()) return false
            ToolPathHeader(path = path)
            if (running && tc.visibleResult.isBlank()) {
                Spacer(Modifier.height(WtaSpacing.Tiny + 2.dp))
                ToolMonoBlock(
                    text = Strings.agentPhaseToolRunning,
                    spinner = true
                )
            } else if (tc.visibleResult.isNotBlank()) {
                Spacer(Modifier.height(WtaSpacing.Tiny + 2.dp))
                CodeBlock(
                    code = tc.visibleResult,
                    language = languageFor(path),
                    showCaret = running,
                    maxHeightDp = 280
                )
            }
            true
        }
        "Delete" -> {
            val path = args.stringValue("path")
            if (path.isEmpty()) return false
            ToolPathHeader(path = path)
            if (!running && tc.visibleResult.isNotBlank()) {
                Spacer(Modifier.height(WtaSpacing.Tiny))
                Text(
                    text = tc.visibleResult,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            true
        }
        "Glob", "Grep", "ListFiles" -> {
            if (running) return false
            val lines = tc.visibleResult.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.isEmpty()) return false
            FileListBody(lines)
            true
        }
        else -> false
    }
}

@Composable
private fun FileListBody(lines: List<String>) {
    val shown = lines.take(60)
    Column(modifier = Modifier.fillMaxWidth()) {
        shown.forEach { line ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = 1.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Description,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = line,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
        }
        if (lines.size > shown.size) {
            Spacer(Modifier.height(WtaSpacing.Tiny))
            Text(
                text = "… +${lines.size - shown.size}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ToolPathHeader(path: String, stats: com.webtoapp.core.agent.diff.LineDiff.Stats? = null) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
    ) {
        SelectionContainer(modifier = Modifier.weight(1f)) {
            Text(
                text = path,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium
            )
        }
        if (stats != null && (stats.added > 0 || stats.removed > 0)) {
            Text(
                text = "+${stats.added}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = WtaColors.semantic.success,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "-${stats.removed}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

private fun languageFor(path: String): String? {
    val ext = path.substringAfterLast('.', "").lowercase()
    return when (ext) {
        "kt" -> "kotlin"
        "java" -> "java"
        "js" -> "javascript"
        "ts" -> "typescript"
        "tsx" -> "tsx"
        "jsx" -> "jsx"
        "py" -> "python"
        "rb" -> "ruby"
        "go" -> "go"
        "rs" -> "rust"
        "php" -> "php"
        "swift" -> "swift"
        "html", "htm" -> "html"
        "css" -> "css"
        "scss", "sass" -> "scss"
        "json" -> "json"
        "md", "markdown" -> "markdown"
        "yml", "yaml" -> "yaml"
        "xml" -> "xml"
        "toml" -> "toml"
        "sh", "bash", "zsh" -> "bash"
        "sql" -> "sql"
        "vue" -> "vue"
        "svelte" -> "svelte"
        "" -> null
        else -> ext
    }
}

@Composable
private fun ToolBlockLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun ToolMonoBlock(
    text: String,
    spinner: Boolean = false,
    truncated: Boolean = false,
    onViewFull: (() -> Unit)? = null
) {
    val copyText = rememberCopyText()
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.surfaceContainerHigh,
        shape = MaterialTheme.shapes.small
    ) {
        Column {
            Row(
                modifier = Modifier.padding(start = WtaSpacing.Medium, top = WtaSpacing.Small, bottom = WtaSpacing.Small),
                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny),
                verticalAlignment = Alignment.Top
            ) {
                if (spinner) {
                    WtaLoadingIndicator(
                        modifier = Modifier.padding(top = WtaSpacing.Tiny),
                        size = 12.dp,
                        color = colors.primary
                    )
                }
                SelectionContainer(modifier = Modifier.weight(1f)) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = colors.onSurface,
                        maxLines = if (truncated) 7 else Int.MAX_VALUE,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!spinner && text.isNotBlank()) {
                    WtaIconButton(
                        onClick = { copyText(text) },
                        icon = Icons.Outlined.ContentCopy,
                        contentDescription = Strings.agentMessageActionCopy,
                        modifier = Modifier.size(WtaSize.TouchTarget)
                    )
                } else {
                    Spacer(Modifier.width(WtaSpacing.Small))
                }
            }
            if (truncated && onViewFull != null) {
                androidx.compose.material3.TextButton(
                    onClick = onViewFull,
                    modifier = Modifier.align(Alignment.End)
                ) { Text(Strings.details) }
            }
        }
    }
}

@Composable
private fun UnifiedDiffBlock(
    lines: List<com.webtoapp.core.agent.diff.LineDiff.Line>,
    @Suppress("UNUSED_PARAMETER") language: String?,
    maxHeightDp: Int
) {
    val copyText = rememberCopyText()
    val plain = remember(lines) {
        lines.joinToString("\n") { ln ->
            when (ln.kind) {
                com.webtoapp.core.agent.diff.LineDiff.Line.Kind.Added -> "+" + ln.text
                com.webtoapp.core.agent.diff.LineDiff.Line.Kind.Removed -> "-" + ln.text
                com.webtoapp.core.agent.diff.LineDiff.Line.Kind.Context -> " " + ln.text
            }
        }
    }
    androidx.compose.material3.Surface(
        modifier = Modifier.fillMaxWidth(),
        color = AppColors.EditorDark,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(
            com.webtoapp.ui.design.WtaRadius.IconPlate
        )
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxHeightDp.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Column(modifier = Modifier.padding(horizontal = WtaSpacing.Small, vertical = WtaSpacing.Small)) {
                    lines.forEach { ln ->
                        DiffLineRow(ln)
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = WtaSpacing.Small, vertical = WtaSpacing.Tiny),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(Modifier.weight(1f))
                WtaIconButton(
                    onClick = { copyText(plain) },
                    icon = Icons.Outlined.ContentCopy,
                    contentDescription = Strings.agentMessageActionCopy,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun DiffLineRow(line: com.webtoapp.core.agent.diff.LineDiff.Line) {
    val (bg, fg, gutter) = when (line.kind) {
        com.webtoapp.core.agent.diff.LineDiff.Line.Kind.Added ->
            Triple(AppColors.DiffAddedBg, AppColors.DiffAddedFg, "+")
        com.webtoapp.core.agent.diff.LineDiff.Line.Kind.Removed ->
            Triple(AppColors.DiffRemovedBg, AppColors.DiffRemovedFg, "-")
        com.webtoapp.core.agent.diff.LineDiff.Line.Kind.Context ->
            Triple(Color.Transparent, AppColors.CodeGutter, " ")
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg)
            .padding(horizontal = WtaSpacing.Tiny, vertical = 1.dp)
    ) {
        Text(
            text = gutter,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                color = fg
            ),
            modifier = Modifier.width(14.dp)
        )
        Text(
            text = line.text.ifEmpty { " " },
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                color = fg
            )
        )
    }
}

private fun parseToolArgs(json: String): com.google.gson.JsonObject? =
    runCatching { JsonParser.parseString(json) as? com.google.gson.JsonObject }.getOrNull()

private fun com.google.gson.JsonObject?.stringValue(key: String): String =
    this?.get(key)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()

private fun toolTarget(json: String): String {
    val args = parseToolArgs(json) ?: return ""
    return listOf("path", "file", "filePath", "pattern", "query", "command", "url", "name", "appId", "moduleId")
        .firstNotNullOfOrNull { args.stringValue(it).takeIf(String::isNotBlank) }
        .orEmpty()
}

private fun prettyJsonOrRaw(json: String): String {
    if (json.isBlank()) return ""
    return runCatching {
        val el = JsonParser.parseString(json)
        com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(el)
    }.getOrElse { json }
}

@Composable
private fun MentionList(paths: List<String>) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny + 2.dp)) {
        items(paths.take(8), key = { "@" + it }) { path ->
            WtaInfoChip(
                label = "@$path",
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
        if (paths.size > 8) {
            item("more") {
                WtaInfoChip(
                    label = "+${paths.size - 8}",
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
    }
}

@Composable
private fun AttachmentList(paths: List<String>) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny + 2.dp)) {
        items(paths.take(8), key = { "att-$it" }) { path ->
            WtaInfoChip(
                label = path,
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
            )
        }
    }
}

@Composable
private fun UserAttachmentList(attachments: List<UserAttachment>) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
        items(attachments.take(8), key = { "uatt-${it.path}" }) { att ->
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Row(
                    modifier = Modifier.padding(
                        horizontal = WtaSpacing.Small,
                        vertical = WtaSpacing.Tiny
                    ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = when {
                            att.path.endsWith("/") -> Icons.Outlined.Folder
                            att.isImage -> Icons.Outlined.Image
                            else -> Icons.Outlined.AttachFile
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(WtaSize.IconSmall)
                    )
                    Spacer(Modifier.width(WtaSpacing.Tiny))
                    Text(
                        text = att.displayName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 160.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun TodoChecklist(todos: List<com.webtoapp.core.agent.todo.TodoManager.Item>) {
    if (todos.isEmpty()) return
    val done = todos.count { it.status == com.webtoapp.core.agent.todo.TodoManager.Item.Status.Completed }
    val total = todos.size
    val complete = done == total
    var expanded by rememberSaveable(complete) { mutableStateOf(!complete) }
    val maxHeight = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp * 0.22f).coerceAtMost(196.dp)
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        role = Role.Button,
                        onClickLabel = if (expanded) Strings.collapse else Strings.expand,
                        onClick = { expanded = !expanded }
                    )
                    .heightIn(min = WtaSize.TouchTarget)
                    .padding(horizontal = WtaSpacing.Medium, vertical = WtaSpacing.Small + 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = if (done == total) WtaColors.semantic.success else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(WtaSpacing.Small))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = Strings.agentTodoListHeader,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(WtaSpacing.Small))
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { done.toFloat() / total },
                        modifier = Modifier.fillMaxWidth().height(4.dp),
                        color = if (complete) WtaColors.semantic.success else MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = "$done / $total",
                    modifier = Modifier.padding(horizontal = WtaSpacing.Medium),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AgentDisclosureIcon(expanded)
            }
            AgentReveal(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxHeight)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = WtaSpacing.Medium)
                        .padding(bottom = WtaSpacing.Medium),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    todos.forEach { item ->
                        val (icon, color) = when (item.status) {
                            com.webtoapp.core.agent.todo.TodoManager.Item.Status.Completed ->
                                Icons.Outlined.CheckCircle to WtaColors.semantic.success
                            com.webtoapp.core.agent.todo.TodoManager.Item.Status.InProgress ->
                                Icons.Outlined.PlayArrow to MaterialTheme.colorScheme.primary
                            else -> Icons.Outlined.CheckCircle to MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = color,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(WtaSpacing.Small))
                            Text(
                                text = item.subject,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (item.status == com.webtoapp.core.agent.todo.TodoManager.Item.Status.Completed)
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (item.status == com.webtoapp.core.agent.todo.TodoManager.Item.Status.InProgress)
                                    FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }
    }
}
