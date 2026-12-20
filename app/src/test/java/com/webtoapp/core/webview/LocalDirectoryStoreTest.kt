package com.webtoapp.core.webview

import android.content.Context
import android.util.Base64
import androidx.documentfile.provider.DocumentFile
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.json.JSONObject
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.RandomAccessFile

@RunWith(RobolectricTestRunner::class)
class LocalDirectoryStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `relative paths reject escape and accept nested names`() {
        assertThat(parseDirectoryPath("")).isEmpty()
        assertThat(parseDirectoryPath("/fonts/")).containsExactly("fonts").inOrder()
        assertThat(parseDirectoryPath("fonts/../secret")).isNull()
        assertThat(parseDirectoryPath("..")).isNull()
        assertThat(parseDirectoryPath("fonts/../../etc/passwd")).isNull()
        assertThat(parseDirectoryPath("a\u0000b")).isNull()
        assertThat(parseDirectoryPath("fonts/My Font.ttf")).containsExactly("fonts", "My Font.ttf").inOrder()
    }

    @Test
    fun `list read write and delete stay inside the granted folder`() {
        val parent = folder.newFolder("parent")
        val rootDir = File(parent, "granted").apply { mkdirs() }
        File(parent, "secret.txt").writeText("secret")
        val store = storeFor(rootDir)

        val written = JSONObject(store.write("fonts/Demo.ttf", base64("hello"), append = false))
        assertThat(written.getBoolean("ok")).isTrue()
        assertThat(File(rootDir, "fonts/Demo.ttf").readText()).isEqualTo("hello")

        val appended = JSONObject(store.write("fonts/Demo.ttf", base64("-more"), append = true))
        assertThat(appended.getBoolean("ok")).isTrue()
        assertThat(File(rootDir, "fonts/Demo.ttf").readText()).isEqualTo("hello-more")

        val replaced = JSONObject(store.write("fonts/Demo.ttf", base64("new"), append = false))
        assertThat(replaced.getBoolean("ok")).isTrue()
        assertThat(File(rootDir, "fonts/Demo.ttf").readText()).isEqualTo("new")
        store.write("fonts/Demo.ttf", base64("hello-more"), append = false)

        val listed = JSONObject(store.list("fonts"))
        assertThat(listed.getBoolean("ok")).isTrue()
        assertThat(listed.getJSONArray("entries").getJSONObject(0).getString("name")).isEqualTo("Demo.ttf")

        val read = JSONObject(store.read("fonts/Demo.ttf", 6, 3))
        assertThat(read.getBoolean("ok")).isTrue()
        assertThat(String(Base64.decode(read.getString("data"), Base64.DEFAULT))).isEqualTo("mor")
        assertThat(read.getBoolean("eof")).isFalse()

        val escaped = JSONObject(store.read("../secret.txt", 0, 16))
        assertThat(escaped.getBoolean("ok")).isFalse()
        assertThat(escaped.getString("error")).isEqualTo("BAD_PATH")
        assertThat(File(parent, "secret.txt").readText()).isEqualTo("secret")

        val removed = JSONObject(store.delete("fonts/Demo.ttf"))
        assertThat(removed.getBoolean("ok")).isTrue()
        assertThat(File(rootDir, "fonts/Demo.ttf").exists()).isFalse()

        val rootDelete = JSONObject(store.delete(""))
        assertThat(rootDelete.getString("error")).isEqualTo("BAD_PATH")
        assertThat(rootDir.exists()).isTrue()
    }

    @Test
    fun `read only grant refuses writes`() {
        val rootDir = folder.newFolder("readonly")
        val store = LocalDirectoryStore(
            context = context,
            grantKey = "read-only",
            rootOverride = { DocumentFile.fromFile(rootDir) },
            writableOverride = false
        )
        val result = JSONObject(store.write("note.txt", base64("x"), append = false))
        assertThat(result.getString("error")).isEqualTo("READ_ONLY")
        assertThat(File(rootDir, "note.txt").exists()).isFalse()
    }

    @Test
    fun `missing grant reports not granted`() {
        val store = LocalDirectoryStore(context, "missing-${System.nanoTime()}")
        val info = JSONObject(store.info())
        assertThat(info.getBoolean("ok")).isTrue()
        assertThat(info.getBoolean("granted")).isFalse()
        assertThat(JSONObject(store.list("")).getString("error")).isEqualTo("NO_GRANT")
    }

    @Test
    fun `stream opens distinguish invalid paths folders and missing grants`() {
        val granted = folder.newFolder("stream-errors")
        File(granted, "audio").mkdir()
        val store = storeFor(granted)
        for ((path, code) in listOf("../song.wav" to "BAD_PATH", "unknown.wav" to "NOT_FOUND", "audio" to "NOT_A_FILE")) {
            val error = assertThrows(LocalDirectoryStore.StreamFileException::class.java) { store.streamFile(path) }
            assertThat(error.code).isEqualTo(code)
        }
        val missing = LocalDirectoryStore(context, "ungranted-${System.nanoTime()}")
        val error = assertThrows(LocalDirectoryStore.StreamFileException::class.java) { missing.streamFile("song.wav") }
        assertThat(error.code).isEqualTo("NO_GRANT")
    }

    @Test
    fun `large offsets read the requested bytes and release invalidates open urls`() {
        val granted = folder.newFolder("large")
        val file = File(granted, "audio.wav")
        val offset = 128L * 1024 * 1024
        RandomAccessFile(file, "rw").use {
            it.seek(offset)
            it.write(byteArrayOf(9, 8, 7))
        }
        val store = storeFor(granted)
        val slice = JSONObject(store.read("audio.wav", offset, 3))
        assertThat(Base64.decode(slice.getString("data"), Base64.DEFAULT)).isEqualTo(byteArrayOf(9, 8, 7))
        assertThat(slice.getBoolean("eof")).isTrue()
        val opened = store.streamFile("audio.wav")
        assertThat(opened.size).isEqualTo(offset + 3)
        assertThat(opened.open(offset + 1)?.use { it.read() }).isEqualTo(8)
        store.release()
        assertThat(opened.open(offset)).isNull()
    }

    @Test
    fun handlesCreateAndReplaceFilesOnlyInTheirOriginalTree() {
        val root = folder.newFolder("handles")
        val store = storeFor(root)
        val id = JSONObject(store.info()).getString("grantId")
        assertThat(JSONObject(storeFor(root).info()).getString("grantId")).isEqualTo(id)
        fun entry(path: String, directory: Boolean = false, create: Boolean = true) =
            JSONObject(store.entry(id, path, directory, create))
        assertThat(entry("missing", create = false).getString("error")).isEqualTo("NOT_FOUND")
        assertThat(entry("../escape").getString("error")).isEqualTo("BAD_PATH")
        assertThat(entry("/absolute").getString("error")).isEqualTo("BAD_PATH")
        assertThat(entry("backup", true).getBoolean("ok")).isTrue()
        assertThat(entry("backup").getString("error")).isEqualTo("TYPE_MISMATCH")
        val path = "backup/data.json"
        assertThat(entry(path).getBoolean("ok")).isTrue()
        val file = File(root, path)
        assertThat(file.isFile).isTrue()
        fun write(text: String, append: Boolean = false) =
            JSONObject(store.writeHandleChunk(id, path, base64(text), append))
        assertThat(write("existing").getBoolean("ok")).isTrue()
        assertThat(entry(path).getBoolean("ok")).isTrue()
        assertThat(file.readText()).isEqualTo("existing")
        assertThat(write("a").getBoolean("ok")).isTrue()
        assertThat(write("b", true).getBoolean("ok")).isTrue()
        assertThat(file.readText()).isEqualTo("ab")
        assertThat(write("").getBoolean("ok")).isTrue()
        assertThat(file.length()).isEqualTo(0L)
        assertThat(JSONObject(store.writeHandleChunk("other", path, base64("x"), false)).getString("error"))
            .isEqualTo("NO_GRANT")
        assertThat(file.length()).isEqualTo(0L)
        assertThat(JSONObject(store.entry("other", "unexpected", false, true)).getString("error")).isEqualTo("NO_GRANT")
        assertThat(File(root, "unexpected").exists()).isFalse()
    }

    @Test
    fun readOnlyHandlesCannotCreateOrTruncate() {
        val root = folder.newFolder("readonly-handles")
        val file = File(root, "backup.json").apply { writeText("original") }
        val store = LocalDirectoryStore(context, "ro", { DocumentFile.fromFile(root) }, false)
        val id = JSONObject(store.info()).getString("grantId")
        assertThat(JSONObject(store.entry(id, file.name, false, false)).getBoolean("ok")).isTrue()
        assertThat(JSONObject(store.entry(id, "under", true, true)).getString("error")).isEqualTo("READ_ONLY")
        assertThat(JSONObject(store.writeHandleChunk(id, file.name, "", false)).getString("error")).isEqualTo("READ_ONLY")
        assertThat(file.readText()).isEqualTo("original")
    }

    private fun storeFor(root: File): LocalDirectoryStore {
        return LocalDirectoryStore(
            context = context,
            grantKey = "test-${root.name}",
            rootOverride = { DocumentFile.fromFile(root) },
            writableOverride = true
        )
    }

    private fun base64(text: String): String =
        Base64.encodeToString(text.toByteArray(), Base64.NO_WRAP)
}
