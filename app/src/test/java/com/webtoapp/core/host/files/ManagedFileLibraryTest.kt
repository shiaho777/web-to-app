package com.webtoapp.core.host.files

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files

class ManagedFileLibraryTest {
    @get:Rule val temporary = TemporaryFolder()
    private val internal by lazy { temporary.newFolder("internal").canonicalFile }
    private val external by lazy { temporary.newFolder("external").canonicalFile }
    private val library by lazy { ManagedFileLibrary(internal, external) }

    private fun write(root: File, path: String, content: String = path): File =
        File(root, path).apply { parentFile!!.mkdirs(); writeText(content) }

    private fun fails(problem: FileProblem, action: () -> Unit) {
        assertEquals(problem, assertThrows(LibraryException::class.java, action).problem)
    }

    @Test fun indexesBothOutputLocationsAndSeparatesMetadataFromInstallers() {
        val externalApk = write(external, "built_apks/dashboard.APK")
        val internalApk = write(internal, "built_apks/dashboard.APK")
        val metadata = write(external, "built_apks/dashboard.build.json")
        write(external, "update_apks/download.part")
        val update = write(internal, "external/update_apks/update.apk")
        assertEquals(setOf(externalApk, internalApk, update), library.list(null).map { it.file }.toSet())
        library.delete(externalApk)
        assertFalse(metadata.exists())
        assertTrue(internalApk.exists())
        assertEquals(listOf(internalApk), ManagedFileLibrary(internal, null).list(LibraryArea.APK).map { it.file })
    }

    @Test fun opensProjectsOneLevelAtATimeAndMeasuresOnRequest() {
        val html = write(internal, "html_projects/dashboard/assets/home.html", "abcd")
        val project = html.parentFile!!.parentFile!!
        write(internal, "html_projects/registry.json")
        assertEquals(listOf(project), library.list(LibraryArea.PROJECTS).map { it.file })
        assertEquals(listOf(html.parentFile), library.list(null, project).map { it.file })
        assertEquals(1 to 4L, library.folderUsage(project))
        assertNull(library.parentFolder(project))
        assertEquals(project, library.parentFolder(html.parentFile!!))
    }

    @Test fun nestedCopyThenRenameAndMovePreserveOriginalProjectAndRejectConflicts() {
        val html = write(internal, "html_projects/dashboard/assets/home.html", "original")
        val source = html.parentFile!!.parentFile!!
        val personal = library.personalRoot
        library.createFolder(personal, "Archive")
        library.transfer(source, personal, false)
        val copy = File(personal, source.name)
        fails(FileProblem.CONFLICT) { library.transfer(source, personal, false) }
        fails(FileProblem.LOCATION) { library.transfer(copy, File(copy, "assets"), false) }
        fails(FileProblem.LOCATION) { library.rename(source, "broken") }
        fails(FileProblem.LOCATION) { library.transfer(source, personal, true) }
        library.rename(copy, "Dashboard copy")
        library.transfer(File(personal, "Dashboard copy"), File(personal, "Archive"), true)
        assertEquals(html.readText(), File(personal, "Archive/Dashboard copy/assets/home.html").readText())
        assertFalse(copy.exists())
        assertEquals(listOf("Archive"), library.destinationFolders(personal).map { it.name })
    }

    @Test fun neverOverwritesNamesOrLeavesPartialImports() {
        val root = library.personalRoot
        library.importFile(root, "paper.txt") { "first".byteInputStream() }
        fails(FileProblem.CONFLICT) { library.importFile(root, "paper.txt") { "other".byteInputStream() } }
        assertEquals("first", File(root, "paper.txt").readText())
        assertThrows(IOException::class.java) {
            library.importFile(root, "broken.txt") {
                object : InputStream() { override fun read(): Int = throw IOException("interrupted") }
            }
        }
        assertFalse(File(root, "broken.txt").exists())
        for (name in listOf("", "..", "../outside", "/outside", "a/b", "a\\b")) {
            fails(FileProblem.INVALID_NAME) { library.createFolder(root, name) }
        }
    }

