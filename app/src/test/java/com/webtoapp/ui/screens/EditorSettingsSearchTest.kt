package com.webtoapp.ui.screens

import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.i18n.AppLanguage
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.ExportPermissionCatalog
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.ui.design.WtaSettingReveal
import com.webtoapp.ui.agent.components.MdBlock
import com.webtoapp.ui.agent.components.parseMarkdownBlocks
import org.junit.After
import org.junit.Test

class EditorSettingsSearchTest {
    private val previousLanguage = Strings.lang

    @Test
    fun lottieControlsLeadToSplashImportInEveryLanguage() {
        for (language in AppLanguage.entries) {
            Strings.setLanguage(language)
            val catalog = search()
            for (query in listOf("Lottie", Strings.lottieScale, Strings.lottiePlays)) {
                val entry = catalog.find(query).single { it.title == Strings.selectLottie }
                assertThat(entry.path).containsExactly(Strings.splashScreen, Strings.selectLottie).inOrder()
            }
        }
    }

    @Test
    fun pluginButtonSearchRevealsPluginSettingsInEveryLanguage() {
        for (language in AppLanguage.entries) {
            Strings.setLanguage(language)
            val title = Strings.hidePluginFloatingButton
            val entry = search().find(title).single { it.title == title }
            assertThat(entry.path).containsExactly(Strings.pluginsTitle, title).inOrder()
        }
    }

    @Test
    fun iconSelectionAndUploadLeadToTheLibraryInEveryLanguage() {
        for (language in AppLanguage.entries) {
            Strings.setLanguage(language)
            for (type in listOf(AppType.WEB, AppType.IMAGE)) {
                val catalog = EditorSettingsSearch(editorSettingsCatalog(type, hasAudioMixing = true))
                for (query in listOf(Strings.uploadToLibrary, Strings.selectIcon, Strings.changeAppIcon, "上传图标", "upload icon")) {
                    val entry = catalog.find(query).single { it.title == Strings.iconLibrary }
                    assertThat(entry.path).containsExactly(Strings.labelAppName, Strings.labelIcon, Strings.iconLibrary).inOrder()
                }
            }
        }
    }

    @Test
    fun faviconSearchRevealsIconControlsInEveryLanguage() {
        for (language in AppLanguage.entries) {
            Strings.setLanguage(language)
            val entry = search().find("favicon").single { it.title == Strings.autoAppIcon }
            assertThat(entry.path).containsExactly(Strings.labelAppName, Strings.labelIcon, Strings.autoAppIcon).inOrder()
        }
    }

    @Test
    fun cleartextPolicyAndItsHostEditorAreSearchableInEveryLanguage() {
        for (language in AppLanguage.entries) {
            Strings.setLanguage(language)
            val entry = search().find("allowlist").single { it.title == Strings.cleartextHostsLabel }
            assertThat(entry.path).containsExactly(
                Strings.editorRuntimePermissions, Strings.networkTrustTitle, Strings.cleartextPolicyTitle, Strings.cleartextHostsLabel
            ).inOrder()
            assertThat(search().find(Strings.cleartextTrafficAllowed).map { it.title }).contains(Strings.cleartextPolicyTitle)
        }
    }

    @After
    fun restoreLanguage() {
        Strings.setLanguage(previousLanguage)
    }

    @Test
    fun linkOpeningDefaultsToInAppAndPreservesLegacyChoices() {
        val base = WebViewConfig(javaScriptEnabled = false)
        assertThat(WebViewConfig().linkOpeningMode).isEqualTo(LinkOpeningMode.IN_APP)
        val external = base.copy(openExternalLinks = true)
        val tapped = base.copy(openTappedLinksInBrowser = true)
        val conflicting = external.copy(openTappedLinksInBrowser = true)
        assertThat(external.linkOpeningMode).isEqualTo(LinkOpeningMode.EXTERNAL_ONLY)
        assertThat(tapped.linkOpeningMode).isEqualTo(LinkOpeningMode.ALL_TAPPED)
        assertThat(conflicting.linkOpeningMode).isEqualTo(LinkOpeningMode.ALL_TAPPED)
        for (config in listOf(base, external, tapped, conflicting)) {
            assertThat(config.withLinkOpeningMode(LinkOpeningMode.IN_APP)).isEqualTo(base)
            assertThat(config.withLinkOpeningMode(LinkOpeningMode.EXTERNAL_ONLY)).isEqualTo(external)
            assertThat(config.withLinkOpeningMode(LinkOpeningMode.ALL_TAPPED)).isEqualTo(tapped)
        }
    }

