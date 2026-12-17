package com.webtoapp.util

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.database.sqlite.SQLiteConstraintException
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import java.io.File
import java.io.IOException
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DownloadPublicationTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val provider = DownloadsProvider(context.cacheDir)
    private val payload = ByteArray(65537) { it.toByte() }
    private var transfers = 0

    @Before
    fun registerProvider() {
        provider.attachInfo(context, ProviderInfo().apply { authority = MediaStore.AUTHORITY })
        ShadowContentResolver.registerProviderInternal(MediaStore.AUTHORITY, provider)
    }

    private fun save() = DownloadArtifact.saveToDownloads(context, "更新.v2.apk", DownloadArtifact.APK_MIME) {
        transfers++
        it.write(payload)
    }

    @Test
    fun `a successful publication keeps the requested name and original row`() {
        val saved = save()

        assertThat(saved.name).isEqualTo("更新.v2.apk")
        assertThat(saved.uri).isEqualTo(provider.uri(1))
        assertThat(provider.deleted).isEmpty()
        assertThat(provider.file(saved.uri!!).readBytes()).isEqualTo(payload)
    }

    @Test
    fun `a moved file survives a publication conflict without reading the network twice`() {
        provider.publishFailures = 1
        val saved = save()

        assertThat(transfers).isEqualTo(1)
        assertThat(provider.names.first()).isEqualTo("更新.v2.apk")
        assertThat(provider.names.last()).matches("更新\\.v2-[a-f0-9]{8}\\.apk")
        assertThat(provider.deleted).containsExactly(provider.uri(1))
        assertThat(saved.uri).isEqualTo(provider.uri(2))
        assertThat(saved.name).isEqualTo(provider.names.last())
        assertThat(provider.file(saved.uri!!).readBytes()).isEqualTo(payload)
    }

    @Test
    fun `an insert conflict retries before consuming the source`() {
        provider.rejectFirstInsert = true
        val saved = save()

        assertThat(transfers).isEqualTo(1)
        assertThat(provider.deleted).isEmpty()
        assertThat(saved.uri).isEqualTo(provider.uri(2))
        assertThat(saved.name).isNotEqualTo("更新.v2.apk")
        assertThat(provider.file(saved.uri!!).readBytes()).isEqualTo(payload)
    }

    @Test
    fun `a second path conflict stops and cleans up both pending rows`() {
        provider.publishFailures = 2
        assertThrows(SQLiteConstraintException::class.java) { save() }
        assertThat(transfers).isEqualTo(1)
        assertThat(provider.names).hasSize(2)
        assertThat(provider.deleted).containsExactly(provider.uri(1), provider.uri(2))
    }

    @Test
    fun `an unrelated constraint is reported without a retry`() {
        provider.publishFailures = 1
        provider.failure = SQLiteConstraintException("UNIQUE constraint failed: files.other")
        val error = assertThrows(SQLiteConstraintException::class.java) { save() }
        assertThat(error).isSameInstanceAs(provider.failure)
        assertThat(provider.names).containsExactly("更新.v2.apk")
        assertThat(provider.deleted).containsExactly(provider.uri(1))
    }

    @Test
    fun `a partial transfer is never published or retried`() {
        assertThrows(IOException::class.java) {
            DownloadArtifact.saveToDownloads(context, "file.pdf", "application/pdf") {
                it.write(1)
                throw IOException("transfer interrupted")
            }
        }
        assertThat(provider.names).containsExactly("file.pdf")
        assertThat(provider.deleted).containsExactly(provider.uri(1))
        assertThat(provider.publications).isEqualTo(0)
    }

    private class DownloadsProvider(private val directory: File) : ContentProvider() {
        val names = mutableListOf<String>()
        val deleted = mutableListOf<Uri>()
        var publications = 0
        var publishFailures = 0
        var rejectFirstInsert = false
        var failure = SQLiteConstraintException("UNIQUE constraint failed: files._data (code 2067 SQLITE_CONSTRAINT_UNIQUE)")

        fun uri(id: Int): Uri = Uri.withAppendedPath(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id.toString())
        fun file(uri: Uri) = File(directory, uri.lastPathSegment!!)

        override fun onCreate() = true
        override fun getType(uri: Uri) = DownloadArtifact.APK_MIME

        override fun insert(uri: Uri, values: ContentValues?): Uri {
            requireNotNull(values)
            assertThat(values.getAsInteger(MediaStore.Downloads.IS_PENDING)).isEqualTo(1)
            names.add(values.getAsString(MediaStore.Downloads.DISPLAY_NAME))
            if (rejectFirstInsert && names.size == 1) throw failure
            return uri(names.size)
        }

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor =
            ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.parseMode(mode))

        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int {
            assertThat(values?.getAsInteger(MediaStore.Downloads.IS_PENDING)).isEqualTo(0)
            if (++publications <= publishFailures) {
                check(file(uri).renameTo(File(directory, "moved-" + uri.lastPathSegment)))
                throw failure
            }
            return 1
        }

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
            deleted.add(uri)
            file(uri).delete()
            return 1
        }

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?
        ): Cursor = MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME)).apply {
            addRow(arrayOf(names[uri.lastPathSegment!!.toInt() - 1]))
        }
    }
}
