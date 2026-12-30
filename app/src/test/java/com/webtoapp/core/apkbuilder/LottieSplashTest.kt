package com.webtoapp.core.apkbuilder

import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.backup.toRestoredWebApp
import com.webtoapp.core.shell.ShellConfig
import com.webtoapp.data.model.LottieScale
import com.webtoapp.data.model.LottieSplashOptions
import com.webtoapp.data.model.SplashConfig
import com.webtoapp.data.model.SplashOrientation
import com.webtoapp.data.model.SplashType
import com.webtoapp.data.model.WebApp
import com.webtoapp.util.GsonProvider
import com.webtoapp.util.SplashAnimation
import org.junit.Assert.assertThrows
import org.junit.Test

class LottieSplashTest {
    private val gson = GsonProvider.gson

    private fun roundTrip(config: SplashConfig): ShellConfig {
        val app = WebApp(name = "Splash", url = "https://example.org", splashConfig = config, splashEnabled = true)
        val payload = ApkConfigJsonFactory.toShellConfigJson(app.toApkConfig("org.example.splash"))
        assertThat(app.getSplashMediaPath()).isEqualTo(config.mediaPath)
        config.mediaPath?.let { assertThat(payload).doesNotContain(it) }
        return gson.fromJson(payload, ShellConfig::class.java)
    }

    @Test
    fun animationSurvivesDraftExportAndRestore() {
        for (scale in LottieScale.entries) {
            val config = SplashConfig(
                type = SplashType.LOTTIE,
                mediaPath = "/splash/animation.json",
                clickToSkip = false,
                showCountdown = false,
                orientation = SplashOrientation.LANDSCAPE,
                lottie = LottieSplashOptions(0xff107651.toInt(), scale, 1.75f, 4)
            )
            val shell = roundTrip(gson.fromJson(gson.toJson(config), SplashConfig::class.java))
            assertThat(shell.splashEnabled).isTrue()
            assertThat(shell.splashType).isEqualTo("LOTTIE")
            assertThat(shell.splashLottie).isEqualTo(config.lottie)
            assertThat(shell.toRestoredWebApp().splashConfig).isEqualTo(config.copy(mediaPath = null))
        }
    }

    @Test
    fun legacyImagesAndVideosRetainTheirTimingAndFilenames() {
        for (type in listOf("IMAGE", "VIDEO")) {
            val config = gson.fromJson("""{"type":"$type","duration":5,"videoStartMs":420,"videoEndMs":6900}""", SplashConfig::class.java)
            assertThat(config.lottie).isEqualTo(LottieSplashOptions())
            val shell = roundTrip(config)
            assertThat(shell.splashType).isEqualTo(type)
            assertThat(shell.splashDuration).isEqualTo(5)
            assertThat(shell.splashVideoStartMs).isEqualTo(420L)
            assertThat(shell.splashVideoEndMs).isEqualTo(6900L)
        }
        assertThat(gson.fromJson("{}", ShellConfig::class.java).splashLottie).isEqualTo(LottieSplashOptions())
        assertThat(SplashType.assetPath("IMAGE")).isEqualTo("splash_media.png")
        assertThat(SplashType.assetPath("VIDEO")).isEqualTo("splash_media.mp4")
        assertThat(SplashType.assetPath("LOTTIE")).isEqualTo("splash_media.json")
    }

    @Test
    fun totalPlaybackUsesTheSourceDurationAndFiniteRepeatCount() {
        assertThat(LottieSplashOptions().totalMillis(1500f)).isEqualTo(1500L)
        assertThat(LottieSplashOptions(speed = 1.5f, plays = 4).totalMillis(1500f)).isEqualTo(4000L)
        assertThat(LottieSplashOptions(speed = 0f, plays = 99).totalMillis(1000f)).isEqualTo(40000L)
        assertThat(LottieSplashOptions(speed = 12f, plays = -1).totalMillis(1000f)).isEqualTo(334L)
        assertThat(LottieSplashOptions(speed = Float.NaN).totalMillis(1000f)).isEqualTo(1000L)
    }

    private fun document(layers: String, assets: String = "") =
        """{"v":"5.7.0","fr":30,"w":240,"h":240,"ip":0,"op":60,"layers":[$layers],"assets":[$assets]}"""

    @Test
    fun acceptsSelfContainedVectorsAndNestedCompositions() {
        SplashAnimation.validate(document("""{"ty":4,"ind":1}"""))
        SplashAnimation.validate(document("""{"ty":0,"refId":"a"}""", """{"id":"a","layers":[{"ty":4}]}"""))
    }

    @Test
    fun externalAssetsAndExpressionsReportSpecificErrors() {
        for (assets in listOf("", """{"id":"a","p":"logo.png","u":"images/"}""")) {
            val error = assertThrows(SplashAnimation.Invalid::class.java) {
                SplashAnimation.validate(document("""{"ty":2,"refId":"a"}""", assets))
            }
            assertThat(error.problem).isEqualTo(SplashAnimation.Problem.ASSET)
        }
        val error = assertThrows(SplashAnimation.Invalid::class.java) {
            SplashAnimation.validate(document("""{"ty":4,"ks":{"r":{"k":0,"x":"time*100"}}}"""))
        }
        assertThat(error.problem).isEqualTo(SplashAnimation.Problem.EXPRESSION)
    }

    @Test
    fun invalidTimelineAndCircularReferencesAreRejected() {
        val valid = document("""{"ty":4}""")
        for (json in listOf(
            "{}", "{", document(""), valid.replace("30", "0"), valid.replace("60", "-1"),
            document("""{"ty":0,"refId":"a"}""", """{"id":"a","layers":[{"ty":0,"refId":"a"}]}"""),
            document("""{"ty":4,"ind":1,"parent":2},{"ty":4,"ind":2,"parent":1}""")
        )) {
            assertThrows(RuntimeException::class.java) { SplashAnimation.validate(json) }
        }
    }

    @Test
    fun rejectsOversizedInputEvenIfProviderOmitsLength() {
        val data = ByteArray(SplashAnimation.MAX_BYTES + 1)
        val error = assertThrows(SplashAnimation.Invalid::class.java) { SplashAnimation.read(data.inputStream()) }
        assertThat(error.problem).isEqualTo(SplashAnimation.Problem.SIZE)
    }
}