    @Test
    fun oldLinkSettingsAndInAppModeLeadToTheMatchingOption() {
        for (language in AppLanguage.entries) {
            Strings.setLanguage(language)
            val index = search()
            for ((query, mode) in listOf(
                Strings.openLinksInApp to LinkOpeningMode.IN_APP,
                Strings.externalLinksSetting to LinkOpeningMode.EXTERNAL_ONLY,
                Strings.openTappedLinksInBrowser to LinkOpeningMode.ALL_TAPPED
            )) {
                val entry = index.find(query).single { it.title == mode.title }
                assertThat(entry.path).containsExactly(
                    Strings.advancedSettings, Strings.sectionNavigation, Strings.linkOpeningMode, mode.title
                ).inOrder()
            }
        }
    }

    @Test
    fun loginSettingsAreSearchableForEachSupportedEngine() {
        Strings.setLanguage(AppLanguage.ENGLISH)
        for (title in listOf(Strings.webViewLogins, Strings.geckoLogins, Strings.manageGeckoLogins)) {
            val entries = search().find(title).filter { it.title == title }
            if (title == Strings.geckoLogins && com.webtoapp.BuildConfig.FDROID) assertThat(entries).isEmpty()
            else assertThat(entries.single().path).containsExactly(
                Strings.specialSettingsTitle, Strings.specialBrowsingSectionTitle, title
            ).inOrder()
        }
    }

    @Test
    fun systemAutofillIsDiscoverableByNameAndPasswordInBrowsingSettings() {
        Strings.setLanguage(AppLanguage.CHINESE)
        for (query in listOf("系统自动填充", "Autofill", "密码管理器")) {
            val entry = search().find(query).single { it.title == Strings.systemAutofillTitle }
            assertThat(entry.card).isEqualTo(EditorConfigCard.SPECIAL)
            assertThat(entry.path).containsExactly(
                Strings.specialSettingsTitle, Strings.specialBrowsingSectionTitle, Strings.systemAutofillTitle
            ).inOrder()
        }
    }

    @Test
    fun `website download control is searchable inside download settings`() {
        Strings.setLanguage(AppLanguage.CHINESE)
        val entry = search().find("website downloads").first()
        assertThat(entry.card).isEqualTo(EditorConfigCard.BROWSER_ADVANCED)
        assertThat(entry.path).containsExactly(
            Strings.advancedSettings, Strings.download, Strings.allowWebsiteDownloads
        ).inOrder()
    }

    @Test
    fun `nested field retains its actual destination`() {
        Strings.setLanguage(AppLanguage.CHINESE)
        val entry = search().find(Strings.proxyPasswordLabel).first()

        assertThat(entry.card).isEqualTo(EditorConfigCard.BROWSER_ADVANCED)
        assertThat(entry.path).containsExactly(
            Strings.advancedSettings,
            Strings.sectionNetworkAccess,
            Strings.proxyModeLabel,
            Strings.proxyTypeLabel,
            Strings.proxyAuthLabel,
            Strings.proxyPasswordLabel
        ).inOrder()
        assertThat(search().find("字体").first().title).isEqualTo(Strings.webTextSize)
    }

