package com.webtoapp.core.linux

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.frontend.PackageManager
import com.webtoapp.core.nodejs.NodeDependencyManager
import kotlinx.coroutines.runBlocking
import java.io.File
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class LinuxEnvironmentManagerTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        LinuxEnvironmentManager.resetForTests()
        LocalBuildEnvironment.getRootDir(context).deleteRecursively()
        NodeDependencyManager.getDepsDir(context).deleteRecursively()
    }

    @After
    fun tearDown() {
        LinuxEnvironmentManager.resetForTests()
        LocalBuildEnvironment.getRootDir(context).deleteRecursively()
        NodeDependencyManager.getDepsDir(context).deleteRecursively()
    }

    @Test
    fun `environment info reports installed when node launcher and npm cli exist`() {
        prepareNodeRuntime()
        LocalBuildEnvironment.getLauncherPath(context).apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(64))
            setExecutable(true)
        }
        LocalBuildEnvironment.getNpmCliPath(context).apply {
            parentFile?.mkdirs()
            writeText("console.log('npm')")
        }

        val info = kotlinx.coroutines.runBlocking {
            LinuxEnvironmentManager.getInstance(context).getEnvironmentInfo()
        }

        assertThat(info.nodeReady).isTrue()
        assertThat(info.npmReady).isTrue()
        assertThat(info.isInstalled).isTrue()
    }

    @Test
    fun `environment info reports node ready but npm missing`() {
        prepareNodeRuntime()
        LocalBuildEnvironment.getLauncherPath(context).apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(64))
            setExecutable(true)
        }

        val info = kotlinx.coroutines.runBlocking {
            LinuxEnvironmentManager.getInstance(context).getEnvironmentInfo()
        }

        assertThat(info.nodeReady).isTrue()
        assertThat(info.npmReady).isFalse()
        assertThat(info.isInstalled).isFalse()
    }

    @Test
    fun `npm builds leave unrelated package managers uninstalled`() = runBlocking {
        prepareNodeRuntime()
        LocalBuildEnvironment.getLauncherPath(context).apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(64))
            setExecutable(true)
        }
        LocalBuildEnvironment.getNpmCliPath(context).apply {
            parentFile?.mkdirs()
            writeText("console.log('npm')")
        }
        LocalBuildEnvironment.prepareNodeTools(context, PackageManager.NPM)
        assertThat(LocalBuildEnvironment.isNpmReady(context)).isTrue()
        assertThat(LocalBuildEnvironment.isPnpmReady(context)).isFalse()
        assertThat(LocalBuildEnvironment.isYarnReady(context)).isFalse()
    }

    @Test
    fun `cache cleanup accounts for all directories without removing tools or project outputs`() = runBlocking {
        val manager = LinuxEnvironmentManager.getInstance(context)
        val tool = File(LocalBuildEnvironment.getToolDir(context), "installed").apply { writeBytes(ByteArray(41)) }
        val project = File(LocalBuildEnvironment.getProjectsRoot(context), "output").apply { writeText("kept") }
        val baseline = manager.getEnvironmentInfo()
        File(LocalBuildEnvironment.getNpmCacheDir(context), "npm").writeBytes(ByteArray(12))
        File(LocalBuildEnvironment.getWorkRoot(context), "work").writeBytes(ByteArray(20))
        File(context.cacheDir, "build_cache/entry").apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(25))
        }
        val snapshot = manager.getEnvironmentInfo()
        assertThat(snapshot.cacheSize - baseline.cacheSize).isEqualTo(57L)
        assertThat(snapshot.storageUsed - baseline.storageUsed).isEqualTo(57L)
        assertThat(manager.clearCache().getOrThrow()).isEqualTo(snapshot.cacheSize)
        assertThat(manager.getEnvironmentInfo().cacheSize).isEqualTo(0L)
        assertThat(tool.length()).isEqualTo(41L)
        assertThat(project.readText()).isEqualTo("kept")
    }

    @Test
    fun `cleanup unlinks working directory links without following them into a project`() = runBlocking {
        val source = File(LocalBuildEnvironment.getProjectsRoot(context), "site").apply { mkdirs() }
        val entry = File(source, "index.html").apply { writeText("kept") }
        val link = File(LocalBuildEnvironment.getWorkRoot(context), "linked-site")
        java.nio.file.Files.createSymbolicLink(link.toPath(), source.toPath())
        LinuxEnvironmentManager.getInstance(context).clearCache().getOrThrow()
        assertThat(entry.readText()).isEqualTo("kept")
        assertThat(link.exists()).isFalse()
    }

    private fun prepareNodeRuntime() {

        val nativeLibDir = File(context.cacheDir, "test-native-lib").apply {
            mkdirs()
        }
        context.applicationInfo.nativeLibraryDir = nativeLibDir.absolutePath
        File(nativeLibDir, NodeDependencyManager.NODE_BINARY_NAME).apply {
            writeBytes(ByteArray(1024))
        }
    }
}