    @Test fun neverFollowsLinksWhenBrowsingCopyingMeasuringOrDeleting() {
        val secret = write(internal, "other/private.txt", "private")
        val normal = write(internal, "html_projects/sample/index.txt", "123")
        val root = normal.parentFile!!
        val link = Files.createSymbolicLink(File(root, "outside").toPath(), secret.parentFile!!.toPath()).toFile()
        assertEquals(listOf(normal), library.list(null, root).map { it.file })
        assertEquals(1 to 3L, library.folderUsage(root))
        fails(FileProblem.LOCATION) { library.preview(File(link, secret.name)) }
        fails(FileProblem.LOCATION) { library.transfer(root, library.personalRoot, false) }
        assertFalse(File(library.personalRoot, root.name).exists())
        library.delete(root)
        assertEquals("private", secret.readText())
        assertFalse(root.exists())
    }

    @Test fun protectsRootsAndReportsStaleItems() {
        val file = write(external, "build_logs/old.log")
        fails(FileProblem.LOCATION) { library.delete(file.parentFile!!) }
        fails(FileProblem.LOCATION) { library.delete(write(internal, "prefs.txt")) }
        assertTrue(file.delete())
        fails(FileProblem.MISSING) { library.delete(file) }
    }

    @Test fun storageBreakdownCountsNestedFilesAndExcludesBuildBookkeeping() {
        write(internal, "html_projects/site/pages/about.html", "about")
        write(internal, "html_projects/site/index.html", "html")
        write(external, "built_apks/dashboard.apk", "apk")
        write(external, "built_apks/dashboard.build.json", "meta")
        assertEquals(listOf(LibraryUsage(LibraryArea.PROJECTS, 2, 9), LibraryUsage(LibraryArea.APK, 1, 3)), library.storageUsage())
    }

    @Test fun readsBoundedTextEvenForOneVeryLongLine() {
        val file = write(external, "build_logs/build.log", "αβγδε")
        assertEquals("αβγ" to true, library.preview(file, 3))
        assertEquals("αβγδε" to false, library.preview(file, 5))
        file.writeText("")
        assertEquals("" to false, library.preview(file))
    }

    @Test fun recursiveSearchOnlyReturnsVisibleFilesWithinScope() {
        val nested = write(internal, "html_projects/site/pages/Index.html")
        val other = write(internal, "file_library/second/index.html")
        val build = write(external, "built_apks/index.apk")
        write(external, "built_apks/index.build.json")
        val hidden = write(internal, "private/index.html")
        Files.createSymbolicLink(nested.parentFile!!.resolve("index").toPath(), hidden.parentFile!!.toPath())
        val all = library.searchFiles(null, null, " INDEX ").entries
        assertEquals(setOf(nested, other, build), all.map { it.file }.toSet())
        assertEquals(listOf(nested), library.searchFiles(LibraryArea.PROJECTS, null, "index").entries.map { it.file })
        assertEquals(listOf(other), library.searchFiles(null, other.parentFile, "index").entries.map { it.file })
        assertTrue(library.searchFiles(null, null, "  ").entries.isEmpty())
        fails(FileProblem.LOCATION) { library.searchFiles(null, hidden.parentFile, "index") }
    }

    @Test fun recursiveSearchOnlyReportsTruncationWhenAnotherFileMatches() {
        repeat(FILE_SEARCH_LIMIT) { write(internal, "file_library/items/$it.txt") }
        assertFalse(library.searchFiles(null, null, ".txt").truncated)
        write(internal, "file_library/items/another.txt")
        val result = library.searchFiles(null, null, ".txt")
        assertTrue(result.truncated)
        assertEquals(FILE_SEARCH_LIMIT, result.entries.size)
    }

    @Test fun filtersVisibleNamesAndSortsAcrossCategories() {
        val first = write(external, "built_apks/alpha.apk", "a")
        val second = write(external, "build_logs/Beta-alpha.log", "bbb")
        val third = write(external, "build_logs/other.log", "bb")
        first.setLastModified(2000)
        second.setLastModified(1000)
        val all = library.list(null)
        assertEquals(listOf(first, second), all.visibleEntries(" ALPHA ", LibrarySort.NEWEST).map { it.file })
        assertEquals(listOf(second, third, first), all.visibleEntries("", LibrarySort.LARGEST).map { it.file })
        assertEquals(listOf(first, second, third), all.visibleEntries("", LibrarySort.NAME).map { it.file })
        assertEquals(listOf(third, second, first), all.visibleEntries("", LibrarySort.NAME_DESC).map { it.file })
        assertEquals(listOf(first, third, second), all.visibleEntries("", LibrarySort.SMALLEST).map { it.file })
        assertEquals(listOf(second, first), all.visibleEntries("alpha", LibrarySort.OLDEST).map { it.file })
    }
}
