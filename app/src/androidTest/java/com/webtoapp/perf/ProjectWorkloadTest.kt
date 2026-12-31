package com.webtoapp.perf

import android.util.Log
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.webtoapp.core.apkbuilder.ZipAligner
import com.webtoapp.data.database.AppDatabase
import com.webtoapp.data.model.UserScript
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.data.repository.WebAppRepository
import java.io.File
import java.util.zip.ZipFile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.system.measureNanoTime

@RunWith(AndroidJUnit4::class)
class ProjectWorkloadTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private suspend fun measure(task: String, repetitions: Int, block: suspend () -> Unit) {
        block()
        val samples = List(repetitions) { measureNanoTime { block() } / 1000 }.sorted()
        Log.i("ProjectWorkload", "$task medianUs=${samples[repetitions / 2]} samplesUs=$samples")
    }

    @Test
    fun projectLibrary() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.webAppDao()
            val repository = WebAppRepository(dao)
            val scripts = listOf(UserScript(name = "large", code = "a".repeat(32768)))
            val projects = List(120) { n ->
                WebApp(name = "Project $n", url = "https://example.org/$n", entryId = "entry-$n",
                    packageName = "org.example.p$n",
                    webViewConfig = if (n % 5 == 0) WebViewConfig(injectScripts = scripts) else WebViewConfig())
            }
            val ids = dao.insertAll(projects)
            measure("read120", 7) { check(dao.getAllWebApps().first().size == 120) }
            measure("entry", 31) { check(dao.entryMatches("entry-100").size == 1) }
            val edited = projects.first().copy(id = ids.first())
            measure("save", 21) { check(dao.updatePreservingPublishedIdentity(edited, null)) }
            var number = 0
            measure("rename", 21) { check(repository.renameWebApp(ids.first(), "Renamed ${++number}")) }
            check(dao.getWebAppById(ids.first())?.webViewConfig?.injectScripts == scripts)
        } finally {
            db.close()
        }
    }

    @Test
    fun alignShellTemplate() = runBlocking {
        val original = File.createTempFile("template-", ".apk", context.cacheDir)
        val aligned = File.createTempFile("aligned-", ".apk", context.cacheDir)
        try {
            context.assets.open("template/webview_shell.apk").use { input ->
                original.outputStream().use { output -> input.copyTo(output) }
            }
            measure("align", 3) { check(ZipAligner.align(original, aligned)) }
            check(ZipAligner.verifyNativeLibAlignment(aligned))
            check(ZipAligner.verifyAlignment(aligned))
            ZipFile(original).use { before ->
                ZipFile(aligned).use { after ->
                    check(before.size() == after.size())
                    for (entry in before.entries()) {
                        val result = checkNotNull(after.getEntry(entry.name))
                        check(entry.size == result.size && entry.crc == result.crc)
                    }
                }
            }
        } finally {
            original.delete()
            aligned.delete()
        }
    }
}
