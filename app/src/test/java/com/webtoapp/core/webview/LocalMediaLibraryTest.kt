package com.webtoapp.core.webview

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.ProviderInfo
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.documentfile.provider.DocumentFile
import com.google.common.truth.Truth.assertThat
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LocalMediaLibraryTest {
    private val app = RuntimeEnvironment.getApplication()
    private val audio = "android.permission.READ_MEDIA_AUDIO"

    @Test
    fun disabledProjectsHaveNoEndpointAndLegacyAccessStaysWithinSelectedKinds() {
        LocalMediaServer().use { assertThat(it.start(app, emptyList(), null)).isEmpty() }
        app.applicationInfo.targetSdkVersion = 28
        shadowOf(app).grantPermissions("android.permission.READ_EXTERNAL_STORAGE")
        val library = LocalMediaLibrary(app, listOf("audio"), null)
        assertThat(library.access("audio")).isEqualTo("full")
        assertThat(library.access("video")).isEqualTo("disabled")
        assertThat(library.access("images")).isEqualTo("disabled")
    }

    @Test
    fun partialVisualGrantsNeverEnableAudio() {
        app.applicationInfo.targetSdkVersion = 35
        shadowOf(app).denyPermissions(audio, "android.permission.READ_MEDIA_VIDEO", "android.permission.READ_MEDIA_IMAGES")
        shadowOf(app).grantPermissions("android.permission.READ_MEDIA_VISUAL_USER_SELECTED")
        val library = LocalMediaLibrary(app, listOf("audio", "video", "images"), null)
        assertThat(library.access("audio")).isEqualTo("denied")
        assertThat(library.access("video")).isEqualTo("partial")
        assertThat(library.access("images")).isEqualTo("partial")
    }

    @Test
    fun requestsCannotCrossOriginsOrPorts() {
        val local = "http://127.0.0.1:7912"
        assertThat(LocalMediaBridge.allowed(local, "$local/player", local)).isTrue()
        assertThat(LocalMediaBridge.allowed(local, "$local/player", "http://127.0.0.1:7913")).isFalse()
        assertThat(LocalMediaBridge.allowed("https://app.test", "http://app.test", "http://app.test")).isFalse()
        assertThat(LocalMediaBridge.allowed("https://app.test", local, local)).isFalse()
    }

    @Test
    fun folderPagesPinTheGrantAndRejectTraversal() {
        val root = File(app.cacheDir, "picked").apply { mkdirs() }
        for (name in listOf("one.txt", "two.txt")) File(root, name).writeText("contents")
        val store = LocalDirectoryStore(app, "session", { DocumentFile.fromFile(root) }, true)
        val library = LocalMediaLibrary(app, emptyList(), store)
        val page = library.scan("folder", 0, 1)
        val grant = page.getString("grantId")
        assertThat(page.getBoolean("hasMore")).isTrue()
        val second = library.scan("folder", page.getLong("nextAfter"), 1, "", grant)
        assertThat(second.getBoolean("hasMore")).isFalse()
        assertThat(library.scan("folder", 0, 20, "../").getString("error")).isEqualTo("BAD_PATH")
        assertThat(library.scan("folder", 1, 20, "", "stale").getString("error")).isEqualTo("STALE_GRANT")
        val file = library.file("folder", "", "one.txt", grant)
        assertThat(file.open(3)!!.bufferedReader().use { it.readText() }).isEqualTo("tents")
        store.release()
        assertThat(file.open(0)).isNull()
    }

    @Test
    fun authenticatedRuntimeReadsPagedMetadataAndByteRangesAndHonorsRevocation() {
        val provider = TestMedia(File(app.cacheDir, "payload").apply { writeText("0123456789") })
        provider.attachInfo(app, ProviderInfo().apply { authority = "media" })
        ShadowContentResolver.registerProviderInternal("media", provider)
        app.applicationInfo.targetSdkVersion = 35
        shadowOf(app).denyPermissions(audio)
        LocalMediaServer().use { server ->
            val env = server.start(app, listOf("audio"), "missing")
            fun get(path: String, code: Int, auth: Boolean = true, range: String? = null): String {
                val conn = URL(env.getValue("WTA_MEDIA_URL") + path).openConnection() as HttpURLConnection
                try {
                    conn.readTimeout = 4000
                    if (auth) conn.setRequestProperty("Authorization", "Bearer " + env.getValue("WTA_MEDIA_TOKEN"))
                    if (range != null) conn.setRequestProperty("Range", range)
                    assertThat(conn.responseCode).isEqualTo(code)
                    val body = if (code >= 400) conn.errorStream else conn.inputStream
                    return body?.bufferedReader()?.use { it.readText() }.orEmpty()
                } finally {
                    conn.disconnect()
                }
            }
            get("/status", 403, auth = false)
            assertThat(get("/scan/audio", 403)).contains("PERMISSION_DENIED")
            shadowOf(app).grantPermissions(audio)
            val page = JSONObject(get("/scan/audio?limit=1", 200))
            assertThat(page.getBoolean("hasMore")).isTrue()
            assertThat(page.getString("nextAfter")).isEqualTo("7")
            assertThat(page.getJSONArray("entries").getJSONObject(0).getString("artist")).isEqualTo("Test")
            val last = JSONObject(get("/scan/audio?after=7", 200))
            assertThat(last.getBoolean("hasMore")).isFalse()
            assertThat(last.getString("nextAfter")).isEqualTo("8")
            assertThat(get("/file/audio/7", 206, range = "bytes=3-6")).isEqualTo("3456")
            assertThat(get("/scan/folder", 403)).contains("NO_GRANT")
            assertThat(get("/scan/video", 403)).contains("DISABLED")
            get("/file/audio/9", 404)
            get("/file/audio/7", 403, auth = false)
            shadowOf(app).denyPermissions(audio)
            assertThat(get("/file/audio/7", 403)).contains("PERMISSION_DENIED")
        }
    }

    private class TestMedia(private val data: File) : ContentProvider() {
        override fun onCreate() = true
        override fun getType(uri: Uri) = "audio/mpeg"
        override fun query(
            uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?
        ): MatrixCursor {
            val columns = requireNotNull(projection)
            val cursor = MatrixCursor(columns)
            val id = uri.lastPathSegment?.toIntOrNull()
            val after = selectionArgs?.firstOrNull()?.toInt() ?: 0
            for (number in 7..8) {
                if (number <= after || id != null && number != id) continue
                cursor.addRow(columns.map<String, Any?> {
                    when (it) {
                        "_id" -> number
                        "_size" -> data.length()
                        "mime_type" -> getType(uri)
                        "artist" -> "Test"
                        else -> null
                    }
                }.toTypedArray())
            }
            return cursor
        }
        override fun openFile(uri: Uri, mode: String) = ParcelFileDescriptor.open(data, ParcelFileDescriptor.MODE_READ_ONLY)
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    }
}
