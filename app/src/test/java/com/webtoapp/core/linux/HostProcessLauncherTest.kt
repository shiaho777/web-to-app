package com.webtoapp.core.linux

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class HostProcessLauncherTest {

    @Test
    fun `unrestricted builds spawn through ProcessBuilder and overlay the env`() {
        val app = RuntimeEnvironment.getApplication()
        app.applicationInfo.targetSdkVersion = 28
        val workdir = File(app.filesDir, "wd").apply { mkdirs() }
        val result = HostProcessLauncher.start(
            app,
            listOf("sh", "-c", "echo marker-\$WTA_TEST_FOO; pwd"),
            mapOf("WTA_TEST_FOO" to "42"),
            workdir
        )
        val out = result.process!!.inputStream.bufferedReader().readText()
        result.process!!.waitFor()
        assertThat(result.error).isNull()
        assertThat(out).contains("marker-42")
        assertThat(out.trim().endsWith(workdir.name)).isTrue()
    }

    @Test
    fun `restricted builds without the static bridge surface the blocked message`() {
        val app = RuntimeEnvironment.getApplication()
        app.applicationInfo.targetSdkVersion = 35
        File(app.applicationInfo.nativeLibraryDir, "libsys_optimizer.so").delete()
        val result = HostProcessLauncher.start(
            app, listOf("sh", "-c", "echo never"), emptyMap(), null, "WordPress (PHP)"
        )
        assertThat(result.process).isNull()
        assertThat(result.error).contains("WordPress (PHP)")
        assertThat(result.error).contains("targetSdk")
    }

    @Test
    fun `restricted builds can run an installed Node launcher with its working directory and environment`() {
        val app = RuntimeEnvironment.getApplication()
        app.applicationInfo.targetSdkVersion = 36
        val nativeDir = File(app.cacheDir, "installed-libs").apply { mkdirs() }
        app.applicationInfo.nativeLibraryDir = nativeDir.absolutePath
        val launcher = File(nativeDir, "libnode_launcher.so").apply {
            writeText("#!/bin/sh\nprintf '%s\\n' \"\$WTA_NODE_LIB\" \"\$1\"\npwd\n")
            setExecutable(true)
        }
        val projectDir = File(app.filesDir, "node-project").apply { mkdirs() }

        val result = HostProcessLauncher.start(
            app,
            listOf(launcher.absolutePath, "--version"),
            mapOf("WTA_NODE_LIB" to "node-runtime"),
            projectDir,
            "Node.js"
        )

        assertThat(result.error).isNull()
        val process = checkNotNull(result.process)
        val output = process.inputStream.bufferedReader().use { it.readLines() }
        assertThat(process.waitFor()).isEqualTo(0)
        assertThat(output).containsExactly("node-runtime", "--version", projectDir.canonicalPath).inOrder()
    }

    @Test
    fun `restricted builds do not directly execute a link from nativeLibraryDir to app data`() {
        val app = RuntimeEnvironment.getApplication()
        app.applicationInfo.targetSdkVersion = 36
        val nativeDir = File(app.cacheDir, "installed-libs").apply { mkdirs() }
        app.applicationInfo.nativeLibraryDir = nativeDir.absolutePath
        val downloaded = File(app.filesDir, "downloaded-elf").apply {
            writeText("#!/bin/sh\nexit 0\n")
            setExecutable(true)
        }
        val link = File(nativeDir, "libdownloaded.so")
        Files.createSymbolicLink(link.toPath(), downloaded.toPath())

        val result = HostProcessLauncher.start(app, listOf(link.absolutePath), emptyMap(), null)

        assertThat(result.process).isNull()
        assertThat(result.error).contains("targetSdk")
    }
}
