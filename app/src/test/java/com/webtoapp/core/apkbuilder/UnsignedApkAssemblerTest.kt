package com.webtoapp.core.apkbuilder

import com.google.common.truth.Truth.assertThat
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UnsignedApkAssemblerTest {
    @get:Rule val folder = TemporaryFolder()

    private val template by lazy { folder.newFile("template.apk").apply { writeText("template") } }
    private val cache by lazy { folder.newFile("cache.apk").apply { writeText("cached") } }
    private val output by lazy { File(folder.root, "output.apk") }

    private fun plan(mode: IncrementalBuildMode) =
        IncrementalPlan(mode, cache, "identity", "content", "template", "test")

    @Test
    fun `reuse copies without modifying either the cache or template`(): Unit = runBlocking {
        val request = plan(IncrementalBuildMode.REUSE_UNSIGNED)
        val actual = assembleUnsignedApk(request, template, output, { throw it }) { _, _ ->
            error("Reuse must not run a modification")
        }
        assertThat(actual).isEqualTo(request)
        assertThat(output.readText()).isEqualTo("cached")
        assertThat(cache.readText()).isEqualTo("cached")
        assertThat(template.readText()).isEqualTo("template")
    }

    @Test
    fun `overlay failure retries from the template after discarding the partial output`(): Unit = runBlocking {
        val request = plan(IncrementalBuildMode.CONTENT_OVERLAY)
        val attempts = mutableListOf<Pair<File, ModifyApkMode>>()
        val failure = IOException("broken cache")
        val errors = mutableListOf<Exception>()
        val actual = assembleUnsignedApk(request, template, output, { errors += it }) { source, mode ->
            attempts += source to mode
            assertThat(output.exists()).isFalse()
            output.writeText(source.readText())
            if (mode == ModifyApkMode.CONTENT_OVERLAY) throw failure
        }

        assertThat(attempts).containsExactly(cache to ModifyApkMode.CONTENT_OVERLAY, template to ModifyApkMode.FULL).inOrder()
        assertThat(errors).containsExactly(failure)
        assertThat(output.readText()).isEqualTo("template")
        assertThat(actual).isEqualTo(request.copy(mode = IncrementalBuildMode.FULL, cachedUnsigned = null, reason = "fallbackFull:test"))
    }

    @Test
    fun `cache eviction after planning rebuilds from the template`(): Unit = runBlocking {
        val request = plan(IncrementalBuildMode.REUSE_UNSIGNED)
        assertThat(cache.delete()).isTrue()
        val actual = assembleUnsignedApk(request, template, output, { assertThat(it).isInstanceOf(IOException::class.java) }) { source, mode ->
            assertThat(source).isEqualTo(template)
            assertThat(mode).isEqualTo(ModifyApkMode.FULL)
            source.copyTo(output)
        }
        assertThat(output.readText()).isEqualTo("template")
        assertThat(actual.mode).isEqualTo(IncrementalBuildMode.FULL)
        assertThat(actual.cachedUnsigned).isNull()
    }

    @Test
    fun `cancellation never restarts a full build`(): Unit = runBlocking {
        val cancelled = CancellationException("cancelled")
        val attempts = mutableListOf<ModifyApkMode>()
        val result = runCatching {
            assembleUnsignedApk(plan(IncrementalBuildMode.CONTENT_OVERLAY), template, output, { error("Unexpected fallback") }) { _, mode ->
                attempts += mode
                throw cancelled
            }
        }
        assertThat(result.exceptionOrNull()).isSameInstanceAs(cancelled)
        assertThat(attempts).containsExactly(ModifyApkMode.CONTENT_OVERLAY)
    }

    @Test
    fun `full builds only read the template and propagate failures`(): Unit = runBlocking {
        val failure = IOException("write failed")
        val result = runCatching {
            assembleUnsignedApk(plan(IncrementalBuildMode.FULL), template, output, { error("Unexpected fallback") }) { source, mode ->
                assertThat(mode).isEqualTo(ModifyApkMode.FULL)
                assertThat(source).isEqualTo(template)
                throw failure
            }
        }
        assertThat(result.exceptionOrNull()).isSameInstanceAs(failure)
    }
}
