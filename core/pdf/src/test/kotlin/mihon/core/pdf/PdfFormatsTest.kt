package mihon.core.pdf

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PdfFormatsTest {

    @Test
    fun `detects pdf extension case insensitively`() {
        assertTrue(PdfFormats.isPdf("book.pdf"))
        assertTrue(PdfFormats.isPdf("BOOK.PDF"))
        assertTrue(PdfFormats.isPdf("Book.PdF"))
        assertTrue(PdfFormats.isPdf("my.book.v2.pdf"))
        assertTrue(PdfFormats.isPdf("/downloads/Book.PDF"))
    }

    @Test
    fun `rejects non pdf names`() {
        assertFalse(PdfFormats.isPdf("book.txt"))
        assertFalse(PdfFormats.isPdf("book"))
        assertFalse(PdfFormats.isPdf(""))
        assertFalse(PdfFormats.isPdf("book.pdf.zip"))
        assertFalse(PdfFormats.isPdf("book.pd"))
        assertFalse(PdfFormats.isPdf("pdf"))
        assertFalse(PdfFormats.isPdf("book.pdfx"))
    }
}
