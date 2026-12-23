package com.webtoapp.core.agent.session

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.agent.files.ProjectFileManager
import com.webtoapp.core.agent.permission.ChoiceRequest
import com.webtoapp.core.agent.permission.PermissionPrompter
import com.webtoapp.core.agent.permission.PermissionRequest
import com.webtoapp.core.agent.permission.PermissionResponse
import com.webtoapp.core.agent.todo.TodoManager.Item.Status
import com.webtoapp.util.GsonProvider
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class AgentChecklistRecoveryTest {
    private fun store(): SessionStore {
        val app = ApplicationProvider.getApplicationContext<Application>()
        return SessionStore(app, ProjectFileManager(app))
    }

    private fun call(name: String, args: String, ok: Boolean = true) =
        RecordedToolCall("call-$name", name, args, "", ok)

    private val write = call("TodoWrite", """{"todos":[{"id":"a","subject":"Read","status":"in_progress"},{"subject":"Build"}]}""")
    private val finish = call("TodoUpdate", """{"id":"a","status":"completed"}""")

    @Test
    fun legacyRecoverySkipsFailedInterruptedAndInvalidCallsAndHonorsExplicitEmptyLists() {
        val session = AgentSession(messages = listOf(
            AgentMessage(role = AgentMessage.Role.ASSISTANT, content = "", toolCalls = listOf(
                write,
                call("TodoWrite", "{"),
                finish,
                write.copy(ok = false),
                write.copy(status = RecordedToolCall.Status.Running)
            ))
        ))
        val json = GsonProvider.gson.toJson(listOf(session, session.copy(todos = emptyList())))
        val recovered = store().decodeForTest(json)
        assertThat(recovered[0].todos!!.map { it.subject }).containsExactly("Read", "Build").inOrder()
        assertThat(recovered[0].todos!!.first().status).isEqualTo(Status.Completed)
        assertThat(recovered[1].todos).isEmpty()
    }

    @Test
    fun writesSurviveReattachmentAndConcurrentUpdatesStayInTheirSession() = runBlocking {
        val owner = store()
        val a = owner.create()
        val manager = owner.checklist(a.id)
        manager.edit { it.replaceAll(listOf("A" to Status.InProgress, "B" to Status.Pending)) }
        val b = owner.create()
        val first = async { manager.edit { it.update("1", status = Status.Completed) } }
        val second = async { manager.edit { it.update("2", status = Status.InProgress) } }
        first.await()
        second.await()
        val reopened = store()
        assertThat(reopened.get(b.id)!!.todos).isEmpty()
        assertThat(reopened.checklist(a.id).items.value.map { it.status })
            .containsExactly(Status.Completed, Status.InProgress).inOrder()
        owner.replaceMessages(a.id, emptyList())
        assertThat(reopened.get(a.id)!!.todos).hasSize(2)
        owner.delete(a.id)
        assertThat(runCatching { manager.edit { it.update("2", status = Status.Completed) } }.isFailure).isTrue()
        assertThat(manager.get("2")?.status).isEqualTo(Status.InProgress)
        assertThat(reopened.get(a.id)).isNull()
    }

    @Test
    fun rewindingHistoryRemovesLaterProgress() = runBlocking {
        val owner = store()
        val session = owner.create()
        val messages = listOf(write, finish).map {
            AgentMessage(role = AgentMessage.Role.ASSISTANT, content = "", toolCalls = listOf(it))
        }
        owner.replaceMessages(session.id, messages, rewind = true)
        assertThat(owner.checklist(session.id).get("a")?.status).isEqualTo(Status.Completed)
        owner.truncateAt(session.id, messages.last().id, false)
        assertThat(owner.checklist(session.id).get("a")?.status).isEqualTo(Status.InProgress)
        owner.truncateAt(session.id, messages.first().id, false)
        assertThat(owner.checklist(session.id).items.value).isEmpty()
    }

    @Test
    fun pendingPromptsAreReplayableOnlyUntilAnsweredOrCancelled() = runBlocking {
        val prompts = PermissionPrompter()
        val request = PermissionRequest("one", "preview", null, emptyMap())
        val response = async { prompts.request(request) }
        assertThat(prompts.requests.first()).isEqualTo(request)
        assertThat(prompts.pendingRequest.first()).isEqualTo(request)
        prompts.respond("one", PermissionResponse.Deny)
        assertThat(response.await()).isEqualTo(PermissionResponse.Deny)
        assertThat(prompts.pendingRequest.value).isNull()
        val choice = ChoiceRequest("two", emptyList())
        val task = async { prompts.askChoice(choice) }
        assertThat(prompts.choices.first()).isEqualTo(choice)
        task.cancelAndJoin()
        assertThat(prompts.pendingChoice.value).isNull()
    }
}
