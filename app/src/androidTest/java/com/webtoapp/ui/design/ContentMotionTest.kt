package com.webtoapp.ui.design

import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.MainActivity
import com.webtoapp.ui.theme.WebToAppTheme
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ContentMotionTest {
    private val automation = InstrumentationRegistry.getInstrumentation().uiAutomation

    private fun AccessibilityNodeInfo.nodes(): Sequence<AccessibilityNodeInfo> = sequence {
        yield(this@nodes)
        for (i in 0 until childCount) getChild(i)?.let { yieldAll(it.nodes()) }
    }

    private fun await(label: String, absent: String? = null): AccessibilityNodeInfo {
        val deadline = SystemClock.uptimeMillis() + 10000
        while (SystemClock.uptimeMillis() < deadline) {
            val nodes = automation.rootInActiveWindow?.nodes()?.toList().orEmpty()
            val target = nodes.firstOrNull { it.text?.toString() == label || it.contentDescription?.toString() == label }
            if (target != null && (absent == null || nodes.none { it.text?.toString() == absent })) return target
            SystemClock.sleep(50)
        }
        error("Expected $label without $absent")
    }

    private fun click(label: String) {
        val button = generateSequence(await(label)) { it.parent }.first { it.isClickable }
        check(button.performAction(AccessibilityNodeInfo.ACTION_CLICK))
    }

    @Test
    fun repeatedSectionTogglesReuseBodyAndReleaseItWhenIdle() {
        val mounts = AtomicInteger()
        val released = CountDownLatch(1)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    WebToAppTheme { _ ->
                        Column(Modifier.systemBarsPadding()) {
                            WtaSection("Options", collapsible = true, initiallyExpanded = false) {
                                DisposableEffect(Unit) {
                                    mounts.incrementAndGet()
                                    onDispose { released.countDown() }
                                }
                                TextButton(onClick = {}) { Text("Inner action") }
                            }
                            Text("After")
                        }
                    }
                }
            }
            await("After", "Inner action")
            check(mounts.get() == 0)
            repeat(3) {
                click("Options")
                await("Inner action")
                click("Options")
                await("After", "Inner action")
                SystemClock.sleep(550)
            }
            check(mounts.get() == 1)
            check(released.await(3, TimeUnit.SECONDS))
            click("Options")
            await("Inner action")
            check(mounts.get() == 2)
        }
    }

    @Test
    fun switchingPanelsKeepsDraftAndRemovesPreviousActions() {
        val rtl = mutableStateOf(false)
        val open = mutableStateOf(true)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    WebToAppTheme { _ ->
                        CompositionLocalProvider(
                            LocalLayoutDirection provides if (rtl.value) LayoutDirection.Rtl else LayoutDirection.Ltr
                        ) {
                            Column(Modifier.systemBarsPadding()) {
                                WtaEditorPanels(listOf("Alpha", "Beta"), listOf(emptyList(), emptyList())) { panel ->
                                    var value by rememberSaveable { mutableIntStateOf(0) }
                                    TextButton(onClick = { value++ }) { Text("Draft $panel/$value") }
                                }
                                WtaReveal(open.value) { Text("Nested") }
                                WtaPagedItems(listOf("First", "Second"), 1, { it }) { _, item -> Text(item) }
                            }
                        }
                    }
                }
            }
            click("Draft 0/0")
            await("Draft 0/1")
            click("Beta")
            await("Draft 1/0", "Draft 0/1")
            click("Alpha")
            await("Draft 0/1", "Draft 1/0")
            click(Strings.goForward)
            await("Second", "First")
            scenario.onActivity {
                rtl.value = true
                open.value = false
            }
            await("Second", "Nested")
            click(Strings.goBack)
            await("First", "Second")
            scenario.onActivity { open.value = true }
            await("Nested")
        }
    }
}
