package com.webtoapp.core.apkbuilder

import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.WebApp
import com.webtoapp.ui.appearance.AppearanceStore
import com.webtoapp.ui.theme.ThemeManager
import com.webtoapp.ui.theme.themeDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

@RunWith(AndroidJUnit4::class)
class LauncherAppearanceExportTest {
    @Test
    fun exportedLayersFollowAppearanceAndReuseOnlyMatchingIcons() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = AppearanceStore(context)
        val previous = context.themeDataStore.data.first()
        val builder = ApkBuilder(context)
        val config = ApkExportConfig(customPackageName = "org.example.wtamonogram")
        val app = WebApp(name = "Atlas", url = "https://example.org", apkExportConfig = config)

        val resources = ZipInputStream(context.assets.open("template/webview_shell.apk")).use { zip ->
            while (zip.nextEntry.name != "resources.arsc") zip.closeEntry()
            zip.readBytes()
        }
        val rebuilder = ArscRebuilder()
        rebuilder.rebuildWithNewAppNameAndIcons(resources, app.name, replaceIcons = true)
        val icons = rebuilder.getLastDiscoveredIconSpecs()
        fun path(kind: ArscRebuilder.LauncherIconKind) = icons.filter { it.kind == kind }.maxBy { it.densityDpi }.path

        suspend fun export(
            background: Int,
            foreground: Int,
            overrideColor: String? = null,
            iconPath: String? = null,
            adaptiveBackground: Int = background
        ): BuildResult.Success {
            val project = app.copy(iconPath = iconPath, apkExportConfig = config.copy(iconBackgroundColor = overrideColor))
            val result = builder.buildApk(project)
            check(result is BuildResult.Success) { result.toString() }
            ZipFile(result.apkFile).use { zip ->
                fun pixels(path: String): IntArray {
                    val bitmap = zip.getInputStream(zip.getEntry(path)).use { BitmapFactory.decodeStream(it) }
                    val values = IntArray(bitmap.width * bitmap.height)
                    bitmap.getPixels(values, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                    bitmap.recycle()
                    return values
                }
                val plate = pixels(ArscRebuilder.LAUNCHER_BACKGROUND_DRAWABLE_PATH)
                assertEquals(adaptiveBackground, plate.first())
                assertTrue(plate.all { it == adaptiveBackground })
                val layer = pixels(path(ArscRebuilder.LauncherIconKind.FOREGROUND))
                assertEquals(Color.TRANSPARENT, layer.first())
                assertTrue(layer.contains(foreground))
                val legacy = pixels(path(ArscRebuilder.LauncherIconKind.LAUNCHER))
                assertEquals(background, legacy.first())
                assertTrue(legacy.contains(foreground))
                val round = pixels(path(ArscRebuilder.LauncherIconKind.ROUND))
                assertTrue(round.contains(foreground))
                assertTrue(round.contains(background))
            }
            return result
        }

        val custom = File.createTempFile("launcher", ".png", context.cacheDir)
        val manager = ThemeManager.getInstance(context)
        try {
            manager.setDarkMode(ThemeManager.DarkModeSettings.LIGHT)
            store.chooseColor("MINT")
            val mint = export(0xFFDCF3E5.toInt(), 0xFF19543E.toInt())
            ZipFile(mint.apkFile).use { zip ->
                val entry = zip.getEntry(path(ArscRebuilder.LauncherIconKind.LAUNCHER))
                zip.getInputStream(entry).use { input -> custom.outputStream().use { input.copyTo(it) } }
            }
            if (InstrumentationRegistry.getArguments().containsKey("exportFixture")) {
                mint.apkFile.copyTo(File(context.cacheDir, "monogram.apk"), overwrite = true)
            }
            assertEquals("REUSE_UNSIGNED", export(0xFFDCF3E5.toInt(), 0xFF19543E.toInt()).buildMode)
            store.chooseColor("BLUSH")
            assertEquals("FULL", export(0xFFFFE3EC.toInt(), 0xFF802F50.toInt()).buildMode)
            manager.setDarkMode(ThemeManager.DarkModeSettings.DARK)
            export(0xFF802F50.toInt(), 0xFFFFE3EC.toInt())
            export(Color.WHITE, Color.BLACK, "#FFFFFF")
            store.chooseColor("MINT")
            assertEquals("REUSE_UNSIGNED", export(Color.WHITE, Color.BLACK, "#FFFFFF").buildMode)
            export(Color.BLACK, Color.WHITE, "#000000")
            export(Color.TRANSPARENT, 0xFFDCF3E5.toInt(), "#00000000")
            suspend fun exportCustom() = export(
                0xFFDCF3E5.toInt(), 0xFF19543E.toInt(),
                iconPath = custom.path, adaptiveBackground = 0xFFD8F0E0.toInt()
            )
            exportCustom()
            store.chooseColor("LAVENDER")
            assertEquals("REUSE_UNSIGNED", exportCustom().buildMode)
        } finally {
            custom.delete()
            manager.setDarkMode(ThemeManager.darkMode(previous))
            context.themeDataStore.updateData { previous }
        }
    }
}
