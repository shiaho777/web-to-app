package com.webtoapp.ui.shell

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PdfThumbnailBatchTest {
    @Test
    fun `keeps requested page order and supplies a default thumbnail edge`() {
        assertEquals(
            PdfThumbnailBatch("sample", listOf(2, 0, 8), 256),
            PdfThumbnailBatch.decode(JsonParser.parseString("""{"document":"sample","pages":[2,0,8]}""").asJsonObject)
        )
    }

    @Test
    fun `rejects invalid page lists and thumbnail sizes`() {
        listOf(
            """{"document":"sample","pages":[]}""",
            """{"document":"sample","pages":[1,1]}""",
            """{"document":"sample","pages":[-1]}""",
            """{"document":"sample","pages":[0],"edge":481}""",
            """{"document":"sample","pages":[0],"edge":"wide"}"""
        ).forEach { json ->
            assertThrows(IllegalArgumentException::class.java) {
                PdfThumbnailBatch.decode(JsonParser.parseString(json).asJsonObject)
            }
        }
    }
}
