package com.webtoapp.benchmark

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import java.util.regex.Pattern
import org.junit.Assume.assumeTrue
import org.junit.Test

class HomeMotionTest {
    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private val grid = By.desc(Pattern.compile("网格|Grid")).pkg(HOST)
    private val list = By.desc(Pattern.compile("列表|List")).pkg(HOST)
    private val more = By.desc(Pattern.compile("(?:更多|More) · .+")).pkg(HOST)

    private fun visible(selector: BySelector) =
        checkNotNull(device.wait(Until.findObject(selector), 5000)) { "Missing $selector" }

    private fun awaitLayout(activeToggle: BySelector, outgoingToggle: BySelector) {
        device.waitForIdle()
        check(device.wait(Until.gone(outgoingToggle), 5000)) { "Still showing $outgoingToggle" }
        visible(activeToggle)
    }

    @Test
    fun coldStartListAndCancelSwipeDelete() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("populatedHome") == "true")
        device.executeShellCommand("am start -S -W -n $HOST/.ui.MainActivity")
        visible(grid)
        visible(more)
        device.waitForIdle()
        val rows = device.findObjects(more).sortedBy { it.visibleBounds.top }
        check(rows.size >= 2 && rows[0].visibleBounds.bottom <= rows[1].visibleBounds.top)
        val first = By.desc(checkNotNull(rows.first().contentDescription)).pkg(HOST)
        val y = rows.first().visibleCenter.y
        val width = device.displayWidth
        check(device.swipe(width * 3 / 4, y, width / 4, y, 30))
        val confirm = By.text(Pattern.compile("确认删除|Confirm Delete")).pkg(HOST)
        visible(confirm)
        device.pressBack()
        check(device.wait(Until.gone(confirm), 5000))
        visible(first)
        visible(grid)
    }

    @Test
    fun switchLayoutEditAndReturn() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("populatedHome") == "true")
        visible(grid)
        InstrumentationRegistry.getArguments().getString("iconProject")?.let { name ->
            val anchor = menus().first { it.substringAfter(" · ") == name }
            editAndReturn(anchor, cancelFirst = true)
        }
        val first = menus().first()
        val x = device.displayWidth / 2
        check(device.swipe(x, device.displayHeight * 4 / 5, x, device.displayHeight / 4, 55))
        device.waitForIdle()
        val anchor = menus().first()
        check(first != anchor) { "The fixture must span several screens" }
        val toggle = visible(grid).visibleCenter
        fun tapToggle() = check(device.click(toggle.x, toggle.y))
        repeat(4) { tapToggle() }
        awaitLayout(grid, list)
        visible(By.desc(anchor).pkg(HOST))
        tapToggle()
        awaitLayout(list, grid)
        check(first !in menus()) { "Grid returned to top" }
        visible(By.desc(anchor).pkg(HOST))
        tapToggle()
        awaitLayout(grid, list)
        check(first !in menus()) { "List returned to top" }
        editAndReturn(anchor, cancelFirst = false)
    }

    private fun editAndReturn(anchor: String, cancelFirst: Boolean) {
        val menu = By.desc(anchor).pkg(HOST)
        visible(menu).click()
        visible(By.text(Pattern.compile("编辑|Edit")).pkg(HOST)).click()
        val name = anchor.substringAfter(" · ")
        val editor = By.clazz("android.widget.EditText").text(name).pkg(HOST)
        visible(editor)
        device.waitForIdle()
        if (cancelFirst) {
            val journey = EditorJourney(device)
            journey.reverseEdgeDrag(editor)
            journey.edgeBack()
        } else {
            device.pressBack()
        }
        check(device.wait(Until.gone(editor), 5000))
        visible(menu)
        visible(grid)
        device.waitForIdle()
    }

    private fun menus() = device.findObjects(more)
        .filter { it.visibleBounds.height() > 0 }
        .sortedBy { it.visibleBounds.top }
        .map { checkNotNull(it.contentDescription) }
}
