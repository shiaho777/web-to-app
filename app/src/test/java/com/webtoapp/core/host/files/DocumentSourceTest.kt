package com.webtoapp.core.host.files

import com.webtoapp.core.lightentry.EntryIdentity
import com.webtoapp.core.lightentry.EntryOutput
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream

class DocumentSourceTest {
    @get:Rule val temporary = TemporaryFolder()
    private val root by lazy { temporary.newFolder("internal").canonicalFile }
    private val library by lazy { ManagedFileLibrary(root, null) }
    private fun file(path: String, bytes: Int) = File(root, path).apply {
        parentFile!!.mkdirs()
        writeBytes(ByteArray(bytes) { it.toByte() })
    }

    @Test fun onlyCompletedLauncherOutputsCanBeSavedFromCache() {
        val cache = temporary.newFolder("cache")
        val work = EntryOutput.createWorkspace(cache)
        val apk = File(work, "demo_${EntryIdentity.newId()}.apk")
        val archive = File(work, EntryOutput.ARCHIVE)
        for (file in listOf(apk, archive)) {
            file.writeText("signed")
            val source = DocumentSource(file)
            val bytes = ByteArrayOutputStream()
            source.copyTo(library, { bytes }, cache) {}
            assertArrayEquals(file.readBytes(), bytes.toByteArray())
            file.appendText("changed")
            val error = assertThrows(LibraryException::class.java) {
                source.copyTo(library, { throw AssertionError("destination opened") }, cache) {}
            }
            assertEquals(FileProblem.CHANGED, error.problem)
        }
        val link = File(work, "linked_${EntryIdentity.newId()}.apk")
        java.nio.file.Files.createSymbolicLink(link.toPath(), apk.toPath())
        for (file in listOf(link, File(cache, apk.name), File(work, "unsigned.apk"), File(work, "aligned.apk"))) {
            if (file != link) file.writeText("private")
            assertThrows(LibraryException::class.java) {
                DocumentSource(file).copyTo(library, { throw AssertionError("destination opened") }, cache) {}
            }
        }
    }

    @Test fun streamsTheSelectedBytesAndClosesTheDestination() {
        val apk = file("built_apks/example.APK", 400_007)
        val source = DocumentSource(library.entry(apk))
        val bytes = ByteArrayOutputStream()
        var closed = false
        val progress = mutableListOf<Long>()
        source.copyTo(library, {
            object : java.io.FilterOutputStream(bytes) {
                override fun close() {
                    super.close()
                    closed = true
                }
            }
        }) { progress += it }
        assertTrue(closed)
        assertArrayEquals(apk.readBytes(), bytes.toByteArray())
        assertTrue(progress.size > 1)
        assertTrue(progress.zipWithNext().all { it.first < it.second })
        assertEquals(source.bytes, progress.last())
    }

    @Test fun staleOrMissingSourceNeverOpensDestination() {
        val file = file("built_apks/sample.apk", 10)
        val source = DocumentSource(file)
        assertTrue(file.setLastModified(source.modified - 5000))
        fun rejected(problem: FileProblem) {
            val error = assertThrows(LibraryException::class.java) {
                source.copyTo(library, { throw AssertionError("destination opened") }) {}
            }
            assertEquals(problem, error.problem)
        }
        rejected(FileProblem.CHANGED)
        assertTrue(file.delete())
        rejected(FileProblem.MISSING)
    }

    @Test fun changesDuringCopyAreReported() {
        val source = DocumentSource(file("file_library/demo.txt", 300_000))
        val error = assertThrows(LibraryException::class.java) {
            source.copyTo(library, { ByteArrayOutputStream() }) {
                source.file.appendText("more")
            }
        }
        assertEquals(FileProblem.CHANGED, error.problem)
    }

    @Test fun closeFailureIsNotReportedAsSuccess() {
        val source = DocumentSource(file("file_library/note.txt", 12))
        val sink = object : OutputStream() {
            override fun write(b: Int) = Unit
            override fun close() = throw IOException("out of space")
        }
        assertThrows(IOException::class.java) { source.copyTo(library, { sink }) {} }
        assertTrue(source.matchesFile())
    }

    @Test fun sourceMustBelongToLibrary() {
        val source = DocumentSource(file("private/demo.txt", 4))
        val error = assertThrows(LibraryException::class.java) {
            source.copyTo(library, { throw AssertionError("destination opened") }) {}
        }
        assertEquals(FileProblem.LOCATION, error.problem)
    }

    @Test fun measuresDirectoriesOnlyOnRequestAndSortsThemWithFiles() {
        val apk = file("built_apks/sample.apk", 80)
        val project = file("html_projects/site/index.html", 20).parentFile!!
        file("html_projects/site/js/main.js", 70)
        val note = file("file_library/readme.txt", 40)
        val empty = File(library.personalRoot, "empty")
        assertTrue(empty.mkdir())
        val entries = library.list(null)
        assertNull(entries.knownBytes())
        assertFalse(entries.any { it.containedFiles != null })
        val measured = library.measuredEntries(entries).visibleEntries("", LibrarySort.LARGEST)
        assertEquals(listOf(project, apk, note, empty), measured.map { it.file })
        assertEquals(2, measured.first().containedFiles)
        assertEquals(0, measured.last().containedFiles)
        assertEquals(210L, measured.knownBytes())
        assertEquals(90L, measured.visibleEntries("SITE", LibrarySort.LARGEST).knownBytes())
    }

    @Test fun refusesToDeleteAnItemReplacedSinceConfirmationOpened() {
        val file = file("file_library/notes.txt", 5)
        val entry = library.entry(file)
        file.appendText("updated")
        assertEquals(FileProblem.CHANGED, assertThrows(LibraryException::class.java) {
            library.delete(entry)
        }.problem)
        assertTrue(file.exists())
    }

    @Test fun searchesPastThePreviewLimitWithLineNumbersAndOverlappingBuffers() {
        val log = file("build_logs/example.log", 0)
        log.writeText("x".repeat(8190) + "FaILED\r\n" + "x".repeat(50000) + "\nfailed and FAILED")
        val result = library.findText(log, "failed")
        assertEquals(listOf(1L, 3L, 3L), result.hits.map { it.line })
        assertEquals(listOf("FaILED", "failed", "FAILED"), result.hits.map { it.text.substring(it.start, it.end) })
        assertTrue(result.hits.all { it.text.length < 200 })
        assertFalse(result.truncated)
        assertTrue(library.findText(log, "unknown").hits.isEmpty())
    }

    @Test fun capsSearchMemoryAndReportsOnlyRealOverflow() {
        val log = file("build_logs/example.log", 0)
        log.writeText("第一行\r😀测试😀测试")
        val hits = library.findText(log, "测试", limit = 2)
        assertEquals(listOf(2L, 2L), hits.hits.map { it.line })
        assertFalse(hits.truncated)
        log.appendText("测试".repeat(50_000))
        val limited = library.findText(log, "测试", limit = 2)
        assertTrue(limited.truncated)
        assertEquals(2, limited.hits.size)
    }

    @Test fun findsHitsExactlyAtWindowBoundariesOnce() {
        val log = file("build_logs/example.log", 0)
        for (offset in listOf(0, 8099, 8100, 8101, 8191, 8192, 8193, 16384)) {
            log.writeText("a".repeat(offset) + "id" + "b".repeat(10_000))
            val match = library.findText(log, "id").hits.single()
            assertEquals("id", match.text.substring(match.start, match.end))
        }
    }
}
