package com.webtoapp.ui.screens

import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.host.AdvancedAppTypes
import com.webtoapp.data.model.AppType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeCreateCatalogTest {
    private val basic = HomeCreateCatalog(advanced = false)
    private val advanced = HomeCreateCatalog(advanced = true)

    @Test
    fun basicModeIncludesWidgetsAndFiltersBeforeSearching() {
        assertEquals(
            listOf(CreateRoute.Web, CreateRoute.MultiWeb, CreateRoute.Offline, CreateRoute.Html, CreateRoute.Frontend, CreateRoute.Gallery, CreateRoute.Widget),
            basic.search("  ")
        )
        assertEquals(listOf(CreateRoute.Gallery), basic.search("mp4"))
        assertTrue(listOf(AppType.IMAGE, AppType.VIDEO, AppType.GALLERY).none(AdvancedAppTypes::isAdvanced))
        assertEquals(listOf(CreateRoute.Frontend), basic.search("package.json"))
        assertTrue(basic.search("Django").isEmpty())
    }

    @Test
    fun advancedSearchCombinesMediaAndAlbumsAndKeepsTwelveEntries() {
        assertEquals(12, advanced.routes.size)
        assertEquals(5, advanced.routes.count { it.group == CreateGroup.Server })
        assertEquals(listOf(CreateRoute.Gallery), advanced.search("mp4"))
        assertEquals(listOf(CreateRoute.Gallery), basic.search(Strings.createMediaApp))
        assertEquals(listOf(CreateRoute.Widget), basic.search("widget"))
        assertEquals(listOf(CreateRoute.Frontend, CreateRoute.Node), advanced.search("package.json"))
    }

    @Test
    fun queriesRespectExactTitlesAndSupportFrameworksAndFileNames() {
        assertEquals(listOf(CreateRoute.Go), advanced.search("go"))
        assertEquals(listOf(CreateRoute.Node), advanced.search("  ＮＯＤＥ．ＪＳ  "))
        assertEquals(listOf(CreateRoute.Python), advanced.search("Flask   requirements.txt"))
        assertEquals(listOf(CreateRoute.Frontend), advanced.search("Vue zip"))
        assertEquals(listOf(CreateRoute.Html), advanced.search("index.html"))
        assertEquals(listOf(CreateRoute.Go), advanced.search("src/service.go"))
        assertEquals(listOf(CreateRoute.Php), advanced.search("Laravel"))
        assertTrue(advanced.search("xxx-no-match").isEmpty())
    }

    @Test
    fun serverStatusRequiresTheFullWordPressKitAndChecksAbi() {
        val php = CreateRuntimeStatus("arm64-v8a", setOf(RuntimeKind.PHP))
        assertEquals(Strings.depStatusReady, php.status(RuntimeKind.PHP))
        assertEquals(Strings.depSomeNotReady, php.status(RuntimeKind.WORDPRESS))
        val all = CreateRuntimeStatus("arm64-v8a", RuntimeKind.entries.toSet())
        assertEquals(Strings.depStatusReady, all.status(RuntimeKind.WORDPRESS))
        val unsupported = CreateRuntimeStatus("x86_64", emptySet())
        assertEquals(Strings.runtimeUnavailable, unsupported.status(RuntimeKind.WORDPRESS))
        assertEquals(Strings.runtimeUnavailable, unsupported.status(RuntimeKind.GO))
        assertEquals(Strings.depStatusNotInstalled, unsupported.status(RuntimeKind.PYTHON))
    }
}
