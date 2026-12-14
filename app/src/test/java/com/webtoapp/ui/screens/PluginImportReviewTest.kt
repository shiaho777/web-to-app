package com.webtoapp.ui.screens

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.plugin.PluginImporter
import com.webtoapp.core.plugin.PluginKind
import com.webtoapp.core.plugin.PluginStore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PluginImportReviewTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun archive(name: String, entries: Map<String, String>): Uri {
        val file = File(context.cacheDir, name)
        ZipOutputStream(file.outputStream()).use { zip ->
            for ((path, body) in entries) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(body.toByteArray())
                zip.closeEntry()
            }
        }
        return Uri.fromFile(file)
    }

    @Test
    fun previewFindsPanelEvenBeforeManifestWithoutInstalling() {
        val source = archive("notes.hcj", mapOf(
            "notes/panel.html" to "<p>Notes</p>",
            "notes/plugin.json" to """{"id":"preview-notes","name":"Notes"}"""
        ))
        val review = PluginImportReview.prepare(context, source, PluginImporter(context))
        assertThat(review.plugin.hasPanel).isTrue()
        assertThat(review.plugin.id).isEqualTo("preview-notes")
        review.discard()
        assertThat(context.filesDir.resolve(PluginStore.PLUGINS_DIR).resolve("preview-notes").exists()).isFalse()
    }

    @Test
    fun scriptPreviewAcceptsPlainJavaScript() {
        val file = File(context.cacheDir, "example.js").apply { writeText("void 0") }
        val review = PluginImportReview.prepare(context, Uri.fromFile(file), PluginImporter(context))
        assertThat(review.plugin.kind).isEqualTo(PluginKind.USERSCRIPT)
        assertThat(review.plugin.name).isEqualTo("example")
        review.discard()
    }

    @Test
    fun cancelledChromePreviewDiscardsStagedFiles() {
        val uri = archive("demo.zip", mapOf(
            "manifest.json" to """{"manifest_version":3,"name":"Demo","version":"1.0","content_scripts":[{"matches":["https://example.org/*"],"js":["demo.js"]}]}""",
            "demo.js" to "void 0"
        ))
        val review = PluginImportReview.prepare(context, uri, PluginImporter(context))
        assertThat(review.plugin.kind).isEqualTo(PluginKind.CHROME_EXTENSION)
        val staging = context.cacheDir.resolve("tmp_" + review.plugin.chromeExtId)
        assertThat(staging.isDirectory).isTrue()
        review.discard()
        assertThat(staging.exists()).isFalse()
    }
}