    @Test
    fun `exact titles lead related results and no duplicate path is listed`() {
        Strings.setLanguage(AppLanguage.ENGLISH)
        val entry = EditorSetting(EditorConfigCard.BROWSER_ADVANCED, listOf("Advanced settings", "Proxy"))
        val child = entry.copy(path = entry.path + "Proxy username")
        val descendant = entry.copy(path = entry.path + "Account")
        val index = EditorSettingsSearch(listOf(child, descendant, entry, child))

        assertThat(index.find("proxy")).containsExactly(entry, child, descendant).inOrder()
        assertThat(index.find("proxy username")).containsExactly(child)
        assertThat(index.find("   ")).isEmpty()
        assertThat(index.find("unrelated search")).isEmpty()
    }

    @Test
    fun `search normalizes accents width punctuation and multiple terms`() {
        val entry = EditorSetting(
            EditorConfigCard.BROWSER_ADVANCED,
            listOf("Paramètres avancés", "Taille du texte"),
            listOf("Text zoom")
        )
        val index = EditorSettingsSearch(listOf(entry))

        assertThat(index.find(" ＰＡＲＡＭÈＴＲＥＳ · texte ")).containsExactly(entry)
        assertThat(index.find("text-zoom")).containsExactly(entry)
    }

    @Test
    fun `browser export and media searches respect the available cards and controls`() {
        Strings.setLanguage(AppLanguage.ENGLISH)
        val web = editorSettingsCatalog(AppType.WEB, hasAudioMixing = true)
        val image = editorSettingsCatalog(AppType.IMAGE, hasAudioMixing = false)

        assertThat(web.map { it.card }.distinct()).containsExactlyElementsIn(EditorConfigCard.entries).inOrder()
        assertThat(image.map { it.card }.distinct()).doesNotContain(EditorConfigCard.PWA)
        assertThat(image.map { it.title }).containsNoneOf(Strings.labelUrl, Strings.resumeLastPageOnLaunchTitle, Strings.audioMixingTitle)
        assertThat(web.map { it.title }).containsAtLeast(Strings.webTextSize, Strings.autoRefreshIntervalLabel, Strings.fwLockPosition)
        assertThat(EditorConfigCard.PWA.listIndex(AppType.WEB, hasError = false)).isEqualTo(1)
        for (external in listOf(false, true)) {
            assertThat(editorCards(AppType.WEB, external)).doesNotContain(EditorConfigCard.WEB_LAUNCH)
            assertThat(EditorConfigCard.WEB_LAUNCH.listIndex(AppType.WEB, false, external)).isEqualTo(0)
        }
        assertThat(EditorConfigCard.APP_BUILD.listIndex(AppType.WEB, hasError = false)).isEqualTo(23)
        assertThat(EditorConfigCard.APP_BUILD.listIndex(AppType.IMAGE, hasError = true)).isEqualTo(21)
    }

    @Test
    fun exportGroupsMatchTheirVisibleControlsInEveryLanguage() {
        for (language in AppLanguage.entries) {
            Strings.setLanguage(language)
            for (mode in listOf("EMBEDDED", "CUSTOM_TABS", "TWA")) {
                val catalog = editorSettingsCatalog(AppType.WEB, true, mode)
                val build = EditorConfigCard.APP_BUILD
                val runtime = EditorConfigCard.RUNTIME_PERMISSIONS
                fun groups(card: EditorConfigCard) = catalog.filter { it.card == card && it.path.size == 2 }.map { it.title }
                assertThat(groups(build)).containsExactly(
                    Strings.apkIdentityBuildSection, Strings.apkBuildOptionsSection, Strings.signingSectionTitle
                ).inOrder()
                val expected = if (mode == "EMBEDDED") listOf(
                    Strings.editorFilesLogs, Strings.networkTrustTitle, Strings.performanceOptimization, Strings.capabilityPermissions
                ) else listOf(Strings.editorFilesLogs)
                assertThat(groups(runtime)).containsExactlyElementsIn(expected).inOrder()
                val legacy = EditorSettingsSearch(catalog).find(Strings.apkExportConfig)
                assertThat(legacy.filter { it.path.size == 1 }.map { it.card }).containsAtLeast(build, runtime)
                assertThat(runtime.listIndex(AppType.WEB, false, mode != "EMBEDDED"))
                    .isEqualTo(build.listIndex(AppType.WEB, false, mode != "EMBEDDED") + 1)
            }
        }
    }

