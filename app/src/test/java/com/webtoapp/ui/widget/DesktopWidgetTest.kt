package com.webtoapp.ui.widget

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import com.webtoapp.util.GsonProvider
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class DesktopWidgetTest {
    @Test
    fun countdownHandlesLeapYearsAndLocalDateBoundaries() {
        assertThat(dayDistance(20240228, 20240301)).isEqualTo(2)
        assertThat(dayDistance(20260308, 20260309)).isEqualTo(1)
        assertThat(dayDistance(20261231, 20270101)).isEqualTo(1)
        assertThat(dayDistance(20260101, 20251231)).isEqualTo(-1)
        val options = TemplateType.COUNTDOWN.options(localDay(20261231))
        assertThat(options.date).isEqualTo(20270101)
    }

    @Test
    fun habitTapUpdatesAllCopiesAndSurvivesAnOpenEditor() {
        val store = WidgetStore(ApplicationProvider.getApplicationContext())
        val card = TemplateType.HABIT.card(localDay(20260101))
        store.save(card)
        store.bind(21, card.id)
        store.bind(22, card.id)
        assertThat(store.toggleHabit(23, card.id, 20260101)).isNull()
        store.toggleHabit(21, card.id, 20260101)
        store.toggleHabit(22, card.id, 20260102)
        val edited = store.saveEditor(card.copy(name = "Read"))
        assertThat(edited.habit?.template?.checks).containsExactly(20260101, 20260102)
        val undone = store.toggleHabit(22, card.id, 20260102)
        assertThat(undone?.habit?.template?.checks).containsExactly(20260101)
        val mixed = edited.addLayer(WidgetLayer(kind = SourceKind.IMAGE))
        assertThat(mixed.habit).isNull()
        assertThat(mixed.hasBrowser).isFalse()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun templatesRoundTripAndRenderWithoutCaptureFiles() {
        val store = WidgetStore(ApplicationProvider.getApplicationContext())
        val platforms = TemplateType.entries.map { it.card(localDay(20261222)) }
        for (card in platforms) {
            store.save(card)
            val reopened = requireNotNull(store.get(card.id))
            assertThat(reopened).isEqualTo(card)
            assertThat(reopened.hasBrowser).isFalse()
            assertThat(reopened.dynamic).isEqualTo(reopened.layers.single().template?.type != TemplateType.NOTE)
            val image = kotlinx.coroutines.runBlocking { store.render(reopened, 480) }
            assertThat(image.getPixel(0, 0)).isEqualTo(Color.TRANSPARENT)
            assertThat(image.getPixel(240, 120)).isNotEqualTo(Color.TRANSPARENT)
        }
        val legacy = GsonProvider.gson.fromJson("""{"kind":"WEB","url":"https://example.org"}""", WidgetLayer::class.java)
        assertThat(legacy.template).isNull()
        assertThat(legacy.browserSource).isTrue()
        assertThat(legacy.dynamic).isTrue()
    }

    @Test
    fun cropAndLayerMovementStayInsideTheCanvas() {
        val crop = Region.between(.75f, .9f, -.2f, .2f)
        assertThat(crop.x).isEqualTo(0f)
        assertThat(crop.width).isEqualTo(.75f)
        val moved = crop.moved(1f, -1f)
        assertThat(moved.right).isEqualTo(1f)
        assertThat(moved.y).isEqualTo(0f)
        assertThat(moved.resized(1f, 1f).bottom).isEqualTo(1f)
        val layers = List(3) { WidgetLayer(kind = SourceKind.IMAGE, crop = crop) }
        val grid = DesktopCard(layers = layers).arrange(2)
        assertThat(grid.layers.last().frame).isEqualTo(Region(0f, .5f, 1f, .5f))
        assertThat(grid.layers.first().crop).isEqualTo(crop)
        assertThat(grid.due(Long.MAX_VALUE)).isFalse()
    }

    @Test
    fun onlyScheduledDynamicCardsAreDueAndOnlyWebUrlsLoad() {
        val html = WidgetLayer(kind = SourceKind.HTML)
        val card = DesktopCard(layers = listOf(html), minutes = 15, lastUpdate = 100)
        assertThat(card.due(900099)).isFalse()
        assertThat(card.due(900100)).isTrue()
        assertThat(card.copy(minutes = 0).due(900100)).isFalse()
        assertThat(webAddress("example.com")).isEqualTo("https://example.com")
        assertThat(webAddress("file:///etc/passwd")).isNull()
        assertThat(webAddress("https://user:pass@example.com")).isNull()
        assertThat(webAddress("content://documents/42")).isNull()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun mixedCardReopensWithBoundInstancesAndCroppedPixels() {
        val store = WidgetStore(ApplicationProvider.getApplicationContext())
        val html = WidgetLayer(kind = SourceKind.HTML, crop = Region(.5f, 0f, .5f, 1f))
        val photo = WidgetLayer(kind = SourceKind.IMAGE)
        val card = DesktopCard(layers = listOf(html, photo), radius = 0f).arrange(2)
        val input = Bitmap.createBitmap(2, 1, Bitmap.Config.ARGB_8888)
        input.setPixel(0, 0, Color.RED)
        input.setPixel(1, 0, Color.BLUE)
        store.write(card.id, html.id, input, "<h1>42</h1>")
        store.write(card.id, photo.id, Bitmap.createBitmap(intArrayOf(Color.GREEN), 1, 1, Bitmap.Config.ARGB_8888))
        store.save(card)
        store.bind(2, card.id)
        store.bind(3, card.id)
        store.unbind(intArrayOf(2))
        assertThat(store.binding(2)).isNull()
        val saved = requireNotNull(store.get(requireNotNull(store.binding(3))))
        assertThat(saved).isEqualTo(card)
        assertThat(store.html(saved.id, html.id)).isEqualTo("<h1>42</h1>")
        val result = kotlinx.coroutines.runBlocking { store.render(saved, 200) }
        assertThat(result.getPixel(50, 50)).isEqualTo(Color.BLUE)
        assertThat(result.getPixel(150, 50)).isEqualTo(Color.GREEN)
        val edited = saved.copy(name = "Updated")
        store.save(edited)
        assertThat(store.refreshImage(saved, html, input)).isFalse()
        store.finishRefresh(saved, failed = true)
        assertThat(store.get(saved.id)).isEqualTo(edited)
        store.remove(edited)
        store.finishRefresh(edited, failed = false)
        assertThat(store.get(edited.id)).isNull()
    }
}
