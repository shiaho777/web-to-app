package com.webtoapp.util

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayInputStream
import java.io.EOFException
import org.junit.Test
import org.junit.Assert.assertThrows
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class DownloadArtifactTest {

    @Test
    fun `response filenames preserve literal plus signs and exclude trailing parameters`() {
        val disposition = "attachment; filename*=UTF-8''Q1+Q2%20report.tar.gz; size=42"
        assertThat(DownloadHelper.parseFileName("https://example.org/job", disposition, "application/octet-stream"))
            .isEqualTo("Q1+Q2 report.tar.gz")
    }

    @Test
    fun `APK MIME survives a storage provider renaming a duplicate download`() {
        val mime = DownloadArtifact.resolvedMimeType("update.apk", "application/octet-stream")
        assertThat(DownloadArtifact.isApk("update.apk (1)", mime)).isTrue()
        assertThat(DownloadArtifact.resolvedMimeType("notes.pdf", "application/pdf")).isEqualTo("application/pdf")
    }
    @Test
    fun `a document without a display name retains its URI and requested name`() {
        val uri = DocumentsContract.buildDocumentUri("unnamed.test.documents", "download:42")
        val provider = object : ContentProvider() {
            override fun onCreate(): Boolean = true

            override fun query(
                uri: Uri,
                projection: Array<out String>?,
                selection: String?,
                selectionArgs: Array<out String>?,
                sortOrder: String?
            ): Cursor = MatrixCursor(arrayOf(OpenableColumns.SIZE)).apply { addRow(arrayOf(42L)) }

            override fun getType(uri: Uri): String = "application/pdf"
            override fun insert(uri: Uri, values: ContentValues?): Uri? = null
            override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
            override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
        }
        ShadowContentResolver.registerProviderInternal(uri.authority, provider)

        val saved = DownloadArtifact.fromUri(ApplicationProvider.getApplicationContext(), uri, "requested.pdf")

        assertThat(saved.name).isEqualTo("requested.pdf")
        assertThat(saved.path).isEqualTo(uri.toString())
        assertThat(saved.uri).isEqualTo(uri)
    }

    @Test
    fun `filesystem downloads retain their resolved name and path`() {
        val file = java.io.File(ApplicationProvider.getApplicationContext<Application>().filesDir, "report (2).pdf")

        val saved = DownloadArtifact.fromFile(file)

        assertThat(saved.name).isEqualTo("report (2).pdf")
        assertThat(saved.path).isEqualTo(file.absolutePath)
        assertThat(saved.uri).isNull()
    }

    @Test
    fun `file URI display names decode spaces and non ASCII characters`() {
        val file = java.io.File("/storage/emulated/0/Download/报告 (2).pdf")

        assertThat(DownloadArtifact.displayName(ApplicationProvider.getApplicationContext(), Uri.fromFile(file)))
            .isEqualTo("报告 (2).pdf")
    }

    @Test
    fun `APK detection recognizes names and response MIME types`() {
        assertThat(DownloadArtifact.isApk("example.APK", "application/octet-stream")).isTrue()
        assertThat(DownloadArtifact.isApk("build", "application/vnd.android.package-archive; charset=utf-8")).isTrue()
        assertThat(DownloadArtifact.isApk("empty.txt", "text/plain")).isFalse()
    }

    @Test
    fun `an empty APK produces a failure before copying`() {
        val error = assertThrows(EOFException::class.java) {
            DownloadArtifact.requireContent(ByteArrayInputStream(byteArrayOf()), "Empty APK")
        }
        assertThat(error).hasMessageThat().isEqualTo("Empty APK")
    }

    @Test
    fun `checking the first byte preserves the payload`() {
        val bytes = byteArrayOf(0x50, 0x4b, 0x03, 0x04)
        val stream = DownloadArtifact.requireContent(ByteArrayInputStream(bytes), "Empty APK")
        assertThat(stream.readBytes()).isEqualTo(bytes)
    }
}