    @Test
    fun `every export permission is searchable by its Android identifier`() {
        Strings.setLanguage(AppLanguage.ENGLISH)
        val index = search()
        ExportPermissionCatalog.entries.forEach { permission ->
            val expected = listOf(
                Strings.editorRuntimePermissions,
                Strings.capabilityPermissions,
                exportPermGroupTitle(permission.group),
                exportPermissionTitle(permission.key)
            )
            assertThat(index.find(permission.manifest).map { it.path }).contains(expected)
        }
    }

    @Test
    fun `a permission row takes priority over a group with the same name`() {
        val reveal = WtaSettingReveal(listOf("Export", "Permissions", "Camera", "Camera"))

        assertThat(reveal.rank("Camera", groupHeader = true)).isEqualTo(2)
        assertThat(reveal.rank("Camera", groupHeader = false)).isEqualTo(3)
    }

    @Test
    fun directoryMatchesVisibleCardsAndIncludesTheMultiSiteUrlField() {
        for (type in AppType.entries) {
            val search = EditorSettingsSearch(editorSettingsCatalog(type, hasAudioMixing = true))
            assertThat(search.directory.map { it.card })
                .containsExactlyElementsIn(EditorConfigCard.entries.filter { it.isVisible(type) }).inOrder()
            val url = search.find(Strings.labelUrl).any { it.card == EditorConfigCard.BASIC_INFO && it.title == Strings.labelUrl }
            assertThat(url).isEqualTo(type == AppType.WEB || type == AppType.MULTI_WEB)
        }
    }

    @Test
    fun notificationOptionsBelongToTheirOwnFeatureSwitch() {
        val sound = search().find(Strings.smartSound).single {
            it.card == EditorConfigCard.NOTIFICATIONS && it.title == Strings.smartSound
        }
        assertThat(sound.card.section).isEqualTo(EditorConfigSection.FEATURES)
        assertThat(sound.path).containsExactly(Strings.notificationConfigTitle, Strings.notificationAlerts, Strings.smartSound).inOrder()
    }

    @Test
    fun launchComparisonHasThreeModesAndLocalizedRowsInEveryLanguage() {
        for (language in AppLanguage.entries) {
            Strings.setLanguage(language)
            val table = parseMarkdownBlocks(webLaunchComparison()).single() as MdBlock.Table
            assertThat(table.header).containsExactly(Strings.launchCompare, Strings.webLaunchEmbedded, "TWA", "Custom Tabs").inOrder()
            assertThat(table.rows).hasSize(7)
            assertThat(table.rows.flatten()).doesNotContain("")
            assertThat(table.rows[3]).containsExactly(Strings.launchSiteCheck, Strings.launchNo, Strings.launchYes, Strings.launchNo).inOrder()
        }
    }

    @Test
    fun browserLaunchUsesWebOnlyControlsAndKeepsVisibleIndices() {
        Strings.setLanguage(AppLanguage.ENGLISH)
        val twa = editorSettingsCatalog(AppType.WEB, true, "TWA")
        val cards = twa.map { it.card }.distinct()
        val launch = twa.first { it.title == Strings.webLaunchMode }
        assertThat(launch.location).isEqualTo(Strings.editorTopBar)
        assertThat(twa.first { it.title == Strings.twaVerify }.location)
            .isEqualTo(Strings.editorTopBar + " › " + Strings.webLaunchMode)
        assertThat(cards).containsExactly(
            EditorConfigCard.BASIC_INFO, EditorConfigCard.WEB_LAUNCH, EditorConfigCard.SPLASH,
            EditorConfigCard.ANNOUNCEMENT, EditorConfigCard.ORIENTATION, EditorConfigCard.ACTIVATION,
            EditorConfigCard.APP_BUILD, EditorConfigCard.RUNTIME_PERMISSIONS
        ).inOrder()
        assertThat(EditorConfigCard.APP_BUILD.listIndex(AppType.WEB, false, true)).isEqualTo(5)
        assertThat(EditorSettingsSearch(twa).find("assetlinks.json").first().title).isEqualTo(Strings.twaVerify)
        assertThat(EditorSettingsSearch(twa).find("SHA-256").map { it.title }).contains(Strings.twaPlayKey)
        assertThat(twa.map { it.title }).doesNotContain(Strings.networkTrustTitle)
        assertThat(editorSettingsCatalog(AppType.WEB, true, "CUSTOM_TABS").map { it.title }).doesNotContain(Strings.twaOrigins)
        assertThat(editorSettingsCatalog(AppType.HTML, true).map { it.title }).doesNotContain(Strings.webLaunchMode)
        assertThat(search().find("TWA").map { it.title }).contains(Strings.webLaunchMode)
    }

