package com.webtoapp.ui.agent

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.webtoapp.core.agent.session.AgentMessage
import com.webtoapp.core.agent.session.AgentSession
import com.webtoapp.core.agent.session.UserAttachment
import com.webtoapp.data.model.AiFeature
import com.webtoapp.data.model.AiSettings
import com.webtoapp.data.model.SavedModel

data class AgentDraft(val value: TextFieldValue, val attachments: List<UserAttachment>)

internal fun AgentUiState.beginEditing(message: AgentMessage): AgentUiState {
    if (!canSend || message.role != AgentMessage.Role.USER) return this
    return copy(
        suspendedDraft = suspendedDraft ?: AgentDraft(composerValue.copy(composition = null), pendingAttachments),
        editingMessageId = message.id,
        composerValue = TextFieldValue(message.content, TextRange(message.content.length)),
        pendingAttachments = message.userAttachmentsSafe,
        slashOpen = false,
        mentionPickerOpen = false,
        mentionQuery = "",
        mentionMatches = emptyList()
    )
}

internal fun AgentUiState.restoreDraft(): AgentUiState {
    val draft = suspendedDraft ?: return this
    return copy(
        editingMessageId = null,
        suspendedDraft = null,
        composerValue = draft.value,
        pendingAttachments = draft.attachments,
        slashOpen = false,
        mentionPickerOpen = false,
        mentionQuery = "",
        mentionMatches = emptyList()
    )
}

internal fun AgentUiState.afterSubmission(sent: AgentUiState): AgentUiState {
    val unchanged = composerText == sent.composerText
    val remaining = pendingAttachments - sent.pendingAttachments.toSet()
    val draft = sent.suspendedDraft
    val value = when {
        unchanged -> draft?.value ?: TextFieldValue()
        draft == null || draft.value.text.isEmpty() -> composerValue
        else -> {
            val prefix = draft.value.text + "\n"
            val selection = composerValue.selection
            TextFieldValue(prefix + composerText, TextRange(prefix.length + selection.start, prefix.length + selection.end))
        }
    }
    return copy(
        composerValue = value,
        pendingAttachments = (draft?.attachments.orEmpty() + remaining).distinctBy { it.path },
        suspendedDraft = null,
        editingMessageId = null,
        slashOpen = !unchanged && draft == null && slashOpen,
        mentionPickerOpen = !unchanged && draft == null && mentionPickerOpen,
        mentionQuery = if (unchanged || draft != null) "" else mentionQuery,
        mentionMatches = if (unchanged || draft != null) emptyList() else mentionMatches
    )
}

internal fun String.withStarter(prompt: String): String = when {
    isEmpty() -> prompt
    lineSequence().any { it.trim() == prompt } -> this
    endsWith('\n') -> this + prompt
    else -> this + "\n" + prompt
}

internal fun AiSettings.agentModels(): List<SavedModel> {
    val active = apiKeys.filter { it.isActive && (!it.provider.requiresApiKey || it.apiKey.isNotBlank()) }
        .mapTo(mutableSetOf()) { it.id }
    return savedModels.filter { it.apiKeyId in active && it.supportsFeature(AiFeature.AGENT) }
}

internal fun AiSettings.agentModel(): SavedModel? {
    val available = agentModels()
    return available.firstOrNull { it.id == defaultModelId } ?: available.firstOrNull()
}

internal data class AgentMatch(val messageId: String, val excerpt: String)

internal fun AgentSession.matchMessage(query: String): AgentMatch? {
    if (query.isBlank()) return null
    for (message in messages.asReversed()) {
        if (message.role == AgentMessage.Role.SYSTEM) continue
        val text = message.content
        val index = text.indexOf(query, ignoreCase = true)
        if (index < 0) continue
        val start = (index - 12).coerceAtLeast(0)
        val end = (index + query.length + 48).coerceAtMost(text.length)
        val excerpt = text.substring(start, end).replace('\n', ' ').trim()
        return AgentMatch(message.id, if (start == 0) excerpt else "…$excerpt")
    }
    return null
}
