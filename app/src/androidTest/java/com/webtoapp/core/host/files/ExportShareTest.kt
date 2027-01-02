package com.webtoapp.core.host.files

import android.content.Intent
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.webtoapp.core.lightentry.EntryIdentity
import com.webtoapp.core.lightentry.EntryOutput
import java.io.File
import java.io.FileNotFoundException
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExportShareTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext
    private val resolver = app.contentResolver

    private fun verify(uri: Uri, name: String, file: File) {
        assertEquals(name, uri.lastPathSegment)
        val projection = arrayOf(OpenableColumns.SIZE, OpenableColumns.DISPLAY_NAME)
        requireNotNull(resolver.query(uri, projection, null, null, null)).use {
            assertTrue(it.moveToFirst())
            assertEquals(file.length(), it.getLong(0))
            assertEquals(name, it.getString(1))
        }
        assertArrayEquals(file.readBytes(), resolver.openInputStream(uri)!!.use { it.readBytes() })
        assertThrows(FileNotFoundException::class.java) { resolver.openFileDescriptor(uri, "rw")?.close() }
    }

    @Test fun repeatedApksUseDistinctReadOnlyGrantsAndPublicNames() {
        val files = listOf(app.filesDir, requireNotNull(app.getExternalFilesDir(null))).mapIndexed { index, root ->
            val folder = File(root, "built_apks").apply { mkdirs() }
            File(folder, "示例_v1.0.0_${UUID.randomUUID()}.APK").apply { writeText("export-$index") }
        }
        try {
            val intent = app.exportShareIntent(files)
            assertEquals(Intent.ACTION_SEND_MULTIPLE, intent.action)
            assertEquals("application/vnd.android.package-archive", intent.type)
            assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, intent.flags)
            val clips = requireNotNull(intent.clipData)
            assertEquals("示例_v1.0.0.apk", clips.description.label.toString())
            val streams = requireNotNull(intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM))
            assertEquals(2, streams.distinct().size)
            for ((index, uri) in streams.withIndex()) {
                assertEquals(uri, clips.getItemAt(index).uri)
                assertEquals(intent.type, resolver.getType(uri))
                verify(uri, if (index == 0) "示例_v1.0.0.apk" else "示例_v1.0.0 (1).apk", files[index])
                app.grantUriPermission("com.android.shell", uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                try {
                    val read = instrumentation.uiAutomation.executeShellCommand("content read --uri $uri")
                    val bytes = ParcelFileDescriptor.AutoCloseInputStream(read).use { it.readBytes() }
                    assertArrayEquals(files[index].readBytes(), bytes)
                } finally {
                    app.revokeUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
        } finally {
            files.forEach { it.delete() }
        }
    }

    @Test fun oldLaunchersAndDesktopArchivesCanBeSharedWithoutRenaming() {
        val work = EntryOutput.createWorkspace(app.cacheDir)
        val launcher = File(work, "旧项目_${EntryIdentity.newId()}.apk").apply { writeText("entry") }
        val personal = File(app.filesDir, "file_library").apply { mkdirs() }
        val desktop = File(personal, "Demo-2.0.0-Linux-x64-${EntryIdentity.newId().take(8)}.tar.gz").apply { writeText("archive") }
        try {
            for ((file, name) in listOf(launcher to "旧项目.apk", desktop to "Demo-2.0.0-Linux-x64.tar.gz")) {
                val intent = app.exportShareIntent(listOf(file))
                assertEquals(Intent.ACTION_SEND, intent.action)
                val stream = requireNotNull(intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
                verify(stream, name, file)
                assertEquals(stream, intent.clipData!!.getItemAt(0).uri)
            }
        } finally {
            work.deleteRecursively()
            desktop.delete()
        }
    }
}
