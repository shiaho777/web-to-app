package com.webtoapp.ui.design

import com.google.common.truth.Truth.assertThat
import java.io.File
import org.junit.Test

class ContentMotionCoverageTest {
    private val ui = File("src/main/java/com/webtoapp/ui")

    @Test
    fun `content replacements and nested settings use transitions`() {
        val directSwitch = Regex("""\bCrossfade\s*\(|\bif\s*\(\s*wtaSettingChildrenVisible\s*\(""")
        val files = ui.walkTopDown().filter { it.extension == "kt" }.toList()
        assertThat(files).isNotEmpty()
        val violations = files.flatMap { file ->
            val content = file.readText()
            directSwitch.findAll(content).map {
                val line = content.take(it.range.first).count { char -> char == '\n' } + 1
                "${file.relativeTo(ui)}:$line"
            }
        }
        assertThat(violations).isEmpty()
    }
}
