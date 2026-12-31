package com.webtoapp.benchmark

import android.graphics.Point
import android.os.SystemClock
import android.view.accessibility.AccessibilityWindowInfo
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import java.util.regex.Pattern

internal const val HOST = "com.webtoapp"

internal class EditorJourney(private val device: UiDevice) {
    private fun label(names: String) = By.text(Pattern.compile(names)).pkg(HOST)

    private val create = By.desc(Pattern.compile("创建应用|Create App")).pkg(HOST)
    private val web = label("网页|Web")
    private val toolbar = label("工具栏|Toolbar")
    private val toolbarPreview = label("示例预览|Sample preview")
    val settingsSearch = By.desc(Pattern.compile("搜索设置…|Search settings…")).pkg(HOST)
    private val keep = label("继续编辑|Keep Editing")

    private fun visible(selector: BySelector): UiObject2 {
        val node = checkNotNull(device.wait(Until.findObject(selector), 5000)) { "Missing $selector" }
        check(!node.visibleBounds.isEmpty) { "Off screen: $selector" }
        return node
    }

    fun clickWhenStable(selector: BySelector) {
        val deadline = SystemClock.uptimeMillis() + 5000
        var bounds = visible(selector).visibleBounds
        var since = SystemClock.uptimeMillis()
        while (SystemClock.uptimeMillis() < deadline) {
            device.waitForWindowUpdate(HOST, 100)
            val current = visible(selector)
            val next = current.visibleBounds
            if (next != bounds || next.isEmpty) {
                bounds = next
                since = SystemClock.uptimeMillis()
            } else if (SystemClock.uptimeMillis() - since >= 200) {
                current.click()
                return
            }
        }
        error("Target never settled: $selector")
    }

    fun openSheet() {
        clickWhenStable(create)
        check(device.wait(Until.gone(create), 5000)) { "Creation sheet did not take focus" }
        visible(label("创建应用|Create App"))
        visible(web)
    }

    fun enterEditor() {
        visible(web).click()
        visible(toolbar)
    }

    fun edgeBack() {
        val y = device.displayHeight * 2 / 3
        check(device.swipe(4, y, device.displayWidth * 3 / 4, y, 85))
    }

    fun reverseEdgeDrag(expected: BySelector = toolbar) {
        val y = device.displayHeight * 2 / 3
        val path = arrayOf(Point(4, y), Point(device.displayWidth / 2, y), Point(4, y))
        check(device.swipe(path, 50))
        device.waitForIdle()
        visible(expected)
        check(!device.hasObject(keep))
    }

    fun verifyDraft(back: () -> Unit) {
        visible(toolbar).click()
        visible(toolbarPreview)
        back()
        visible(keep).click()
        visible(toolbarPreview)
        visible(toolbar).click()
        check(device.wait(Until.gone(toolbarPreview), 3000))
        visible(toolbar).click()
        visible(toolbarPreview)
        back()
        visible(label("放弃|Discard")).click()
    }

    fun searchSettings(query: String) {
        clickWhenStable(settingsSearch)
        val field = By.clazz("android.widget.EditText").pkg(HOST).focused(true)
        visible(field).text = query
        device.waitForIdle()
        val windows = InstrumentationRegistry.getInstrumentation().uiAutomation.windows
        if (windows.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }) {
            device.pressBack()
            device.waitForIdle()
        }
    }

    fun searchExport() {
        val save = label("保存|Save")
        device.waitForIdle()
        searchSettings("export")
        check(device.wait(Until.gone(save), 5000))
        clickWhenStable(label("APK 导出配置|APK Export Config"))
        visible(save)
        visible(label("应用标识|App Identity"))
        device.waitForIdle()
    }

    fun closeSheet() {
        device.pressBack()
        check(device.wait(Until.gone(web), 5000))
        verifyHome()
    }

    fun verifySearchAndInvalidSave() {
        visible(toolbar).click()
        visible(toolbarPreview)
        searchSettings("DNS")
        visible(label("DNS 提供商|DNS Provider"))
        edgeBack()
        visible(settingsSearch)
        visible(toolbarPreview)
        check(!device.hasObject(keep))
        visible(label("保存|Save")).click()
        val error = label("请输入应用名称|Please enter app name")
        visible(error)
        edgeBack()
        visible(keep).click()
        visible(error)
        visible(toolbar).click()
        check(device.wait(Until.gone(toolbarPreview), 3000))
        visible(toolbar).click()
        edgeBack()
        visible(label("放弃|Discard")).click()
    }

    private fun toolbarSwitch(checked: Boolean): UiObject2 {
        val row = checkNotNull(generateSequence(visible(toolbar)) { it.parent }.firstOrNull { it.isCheckable }) {
            "The toolbar label has no checkable ancestor"
        }
        check(row.isClickable && row.isChecked == checked) { "Unexpected toolbar state" }
        check(row.children.none { it.isCheckable || it.hasObject(By.checkable(true)) }) {
            "The row and its thumb expose separate switches"
        }
        return row
    }

    fun verifyControls() {
        val save = visible(label("保存|Save")).visibleBounds
        check(device.swipe(save.centerX(), save.centerY(), save.centerX(), device.displayHeight / 2, 45))
        device.waitForIdle()
        check(!device.hasObject(label("请输入应用名称|Please enter app name")))
        toolbarSwitch(false)
        val name = By.clazz("android.widget.EditText").hasDescendant(label("应用名称|App Name"))
        val draft = "网页 テスト 42"
        visible(name).text = draft
        visible(toolbar).click()
        visible(toolbarPreview)
        val row = toolbarSwitch(true).visibleBounds
        check(device.click(row.right - row.height() / 2, row.centerY()))
        check(device.wait(Until.gone(toolbarPreview), 3000))
        toolbarSwitch(false)
        visible(label(draft))
        device.pressBack()
        visible(label("放弃|Discard")).click()
    }

    fun verifyHome() {
        visible(create)
        check(device.wait(Until.gone(toolbar), 5000)) { "Editor still visible after returning home" }
        device.waitForIdle()
        check(!device.hasObject(keep))
    }
}
