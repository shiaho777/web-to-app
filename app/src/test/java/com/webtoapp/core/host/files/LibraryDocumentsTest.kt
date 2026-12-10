package com.webtoapp.core.host.files

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.nio.file.Files

class LibraryDocumentsTest {
    @get:Rule val temporary = TemporaryFolder()
    private val internal by lazy { temporary.newFolder("internal").canonicalFile }
    private val external by lazy { temporary.newFolder("external").canonicalFile }
    private val library by lazy { ManagedFileLibrary(internal, external) }
    private val documents by lazy { LibraryDocuments(library) }

    private fun file(base: File, path: String): File = File(base, path).apply {
        parentFile!!.mkdirs()
        writeText(name)
    }

    @Test fun directoryTreeAndBreadcrumbsUseTheSameStableDocumentIds() {
        val nested = file(internal, "html_projects/项目 42/pages/100%.html")
        val id = library.documentKey(library.entry(nested))
        val doc = documents.resolve(id)
        val path = documents.path(doc)
        assertEquals(listOf("library", "area/PROJECTS", "internal/html_projects/项目 42",
            "internal/html_projects/项目 42/pages", id), path)
        path.zipWithNext().forEach { (parent, child) ->
            assertTrue(documents.isChild(parent, child))
            assertTrue(documents.children(documents.resolve(parent)).any { it.id == child })
        }
        assertTrue(documents.isChild(path[2], id))
        assertFalse(documents.isChild("area/PERSONAL", id))
        assertFalse(documents.isChild(id, id))
        assertEquals(nested, doc.entry!!.file)
        assertThrows(IOException::class.java) { documents.children(doc) }
    }

    @Test fun fileIdsKeepInternalAndExternalBuildsDistinct() {
        val builds = listOf(internal, external).map { file(it, "built_apks/same.apk") }
        val entries = documents.children(documents.resolve("area/APK"))
        assertEquals(2, entries.map { it.id }.distinct().size)
        assertEquals(builds.toSet(), entries.map { documents.resolve(it.id).entry!!.file }.toSet())
        builds.first().delete()
        assertThrows(IOException::class.java) { documents.resolve("internal/built_apks/same.apk") }
    }

    @Test fun onlyDocumentsVisibleInTheLibraryCanBeAddressed() {
        file(internal, "other/private.txt")
        file(internal, "built_apks/demo.build.json")
        file(internal, "html_projects/settings.json")
        val valid = file(internal, "file_library/ok.txt")
        val link = File(valid.parentFile, "alias")
        Files.createSymbolicLink(link.toPath(), File(internal, "other").toPath())
        for (id in listOf("internal/other/private.txt", "internal/built_apks/demo.build.json", "internal/html_projects/settings.json",
            "internal/file_library/../other/private.txt", "internal/file_library/alias/private.txt", "internal//file_library/ok.txt",
            "internal/file_library/./ok.txt", "area/MISSING", "external", "internal/file_library/")) {
            assertThrows(id, IOException::class.java) { documents.resolve(id) }
        }
        assertEquals(listOf(valid), documents.children(documents.resolve("area/PERSONAL")).map { it.entry!!.file })
    }
}
