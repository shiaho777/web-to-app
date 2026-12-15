package com.webtoapp.core.shell

import android.app.Application
import com.google.common.truth.Truth.assertThat
import com.webtoapp.data.model.NodeJsBuildMode
import com.webtoapp.data.model.PortConflictMode
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class ShellServerRoutingTest {
    @get:Rule val files = TemporaryFolder()

    @Test
    fun onlyNodeBackendModesRequireNativeNode() {
        for (mode in NodeJsBuildMode.entries) {
            val kind = ShellServerKind.resolve("NODEJS_APP", mode.name)
            if (mode == NodeJsBuildMode.STATIC) assertThat(kind).isNull()
            else assertThat(kind).isEqualTo(ShellServerKind.NODE)
        }
        assertThat(ShellServerKind.resolve("nodejs_app", "static")).isNull()
        assertThat(ShellServerKind.resolve("HTML", "SSR")).isNull()
        assertThat(ShellServerKind.resolve("WEB", "SSR")).isNull()
    }

    @Test
    fun eachPackagedBackendUsesItsOwnLauncher() {
        val expected = mapOf(
            "wordpress" to ShellServerKind.WORDPRESS,
            "PHP_APP" to ShellServerKind.PHP,
            "PYTHON_APP" to ShellServerKind.PYTHON,
            "GO_APP" to ShellServerKind.GO
        )
        expected.forEach { (app, kind) -> assertThat(ShellServerKind.resolve(app, "STATIC")).isEqualTo(kind) }
    }

    @Test
    fun nodePortDefaultsPreserveExplicitEnvironmentAndPersistentData() {
        val data = files.newFolder()
        val node = NodeJsShellConfig(port = 8021)
        assertThat(node.runtimeEnvironment(data)).containsExactly("PORT", "8021", "WTA_DATA_DIR", data.absolutePath)
        val overrides = mapOf("PORT" to "8080", "WTA_DATA_DIR" to "/stale", "MODE" to "prod")
        assertThat(node.copy(envVars = overrides).runtimeEnvironment(data))
            .containsExactly("PORT", "8080", "MODE", "prod", "WTA_DATA_DIR", data.absolutePath)
        assertThat(overrides["WTA_DATA_DIR"]).isEqualTo("/stale")
        assertThat(NodeJsShellConfig().runtimeEnvironment(data)).doesNotContainKey("PORT")
    }

    @Test
    fun unknownPortModeKeepsTheExistingDefault() {
        for (mode in PortConflictMode.entries) {
            assertThat(ShellServerLauncher.resolvePortConflictMode(mode.name)).isEqualTo(mode)
        }
        assertThat(ShellServerLauncher.resolvePortConflictMode("legacy")).isEqualTo(PortConflictMode.AUTO_KILL)
        assertThat(ShellServerLauncher.resolvePortConflictMode(null)).isEqualTo(PortConflictMode.AUTO_KILL)
    }

    @Test
    fun previewRequiresARegularFileAndEscapesSpecialCharacters() {
        val dir = files.newFolder("app #1")
        val config = ShellConfig(targetUrl = "sentinel")
        val preview = File(dir, "_preview_.html")
        preview.mkdir()
        assertThat(ShellServerLauncher.previewOrError(dir, config, "missing").error).isEqualTo("missing")
        preview.delete()
        preview.writeText("preview")
        val result = ShellServerLauncher.previewOrError(dir, config, "missing")
        assertThat(result.error).isNull()
        assertThat(android.net.Uri.parse(result.resolvedUrl).path).isEqualTo(preview.absolutePath)
    }

    @Test
    fun cancellationInProgressCallbackPreventsServerStartup() = runBlocking {
        var started = false
        var stopped = false
        val outcome = runCatching {
            ShellServerLauncher.launchOwnedRuntime(onStarting = { throw CancellationException("dismissed") }) {
                register { stopped = true }
                started = true
                ShellServerLauncher.LaunchResult("ready", this)
            }
        }
        assertThat(outcome.exceptionOrNull()).isInstanceOf(CancellationException::class.java)
        assertThat(started).isFalse()
        assertThat(stopped).isFalse()
    }
}
