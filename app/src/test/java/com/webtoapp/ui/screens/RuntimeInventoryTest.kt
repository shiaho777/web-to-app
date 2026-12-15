package com.webtoapp.ui.screens

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.wordpress.WordPressDependencyManager
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class RuntimeInventoryTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val root get() = WordPressDependencyManager.getDepsDir(context)

    private fun write(path: String, text: String = "data"): File = File(root, path).apply {
        parentFile!!.mkdirs()
        writeText(text)
    }

    @Test
    fun componentRemovalPreservesOtherDependenciesAndProjects() = runBlocking {
        val php = write("php/arm64-v8a/bin/php")
        val core = write("wordpress/wp-includes/version.php")
        val plugin = write("sqlite-database-integration/load.php")
        val project = File(WordPressDependencyManager.getWordPressProjectsDir(context), "example").apply { mkdirs() }
        val inventory = readRuntimeInventory(context)
        assertThat(inventory.items.single { it.kind == RuntimeKind.SQLITE }.bytes).isEqualTo(plugin.length())
        assertThat(inventory.wordpress).doesNotContain(RuntimeKind.SQLITE)
        RuntimeKind.SQLITE.apply(context, RuntimeOperation.REMOVE)
        assertThat(plugin.exists()).isFalse()
        assertThat(core.exists()).isTrue()
        assertThat(php.exists()).isTrue()
        assertThat(project.exists()).isTrue()
    }

    @Test
    fun clearingPartialDownloadLeavesInstalledComponentAndOtherTransfersIntact() = runBlocking {
        val plugin = write("sqlite-database-integration/load.php")
        val partial = write(WordPressDependencyManager.Component.SQLITE.archive + ".tmp")
        val other = write(WordPressDependencyManager.Component.CORE.archive + ".tmp")
        val item = readRuntimeInventory(context).items.single { it.kind == RuntimeKind.SQLITE }
        assertThat(item.partial).isEqualTo(partial.length())
        assertThat(item.bytes).isEqualTo(partial.length() + plugin.length())
        RuntimeKind.SQLITE.apply(context, RuntimeOperation.DISCARD)
        assertThat(partial.exists()).isFalse()
        assertThat(other.exists()).isTrue()
        assertThat(plugin.exists()).isTrue()
    }

    @Test
    fun failedOrCancelledReinstallRestoresPreviousVersion() = runBlocking {
        val path = "sqlite-database-integration/load.php"
        val plugin = write(path, "old")
        val kind = RuntimeKind.SQLITE
        assertThat(kind.replace(context) { write(path, "incomplete"); false }).isFalse()
        assertThat(plugin.readText()).isEqualTo("old")
        val error = runCatching { kind.replace(context) { throw CancellationException() } }.exceptionOrNull()
        assertThat(error).isInstanceOf(CancellationException::class.java)
        assertThat(plugin.readText()).isEqualTo("old")
        assertThat(kind.replace(context) { write(path, "new"); true }).isTrue()
        assertThat(plugin.readText()).isEqualTo("new")
    }

    @Test
    fun interruptedReplacementIsRecoveredOnNextRead() = runBlocking {
        write(".sqlite-database-integration.previous/load.php", "old")
        val plugin = write("sqlite-database-integration/load.php", "incomplete")
        readRuntimeInventory(context)
        assertThat(plugin.readText()).isEqualTo("old")
    }
}
