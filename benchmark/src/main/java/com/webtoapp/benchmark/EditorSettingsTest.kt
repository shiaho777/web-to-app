package com.webtoapp.benchmark

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import java.util.regex.Pattern
import org.junit.Test

class EditorSettingsTest {
    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private val journey = EditorJourney(device)
    private val save = label("保存|Save")
    private val error = label("请输入应用名称|Please enter app name")
    private val custom = label("自定义 DoH URL|Custom DoH URL")

    private fun label(names: String) = By.text(Pattern.compile(names)).pkg(HOST)

    private fun visible(selector: BySelector) =
        checkNotNull(device.wait(Until.findObject(selector), 5000)) { "Missing $selector" }

    private fun open() {
        journey.openSheet()
        journey.enterEditor()
        device.waitForIdle()
    }

    private fun select(query: String, result: BySelector) {
        journey.searchSettings(query)
        check(device.wait(Until.gone(save), 5000))
        device.waitForIdle()
        visible(result).click()
        visible(journey.settingsSearch)
        visible(save)
        device.waitForIdle()
    }

    @Test
    fun searchAfterInvalidSaveKeepsDnsDisabledAndCanReturnToError() {
        open()
        visible(save).click()
        visible(error)
        select("DoH URL", custom)
        val field = visible(By.clazz("android.widget.EditText").hasDescendant(custom))
        check(!field.isEnabled && !field.visibleBounds.isEmpty)
        val dns = visible(label("自定义 DNS|Custom DNS"))
        val toggle = generateSequence(dns) { it.parent }.first { it.isCheckable }
        check(!toggle.isChecked && toggle.isClickable)
        visible(
            By.pkg(HOST).enabled(false)
                .hasDescendant(label("Cloudflare"))
                .hasDescendant(By.text("https://cloudflare-dns.com/dns-query"))
        )
        visible(save).click()
        visible(error)
        device.pressBack()
        journey.verifyHome()
    }

    @Test
    fun exportDrawerSurvivesSearchAndCanBeReopened() {
        open()
        val export = label("APK 导出配置|APK Export Config")
        val identity = label("应用标识|App Identity")
        val permissions = label("权限配置|Permissions")
        select("export", export)
        visible(identity)
        visible(permissions)
        journey.clickWhenStable(By.pkg(HOST).clickable(true).hasDescendant(export))
        check(device.wait(Until.gone(identity), 5000))
        journey.clickWhenStable(By.pkg(HOST).clickable(true).hasDescendant(export))
        visible(identity)
        device.waitForIdle()
        val last = visible(permissions)
        check(last.visibleBounds.bottom < visible(save).visibleBounds.top)
        visible(export)
        journey.searchSettings("DNS")
        visible(label("DNS 提供商|DNS Provider"))
        device.pressBack()
        visible(journey.settingsSearch)
        visible(identity)
        device.pressBack()
        journey.verifyHome()
    }
}
