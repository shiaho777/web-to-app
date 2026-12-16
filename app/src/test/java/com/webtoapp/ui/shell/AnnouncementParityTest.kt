package com.webtoapp.ui.shell

import android.app.Application
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.announcement.AnnouncementManager
import com.webtoapp.core.announcement.enabledAnnouncement
import com.webtoapp.core.announcement.toAnnouncement
import com.webtoapp.core.apkbuilder.ApkConfigJsonFactory
import com.webtoapp.core.apkbuilder.toApkConfig
import com.webtoapp.core.backup.toRestoredWebApp
import com.webtoapp.core.shell.ShellConfig
import com.webtoapp.data.converter.Converters
import com.webtoapp.data.model.Announcement
import com.webtoapp.data.model.AnnouncementTemplateType
import com.webtoapp.data.model.WebApp
import com.webtoapp.ui.viewmodel.applyDraft
import com.webtoapp.ui.viewmodel.toDraftPayload
import com.webtoapp.ui.viewmodel.toEditState
import com.webtoapp.ui.webview.DraftAnnouncementStore
import com.webtoapp.util.GsonProvider
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class AnnouncementParityTest {
    private val notice = Announcement(
        title = "Title", content = "<b>Body</b>", contentIsHtml = true,
        template = AnnouncementTemplateType.DARK, requireConfirmation = true,
        linkUrl = "https://example.org", linkText = "Open", version = 4,
        triggerOnNoNetwork = true, triggerIntervalMinutes = 5,
        triggerIntervalIncludeLaunch = true, showIcon = false
    )
    private val app = WebApp(name = "Sample", url = "https://example.org", announcementEnabled = true, announcement = notice)

    private fun WebApp.export(): ShellConfig {
        val json = ApkConfigJsonFactory.toShellConfigJson(toApkConfig("org.example.notice"))
        return GsonProvider.gson.fromJson(json, ShellConfig::class.java)
    }

    private fun session() = AnnouncementManager(RuntimeEnvironment.getApplication(), DraftAnnouncementStore())

    @Test
    fun contentOnlyAndTitleOnlyAnnouncementsDisplayButBlankAnnouncementsDoNot() = runBlocking {
        val session = session()
        for ((item, expected) in listOf(
            notice.copy(title = "") to true,
            notice.copy(content = "") to true,
            notice.copy(title = " ", content = "\n") to false
        )) {
            val source = app.copy(announcement = item)
            val exported = source.export().toAnnouncement()
            assertThat(exported).isEqualTo(item)
            assertThat(session.shouldShowAnnouncement(1L, source.enabledAnnouncement)).isEqualTo(expected)
            assertThat(session.shouldShowAnnouncement(1L, exported)).isEqualTo(expected)
        }
    }

    @Test
    fun allSwitchCombinationsAgreeForLaunchOfflineAndInterval() = runBlocking {
        val session = session()
        for (outer in listOf(false, true)) {
            for (inner in listOf(null, false, true)) {
                val source = app.copy(announcementEnabled = outer, announcement = inner?.let { notice.copy(enabled = it) })
                val expected = outer && inner == true
                val shell = source.export()
                assertThat(source.toEditState().announcementEnabled).isEqualTo(expected)
                assertThat(shell.announcementEnabled).isEqualTo(expected)
                for (candidate in listOf(source.enabledAnnouncement, shell.toAnnouncement())) {
                    assertThat(session.shouldShowAnnouncement(1L, candidate)).isEqualTo(expected)
                    assertThat(session.shouldShowAnnouncementForTrigger(1L, candidate, isNoNetwork = true)).isEqualTo(expected)
                    assertThat(session.shouldShowAnnouncementForTrigger(1L, candidate, isInterval = true)).isEqualTo(expected)
                    assertThat(session.shouldTriggerIntervalAnnouncement(1L, candidate)).isEqualTo(expected)
                }
            }
        }
    }

    @Test
    fun legacyMissingFlagKeepsDefaultAndExplicitFalseSurvivesStorage() {
        val converter = Converters()
        val old = converter.toAnnouncement("""{"title":"Legacy"}""")
        assertThat(app.copy(announcement = old).export().announcementEnabled).isTrue()
        val disabled = converter.toAnnouncement(converter.fromAnnouncement(notice.copy(enabled = false)))
        assertThat(app.copy(announcement = disabled).export().announcementEnabled).isFalse()
    }

    @Test
    fun restoringOrEditingConflictingFlagsKeepsContentAndAllowsReenabling() {
        val conflict = app.copy(announcement = notice.copy(enabled = false))
        val disabled = conflict.export()
        assertThat(disabled.toAnnouncement()).isEqualTo(notice.copy(enabled = false))
        for (source in listOf(conflict, disabled.toRestoredWebApp())) {
            val editor = source.toEditState()
            assertThat(editor.announcementEnabled).isFalse()
            assertThat(editor.announcement).isEqualTo(notice)
            val enabled = editor.copy(announcementEnabled = true)
            val payload = enabled.toDraftPayload(enabled.url, null, emptySet(), enabled.themeType, enabled.webViewConfig)
            val saved = source.applyDraft(enabled, payload)
            assertThat(saved.enabledAnnouncement).isEqualTo(notice)
            assertThat(saved.export().toAnnouncement()).isEqualTo(notice)
        }
    }

    @Test
    fun draftDismissalAndIntervalHistoryAreScopedToOnePreview() = runBlocking {
        val first = session()
        val second = session()
        first.markAnnouncementShown(-1L, notice.version)
        first.markIntervalTrigger(-1L)
        assertThat(first.shouldShowAnnouncement(-1L, notice)).isFalse()
        assertThat(first.shouldTriggerIntervalAnnouncement(-1L, notice)).isFalse()
        assertThat(first.shouldShowAnnouncement(-1L, notice.copy(version = 5))).isTrue()
        first.markNeverShow(-1L)
        assertThat(first.shouldShowAnnouncement(-1L, notice.copy(version = 5))).isFalse()
        assertThat(second.shouldShowAnnouncement(-1L, notice)).isTrue()
        assertThat(second.shouldTriggerIntervalAnnouncement(-1L, notice)).isTrue()
    }
}
