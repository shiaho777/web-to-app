package com.webtoapp.core.host.files

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Intent
import android.content.pm.ProviderInfo
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.webtoapp.ui.screens.files.openLibraryDirectory
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileNotFoundException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class FileLibraryDocumentsProviderTest {
    @Test fun eachFolderHandoffOpensTheRequestedDirectoryWithReadOnlyTreeAccess() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val id = "internal/file_library/sub"
        activity.openLibraryDirectory(id)
        val intent = shadowOf(activity).nextStartedActivity
        val uri = requireNotNull(intent.data)
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals(Document.MIME_TYPE_DIR, intent.type)
        assertEquals(id, DocumentsContract.getDocumentId(uri))
        assertEquals(id, DocumentsContract.getTreeDocumentId(intent.clipData!!.getItemAt(0).uri))
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertTrue(intent.flags and Intent.FLAG_GRANT_PREFIX_URI_PERMISSION != 0)
        assertEquals(0, intent.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_DOCUMENT != 0)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_MULTIPLE_TASK != 0)
    }

    @Test fun externalClientsReadTheOriginalButCannotWriteOrLeaveTheirTree() {
        val app: Application = RuntimeEnvironment.getApplication()
        val provider = FileLibraryDocumentsProvider()
        provider.attachInfo(app, ProviderInfo().apply {
            authority = FileLibraryDocumentsProvider.authority(app)
            exported = true
            grantUriPermissions = true
            readPermission = Manifest.permission.MANAGE_DOCUMENTS
            writePermission = Manifest.permission.MANAGE_DOCUMENTS
        })
        val parent = File(app.filesDir, "file_library/folder").apply { mkdirs() }
        val file = File(parent, "note.log").apply { writeText("device log") }
        val id = "internal/file_library/folder/note.log"
        val columns = arrayOf(Document.COLUMN_FLAGS, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE)
        provider.queryDocument(id, columns).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertArrayEquals(columns, cursor.columnNames)
            assertEquals(0, cursor.getInt(0))
            assertEquals(file.name, cursor.getString(1))
            assertEquals("text/plain", cursor.getString(2))
            assertEquals(file.length(), cursor.getLong(3))
        }
        ParcelFileDescriptor.AutoCloseInputStream(provider.openDocument(id, "r", null)).use {
            assertEquals("device log", it.bufferedReader().readText())
        }
        for (mode in listOf("rw", "w", "wt", "wa", "rwt")) {
            assertThrows(FileNotFoundException::class.java) { provider.openDocument(id, mode, null) }
        }
        val subtree = "internal/file_library/folder"
        assertTrue(provider.isChildDocument(subtree, id))
        assertEquals(listOf(subtree, id), provider.findDocumentPath(subtree, id).path)
        assertThrows(FileNotFoundException::class.java) { provider.findDocumentPath("area/APK", id) }
        assertEquals("device log", file.readText())
    }
}
