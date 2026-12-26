package com.webtoapp.core.apkbuilder

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.webtoapp.core.host.icons.IconImage
import com.webtoapp.core.host.icons.IconSource
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.WebApp
import com.webtoapp.util.FaviconFetcher
import com.webtoapp.util.IconStorage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import java.util.zip.ZipFile

@RunWith(AndroidJUnit4::class)
class AppIconDiscoveryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val svg = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 32 32"><circle cx="16" cy="16" r="12" fill="#12aaff"/></svg>"""

    @Test
    fun embeddedSvgBecomesOfflineLauncherIcon() = runBlocking {
        val root = File(context.cacheDir, UUID.randomUUID().toString()).apply { mkdirs() }
        val entry = File(root, "random-name").apply {
            writeText("""<link rel='icon' href='data:image/svg+xml,$svg'>""")
        }
        val source = IconSource.Project(entry = "pages/main.html", files = mapOf("pages/main.html" to entry.path))
        val icon = FaviconFetcher.discover(source).single().bitmap
        assertEquals(512, icon.width)
        assertEquals(0, Color.alpha(icon.getPixel(0, 0)))
        assertEquals(Color.rgb(18, 170, 255), icon.getPixel(256, 256))
        val path = requireNotNull(IconStorage.saveIconFromBitmap(context, icon))
        root.deleteRecursively()
        try {
            val app = WebApp(
                name = "Offline SVG", url = "https://example.org", iconPath = path,
                apkExportConfig = ApkExportConfig(customPackageName = "org.example.wtaembeddedicon")
            )
            val result = ApkBuilder(context).buildApk(app)
            check(result is BuildResult.Success) { result.toString() }
            ZipFile(result.apkFile).use { apk ->
                val image = apk.getInputStream(apk.getEntry("res/drawable/ic_launcher_foreground.png"))
                    .use { BitmapFactory.decodeStream(it) }
                val center = image.getPixel(image.width / 2, image.height / 2)
                assertTrue(Color.red(center) < 30 && Color.green(center) > 160 && Color.blue(center) > 240)
            }
            if (InstrumentationRegistry.getArguments().containsKey("exportFixture")) {
                result.apkFile.copyTo(File(context.cacheDir, "embedded-icon.apk"), overwrite = true)
            }
        } finally {
            File(path).delete()
        }
        Unit
    }

    @Test
    fun selectedEntryAndStaticDirectoryUseOnlyLocalImages() = runBlocking {
        val root = File(context.cacheDir, UUID.randomUUID().toString()).apply { mkdirs() }
        try {
            val dir = root.resolve("public").apply { mkdir() }
            dir.resolve("index.html").writeText("<link rel=manifest href='assets/site.webmanifest'>")
            dir.resolve("assets").mkdir()
            dir.resolve("assets/site.webmanifest").writeText("""{"icons":[{"src":"../logo.svg?v=1","sizes":"any"}]}""")
            dir.resolve("logo.svg").writeText(svg)
            dir.resolve("alt.html").writeText("<link rel=icon href='https://example.org/logo.png'>")
            assertEquals(1, FaviconFetcher.discover(IconSource.directory(root.path)!!).size)
            assertTrue(FaviconFetcher.discover(IconSource.Project(dir.path, "alt.html")).isEmpty())
            dir.resolve("favicon.png").writeBytes(png(32, Color.RED))
            val icons = FaviconFetcher.discover(IconSource.Project(dir.path))
            assertEquals(listOf(512, 32), icons.map { it.bitmap.width })
        } finally {
            root.deleteRecursively()
        }
        Unit
    }

    @Test
    fun decodesEmojiAndLargestIcoLayerAndRejectsInvalidImages() {
        val emoji = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100"><text y="85" font-size="80">🌙</text></svg>"""
        assertNotNull(IconImage.decode(emoji.toByteArray()))
        assertNull(IconImage.decode("""<svg><use href="#cycle"/></svg>""".toByteArray()))
        assertNull(IconImage.decode("<svg/>".toByteArray()))
        assertNull(IconImage.decode("<!DOCTYPE svg><svg/>".toByteArray()))
        val small = png(16, Color.RED)
        val large = png(128, Color.GREEN)
        val data = ByteBuffer.allocate(38 + small.size + large.size).order(ByteOrder.LITTLE_ENDIAN)
        data.putShort(0).putShort(1).putShort(2)
        fun layer(side: Byte, size: Int, start: Int) {
            data.put(side).put(side).putShort(0).putShort(1).putShort(32).putInt(size).putInt(start)
        }
        layer(16, small.size, 38)
        layer(128.toByte(), large.size, 38 + small.size)
        data.put(small).put(large)
        val image = requireNotNull(IconImage.decode(data.array()))
        assertEquals(128, image.width)
        assertEquals(Color.GREEN, image.getPixel(64, 64))
        data.putInt(34, Int.MAX_VALUE)
        assertEquals(16, IconImage.decode(data.array())?.width)
    }

    private fun png(side: Int, color: Int): ByteArray {
        val image = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        image.eraseColor(color)
        return ByteArrayOutputStream().apply { image.compress(Bitmap.CompressFormat.PNG, 100, this) }.toByteArray()
    }
}
