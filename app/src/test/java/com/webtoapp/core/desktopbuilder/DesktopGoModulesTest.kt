package com.webtoapp.core.desktopbuilder

import com.google.common.truth.Truth.assertThat
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DesktopGoModulesTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun verifiesModuleAndSortedZipEntriesUsingGoSumFormat() {
        val module = folder.newFile().apply { writeText("module example.org/m\n") }
        assertThat(DesktopGoModules.checksum(module, false))
            .isEqualTo("h1:oLYEV31HsMvpZPijnIFN1mguDFwUXZ84V7yozKlxX3M=")
        val archive = folder.newFile()
        ZipOutputStream(archive.outputStream()).use { zip ->
            for (name in listOf("z", "a")) {
                zip.putNextEntry(ZipEntry("example.org/m@v1.0.0/$name"))
                zip.write(name.toByteArray())
                zip.closeEntry()
            }
        }
        assertThat(DesktopGoModules.checksum(archive, true))
            .isEqualTo("h1:KrtFIIt7RIYWNLQsFLMT98NeAiiVqVUQ0x0hJz2lukc=")
    }
}
