package com.webtoapp.ui.screens

import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.apkbuilder.BuildHistoryEntry
import com.webtoapp.core.shell.GodotAndroidRuntime
import com.webtoapp.data.model.ApkExportConfig
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BuildWorkspaceTest {
    @get:Rule val directory = TemporaryFolder()

    @Test
    fun previewUsesEffectiveSdkBounds() {
        val config = ApkExportConfig(minSdk = 31, targetSdk = 36)
        val process = config.buildTargets(requiresProcessExec = true)
        assertThat(process.targetSdk).isEqualTo(28)
        assertThat(process.minSdk).isEqualTo(28)
        val godot = config.copy(engineType = GodotAndroidRuntime.engineType, minSdk = 23)
        assertThat(godot.buildTargets(false).minSdk).isEqualTo(GodotAndroidRuntime.minSdk)
        assertThat(config.buildTargets(false).targetSdk).isEqualTo(36)
    }

    @Test
    fun historyMatchesFilenameVersionOrCodeAndExcludesMissingAndEmptyFiles() {
        val apk = directory.newFile("Guide_v2.3_a5ca82b2-f36c-4fa7-bc52-98be82f8625c.APK").apply { writeText("apk") }
        val entry = BuildHistoryEntry(
            apkFileName = apk.name, apkPath = apk.path, metadataPath = null,
            appName = "Guide", packageName = "org.example.guide",
            versionName = "2.3", versionCode = 514, buildMode = null,
            buildReason = null, durationMs = null, sizeBytes = apk.length(),
            generatedAtMs = 0, apkExists = true
        )
        val existing = BuildHistoryItem(entry)
        val empty = BuildHistoryItem(entry.copy(apkPath = directory.newFile().path))
        val removed = BuildHistoryItem(entry.copy(apkExists = false, apkPath = null))
        val history = listOf(existing, empty, removed)
        assertThat(existing.document?.displayName).isEqualTo("Guide_v2.3.apk")
        assertThat(removed.displayName).isEqualTo("Guide_v2.3.apk")
        assertThat(history.matchingBuilds("Guide_v2.3.apk", false)).containsExactlyElementsIn(history)
        assertThat(history.matchingBuilds("a5ca82b2", true)).containsExactly(existing)
        for (term in listOf(" GUide ", "2.3", "514", "")) {
            assertThat(history.matchingBuilds(term, true)).containsExactly(existing)
        }
        assertThat(history.matchingBuilds(".APK", false)).containsExactlyElementsIn(history).inOrder()
        assertThat(history.matchingBuilds("3.4", false)).isEmpty()
    }

    @Test
    fun reopeningFailurePreservesTheOriginalReport() {
        val session = BuildSession()
        val report = BuildFailureReport("title", "summary", "public") { "local" }
        session.fail(report)
        session.dismissFailure()
        session.showFailure()
        val failure = session.status as BuildStatus.Failed
        assertThat(failure.showDetails).isTrue()
        assertThat(failure.report).isSameInstanceAs(report)
    }
}
