package com.webtoapp.core.apkbuilder

import android.app.Application
import android.net.Uri
import com.google.common.truth.Truth.assertThat
import com.webtoapp.data.model.SplashType
import com.webtoapp.util.SplashAnimation
import com.webtoapp.util.SplashStorage
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class SplashImportTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val vector = """
        {"v":"5.9.0","fr":30,"w":320,"h":180,"ip":0,"op":90,"assets":[],
         "layers":[{"ind":1,"ty":1,"nm":"Logo","sr":1,"sw":32,"sh":32,"sc":"#2196f3","ip":0,"op":90,
           "ks":{"o":{"a":0,"k":100},"r":{"a":0,"k":0},"p":{"a":0,"k":[160,90,0]},
                 "a":{"a":0,"k":[16,16,0]},"s":{"a":0,"k":[100,100,100]}}}]}
    """.trimIndent()

    @Test
    fun importOwnsItsFileAndRejectsABrokenReplacement() {
        val input = File(context.cacheDir, "logo.json").apply { writeText(vector) }
        val uri = Uri.fromFile(input)
        val path = checkNotNull(SplashStorage.saveMediaFromUri(context, uri, SplashType.LOTTIE))
        input.writeText("{}")
        assertThrows(IllegalArgumentException::class.java) {
            SplashStorage.saveMediaFromUri(context, uri, SplashType.LOTTIE)
        }
        assertThat(File(path).readText()).isEqualTo(vector)
        assertThat(File(path).extension).isEqualTo("json")
        val drawable = SplashAnimation.load(context, path)
        assertThat(checkNotNull(drawable.composition).duration).isWithin(1f).of(3000f)
        assertThat(SplashStorage.getStorageStats(context).animationCount).isEqualTo(1)
        assertThat(SplashStorage.getStorageStats(context).imageCount).isEqualTo(0)
    }

    @Test
    fun embeddedImagesRespectPixelBudget() {
        val pixel = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="
        fun image(side: Int) = """
            {"v":"5.9.0","fr":30,"w":100,"h":100,"ip":0,"op":30,
             "assets":[{"id":"logo","w":$side,"h":$side,"p":"data:image/png;base64,$pixel","e":1}],
             "layers":[{"ind":1,"ty":2,"refId":"logo","ip":0,"op":30}]}
        """.trimIndent()
        SplashAnimation.validate(image(1))
        val error = assertThrows(SplashAnimation.Invalid::class.java) {
            SplashAnimation.validate(image(2049))
        }
        assertThat(error.problem).isEqualTo(SplashAnimation.Problem.SIZE)
    }

    @Test
    fun overlaysReplaceAllSplashFormats() {
        val cache = ApkBuildCache(context)
        for (type in SplashType.entries) {
            val name = "assets/" + SplashType.assetPath(type.name)
            assertThat(cache.isContentReplaceableEntry(name)).isTrue()
            assertThat(cache.isContentReplaceableEntry("$name.enc")).isTrue()
        }
    }
}
