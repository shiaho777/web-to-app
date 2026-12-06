package com.webtoapp.core.iconeditor

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.util.IconLibraryStorage
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MaterialIconArtworkTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val catalog by lazy { MaterialSymbolCatalog.load(context) }

    @Test
    fun `bundled catalog resolves aliases and multilingual search to one glyph`() {
        val camera = catalog.search("photo-camera").first()
        assertThat(camera.names).containsAtLeast("photo_camera", "camera_alt")
        assertThat(catalog.search("相机").first().codepoint).isEqualTo(camera.codepoint)
        assertThat(catalog.search(" CAMERA_ALT ").first().codepoint).isEqualTo(camera.codepoint)
        assertThat(catalog.search("no-such-symbol-zz99")).isEmpty()
        assertThat(catalog.symbols).hasSize(catalog.symbols.map { it.codepoint }.toSet().size)
    }

    @Test
    fun `render keeps the actual symbol inside the safe area and generates transparent corners`() {
        val artwork = MaterialIconArtwork(
            codepoint = catalog.search("home").first().codepoint,
            foreground = Color.BLACK,
            background = Color.TRANSPARENT,
            scale = 1f
        )
        val bitmap = artwork.render(catalog.typeface)
        assertThat(bitmap.width).isEqualTo(512)
        assertThat(bitmap.height).isEqualTo(512)
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val opaque = pixels.indices.filter { Color.alpha(pixels[it]) != 0 }
        assertThat(opaque).isNotEmpty()
        assertThat(opaque.all { index ->
            val x = index % bitmap.width
            val y = index / bitmap.width
            x in 86..425 && y in 86..425
        }).isTrue()
        bitmap.recycle()
    }

    @Test
    fun `shape and corner controls produce distinct PNG edges and survive the library save`() = runBlocking {
        val artwork = MaterialIconArtwork(codepoint = catalog.suggested.first().codepoint, background = Color.BLUE)
        val square = artwork.copy(cornerRadius = 0f).render(catalog.typeface)
        val rounded = artwork.render(catalog.typeface)
        val circle = artwork.copy(shape = IconArtworkShape.CIRCLE).render(catalog.typeface)
        val squircle = artwork.copy(shape = IconArtworkShape.SQUIRCLE).render(catalog.typeface)
        assertThat(square.getPixel(0, 0)).isEqualTo(Color.BLUE)
        assertThat(rounded.getPixel(0, 0)).isEqualTo(Color.TRANSPARENT)
        assertThat(circle.getPixel(64, 64)).isEqualTo(Color.TRANSPARENT)
        assertThat(squircle.getPixel(64, 64)).isEqualTo(Color.BLUE)

        val item = requireNotNull(IconLibraryStorage.saveFromBitmap(context, squircle, "language"))
        IconLibraryStorage.initialize(context)
        assertThat(IconLibraryStorage.getIcons().single().path).isEqualTo(item.path)
        val saved = requireNotNull(BitmapFactory.decodeFile(item.path))
        assertThat(saved.sameAs(squircle)).isTrue()
        listOf(square, rounded, circle, squircle, saved).forEach { it.recycle() }
    }
}
