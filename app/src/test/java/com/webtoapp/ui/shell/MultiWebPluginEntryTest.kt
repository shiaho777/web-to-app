package com.webtoapp.ui.shell

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.plugin.Plugin
import com.webtoapp.core.plugin.PluginConfigStore
import com.webtoapp.core.plugin.PluginHostState
import com.webtoapp.core.plugin.PluginSession
import com.webtoapp.core.shell.MultiWebShellConfig
import com.webtoapp.core.shell.MultiWebSiteShellConfig
import com.webtoapp.core.shell.ShellConfig
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class MultiWebPluginEntryTest {
    @Test
    fun `only the selected site can opt into plugins when parent is disabled`() {
        val linked = MultiWebSiteShellConfig(id = "linked", siteShellConfig = ShellConfig(pluginsEnabled = true))
        val plain = MultiWebSiteShellConfig(id = "plain")
        val parent = ShellConfig(
            appType = "MULTI_WEB",
            multiWebConfig = MultiWebShellConfig(sites = listOf(plain, linked), sitesUseOwnConfig = true)
        )

        assertThat(parent.pluginsForSite(plain).pluginsEnabled).isFalse()
        assertThat(parent.pluginsForSite(linked).pluginsEnabled).isTrue()
        assertThat(parent.pluginsForSite(null).pluginsEnabled).isFalse()
        val inherited = parent.copy(multiWebConfig = parent.multiWebConfig.copy(sitesUseOwnConfig = false))
        assertThat(inherited.pluginsForSite(linked).pluginsEnabled).isFalse()
        assertThat(inherited.copy(pluginsEnabled = true).pluginsForSite(plain).pluginsEnabled).isTrue()
    }

    @Test
    fun `retained sites keep their own plugin commands and cannot replace the foreground panel`() {
        val store = PluginConfigStore(ApplicationProvider.getApplicationContext())
        fun site(name: String) = PluginSession(store, { "en" }, {}).apply {
            setPlugins(listOf(PluginSession.Resolved(Plugin(id = "shared", name = name, hasPanel = true))))
        }
        val first = site("First")
        val second = site("Second")
        try {
            first.attach()
            first.updateMenuCommands("shared", listOf("First action"))
            first.activateEntry("shared")
            assertThat(PluginHostState.panelOpen.value).isTrue()
            PluginHostState.openPluginSheet()

            second.attach()
            first.detach()
            assertThat(PluginHostState.session).isSameInstanceAs(second)
            assertThat(PluginHostState.panelOpen.value).isFalse()
            assertThat(PluginHostState.sheetOpen.value).isFalse()
            second.updateBadge("shared", "2", "blue")
            first.onUrlChanged("https://first.example/")
            first.updateMenuCommands("shared", listOf("Updated"))
            first.updateBadge("shared", "1", "red")
            first.activateEntry("shared")
            val current = PluginHostState.entries.value.single()
            assertThat(current.name).isEqualTo("Second")
            assertThat(current.menuCommands).isEmpty()
            assertThat(current.badge).isEqualTo("2")
            assertThat(PluginHostState.panelOpen.value).isFalse()

            second.detach()
            assertThat(PluginHostState.session).isNull()
            assertThat(PluginHostState.entries.value).isEmpty()
            first.attach()
            second.destroy()
            val restored = PluginHostState.entries.value.single()
            assertThat(restored.name).isEqualTo("First")
            assertThat(restored.menuCommands).containsExactly("Updated")
            assertThat(restored.badge).isEqualTo("1")
        } finally {
            first.destroy()
            second.destroy()
        }
    }
}
