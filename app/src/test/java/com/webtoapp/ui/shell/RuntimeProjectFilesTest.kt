package com.webtoapp.ui.shell

import com.webtoapp.core.shell.RuntimeProjectFiles
import com.webtoapp.core.shell.withRuntimeData
import com.google.common.truth.Truth.assertThat
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RuntimeProjectFilesTest {
    @get:Rule val temp = TemporaryFolder()
    private val site get() = File(temp.root, "service")

    private fun token(content: String) = MessageDigest.getInstance("SHA-256").digest(content.toByteArray()).toHexString()

    private fun File.put(path: String, content: String) {
        val target = File(this, path)
        target.parentFile!!.mkdirs()
        target.writeText(content)
    }

    @Test
    fun sameVersionChangesReplaceCodeWithoutResettingWrites() {
        val app = RuntimeProjectFiles(site)
        assertThat(app.prepare(token("one")) {
            it.put("index.js", "one")
            it.put("removed.js", "obsolete")
            it.put("seed.db", "seed")
            it.put("prefs.json", "{}")
        }).isTrue()
        site.put("records.db", "runtime")
        site.put("uploads/a", "upload")
        site.put("state/custom", "user")
        site.put("seed.db", "changed")
        site.put("prefs.json", "custom")
        app.data.put("private", "stable")
        assertThat(app.prepare(token("one")) { error("unnecessary extract") }).isFalse()
        val restart = RuntimeProjectFiles(site)
        assertThat(restart.prepare(token("two")) {
            it.put("index.js", "two")
            it.put("seed.db", "replacement")
            it.put("prefs.json", "{}")
        }).isTrue()
        assertThat(File(site, "index.js").readText()).isEqualTo("two")
        assertThat(File(site, "removed.js").exists()).isFalse()
        assertThat(File(site, "records.db").readText()).isEqualTo("runtime")
        assertThat(File(site, "seed.db").readText()).isEqualTo("changed")
        assertThat(File(site, "prefs.json").readText()).isEqualTo("custom")
        assertThat(File(site, "uploads/a").readText()).isEqualTo("upload")
        assertThat(File(site, "state/custom").readText()).isEqualTo("user")
        assertThat(File(restart.data, "private").readText()).isEqualTo("stable")
        assertThat(restart.data.startsWith(site)).isFalse()
        assertThat(emptyMap<String, String>().withRuntimeData(restart.data)["WTA_DATA_DIR"]).isEqualTo(app.data.path)
    }

    @Test
    fun legacyMigrationArchivesConflictsWithoutRevivingOldScripts() {
        site.put(".nodejs_extracted", "nodejs|cfg=1")
        site.put("index.js", "old")
        site.put("unpacked.js", "removed")
        site.put("wp-content/database/.ht.sqlite", "records")
        site.put("wp-content/uploads/photo.jpg", "upload")
        site.put("db.sqlite-wal", "pending")
        site.put("settings", "user")
        site.put("records.db", "local")
        val app = RuntimeProjectFiles(site)
        app.prepare(token("new")) {
            it.put("index.js", "new")
            it.put("settings", "defaults")
            it.put("wp-content/database/.ht.sqlite", "empty")
            it.put("wp-content/uploads/photo.jpg", "image")
        }
        assertThat(File(site, "index.js").readText()).isEqualTo("new")
        assertThat(File(site, "unpacked.js").exists()).isFalse()
        assertThat(File(site, "records.db").readText()).isEqualTo("local")
        assertThat(File(site, "wp-content/database/.ht.sqlite").readText()).isEqualTo("records")
        assertThat(File(site, "wp-content/uploads/photo.jpg").readText()).isEqualTo("upload")
        assertThat(File(site, "db.sqlite-wal").readText()).isEqualTo("pending")
        val backups = File(app.data.parentFile, "backups").walkTopDown().filter { it.isFile }.map { it.readText() }.toList()
        assertThat(backups).containsExactly("old", "removed", "user")
    }

    @Test
    fun failedExtractionAllowsRetryAndPreservesPreviousRelease() {
        val app = RuntimeProjectFiles(site)
        app.prepare(token("old")) { it.put("main", "old") }
        site.put("sessions", "active")
        val result = runCatching {
            app.prepare(token("new")) {
                it.put("main", "partial")
                throw IOException("write failed")
            }
        }
        assertThat(result.exceptionOrNull()).isInstanceOf(IOException::class.java)
        assertThat(File(site, "main").readText()).isEqualTo("old")
        assertThat(File(site, "sessions").readText()).isEqualTo("active")
        assertThat(app.prepare(token("old")) { error("not rolled back") }).isFalse()
        assertThat(app.prepare(token("new")) { it.put("main", "new") }).isTrue()
        assertThat(File(site, "sessions").readText()).isEqualTo("active")
    }

    @Test
    fun interruptedDirectorySwitchRecoversBeforeCheckingTheMarker() {
        val app = RuntimeProjectFiles(site)
        app.prepare(token("1")) { it.put("app.py", "old") }
        site.put("files/record", "saved")
        val state = app.data.parentFile!!
        check(site.renameTo(File(state, "previous")))
        state.put("staged/app.py", "incomplete")
        val recovered = RuntimeProjectFiles(site)
        assertThat(recovered.prepare(token("1")) { error("already installed") }).isFalse()
        assertThat(File(site, "app.py").readText()).isEqualTo("old")
        assertThat(File(site, "files/record").readText()).isEqualTo("saved")
        assertThat(File(state, "staged").exists()).isFalse()
    }
}
