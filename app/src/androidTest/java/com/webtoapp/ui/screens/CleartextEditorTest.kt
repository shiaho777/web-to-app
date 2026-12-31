package com.webtoapp.ui.screens

import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.webtoapp.core.i18n.AppLanguage
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.CleartextMode
import com.webtoapp.data.model.NetworkTrustConfig
import com.webtoapp.ui.MainActivity
import com.webtoapp.ui.design.LocalWtaSettingReveal
import com.webtoapp.ui.design.WtaSettingReveal
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.WebToAppTheme
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CleartextEditorTest {
    private val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    private val hold = InstrumentationRegistry.getArguments().getString("holdMillis")?.toLong() ?: 0L

    private fun AccessibilityNodeInfo.nodes(): Sequence<AccessibilityNodeInfo> = sequence {
        yield(this@nodes)
        for (index in 0 until childCount) getChild(index)?.let { yieldAll(it.nodes()) }
    }

    private fun find(text: String) = automation.rootInActiveWindow?.nodes()?.firstOrNull {
        it.text?.toString()?.contains(text) == true
    }

    private fun await(text: String): AccessibilityNodeInfo {
        val deadline = SystemClock.uptimeMillis() + 12000
        while (SystemClock.uptimeMillis() < deadline) {
            if (Build.VERSION.SDK_INT >= 34) automation.clearCache()
            find(text)?.let { return it }
            automation.rootInActiveWindow?.nodes()?.firstOrNull { it.isScrollable }
                ?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
            SystemClock.sleep(250)
        }
        val labels = automation.rootInActiveWindow?.nodes()?.mapNotNull { it.text }?.toList()
        error("Missing setting $text in $labels")
    }

    private fun click(text: String) {
        val row = generateSequence(await(text)) { it.parent }.first { it.isClickable }
        check(row.performAction(AccessibilityNodeInfo.ACTION_CLICK))
        SystemClock.sleep(500)
    }

    @Test
    fun searchAndManualExpansionPreserveTheSelectedPolicy() {
        val config = mutableStateOf(NetworkTrustConfig())
        val rtl = mutableStateOf(false)
        val previous = Strings.currentLanguage.value
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    Strings.setLanguage(AppLanguage.CHINESE)
                    activity.setContent {
                        WebToAppTheme { _ ->
                            val search = if (rtl.value) WtaSettingReveal(listOf(
                                Strings.networkTrustTitle, Strings.cleartextPolicyTitle, Strings.cleartextHostsLabel
                            )) else null
                            CompositionLocalProvider(
                                LocalWtaSettingReveal provides search,
                                LocalShowDescriptions provides !rtl.value,
                                LocalLayoutDirection provides if (rtl.value) LayoutDirection.Rtl else LayoutDirection.Ltr
                            ) {
                                Surface(Modifier.fillMaxSize()) {
                                    Column(Modifier.systemBarsPadding().verticalScroll(rememberScrollState())) {
                                        NetworkTrustConfigPanel(
                                            config = config.value,
                                            clientCertificateAuthEnabled = false,
                                            antiCapture = false,
                                            onConfigChange = { config.value = it },
                                            onClientCertificateAuthEnabledChange = {}
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                click(Strings.networkTrustTitle)
                val system = await(Strings.trustSystemCa)
                val user = await(Strings.trustUserCa)
                val systemRect = android.graphics.Rect().also(system::getBoundsInScreen)
                val userRect = android.graphics.Rect().also(user::getBoundsInScreen)
                check(systemRect.bottom <= userRect.top)
                click("HTTP")
                await(Strings.cleartextAutoHint)
                check(config.value.trafficMode == CleartextMode.AUTO)
                SystemClock.sleep(hold)
                click(Strings.cleartextCustom)
                await(Strings.cleartextInvalid)
                check(config.value.trafficMode == CleartextMode.CUSTOM)
                click(Strings.cleartextNone)
                check(config.value.trafficMode == CleartextMode.BLOCK)
                click(Strings.editorTrustRoots)
                scenario.onActivity {
                    Strings.setLanguage(AppLanguage.ARABIC)
                    rtl.value = true
                }
                await(Strings.cleartextHostsLabel)
                check(find(Strings.cleartextNoneHint) == null)
                check(config.value.trafficMode == CleartextMode.BLOCK)
                SystemClock.sleep(hold)
            }
        } finally {
            Strings.setLanguage(previous)
        }
    }
}
