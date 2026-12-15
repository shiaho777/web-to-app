package com.webtoapp.ui.agent

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.agent.session.AgentMessage
import com.webtoapp.core.agent.session.AgentSession
import com.webtoapp.core.agent.session.UserAttachment
import com.webtoapp.data.model.AiModel
import com.webtoapp.data.model.AiProvider
import com.webtoapp.data.model.AiSettings
import com.webtoapp.data.model.ApiKeyConfig
import com.webtoapp.data.model.ModelCapability
import com.webtoapp.data.model.SavedModel
import org.junit.Test

class AgentInteractionTest {
    private val original = UserAttachment("a", "a", "text/plain", false)
    private val pending = original.copy(path = "b")
    private val message = AgentMessage(
        role = AgentMessage.Role.USER,
        content = "First request",
        userAttachments = listOf(original)
    )
    private val state = AgentUiState(
        composerValue = TextFieldValue("unfinished", TextRange(2, 4)),
        pendingAttachments = listOf(pending)
    )

    @Test
    fun startersPreserveTextAndIgnoreRepeatedSelections() {
        assertThat("draft".withStarter("task").withStarter("task")).isEqualTo("draft\ntask")
        assertThat("draft\n".withStarter("task")).isEqualTo("draft\ntask")
    }

    @Test
    fun switchingEditsThenCancelingRestoresSelectionAndAttachments() {
        val editing = state.beginEditing(message)
        assertThat(editing.pendingAttachments).containsExactly(original)
        assertThat(editing.beginEditing(message.copy(id = "other")).restoreDraft()).isEqualTo(state)
    }

    @Test
    fun resendingEditRestoresDraftAndRetainsNewAttachments() {
        val editing = state.beginEditing(message)
        val added = original.copy(path = "c")
        val result = editing.copy(pendingAttachments = listOf(original, added)).afterSubmission(editing)
        assertThat(result).isEqualTo(state.copy(pendingAttachments = listOf(pending, added)))
    }

    @Test
    fun submissionDoesNotClearTextEnteredWhileSaving() {
        val changed = state.copy(composerValue = TextFieldValue("new"))
        assertThat(changed.afterSubmission(state).composerText).isEqualTo("new")
    }

    @Test
    fun searchFindsLatestVisibleMessageAndProvidesContext() {
        val reply = AgentMessage(role = AgentMessage.Role.ASSISTANT, content = "A".repeat(100) + "Request\nreceived")
        val session = AgentSession(messages = listOf(
            message, reply, message.copy(role = AgentMessage.Role.SYSTEM, content = "hidden request")
        ))
        assertThat(session.matchMessage("request")?.messageId).isEqualTo(reply.id)
        assertThat(session.matchMessage("REQUEST")?.excerpt).contains("Request received")
        assertThat(session.matchMessage("hidden")).isNull()
        assertThat(session.matchMessage(" ")).isNull()
    }

    @Test
    fun agentIgnoresMissingDisabledAndUnconfiguredServices() {
        val local = ApiKeyConfig(provider = AiProvider.OLLAMA, apiKey = "")
        val disabled = local.copy(id = "disabled", isActive = false)
        val empty = local.copy(id = "empty", provider = AiProvider.OPENAI)
        val model = SavedModel(
            model = AiModel("test", "Test", AiProvider.OLLAMA),
            apiKeyId = local.id, capabilities = listOf(ModelCapability.TEXT)
        )
        val settings = AiSettings(
            listOf(local, disabled, empty),
            listOf(model, model.copy(apiKeyId = "missing"), model.copy(apiKeyId = disabled.id),
                model.copy(apiKeyId = empty.id), model.copy(capabilities = listOf(ModelCapability.IMAGE_GENERATION)))
        )
        assertThat(settings.agentModels()).containsExactly(model)
        assertThat(settings.copy(apiKeys = emptyList()).agentModel()).isNull()
    }
}
