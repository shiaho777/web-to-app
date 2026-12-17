package com.webtoapp.core.webview

import android.graphics.pdf.PdfDocument
import android.print.PrintAttributes
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PrintBridgeInstrumentedTest {
    @Test
    fun webPagesSuggestPortraitWithoutFixingPaperSize() {
        val attributes = PrintBridge.printAttributes()
        assertEquals(PrintAttributes.MediaSize.UNKNOWN_PORTRAIT, attributes.mediaSize)
        assertEquals(PrintAttributes.Margins.NO_MARGINS, attributes.minMargins)
        assertEquals(300, attributes.resolution?.horizontalDpi)
        assertEquals(300, attributes.resolution?.verticalDpi)
    }

    @Test
    fun mixedPdfUsesFirstPageWithoutChangingTheFile() {
        assertPdfOrientation(PrintAttributes.MediaSize.UNKNOWN_LANDSCAPE, 842 to 595, 595 to 842)
        assertPdfOrientation(PrintAttributes.MediaSize.UNKNOWN_PORTRAIT, 595 to 842, 842 to 595)
    }

    @Test
    fun squarePdfUsesPortrait() {
        assertPdfOrientation(PrintAttributes.MediaSize.UNKNOWN_PORTRAIT, 500 to 500)
    }

    private fun assertPdfOrientation(expected: PrintAttributes.MediaSize, vararg sizes: Pair<Int, Int>) {
        val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val file = File.createTempFile("print_test_", ".pdf", cache)
        try {
            val document = PdfDocument()
            try {
                sizes.forEachIndexed { index, (width, height) ->
                    val info = PdfDocument.PageInfo.Builder(width, height, index + 1).create()
                    document.finishPage(document.startPage(info))
                }
                file.outputStream().use { document.writeTo(it) }
            } finally {
                document.close()
            }
            val original = file.readBytes()
            assertEquals(expected, PrintBridge.printAttributes(file).mediaSize)
            assertArrayEquals(original, file.readBytes())
        } finally {
            file.delete()
        }
    }
}
