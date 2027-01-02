package com.webtoapp.core.host.files

import com.webtoapp.core.apkbuilder.ApkPublication
import com.webtoapp.core.lightentry.EntryIdentity
import com.webtoapp.core.lightentry.EntryOutput
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ExportNamesTest {
    @get:Rule val temporary = TemporaryFolder()
    private val root by lazy { temporary.newFolder("internal").canonicalFile }
    private val library by lazy { ManagedFileLibrary(root, null) }
    private val id = "a5ca82b2-f36c-4fa7-bc52-98be82f8625c"

    @Test fun onlyTheBuildIdentifierIsRemoved() {
        val stem = "示例_免广告_v2.3_rc1+42"
        assertEquals("$stem.apk", ExportNames.apk("${stem}_$id.APK"))
        assertEquals("2.3_rc1+42", ExportNames.apkVersion("${stem}_$id.APK", "2.3_rc1+42_$id"))
        assertEquals("$stem.apk", ExportNames.apk("$stem.APK"))
        assertEquals("notes_$id.apk", ExportNames.apk("notes_$id.apk"))
        assertEquals("${stem}_12345678.apk", ExportNames.apk("${stem}_12345678.apk"))
        assertEquals("${stem}_$id.aab", ExportNames.apk("${stem}_$id.aab"))
        val owned = File(library.personalRoot, "${stem}_$id.apk")
        library.importFile(library.personalRoot, owned.name) { "user".byteInputStream() }
        assertEquals(owned.name, library.entry(owned).name)
    }

    @Test fun onlyTheProvidedStorageRootMayBeAnAlias() {
        val alias = File(temporary.root, "alias")
        java.nio.file.Files.createSymbolicLink(alias.toPath(), root.toPath())
        val storage = ManagedFileLibrary(alias, null)
        val file = File(alias, "built_apks/Demo_v1.0_$id.APK").apply { parentFile!!.mkdirs(); writeText("original") }
        val entry = storage.entry(file)
        assertEquals("Demo_v1.0.apk", entry.name)
        assertEquals(file.canonicalFile, storage.entryForDocument(storage.documentKey(entry)).file)
        val link = File(file.parentFile, "link.apk")
        java.nio.file.Files.createSymbolicLink(link.toPath(), file.toPath())
        assertThrows(LibraryException::class.java) { storage.entry(link) }
        assertThrows(LibraryException::class.java) { storage.entry(File(alias, "unused/../built_apks/${file.name}")) }
    }

    @Test fun repeatedExportsCopyIndependentlyAndKeepTheirOwnSidecars() {
        val dir = File(root, "built_apks").apply { mkdir() }
        val files = listOf("first", "second").map { text ->
            ApkPublication(dir, "样例", "1/2").use { output ->
                output.apk.writeText(text)
                output.metadata.writeText(text)
                output.apk
            }
        }
        val name = "样例_v1_2.apk"
        assertEquals(2, library.searchFiles(LibraryArea.APK, null, name).entries.size)
        for (file in files) {
            val entry = library.entry(file)
            assertEquals(name, DocumentSource(entry).displayName)
            assertEquals(file, library.entryForDocument(library.documentKey(entry)).file)
            library.transfer(file, library.personalRoot, false)
        }
        assertEquals("first", File(library.personalRoot, name).readText())
        assertEquals("second", File(library.personalRoot, "样例_v1_2 (1).apk").readText())
        library.delete(files.first())
        assertEquals("second", files.last().readText())
        assertEquals("second", dir.listFiles()!!.single { it.extension == "json" }.readText())
    }

    @Test fun launcherIdsRemainPrivateForOldAndNewFileNames() {
        val cache = temporary.newFolder("cache")
        val work = EntryOutput.createWorkspace(cache)
        val identity = EntryIdentity.newId()
        val current = File(work, ExportNames.launcherFile("Web / App", "1/2", identity))
        val old = File(work, "Web App_$identity.apk")
        assertTrue(EntryOutput.owns(cache, current))
        assertTrue(EntryOutput.owns(cache, old))
        assertEquals("Web _ App_v1_2.apk", ExportNames.launcher(current))
        assertEquals("Web App.apk", ExportNames.launcher(old))
        assertEquals(EntryOutput.ARCHIVE, ExportNames.launcher(File(work, EntryOutput.ARCHIVE)))
    }

    @Test fun desktopArchivesKeepTheirArchitectureAndCompoundExtension() {
        for ((target, extension) in listOf("Windows-x64" to "zip", "macOS-ARM64" to "zip", "Linux-x64" to "tar.gz")) {
            val base = "城市地图-1.0.0-$target"
            val legacy = "$base-deadbeef.$extension"
            library.importFile(library.personalRoot, legacy) { "legacy".byteInputStream() }
            val old = library.entry(File(library.personalRoot, legacy))
            assertEquals("$base.$extension", old.name)
            val fresh = library.importExport(library.personalRoot, old.name) { "next".byteInputStream() }
            assertEquals("$base (1).$extension", fresh.name)
            assertEquals("legacy", old.file.readText())
            assertEquals("next", fresh.readText())
        }
        val ordinary = "notes-deadbeef.zip"
        assertEquals(ordinary, ExportNames.legacyDesktop(ordinary))
        val another = "Demo-1.0.0-Linux-x64-deadbeef.zip"
        assertEquals(another, ExportNames.legacyDesktop(another))
    }

    @Test fun concurrentDesktopExportsPublishCompleteFilesWithoutReplacingEachOther() {
        val pool = Executors.newFixedThreadPool(3)
        try {
            val files = (1..3).map { number ->
                pool.submit<File> {
                    library.importExport(library.personalRoot, "App.tar.gz") { number.toString().byteInputStream() }
                }
            }.map { it.get() }
            assertEquals(setOf("App.tar.gz", "App (1).tar.gz", "App (2).tar.gz"), files.map { it.name }.toSet())
            assertEquals(setOf("1", "2", "3"), files.map { it.readText() }.toSet())
            assertThrows(IOException::class.java) { library.importExport(library.personalRoot, "App.tar.gz") { throw IOException() } }
            assertThrows(LibraryException::class.java) { library.importExport(library.personalRoot, "../App.tar.gz") { throw AssertionError() } }
            assertEquals(3, library.list(LibraryArea.PERSONAL).size)
        } finally {
            pool.shutdownNow()
        }
    }
}
