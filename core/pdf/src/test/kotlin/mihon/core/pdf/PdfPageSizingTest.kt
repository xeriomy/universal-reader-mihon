package mihon.core.pdf

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PdfPageSizingTest {

    @Test
    fun `accepts valid zero based indices`() {
        PdfPageSizing.requireValidIndex(0, 1)
        PdfPageSizing.requireValidIndex(2, 3)

        assertThrows(IllegalArgumentException::class.java) { PdfPageSizing.requireValidIndex(3, 3) }
    }

    @Test
    fun `rejects negative out of bounds and empty document indices`() {
        assertThrows(IllegalArgumentException::class.java) { PdfPageSizing.requireValidIndex(-1, 3) }
        assertThrows(IllegalArgumentException::class.java) { PdfPageSizing.requireValidIndex(3, 3) }
        assertThrows(IllegalArgumentException::class.java) { PdfPageSizing.requireValidIndex(4, 3) }
        assertThrows(IllegalArgumentException::class.java) { PdfPageSizing.requireValidIndex(0, 0) }
        assertThrows(IllegalArgumentException::class.java) { PdfPageSizing.requireValidIndex(0, -1) }
    }

    @Test
    fun `scale is limited by the width cap`() {
        assertEquals(0.5f, PdfPageSizing.scaleFor(pageWidth = 1000, pageHeight = 400, maxWidth = 500, maxHeight = 1000))
        assertEquals(
            PdfPageSizing.PageSize(500, 200),
            PdfPageSizing.fitWithin(pageWidth = 1000, pageHeight = 400, maxWidth = 500, maxHeight = 1000),
        )
    }

    @Test
    fun `scale is limited by the height cap`() {
        assertEquals(0.5f, PdfPageSizing.scaleFor(pageWidth = 400, pageHeight = 1000, maxWidth = 1000, maxHeight = 500))
        assertEquals(
            PdfPageSizing.PageSize(200, 500),
            PdfPageSizing.fitWithin(pageWidth = 400, pageHeight = 1000, maxWidth = 1000, maxHeight = 500),
        )
    }

    @Test
    fun `upscales up to the caps when the page is smaller`() {
        assertEquals(2f, PdfPageSizing.scaleFor(pageWidth = 100, pageHeight = 200, maxWidth = 200, maxHeight = 400))
        assertEquals(
            PdfPageSizing.PageSize(200, 400),
            PdfPageSizing.fitWithin(pageWidth = 100, pageHeight = 200, maxWidth = 200, maxHeight = 400),
        )
    }

    @Test
    fun `fitWithin never exceeds either cap`() {
        val size = PdfPageSizing.fitWithin(pageWidth = 333, pageHeight = 777, maxWidth = 100, maxHeight = 100)
        assertTrue(size.width <= 100 && size.height <= 100)
        assertEquals(PdfPageSizing.PageSize(42, 99), size)

        val onePixel = PdfPageSizing.fitWithin(pageWidth = 1000, pageHeight = 1000, maxWidth = 1, maxHeight = 1)
        assertEquals(PdfPageSizing.PageSize(1, 1), onePixel)
    }

    @Test
    fun `rejects invalid page sizes and caps`() {
        assertThrows(IllegalArgumentException::class.java) {
            PdfPageSizing.scaleFor(pageWidth = 0, pageHeight = 10, maxWidth = 10, maxHeight = 10)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PdfPageSizing.scaleFor(pageWidth = 10, pageHeight = -1, maxWidth = 10, maxHeight = 10)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PdfPageSizing.fitWithin(pageWidth = 10, pageHeight = 10, maxWidth = 0, maxHeight = 10)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PdfPageSizing.fitWithin(pageWidth = 10, pageHeight = 10, maxWidth = 10, maxHeight = -5)
        }
    }
}
