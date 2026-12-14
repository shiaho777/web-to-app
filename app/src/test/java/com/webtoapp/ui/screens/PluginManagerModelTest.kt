package com.webtoapp.ui.screens

import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.plugin.Plugin
import com.webtoapp.core.plugin.PluginKind
import com.webtoapp.core.plugin.PluginMatchRule
import com.webtoapp.core.plugin.isPluginPackageDirName
import com.webtoapp.core.plugin.orderPluginSubset
import com.webtoapp.data.dao.PluginProject
import org.junit.Test

class PluginManagerModelTest {
    @Test
    fun filteredOrderKeepsHiddenAndUnmatchedSlots() {
        val catalog = listOf("a", "b", "hidden", "c", "d").map { Plugin(id = it, name = it) }
        val result = orderPluginSubset(catalog, listOf("d", "deleted", "b", "d"))
        assertThat(result.map { it.id }).containsExactly("a", "d", "hidden", "c", "b").inOrder()
    }

    @Test
    fun projectCountsIncludeAutomaticSelectionAndDeduplicateAliases() {
        val first = PluginProject(1, "One", emptyList())
        val second = PluginProject(2, "Two", listOf("old", "new", "new"))
        val third = PluginProject(3, "Three", listOf("other"))
        val links = pluginLinks(listOf(first, second, third)) { if (it == "old") "new" else it }
        assertThat(links.projects("new")).containsExactly(first, second)
        assertThat(links.count("new")).isEqualTo(2)
        assertThat(links.projects("fresh")).containsExactly(first)
    }

    @Test
    fun searchIntersectsTypeAndMetadata() {
        val plugin = Plugin(id = "notes", name = "Demo", authorName = "Pat",
            matches = listOf(PluginMatchRule("https://example.org/*")))
        assertThat(plugin.libraryMatches("  EXAMPLE.ORG ", PluginKind.HCJ)).isTrue()
        assertThat(plugin.libraryMatches("pat", null)).isTrue()
        assertThat(plugin.libraryMatches("notes", PluginKind.USERSCRIPT)).isFalse()
    }

    @Test
    fun packageIdsMustBeSingleDirectoryNames() {
        assertThat(isPluginPackageDirName("notes.sample")).isTrue()
        assertThat(isPluginPackageDirName("nested/plugin")).isFalse()
        assertThat(isPluginPackageDirName("nested\\plugin")).isFalse()
    }
}