    @Test
    fun virtualControllerIsSearchableOnlyForEmbeddedPages() {
        Strings.setLanguage(AppLanguage.ENGLISH)
        assertThat(search().find("gamepad").map { it.title }).contains(Strings.virtualController)
        val entry = search().find(Strings.controllerLayout).first { it.title == Strings.controllerLayout }
        assertThat(entry.path).containsExactly(Strings.virtualController, Strings.controllerLayout).inOrder()
        for (mode in listOf("CUSTOM_TABS", "TWA")) {
            assertThat(editorSettingsCatalog(AppType.WEB, true, mode).map { it.card }).doesNotContain(EditorConfigCard.CONTROLLER)
        }
        assertThat(editorSettingsCatalog(AppType.HTML, true).map { it.card }).contains(EditorConfigCard.CONTROLLER)
    }

    @Test
    fun selectionAndAccentSearchTargetEmbeddedPagesWithoutChangingDefaults() {
        Strings.setLanguage(AppLanguage.ENGLISH)
        val results = search()
        assertThat(results.find("selection handles").map { it.title }).contains(Strings.controlAccent)
        val target = results.find(Strings.selectionBackground).first { it.card == EditorConfigCard.CONTROL_ACCENT && it.title == Strings.selectionBackground }
        assertThat(target.path).containsExactly(Strings.controlAccent, Strings.pageSelectionColor, Strings.selectionBackground).inOrder()
        for (mode in listOf("CUSTOM_TABS", "TWA")) {
            assertThat(editorSettingsCatalog(AppType.WEB, true, mode).map { it.card }).doesNotContain(EditorConfigCard.CONTROL_ACCENT)
        }
        assertThat(editorSettingsCatalog(AppType.HTML, true).map { it.card }).contains(EditorConfigCard.CONTROL_ACCENT)
        assertThat(EditorConfigCard.CONTROL_ACCENT.isVisible(AppType.GALLERY)).isFalse()
    }

    @Test
    fun documentsProviderSearchRevealsNestedOptionsWithoutOfferingRuntimeDataOnWeb() {
        for (language in AppLanguage.entries) {
            Strings.setLanguage(language)
            val index = search()
            val provider = index.find("DocumentsProvider").single { it.title == Strings.documentsProvider }
            assertThat(provider.path).containsExactly(Strings.editorRuntimePermissions, Strings.editorFilesLogs, Strings.documentsProvider).inOrder()
            val option = index.find(Strings.documentsDownloads).single { it.title == Strings.documentsDownloads }
            assertThat(option.path).containsExactly(
                Strings.editorRuntimePermissions, Strings.editorFilesLogs, Strings.documentsProvider, Strings.documentsDownloads
            ).inOrder()
            assertThat(index.find("WTA_DATA_DIR").map { it.title }).doesNotContain(Strings.documentsData)
            val node = EditorSettingsSearch(editorSettingsCatalog(AppType.NODEJS_APP, hasAudioMixing = false))
            assertThat(node.find("WTA_DATA_DIR").map { it.title }).contains(Strings.documentsData)
        }
    }

    private fun search() = EditorSettingsSearch(editorSettingsCatalog(AppType.WEB, hasAudioMixing = true))
}
