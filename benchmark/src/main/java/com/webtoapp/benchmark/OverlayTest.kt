package com.webtoapp.benchmark

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import java.util.regex.Pattern
import org.junit.Test

class OverlayTest {
    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private val journey = EditorJourney(device)
    private val sort = By.desc(Pattern.compile("(?:排序|Sort) · .+")).pkg(HOST)
    private val updated = label("最近更新|Recently updated")
    private val byName = label("按名称|By name")
    private val web = label("网页|Web")
    private val templates = By.desc(Pattern.compile("配置模板|Config Templates")).pkg(HOST)
    private val saveAs = label("保存为模板|Save as template")
    private val templateName = label("模板名称|Template name")

    private fun label(names: String) = By.text(Pattern.compile(names)).pkg(HOST)

    private fun visible(selector: BySelector) =
        checkNotNull(device.wait(Until.findObject(selector), 5000)) { "Missing $selector" }

    private fun gone(selector: BySelector) {
        check(device.wait(Until.gone(selector), 5000)) { "Still showing $selector" }
    }

    private fun selected(selector: BySelector) =
        generateSequence(visible(selector)) { it.parent }.any { it.isChecked }

    @Test
    fun sortMenuExposesTheChosenOptionAndRestoresTheOriginal() {
        journey.clickWhenStable(sort)
        visible(label("管理分类|Manage Categories"))
        val original = visible(By.checked(true).pkg(HOST)).let { row ->
            checkNotNull(row.findObject(By.text(Pattern.compile(".+")))).text
        }
        val target = if (selected(byName)) updated else byName
        journey.clickWhenStable(target)
        gone(byName)
        journey.clickWhenStable(sort)
        check(selected(target))
        check(selected(byName) != selected(updated))
        journey.clickWhenStable(By.text(original).pkg(HOST))
        gone(byName)
        journey.clickWhenStable(sort)
        check(selected(By.text(original).pkg(HOST)))
        device.pressBack()
        gone(byName)
        journey.verifyHome()
    }

    @Test
    fun doubleTapOpensOneEditorAndTemplateDismissReturnsToIt() {
        journey.openSheet()
        device.waitForIdle()
        val center = visible(web).visibleCenter
        repeat(2) { check(device.click(center.x, center.y)) }
        gone(web)
        journey.clickWhenStable(templates)
        journey.clickWhenStable(saveAs)
        visible(templateName)
        device.pressBack()
        gone(templateName)
        gone(saveAs)
        visible(templates)
        device.pressBack()
        journey.verifyHome()
    }

    @Test
    fun dragDismissDoesNotLaunchAnyEditor() {
        journey.openSheet()
        device.waitForIdle()
        val title = visible(label("创建应用|Create App")).visibleBounds
        val x = device.displayWidth / 2
        val handle = title.top - title.height() / 2
        check(device.swipe(x, handle, x, device.displayHeight - 60, 65))
        gone(web)
        journey.verifyHome()
    }
}
