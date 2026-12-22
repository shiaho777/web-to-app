package com.webtoapp.ui.shell

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.shell.MultiWebSiteShellConfig
import com.webtoapp.core.webview.MultiWebResumeStore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MultiWebSiteActionsTest {
    private val first = MultiWebSiteShellConfig(id = "travel", name = "Trip", category = "Guide", url = "https://example.org")
    private val second = first.copy(id = "museum", name = "Museum")
    private val sites = listOf(first, second)

    private fun actions(key: String = "app", entries: List<MultiWebSiteShellConfig> = sites) =
        MultiWebSiteActions(entries, MultiWebResumeStore(ApplicationProvider.getApplicationContext()), key)

    @Test
    fun editsSurviveRestartAndReorderingWithoutChangingTheDestination() {
        actions().update(first.id, "  Coast ", "  ", true)
        val restored = actions(entries = sites.reversed())
        assertThat(restored.sites).containsExactly(second, first.copy(name = "Coast", category = "")).inOrder()
        assertThat(restored.savedIds).containsExactly(first.id)
        assertThat(actions("preview/13").sites).isEqualTo(sites)
        assertThat(actions("preview/13").savedIds).isEmpty()
    }

    @Test
    fun restoringDefaultsFollowsFuturePublisherUpdates() {
        val actions = actions()
        actions.update(first.id, "Lake", "Weekend", true)
        actions.update(first.id, first.name, first.category, false)
        val updated = first.copy(name = "Sea", category = "Places")
        val restored = actions(entries = listOf(updated))
        assertThat(restored.sites).containsExactly(updated)
        assertThat(restored.savedIds).isEmpty()
    }

    @Test
    fun savedSitesAppearOnlyOnceAndReturnToTheirOriginalGroup() {
        val third = first.copy(id = "city", category = "")
        val actions = actions(entries = sites + third)
        actions.setSaved(second.id, true)
        actions.setSaved("missing", true)
        val groups = siteCardGroups(actions.sites, actions.savedIds)
        assertThat(groups.map { it.key }).containsExactly(null, "Guide", "").inOrder()
        assertThat(groups.flatMap { it.value }).containsExactly(second, first, third).inOrder()
        actions.setSaved(second.id, false)
        assertThat(siteCardGroups(actions.sites, actions.savedIds).first().value).isEqualTo(sites)
    }

    @Test
    fun inlinePreviewNeverWritesToRuntimePreferences() {
        val preview = MultiWebSiteActions(sites)
        preview.update(first.id, "Sea", "Places", true)
        assertThat(preview.sites.first().name).isEqualTo("Sea")
        assertThat(actions("").sites).isEqualTo(sites)
        assertThat(actions("").savedIds).isEmpty()
    }

    @Test
    fun linkActionOnlyAcceptsWebUrlsWithoutCredentials() {
        assertThat(canCopyWebLink("https://example.org/path?q=1#top")).isTrue()
        for (url in listOf("file:///android_asset/index.html", "content://example/file", "https:///path",
            "http://user:secret@example.org", "javascript:void(0)", "")) {
            assertThat(canCopyWebLink(url)).isFalse()
        }
    }
}
