package com.webtoapp.ui.screens

import kotlinx.coroutines.runBlocking
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.webtoapp.core.download.DependencyDownloadEngine
import com.webtoapp.core.download.DependencyDownloadEngine.State
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.MainActivity
import com.webtoapp.ui.theme.WebToAppTheme
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RuntimeProgressTest {
    private val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    private val holdMillis = InstrumentationRegistry.getArguments().getString("progressHoldMillis")?.toLong() ?: 0L

    private fun AccessibilityNodeInfo.nodes(): Sequence<AccessibilityNodeInfo> = sequence {
        yield(this@nodes)
        for (index in 0 until childCount) getChild(index)?.let { yieldAll(it.nodes()) }
    }

    private fun await(label: String, condition: (List<AccessibilityNodeInfo>) -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 8000
        while (SystemClock.uptimeMillis() < deadline) {
            val nodes = automation.rootInActiveWindow?.nodes()?.toList().orEmpty()
            if (nodes.any { it.text?.toString() == label } && condition(nodes)) {
                if (holdMillis > 0) SystemClock.sleep(holdMillis)
                return
            }
            SystemClock.sleep(50)
        }
        error("Missing runtime progress state: $label")
    }

    @Test
    fun phasesExposeOnlyApplicableActionsAndRealProgress() {
        val engine = DependencyDownloadEngine
        val previous = engine.state.value
        val file = State.Downloading(
            "https://example.org/fixture", "Python", "fixture.zip", 524288, -1, 0f, 131072, -1, 1, false
        )
        val controls = setOf(Strings.depDlPause, Strings.depDlResume, Strings.depDlCancel)
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    activity.setContent { WebToAppTheme { _ -> RuntimeDepsScreen(onBack = {}) } }
                }
                engine.publishState(file)
                await(Strings.depDlPause) { nodes ->
                    nodes.none { it.rangeInfo != null } &&
                        nodes.any { it.text?.toString()?.contains("512 KB") == true }
                }
                engine.publishState(file.copy(totalBytes = 2097152, progress = .25f))
                await(Strings.depDlPause) { nodes -> nodes.any { it.rangeInfo?.current == .25f } }
                engine.publishState(State.Paused(file.url, file.displayName, file.fileName, 524288, 2097152, .25f, 1))
                await(Strings.depDlResume) { nodes ->
                    nodes.any { it.rangeInfo?.current == .25f } && nodes.none { it.text?.contains("KB/s") == true }
                }
                engine.publishState(file.copy(bytesDownloaded = 1572864, totalBytes = 2097152, progress = .75f))
                await(Strings.depDlPause) { nodes -> nodes.any { it.rangeInfo?.current == .75f } }
                for (state in listOf(State.Verifying(file.displayName), State.Extracting(file.displayName))) {
                    engine.publishState(state)
                    await(checkNotNull(state.runtimeProgress()).label) { nodes ->
                        nodes.none { it.rangeInfo != null || it.text?.toString() in controls }
                    }
                }
                val inventory = runBlocking {
                    readRuntimeInventory(InstrumentationRegistry.getInstrumentation().targetContext)
                }
                engine.publishState(State.Idle)
                await(Strings.depReadyOfTotal(inventory.ready, inventory.items.size)) { nodes ->
                    val ranges = nodes.mapNotNull { it.rangeInfo }
                    nodes.none { it.text?.toString() in controls } &&
                        if (inventory.ready == 0) ranges.isEmpty()
                        else ranges.any { it.current == inventory.ready.toFloat() / inventory.items.size }
                }
            }
        } finally {
            engine.publishState(previous)
        }
    }
}
