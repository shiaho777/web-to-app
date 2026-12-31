package com.webtoapp.ui.screens

import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import java.io.File

class FirstFiveMinutesGateTest {

    private fun source(relative: String): String {
        val candidates = listOf("app/src/main/java/com/webtoapp/$relative", "src/main/java/com/webtoapp/$relative")
        val file = candidates.map(::File).firstOrNull(File::exists)
            ?: error("Could not locate $relative from: $candidates")
        return file.readText()
    }

    @Test
    fun `startup update check stays mounted in navigation and fdroid gated`() {
        val navigation = source("ui/navigation/AppNavigation.kt")
        assertWithMessage("AppNavigation must mount StartupUpdateCheck")
            .that(navigation)
            .contains("com.webtoapp.ui.components.StartupUpdateCheck(")
        val startup = source("ui/components/StartupUpdateCheck.kt")
        assertWithMessage("StartupUpdateCheck must bail out on F-Droid builds")
            .that(startup)
            .contains("if (com.webtoapp.BuildConfig.FDROID) return")
        assertWithMessage("StartupUpdateCheck must honor the skipped version")
            .that(startup)
            .contains("prefs.skippedVersion()")
        assertWithMessage("StartupUpdateCheck must track the last seen version code")
            .that(startup)
            .contains("setLastSeenVersionCode")
    }

    @Test
    fun `onboarding gate sits between language selection and main navigation`() {
        val main = source("ui/MainActivity.kt")
        assertWithMessage("MainActivity must gate onboarding on completion state")
            .that(main)
            .contains("onboardingCompleted == false")
        assertWithMessage("MainActivity must render the onboarding screen")
            .that(main)
            .contains("com.webtoapp.ui.components.OnboardingScreen(")
        assertWithMessage("Finishing onboarding must persist completion")
            .that(main)
            .contains("onboardingPrefs.setCompleted(true)")
    }

    @Test
    fun `startup permissions ask with rationale before launching`() {
        val guide = source("ui/components/HostStartupPermissionGuide.kt")
        assertWithMessage("Permission guidance must present both choices before launching the request")
            .that(guide)
            .contains("WtaAlertDialog(")
        assertWithMessage("The Android request must be a consequence of choosing Continue")
            .that(guide.substringAfter("fun finishGuide").substringBefore("WtaAlertDialog("))
            .contains("if (requestPermission)")
        assertWithMessage("The startup guide directs users to the About permissions section")
            .that(guide)
            .contains("Strings.startupPermissionManageLater")
        assertWithMessage("The unconsumed READ_MEDIA_IMAGES request must stay removed")
            .that(source("core/host/HostPermission.kt"))
            .doesNotContain("Manifest.permission.READ_MEDIA_IMAGES")
    }

    @Test
    fun `startup dialogs wait for the confirmed language and completed tour`() {
        val main = source("ui/MainActivity.kt")
        val content = checkNotNull(Regex("""\bsetContent\s*(?:\([^)]*\)\s*)?\{""").find(main))
        val beforeContent = main.take(content.range.first)
        assertWithMessage("Language selection must be initialized outside the builder theme")
            .that(main.drop(content.range.last + 1).substringBefore("HostAppearanceTheme {"))
            .contains("val hasSelectedLanguage = InitializeLanguage()")
        assertWithMessage("A startup dialog must not interrupt language selection or the tour")
            .that(main)
            .contains("val startupReady = hasSelectedLanguage == true && onboardingCompleted == true")
        assertWithMessage("The permission guide must be gated on startup readiness")
            .that(main)
            .contains("if (startupReady) HostStartupPermissionGuide(onboardingPrefs, messages)")
        assertWithMessage("The permission guide must not run before composition")
            .that(beforeContent)
            .doesNotContain("HostStartupPermissionGuide(")
    }

    @Test
    fun `the floating button is the only create action on empty home`() {
        val home = source("ui/screens/HomeScreen.kt")
        val createButton = home.substringAfter("floatingActionButton = {").substringBefore("\n        },")
        assertWithMessage("The floating Create App button must open the app-type picker")
            .that(createButton)
            .contains("showFabMenu = true")
        assertWithMessage("The floating button must be labeled Create App")
            .that(createButton)
            .contains("Strings.createApp")
        assertWithMessage("The floating button must expose its accessible name")
            .that(createButton)
            .contains("contentDescription = createAppLabel")
        val emptyState = home.substringAfter("fun HomeEmptyState(").substringBefore("\n}\n")
        assertWithMessage("The empty state body must not render an action button")
            .that(emptyState)
            .doesNotContain("Button(")
    }

    @Test
    fun `install entry points preflight unknown sources`() {
        val installer = source("core/apkbuilder/ApkInstaller.kt")
        assertWithMessage("ApkInstaller must expose the unknown-sources preflight")
            .that(installer)
            .contains("fun canInstallFromThisApp")
        assertWithMessage("ApkInstaller must open the unknown-sources settings page")
            .that(installer)
            .contains("ACTION_MANAGE_UNKNOWN_APP_SOURCES")
        listOf(
            "ui/screens/BuildApkScreen.kt",
            "ui/screens/FileManagerScreen.kt",
            "ui/screens/AboutScreen.kt"
        ).forEach { path ->
            assertWithMessage("$path must preflight install permission")
                .that(source(path))
                .contains("canInstallFromThisApp")
        }
    }
}
