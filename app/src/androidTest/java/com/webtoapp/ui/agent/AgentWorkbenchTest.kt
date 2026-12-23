package com.webtoapp.ui.agent

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.webtoapp.core.agent.files.ProjectFileManager
import com.webtoapp.core.agent.runtime.AgentService
import com.webtoapp.core.agent.session.AgentMessage
import com.webtoapp.core.agent.session.SessionStore
import com.webtoapp.core.agent.todo.TodoManager.Item.Status
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.HtmlConfig
import com.webtoapp.data.model.WebApp
import com.webtoapp.ui.MainActivity
import com.webtoapp.ui.theme.WebToAppTheme
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AgentWorkbenchTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val automation = instrumentation.uiAutomation

    private fun AccessibilityNodeInfo.nodes(): Sequence<AccessibilityNodeInfo> = sequence {
        yield(this@nodes)
        for (i in 0 until childCount) getChild(i)?.let { yieldAll(it.nodes()) }
    }

    private fun await(label: String, condition: (List<AccessibilityNodeInfo>) -> Boolean) {
        val end = SystemClock.uptimeMillis() + 8000
        while (SystemClock.uptimeMillis() < end) {
            if (condition(automation.rootInActiveWindow?.nodes()?.toList().orEmpty())) return
            SystemClock.sleep(80)
        }
        error("Missing workbench state $label")
    }

    private fun click(label: String) {
        await(label) { nodes ->
            val node = nodes.firstOrNull { it.contentDescription == label || it.text?.contains(label) == true }
            generateSequence(node) { it.parent }.firstOrNull { it.isClickable }
                ?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        }
    }

    @Test
    fun previewReusesBackgroundPageAndChecklistRemainsInTheWorkbench() = runBlocking<Unit> {
        val store = SessionStore(context, ProjectFileManager(context))
        val previous = store.currentSessionIdFlow.first()
        val session = store.create("Agent workbench")
        val root = File(context.filesDir, "html_projects/${session.id}")
        val service = CompletableDeferred<AgentService>()
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                service.complete((binder as AgentService.LocalBinder).service())
            }
            override fun onServiceDisconnected(name: ComponentName?) = Unit
        }
        var bound = false
        try {
            val manager = store.checklist(session.id)
            manager.edit { it.replaceAll(listOf("Collect" to Status.Completed, "Inspect" to Status.InProgress, "Verify" to Status.Pending)) }
            store.appendMessage(session.id, AgentMessage(role = AgentMessage.Role.USER, content = "Check the page"))
            root.mkdirs()
            val html = File(root, "index.html")
            html.writeText("<title>Probe</title><button id='probe'>Initial</button>")
            val app = WebApp(id = 11, name = "Probe", url = "", appType = AppType.HTML, htmlConfig = HtmlConfig(projectId = session.id))
            fun show(scenario: ActivityScenario<MainActivity>) {
                scenario.onActivity { activity ->
                    activity.setContent { WebToAppTheme { _ -> AgentScreen({}, {}, {}) } }
                }
            }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                show(scenario)
                bound = context.bindService(Intent(context, AgentService::class.java), connection, Context.BIND_AUTO_CREATE)
                val previews = withTimeout(8000) { service.await() }.previews
                suspend fun inspect(script: String = "", reload: Boolean = false) =
                    previews.inspect(context, session.id, app, "", script, 0, reload)
                await("expanded") { nodes -> nodes.any { it.text?.contains("Inspect") == true } }
                assertTrue(inspect().snapshot.contains("Initial"))
                val page = previews.live.value
                assertTrue(inspect("document.querySelector('button').textContent='Changed'; return 7").snapshot.contains("Changed"))
                assertSame(page, previews.live.value)
                await("background") { nodes -> nodes.any { it.text?.contains("1 / 3") == true } }
                val hold = InstrumentationRegistry.getArguments().getString("holdMillis")?.toLongOrNull() ?: 0L
                if (hold > 0) SystemClock.sleep(hold)
                click(Strings.agentPreviewOpen)
                await("watch") { nodes -> nodes.any { it.contentDescription == Strings.agentPreviewClose } }
                click(Strings.agentPreviewClose)
                assertTrue(inspect().snapshot.contains("Changed"))
                html.writeText("<button>Replaced</button>")
                assertTrue(inspect(reload = true).snapshot.contains("Replaced"))
                click(Strings.agentTodoListHeader)
                await("collapsed") { nodes -> nodes.any { it.text?.contains("1 / 3") == true } && nodes.none { it.text?.contains("Inspect") == true } }
                scenario.recreate()
                show(scenario)
                await("recreated") { nodes -> nodes.any { it.text?.contains("1 / 3") == true } }
            }
            manager.edit { it.update("2", status = Status.Completed) }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                show(scenario)
                val previews = service.await().previews
                await("restored") { nodes -> nodes.any { it.text?.contains("2 / 3") == true } }
                manager.edit { it.update("3", status = Status.Completed) }
                await("complete") { nodes -> nodes.any { it.text?.contains("3 / 3") == true } && nodes.none { it.text?.contains("Verify") == true } }
                click(Strings.agentTodoListHeader)
                await("reopened") { nodes -> nodes.any { it.text?.contains("Verify") == true } }
                assertTrue(previews.inspect(context, session.id, app, "", "", 0, false).snapshot.contains("Replaced"))
                previews.leave(session.id)
                withTimeout(5000) { previews.live.first { it == null } }
            }
        } finally {
            if (bound) context.unbindService(connection)
            if (previous != null) store.setCurrent(previous)
            store.delete(session.id)
            root.deleteRecursively()
        }
    }
}
