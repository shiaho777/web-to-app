package com.webtoapp.ui.shell

import android.app.Application
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.apkbuilder.ApkBuildInputs
import com.webtoapp.core.apkbuilder.ApkConfigJsonFactory
import com.webtoapp.core.apkbuilder.orderedBgmTracks
import com.webtoapp.core.apkbuilder.previewBgmConfig
import com.webtoapp.core.apkbuilder.toApkConfig
import com.webtoapp.core.bgm.toLrcText
import com.webtoapp.core.shell.ShellConfig
import com.webtoapp.data.model.BgmConfig
import com.webtoapp.data.model.BgmItem
import com.webtoapp.data.model.LrcData
import com.webtoapp.data.model.LrcLine
import com.webtoapp.data.model.LrcPosition
import com.webtoapp.data.model.LrcTheme
import com.webtoapp.data.model.WebApp
import com.webtoapp.util.GsonProvider
import java.io.IOException
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class BgmRuntimeParityTest {
    private val context = RuntimeEnvironment.getApplication()
    private fun track(name: String, order: Int) = BgmItem(
        id = name, name = name, sortOrder = order, path = "/music/$name.wav",
        coverPath = "/covers/$name.jpg",
        lrcData = LrcData(listOf(LrcLine(125, 4000, name, "sub $name"), LrcLine(4000, 9000, "second")))
    )

    private val settings = BgmConfig(
        playlist = listOf(track("B", 2), track("A", 1)),
        autoPlay = false,
        showFloatingPlayer = false,
        showNotificationPlayer = false,
        lrcTheme = LrcTheme("theme", "Theme", position = LrcPosition.TOP, showTranslation = false)
    )
    private val app = WebApp(name = "Music", url = "https://example.org", bgmEnabled = true, bgmConfig = settings)
    private val tracks = app.orderedBgmTracks()

    @Test
    fun assetsAndPreviewUseTheSameStablePlaylistAndTheme() {
        val inputs = ApkBuildInputs(context, app)
        val json = ApkConfigJsonFactory.toShellConfigJson(app.toApkConfig("org.example.music"))
        val shell = GsonProvider.gson.fromJson(json, ShellConfig::class.java)
        val preview = app.previewBgmConfig(tracks)
        assertThat(inputs.bgmPlaylistPaths).containsExactly("/music/A.wav", "/music/B.wav").inOrder()
        assertThat(inputs.bgmCoverPaths).containsExactly("/covers/A.jpg", "/covers/B.jpg").inOrder()
        assertThat(inputs.bgmLrcDataList).containsExactlyElementsIn(tracks.map { it.lrcData }).inOrder()
        assertThat(preview.bgmPlaylist).isEqualTo(shell.bgmPlaylist)
        assertThat(preview.bgmLrcTheme).isEqualTo(shell.bgmLrcTheme)
        assertThat(preview.bgmAutoPlay).isFalse()
        assertThat(shell.bgmShowNotificationPlayer).isFalse()
        assertThat(shell.bgmShowFloatingPlayer).isFalse()
        assertThat(json).doesNotContain("/music/")
        assertThat(parseLrcText(tracks.first().lrcData!!.toLrcText())!!.lines.first().startTime).isEqualTo(125L)
    }

    @Test
    fun manualPlaybackSeekTrackChangesAndReleaseKeepLyricsInSync() {
        tracks.forEach {
            ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(it.path), ShadowMediaPlayer.MediaInfo(9000, 0))
        }
        val session = BgmPlayerState(context, app.previewBgmConfig(tracks), tracks)
        session.startInitial()
        assertThat(session.title).isEqualTo("A")
        assertThat(session.isPlaying).isFalse()
        session.toggle()
        assertThat(session.isPlaying).isTrue()
        session.transport.seek(124)
        assertThat(session.currentLrcLineIndex).isEqualTo(-1)
        session.transport.seek(125)
        assertThat(session.currentLrcLineIndex).isEqualTo(0)
        session.transport.seek(4100)
        assertThat(session.currentLrcLineIndex).isEqualTo(1)
        session.next()
        assertThat(session.title).isEqualTo("B")
        assertThat(session.currentLrcLineIndex).isEqualTo(-1)
        assertThat(session.currentLrcData!!.lines.first().translation).isEqualTo("sub B")
        session.pause()
        assertThat(session.isPlaying).isFalse()
        session.release()
        session.transport.play()
        assertThat(session.isPlaying).isFalse()
        assertThat(session.currentLrcData).isNull()
    }

    @Test
    fun missingAudioNeverReportsPlaybackOrLeavesStaleLyrics() {
        ShadowMediaPlayer.addException(DataSource.toDataSource(tracks.first().path), IOException("missing"))
        val session = BgmPlayerState(context, app.previewBgmConfig(tracks).copy(bgmAutoPlay = true), tracks)
        session.startInitial()
        session.toggle()
        assertThat(session.isPlaying).isFalse()
        assertThat(session.currentLrcData).isNull()
        session.release()
    }
}
